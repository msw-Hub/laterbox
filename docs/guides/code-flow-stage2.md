# 2단계까지의 백엔드 코드 흐름 (요청 순서대로 읽기)

2단계까지 만든 백엔드를 **요청이 들어와 응답이 나가는 순서**로 따라간다. 이 문서는 2026-12-16의 develop 코드와 PR #63(강제 종료 후 lease 복구와 fencing 증명)의 브랜치 코드를 직접 읽고 썼다. 설명 문서이며 근거 문서는 아니다(근거는 PRD·ERD·API.md).

예시 인물은 하나로 통일한다.

```text
회원 "reader1"  (users.id = 7, 역할 MEMBER, 상태 APPROVED, 하루 저장 한도 20건)
접속 IP 203.0.113.5 (문서용 예시 주소)
```

| 흐름 | 무엇 |
|---|---|
| 0 | 모든 요청이 컨트롤러 전에 지나는 관문 |
| 1 | 로그인 |
| 2 | 회원가입 |
| 3 | 관리자의 회원 이용 중지 |
| 4 | 글 하나 조회(남의 글 막기) |
| 5 | 글 저장 |
| 6 | 워커 한 바퀴: 작업 가져가기 → 처리 → 결과 반영(늦은 결과 차단) |
| 7 | 처리 실패와 재시도 예약 |
| 8 | 점유 시간 만료 복구(서버가 죽었을 때) |
| 9 | 강제 종료 확인을 시간 순서로 (6·8을 묶어 보기) |

---

## 흐름 0. 모든 요청이 지나는 관문

**누가 무엇을 하나**: 브라우저가 어떤 API를 부르든, 컨트롤러에 닿기 전에 서버가 "맞는 문으로 왔는지, 다른 사이트가 시킨 요청은 아닌지, 이 사람이 해도 되는 일인지"를 차례로 본다. 건물 입구의 보안 게이트를 세 번 지나는 것과 같다.

용어: **CSRF**(사이트 간 요청 위조. 다른 사이트가 내 브라우저의 로그인 쿠키를 빌려 몰래 요청을 보내는 공격), **Origin**(요청을 만든 페이지의 주소. 브라우저가 붙인다).

값 예시: reader1이 글을 저장한다. `POST /api/articles`, 공개 포트 8080, `Origin: http://localhost:8080`, `X-XSRF-TOKEN` 헤더 있음.

| 순서 | 파일(클래스.메서드) | 일어나는 일 | 다음으로 넘기는 것 |
|---|---|---|---|
| 1 | `PortRoutingFilter.doFilterInternal` | 경로를 Spring이 컨트롤러를 찾는 방식 그대로 해석한다(`/%69nternal`도 `/internal`로 본다). "관리 경로(`/internal/**`)인가"와 "관리 포트(8081)로 왔는가"가 다르면 **여기서 404**. 깨진 인코딩이면 **여기서 400** | 예시는 공개 경로 + 공개 포트라 통과 |
| 2 | `SecurityConfig` (두 규칙 묶음 중 선택) | 관리 포트 요청이면 `adminPortFilterChain`, 아니면 `securityFilterChain`을 탄다 | 공개 규칙 |
| 3 | `OriginCheckFilter.doFilterInternal` | GET 같은 읽기는 그냥 통과. 변경 요청은 Origin이 허용 목록에 없으면 **여기서 403 `CSRF_INVALID`** | 통과 |
| 4 | Spring Security CSRF 검사 | 쿠키 `XSRF-TOKEN`과 헤더 `X-XSRF-TOKEN`이 다르면 **403 `CSRF_INVALID`**(`applyCommon`의 accessDeniedHandler가 이름을 붙임) | 통과 |
| 5 | 세션 조회 (Spring Session, DB) `[DB]` | 쿠키의 세션 ID로 DB의 세션을 찾아 로그인 정보(`LoginUser(7, "reader1", MEMBER)`)를 꺼낸다. 없으면 로그인 안 한 상태 | `LoginUser` |
| 6 | `SecurityConfig.securityFilterChain` 권한 규칙 | 위에서 아래로 처음 맞는 규칙을 쓴다. 로그인 안 했으면 **401**. `/api/admin/**`는 관리자만(**403 `ADMIN_REQUIRED`**). POST·PUT·PATCH·DELETE는 데모면 **403 `DEMO_READ_ONLY`**(`notDemo`) | 통과하면 컨트롤러로 |

데모 차단을 경로가 아니라 **메서드**로 건 이유: 앞으로 생길 변경 API에도 따로 적지 않아도 자동으로 막힌다.

---

## 흐름 1. 로그인

**누가 무엇을 하나**: 회원이 아이디·비밀번호를 보내면, 서버는 막힌 사람인지 먼저 보고, 비밀번호를 비교한 뒤, 세션(로그인 상태를 기억하는 서버 쪽 기록)을 만들어 쿠키로 돌려준다. 출입증을 발급하기 전에 블랙리스트부터 확인하는 경비실과 같다.

값 예시: `POST /api/auth/login`, `{ "username": "reader1", "password": "correct-horse-1" }`

| 순서 | 파일(클래스.메서드) | 일어나는 일 | 다음으로 넘기는 것 |
|---|---|---|---|
| 1 | `AuthController.login` | IP를 구한다(`ClientIpResolver.resolve` → `203.0.113.5`) | IP, 아이디 |
| 2 | `LoginLimitService.checkNotBlocked` `[DB]` | `request_limits`에서 IP 차단, 계정 차단을 본다. 막혀 있으면 **비밀번호를 보기도 전에 429 `LOGIN_RATE_LIMITED`** | 통과 |
| 3 | `AuthController.login` | 입력 형식 오류(빈 값 등)면 **400 `VALIDATION_ERROR`**. 차단 검사를 먼저 하는 이유: 형식 오류로 차단 여부를 떠보지 못하게 | 아이디·비밀번호 |
| 4 | `AuthService.authenticate` → `checkPassword` `[DB]` | 72바이트 넘는 비밀번호는 비교 없이 실패. 아이디가 없어도 가짜 해시와 한 번 비교한다(응답 시간으로 아이디 존재가 드러나지 않게). 틀리면 `invalidCredentials` | 실패면 순서 5, 맞으면 순서 6 |
| 5 | `LoginLimitService.recordFailure` `[DB][별도 TX]` | IP와 계정 실패 횟수를 올린다. 새 트랜잭션(`REQUIRES_NEW`)이라 로그인이 실패로 롤백돼도 횟수는 남는다. 그다음 **401 `INVALID_CREDENTIALS`**(아이디 없음과 비밀번호 틀림이 같은 응답) | 끝 |
| 6 | `AuthService.authenticate` | 비밀번호는 맞았다. 상태가 승인 대기면 **403 `ACCOUNT_PENDING`**, 이용 중지면 **403 `ACCOUNT_SUSPENDED`** | `LoginUser(7, "reader1", MEMBER)` |
| 7 | `LoginSessionManager.login` `[DB]` | 세션 ID를 새로 바꾸고(세션 고정 공격 방지), 로그인 전 CSRF 토큰을 버리고, 인증 정보를 세션에 저장한다. 공개 포트는 7일, 관리 포트는 30분 유지. 세션은 이 순간 바로 DB에 쓰인다 | 세션 쿠키 |
| 8 | `AuthService.checkStillApproved` `[DB]` | 상태를 DB에서 **한 번 더** 읽는다. 비밀번호 비교(수백 ms) 사이에 관리자가 이용 중지를 했으면 방금 만든 세션을 지우고 **403** | 통과 |
| 9 | `AuthService.findMe` | 화면용 정보(아이디, 역할, 하루 한도 20) | 200 응답 |

8번이 있는 이유는 흐름 3과 짝이다. 중지 쪽은 "상태 저장 → 세션 삭제", 로그인 쪽은 "세션 저장 → 상태 재확인"이라 둘이 어떻게 겹쳐도 한쪽이 다른 쪽의 변경을 본다(교차 검수 사례 7).

---

## 흐름 2. 회원가입

**누가 무엇을 하나**: 처음 온 사람이 아이디·비밀번호·이름을 보내면, 서버는 "승인 대기" 회원으로만 만들어 둔다. 로그인은 관리자가 승인해야 된다. 신청서를 받아 서랍에 넣어 두기만 하는 접수처다.

값 예시: `POST /api/auth/signup`, `{ "username": "reader2", "password": "pw-2026-new", "name": "둘째" }`

| 순서 | 파일(클래스.메서드) | 일어나는 일 | 다음으로 넘기는 것 |
|---|---|---|---|
| 1 | `AuthController.signup` → `SignupService.checkAvailable` `[DB]` | IP가 차단 중이거나 승인 대기 인원이 상한이면 **429 `SIGNUP_TEMPORARILY_UNAVAILABLE`** (세지 않음) | 통과 |
| 2 | `SignupService.recordAttempt` `[DB][별도 TX]` | 신청 횟수를 올린다. "막혀 있지 않을 때만 올린다"를 SQL 한 문장(`increaseUnlessBlocked`)에서 판단한다. 0건이면 동시에 온 다른 요청이 먼저 한도를 채운 것이라 **429** | 통과 |
| 3 | `AuthController.signup` | 비밀번호 72바이트 초과, 형식 오류면 **400 `VALIDATION_ERROR`**. 이 실패도 2번에서 이미 셌다 | 요청 |
| 4 | `SignupService.signup` `[DB]` | 같은 아이디가 있으면 **409 `USERNAME_ALREADY_EXISTS`**. 없으면 비밀번호를 해시해 `MEMBER` / `PENDING`으로 저장한다(요청에 역할을 넣어도 무시) | |
| 5 | `UserRepository.saveAndFlush` `[DB]` | 4번 확인과 저장 사이에 같은 아이디가 먼저 들어왔으면 유니크 제약에 걸린다. 이것도 **409** | 201 응답, 세션은 만들지 않음 |

2번을 "읽고 나서 올리기" 두 단계로 하지 않는 이유: 같은 IP로 8건이 동시에 오면 모두 "안 막힘"을 읽고 넘어가 한도를 넘겼다(교차 검수 사례 2).

---

## 흐름 3. 관리자의 회원 이용 중지

**누가 무엇을 하나**: 관리자가 회원 관리 화면에서 회원을 이용 중지하면, 서버는 상태를 바꾸고 그 회원의 **모든 세션을 즉시 지운다**. 출입증 명단에서 지우는 동시에 이미 발급한 출입증도 회수하는 것이다.

값 예시: 관리자가 `POST /api/admin/members/7/suspend`. 이 경로는 공개 포트의 경로이고, 흐름 0의 6번에서 관리자 역할만 통과한다(관리 포트 8081은 `/internal/**`만 받는다)

| 순서 | 파일(클래스.메서드) | 일어나는 일 | 다음으로 넘기는 것 |
|---|---|---|---|
| 1 | `AdminMemberController.suspend` | 관리자만 여기 온다(흐름 0의 6번) | `memberId = 7` |
| 2 | `MemberAdminService.findManageable` `[DB]` | 없으면 **404 `MEMBER_NOT_FOUND`**, 관리자·데모면 **`MEMBER_NOT_MANAGEABLE`**, 지금 상태가 APPROVED가 아니면 **`INVALID_MEMBER_STATUS`** | `User(7)` |
| 3 | `MemberAdminService.suspend` `[DB]` | 상태를 SUSPENDED로 바꿔 `saveAndFlush`로 바로 확정한다. 이 메서드는 트랜잭션 밖이라 여기서 커밋된다 | |
| 4 | `MemberAdminService.suspend` `[DB]` | 아이디로 색인된 세션(`findByPrincipalName("reader1")`)을 모두 지운다 | 200 응답 |

순서가 "상태 저장 → 세션 삭제"인 이유: 반대로 하면 세션을 지운 직후 상태가 아직 APPROVED라 새 로그인이 생길 수 있다. 그리고 상태 저장 직후에 끼어든 로그인은 흐름 1의 8번이 잡는다.

이용 중지된 회원의 글 작업은 흐름 6의 4번에서 가져가지 않는다(`u.status = 'APPROVED'` 조건).

---

## 흐름 4. 글 하나 조회 (남의 글 막기)

**누가 무엇을 하나**: 회원이 글 번호로 글을 열면, 서버는 "그 번호이면서 **내 글**이고 삭제되지 않은 것"만 찾는다. 남의 글이면 "없다"고 답한다. 용어: **IDOR**(번호만 바꿔서 남의 데이터를 보는 공격).

값 예시: reader1이 `GET /api/articles/42`. 42번은 다른 회원의 글.

| 순서 | 파일(클래스.메서드) | 일어나는 일 | 다음으로 넘기는 것 |
|---|---|---|---|
| 1 | `ArticleController` (GET `/{articleId}`) | 세션의 `userId = 7`과 `articleId = 42`를 넘긴다 | |
| 2 | `ArticleQueryService.findMyArticle` `[DB]` | `findByIdAndUserIdAndDeletedAtIsNull(42, 7)`. 조건에 주인이 들어 있어 남의 글은 아예 찾아지지 않는다. **404 `ARTICLE_NOT_FOUND`** (남의 글과 없는 글이 같은 응답) | 내 글이면 200 |

"찾은 뒤 주인을 비교"가 아니라 "주인 조건으로 찾기"라서, 비교를 빠뜨리는 실수가 생길 자리가 없다.

---

## 흐름 5. 글 저장

**누가 무엇을 하나**: 회원이 주소 하나를 보내면, 서버는 주소를 검사·정리하고, 이미 저장한 주소면 그 글을 돌려주고, 새 주소면 하루 한도를 하나 쓰고 글과 "본문 수집 작업"을 함께 만든다. 본문은 지금 가져오지 않고 나중에 워커가 한다. 택배 접수 창구에서 송장만 붙이고 배송은 기사에게 넘기는 것과 같다.

용어: **정규화**(같은 페이지를 가리키는 서로 다른 모양의 주소를 하나로 맞추기), **트랜잭션**(여러 DB 변경을 "전부 되거나 전부 안 되거나"로 묶는 단위).

값 예시: reader1이 오늘 3건 저장한 상태에서

```json
POST /api/articles
{ "url": " HTTPS://Example.com:443?utm_source=x&id=5#top " }
```

| 순서 | 파일(클래스.메서드) | 일어나는 일 | 다음으로 넘기는 것 |
|---|---|---|---|
| 1 | `ArticleController.saveArticle` | 흐름 0을 지났다(데모는 이미 403). 빈 주소 등 형식 오류는 `@Valid`에서 **400** | `LoginUser(7)`, 원래 주소 |
| 2 | `ArticleSaveService.save` `[TX 시작]` | 이 메서드 전체가 트랜잭션 하나다 | |
| 3 | `SaveUrlValidator.validate` | http/https만, 포트 80/443만, 주소 안 아이디·비밀번호 금지, 호스트 255자 이하. 어기면 **400 `INVALID_URL`** | |
| 4 | `UrlNormalizer.normalize` | 공백 제거 → 스킴·호스트 소문자 → 기본 포트 제거 → 빈 경로는 `/` → `utm_*`·`fbclid`·`gclid`와 `#top` 제거. 결과 `https://example.com/?id=5`. 2,000자를 넘으면 **400** | `ValidUrl(normalized="https://example.com/?id=5", source="example.com")` |
| 5 | `ArticleSaveRepository.insertIfAbsent` `[DB]` | `INSERT ... ON CONFLICT (user_id, normalized_url) WHERE deleted_at IS NULL DO NOTHING RETURNING`. 같은 주소가 이미 있으면 0건 | 새 글이면 순서 7, 아니면 순서 6 |
| 6 | `ArticleSaveRepository.findActive` `[DB]` | 이미 있던 글을 찾아 돌려준다. **한도를 쓰지 않고 작업도 만들지 않는다** | **200** + 기존 글 |
| 7 | `ArticleSaveRepository.increaseDailyCount` `[DB]` | 오늘(서울 날짜) 카운터 행을 없으면 만들고, `UPDATE ... SET count = count + 1 WHERE count < 20`. 3 → 4 | 1건 |
| 8 | `ArticleSaveService.save` | 7번이 0건이면(이미 20건) **429 `DAILY_LIMIT_EXCEEDED`** + `dailyLimit: 20`. 예외라 트랜잭션이 되돌려져 **5번에서 넣은 글도 사라진다** | |
| 9 | `ArticleSaveRepository.insertExtractJob` `[DB][TX 끝]` | `jobs`에 `EXTRACT / PENDING / attempt 0 / next_retry_at = 지금`을 넣는다. 커밋되면 워커가 볼 수 있다 | **202** + 새 글(수집 상태 PENDING, 요약 WAITING) |

한도 검사를 "세어 보고 나서 저장"으로 하지 않고 7번 UPDATE의 조건 하나로 하는 이유: 동시에 두 건이 와도 DB가 한 건씩 줄 세워 처리하므로 20건을 넘을 수 없다(흐름 2의 2번과 같은 원리). 삭제해도 한도는 돌려주지 않는다(PRD 6.2, 2026-12-16 결정).

---

## 흐름 6. 워커 한 바퀴: 가져가기 → 처리 → 결과 반영

**누가 무엇을 하나**: 서버 안의 워커(요청 없이 스스로 도는 일꾼)가 5초마다 대기 작업을 하나 가져가 처리하고, 결과를 글에 쓴다. 결과를 쓸 때 "내가 아직 이 일의 주인인지"를 번호표로 확인한다. 세탁소에서 맡긴 옷을 찾을 때 번호표가 맞아야 내주는 것과 같다.

용어: **claim**(작업을 "내가 한다"고 가져가기), **lease**(가져간 작업을 맡아 둘 수 있는 시간. 수집 2분, 요약 30분), **lock_token**(가져갈 때마다 새로 주는 번호표), **fencing**(번호표가 바뀐 늦은 결과를 막기), **SKIP LOCKED**(다른 워커가 잠근 행은 기다리지 않고 건너뛰기).

값 예시: 흐름 5에서 만든 작업 `jobs.id = 100`(글 51번).

| 순서 | 파일(클래스.메서드) | 일어나는 일 | 다음으로 넘기는 것 |
|---|---|---|---|
| 1 | `JobWorker.runExtract` (`@Scheduled`, 5초 간격) → `drain` | 일감이 있는 동안 `runOnce`를 반복한다. 수집·요약이 따로 돈다(스케줄 스레드 4개) | `EXTRACT` |
| 2 | `JobWorker.runOnce` | 수집 처리기가 없으면 가져가지 않고 끝(2단계에는 실제 처리기가 없다. 가져가면 일 없이 점유만 하게 됨) | |
| 3 | `JobClaimService.claim` `[TX 시작]` → `JobClaimRepository.cancelPendingOfDeletedArticles` `[DB]` | 삭제된 글의 대기 작업은 가져가지 않고 `CANCELLED`로 바꾼다 | |
| 4 | `JobClaimRepository.claimOne` `[DB]` | 대기 중이고, 재시도 시각이 지났고, 글이 안 지워졌고, 글 주인이 APPROVED인 작업 중 가장 오래된 하나를 `FOR UPDATE OF j SKIP LOCKED`로 잠근다. 바로 `PROCESSING`, 새 `lock_token = T1`, `attempt 0 → 1`, `lease_until = 지금 + 2분`으로 바꾼다 | `ClaimedJob(id=100, article=51, token=T1, attempt=1)` |
| 5 | `JobClaimRepository.markArticleProcessing` `[DB][TX 끝]` | 같은 트랜잭션에서 글 51번을 "수집 중"으로. 작업과 글 상태가 어긋나 보이는 순간이 없다 | |
| 6 | `JobHandler.handle` (처리기) | **트랜잭션 밖**에서 처리한다(외부 요청이 오래 걸려도 DB 잠금을 쥐지 않게). 결과를 쓸 함수(`ResultWriter`)를 돌려준다. 예상한 실패(`JobFailedException`)면 흐름 7로. 예상 못한 예외면 로그만 남기고 그대로 둔다(흐름 8이 회수) | `ResultWriter` |
| 7 | `JobResultService.complete` `[TX 시작]` → `JobResultRepository.lockIfOwner` `[DB]` | `status = PROCESSING AND lock_token = T1`인 작업과 그 글을 `FOR UPDATE`로 잠근다. 0건이면 번호표가 바뀐 것: **아무것도 쓰지 않고 `STALE`** | 글 삭제 여부 |
| 8 | `JobResultService.complete` | 글이 그사이 삭제됐으면 결과를 버리고 작업을 `CANCELLED` | |
| 9 | `ResultWriter.write` → `JobResultRepository.complete` `[DB][TX 끝]` | 결과를 글에 쓰고 작업을 `COMPLETED`. 잠금을 쥔 채라 다른 쪽이 끼어들 수 없다 | `COMPLETED` |

4번에서 가져가는 순간 바로 `PROCESSING`으로 바꾸고 트랜잭션을 닫는 이유: 잠금을 처리 내내 쥐고 있으면 처리가 길어질 때 DB가 막힌다. 대신 "누가 언제까지 맡았는지(lease)"를 적어 두고, 결과를 쓸 때 번호표로 확인한다.

---

## 흐름 7. 처리 실패와 재시도 예약

**누가 무엇을 하나**: 처리기가 "이번엔 실패"라고 알리면, 서버는 몇 번째 시도인지 보고 나중에 다시 하도록 예약하거나, 4번째면 포기하고 실패로 확정한다.

값 예시: 흐름 6의 작업 100이 1번째 시도에서 `JobFailedException("FETCH_TIMEOUT", "응답 없음")`

| 순서 | 파일(클래스.메서드) | 일어나는 일 | 다음으로 넘기는 것 |
|---|---|---|---|
| 1 | `JobWorker.runOnce` | 예외를 잡아 `JobFailureService.fail`로 넘긴다 | `job(token=T1, attempt=1)`, 오류 종류 |
| 2 | `JobFailureService.fail` `[TX 시작]` → `JobResultRepository.lockIfOwner` `[DB]` | 흐름 6의 7번과 같은 번호표 확인. 늦은 실패 보고면 **`STALE`, 아무것도 안 바꿈** | |
| 3 | `JobFailureService.fail` | 글이 삭제됐으면 재시도 없이 `CANCELLED` | |
| 4 | `JobRetryPolicy.isFinal` | 시도 횟수가 4 이상이면 최종 실패. 1이라 아님 | |
| 5 | `JobRetryPolicy.retryDelay` | 1번째 실패 → 1분, 2번째 → 10분, 3번째 이후 → 1시간 | 지금 + 1분 |
| 6 | `JobFailureRepository.scheduleRetry`, `markArticleWaiting` `[DB][TX 끝]` | 작업을 `PENDING` + 재시도 시각으로, 오류 내용(1,000자까지)을 남긴다. 글은 다시 "수집 대기" | `RETRY_SCHEDULED` |
| 4' | (4번째 시도였다면) `markFailed`, `markArticleFailed` | 작업 `FAILED`, 글은 수집 `FAILED` / 요약 `NOT_AVAILABLE` | `FAILED` |

---

## 흐름 8. 점유 시간 만료 복구 (서버가 죽었을 때)

**누가 무엇을 하나**: 처리 중에 서버가 죽으면 작업은 "처리 중"으로 남는다. 1분마다 도는 복구가 "맡은 시간이 지났는데 아직 처리 중"인 작업을 찾아 대기로 되돌리거나, 시도 횟수를 다 썼으면 실패로 확정한다. 반납 기한이 지난 대출 도서를 찾아 서가로 돌려놓는 사서와 같다.

값 예시: 작업 100이 `PROCESSING, token=T1, attempt=1, lease_until=10:02`인 채 서버가 10:01에 죽었다. 지금 10:03.

| 순서 | 파일(클래스.메서드) | 일어나는 일 | 다음으로 넘기는 것 |
|---|---|---|---|
| 1 | `JobWorker.recoverExpired` (`@Scheduled`, 1분 간격) | 서버가 다시 켜지면 이 스케줄도 다시 돈다 | |
| 2 | `LeaseRecoveryService.recoverExpired` `[TX 시작]` → `LeaseRecoveryRepository.lockExpired` `[DB]` | `PROCESSING AND lease_until < 지금`인 작업과 글을 최대 100건 `FOR UPDATE ... SKIP LOCKED`로 잠근다. 그 순간의 번호표(T1)도 같이 읽는다 | `ExpiredJob(100, token=T1, attempt=1)` |
| 3 | `LeaseRecoveryService.recoverExpired` | 글이 삭제됐으면 `CANCELLED` | |
| 4 | `JobRetryPolicy.isFinal` | attempt 4면 `markFailed`(오류 "점유 시간 만료") + 글 실패. 1이라 아님 | |
| 5 | `LeaseRecoveryRepository.scheduleRetry`, `JobFailureRepository.markArticleWaiting` `[DB][TX 끝]` | `WHERE lock_token = T1` 조건으로 `PENDING`, 재시도 10:04, 번호표·점유를 비운다. 글은 "수집 대기" | 복구 1건 |

5번에 `lock_token = T1` 조건을 거는 이유: 2번과 5번 사이에 무슨 일이 있어도 "내가 본 그 실행"만 되돌린다.

---

## 흐름 9. 강제 종료 확인을 시간 순서로 (Task 042)

흐름 6·7·8을 한 작업의 시간 순서로 다시 본다. 확인용 처리기는 40초 기다렸다 끝난다.

```text
시각    일어난 일                                        작업 상태             번호표  시도
10:00   저장 → 작업 생성 (흐름 5)                         PENDING               -       0
10:00   워커가 가져감 (흐름 6의 4번)                       PROCESSING, ~10:02    T1      1
10:00   처리 중에 docker compose kill api                  PROCESSING (그대로)   T1      1
10:00   api 다시 켬
10:03   복구가 만료 발견 (흐름 8)                          PENDING, 재시도 10:04 -       1
10:04   워커가 다시 가져감                                 PROCESSING            T2      2
10:05   처리 끝, 번호표 T2 확인 후 반영 (흐름 6의 7~9번)    COMPLETED             T2      2
```

- **4번 반복하면**: 시도 1·2·3은 위처럼 PENDING으로 돌아가고, 4번째 실행이 죽은 뒤 복구가 `attempt 4`를 보고 `FAILED`로 확정한다. 실제 확인 결과는 `FAILED|4`, 글은 수집 `FAILED` / 요약 `NOT_AVAILABLE`.
- **fencing (`FencingWorkerIntegrationTest`)**: 위 표에서 T1을 맡은 실행이 죽지 않고 **아주 느렸다**고 하자. 10:05에 T1 실행이 뒤늦게 결과를 쓰려 하면 흐름 6의 7번에서 `lock_token = T1`인 `PROCESSING` 작업이 없으므로 `STALE`, 0건 반영이다. 글에는 T2의 결과만 남는다.

---

## 흐름 사이의 공통점과 차이

- **"읽고 나서 쓰기"를 하지 않는다.** 가입 횟수(흐름 2), 하루 한도(흐름 5), 작업 가져가기(흐름 6)는 모두 판단을 쓰는 SQL 한 문장(조건부 UPDATE, `ON CONFLICT`, `SKIP LOCKED`) 안에서 한다. 동시 요청이 와도 DB가 한 건씩 줄을 세운다.
- **번호표 하나로 늦은 쓰기를 막는다.** 결과 반영(6), 실패 보고(7), 만료 복구(8)가 모두 `status = 'PROCESSING' AND lock_token = ?` 조건을 건다. 세 경로 중 무엇이 먼저 와도 나머지는 0건이 된다.
- **트랜잭션은 짧게, 외부 일은 밖에서.** 흐름 6에서 가져가기와 반영은 각각 짧은 트랜잭션이고, 시간이 오래 걸리는 처리(외부 요청, AI 요약)는 그 사이 트랜잭션 밖에서 한다.
- **실패는 서로 다르게 센다.** 로그인·가입 실패 횟수는 별도 트랜잭션(`REQUIRES_NEW`)으로 남겨 본 요청이 실패해도 지워지지 않게 하고, 저장 한도는 반대로 본 트랜잭션에 묶어 저장이 실패하면 한도도 쓰지 않게 한다.
- **다른 위험**: 흐름 1~3은 사람이 동시에 하는 일(로그인과 중지)의 순서가 위험하고, 흐름 6~8은 서버가 죽거나 느려지는 시간이 위험하다.

---

막히는 곳이 있으면 "흐름 6의 4번"처럼 흐름 번호와 단계 번호로 물어보면 그 단계의 코드를 더 풀어 설명한다.
