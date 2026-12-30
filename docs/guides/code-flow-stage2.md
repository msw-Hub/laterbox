# 2단계까지의 백엔드 코드 흐름 (요청 순서대로 읽기)

2단계까지 만든 백엔드를 **요청이 들어와 응답이 나가는 순서**로 따라간다. 2026-12-16에 처음 썼고, 2026-12-23까지 지금 코드와 다시 대조해 바뀐 부분을 맞추고 설명을 보탰다. 설명 문서이며 근거 문서는 아니다(근거는 PRD·ERD·API.md).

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

**누가 무엇을 하나**: 브라우저가 어떤 API를 부르든, 컨트롤러에 닿기 전에 서버가 "맞는 문으로 왔는지, 다른 사이트가 시킨 요청은 아닌지, 이 사람이 해도 되는 일인지"를 차례로 본다. 건물 입구의 보안 게이트를 여러 번 지나는 것과 같다.

용어: **CSRF**(사이트 간 요청 위조. 다른 사이트가 내 브라우저의 로그인 쿠키를 빌려 몰래 요청을 보내는 공격), **Origin**(요청을 만든 페이지의 주소. 브라우저가 붙인다).

값 예시: reader1이 글을 저장한다. `POST /api/articles`, 공개 포트 8080, `Origin: http://localhost:8080`, `X-XSRF-TOKEN` 헤더 있음.

```text
요청
 └ 0 본문 크기 ─ 1 포트 검사 ─ 2·3 세션 읽기 ─ [Spring Security: 4 묶음 고르기 → 5 로그인 정보 → 6 Origin → 7 CSRF → 8 권한] ─ 컨트롤러
```

서버가 보기에 필터는 0번, 1번, 2번, 3번, 그리고 `FilterChainProxy`(Spring Security가 자동으로 등록하는 필터) 이렇게 다섯이 줄 서 있고, 요청은 이 다섯을 모두 지나간다. 4~8번은 `FilterChainProxy` **하나의 안쪽**에서 일어난다.

**필터체인 두 개는 둘 중 하나만 탄다.** `adminPortFilterChain`과 `securityFilterChain`은 줄에 선 필터가 아니라 `FilterChainProxy`가 들고 있는 필터 묶음이다. 어느 묶음을 쓸지는 `FilterChainProxy`가 고른다.

```text
0 → 1 → 2 → 3 → FilterChainProxy ─┬ 관리 포트로 왔다 → adminPortFilterChain 묶음 ─┬→ 컨트롤러
                                  └ 그 밖의 모든 요청 → securityFilterChain 묶음 ─┘
```

- 고르는 조건은 `SecurityConfig`의 `http.securityMatcher(adminPort::isAdminRequest)`다. 사람이 관리자인지가 아니라 **들어온 포트**를 본다. 관리자도 공개 포트로 오면 `securityFilterChain`을 탄다.
- `@Order(1)`, `@Order(2)`는 조건을 물어보는 순서다. 하나만 타는 이유는 `@Order`가 아니라, `FilterChainProxy.getFilters`가 처음 맞는 묶음을 돌려주고 끝내기 때문이다.
- 고른 묶음 안의 필터들은 다시 차례로 모두 지나간다(5~8번).

| 순서 | 파일(클래스.메서드) | 일어나는 일 | 다음으로 넘기는 것 |
|---|---|---|---|
| 0 | `RequestBodyLimitFilter` | 글 API(`/api/articles` 아래)에만 걸려 있고, 그중 본문을 직접 넣는 PUT 요청의 크기만 본다. 큰 본문을 다 읽기 전에 끊으려고 맨 앞에 둔다 | 예시는 POST라 검사 없이 통과 |
| 1 | `PortRoutingFilter.doFilterInternal` | 경로를 Spring이 컨트롤러를 찾는 방식 그대로 해석한다(`/%69nternal`도 `/internal`로 본다). "관리 경로(`/internal/**`)인가"와 "관리 포트(8081)로 왔는가"가 다르면 **여기서 404**. 깨진 인코딩이면 **여기서 400** | 예시는 공개 경로 + 공개 포트라 통과 |
| 2 | `SessionRepositoryFilter` (Spring Session) | 이 뒤에서 `getSession`을 부르면 서버 메모리가 아니라 DB의 세션을 쓰도록 요청을 감싼다. 아직 읽지는 않는다 | 감싼 요청 |
| 3 | `SessionCookieRefreshFilter.doFilterInternal` `[DB]` | `getSession(false)`로 쿠키의 세션 ID에 맞는 세션을 DB에서 읽는다. 살아 있으면 쿠키를 다시 써서 수명을 늘린다. 없으면 새로 만들지 않고 그냥 지나간다 | 세션(없으면 로그인 안 한 상태) |
| 4 | `FilterChainProxy.getFilters` (묶음은 `SecurityConfig`에 있음) | 관리 포트 요청이면 `adminPortFilterChain`, 아니면 `securityFilterChain`을 탄다 | 공개 규칙 |
| 5 | `SecurityContextHolderFilter` (Spring Security) | 세션에 담긴 로그인 정보(`LoginUser(7, "reader1", MEMBER)`)를 뒤에서 꺼내 쓸 수 있게 해 둔다. 관리 포트 묶음에서는 바로 뒤 `AdminSessionFilter`가 공개 포트에서 만든 세션을 로그인 안 한 것으로 본다 | `LoginUser` |
| 6 | `OriginCheckFilter.doFilterInternal` | GET 같은 읽기는 그냥 통과. 변경 요청은 Origin이 허용 목록에 없으면 **여기서 403 `CSRF_INVALID`** | 통과 |
| 7 | `CsrfFilter` (Spring Security) | 변경 요청의 쿠키 `XSRF-TOKEN`과 헤더 `X-XSRF-TOKEN`이 맞지 않으면 **403 `CSRF_INVALID`**(`applyCommon`의 accessDeniedHandler가 이름을 붙임) | 통과 |
| 8 | `SecurityConfig.securityFilterChain` 권한 규칙 | 위에서 아래로 처음 맞는 규칙을 쓴다. 로그인·가입·데모 로그인·CSRF 토큰 받기와 화면 파일(`/api` 밖의 GET)은 로그인 없이 통과하고, 나머지는 로그인 안 했으면 **401**. `/api/admin/**`는 관리자만(**403 `ADMIN_REQUIRED`**). POST·PUT·PATCH·DELETE는 데모면 **403 `DEMO_READ_ONLY`**(`notDemo`) | 통과하면 컨트롤러로 |

데모 차단을 경로가 아니라 **메서드**로 건 이유: 앞으로 생길 변경 API에도 따로 적지 않아도 자동으로 막힌다.

---

## 흐름 1. 로그인

**누가 무엇을 하나**: 회원이 아이디·비밀번호를 보내면, 서버는 막힌 사람인지 먼저 보고, 비밀번호를 비교한 뒤, 세션(로그인 상태를 기억하는 서버 쪽 기록)을 만들어 쿠키로 돌려준다. 출입증을 발급하기 전에 블랙리스트부터 확인하는 경비실과 같다.

값 예시: `POST /api/auth/login`, `{ "username": "reader1", "password": "correct-horse-1" }`

**입력 검사(`@Valid`)는 먼저 하지만, 오류는 차단 확인 뒤에 던진다.**

```text
@Valid 검사 → 오류를 bindingResult에 담아 둠 → 차단 확인(429) → 담아 둔 오류가 있으면 400 → 비밀번호 비교(401)
```

- `BindingResult`는 `@Valid` 검사의 결과지다. 이 값을 받지 않으면 스프링이 검사 직후 400을 던져 컨트롤러가 실행되지 않는다. 그러면 차단된 사람이 빈 값을 보냈을 때 429가 아니라 400을 받는다.
- 미뤄 둔 오류는 스프링이 원래 던지는 것과 같은 `MethodArgumentNotValidException`으로 던져, 다른 API와 같은 모양의 400이 나가게 한다. 코드의 `parameter`는 그 예외를 만들 때 필요한 위치 정보일 뿐이다.
- 차단 확인을 필터가 아니라 컨트롤러에서 부르는 이유: 요청 본문의 아이디가 있어야 계정별로 막을 수 있고, 실패 횟수는 비밀번호를 비교한 뒤에야 셀 수 있다. 막혔는지 판단하는 일은 `LoginLimitService`가 한다.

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

**신청 내역 테이블은 따로 없다.** 신청하면 `users`에 바로 한 줄이 생기고 상태만 `PENDING`(승인 대기)이다. 승인하면 같은 줄의 상태가 `APPROVED`로 바뀌고, 거절하면 그 줄을 지운다.

**가짜 신청이 `users`에 쌓이지 않도록 제한을 두 개 둔다.** 값은 `application.yaml`의 `signup-limit`에 있다.

| 제한 | 값 | 코드 | 막는 것 |
|---|---|---|---|
| 같은 IP의 신청 횟수 | 1시간에 5회, 그다음 신청부터 1시간 차단 | `SignupService.recordAttempt` | 한 곳에서 반복하는 신청 |
| 승인 대기 인원 전체 | 20명이 차면 새 신청을 받지 않음 | `SignupService.checkAvailable` | IP를 바꿔 가며 하는 신청 |

- 20명은 **기다리는 사람** 수다. 승인된 회원 수에는 코드상 상한이 없고, 누가 쓸지는 관리자가 승인으로 정한다.
- 남는 한계: 대기 20자리가 가짜 신청으로 차면 관리자가 정리할 때까지 다른 사람도 신청하지 못한다. 오래된 대기 신청을 자동으로 지우는 기능은 없다. 아는 사람만 승인해 쓰는 서비스라서, 데이터가 쌓이는 것보다 가입이 잠시 멈추는 쪽이 낫다.
- 인원을 세는 일과 저장하는 일이 따로라서, 동시에 신청하면 20명을 조금 넘을 수 있다. 한 건도 넘으면 안 되는 하루 저장 한도는 SQL 한 문장으로 세면서 막는다(흐름 5).

---

## 흐름 3. 관리자의 회원 이용 중지

**누가 무엇을 하나**: 관리자가 회원 관리 화면에서 회원을 이용 중지하면, 서버는 상태를 바꾸고 그 회원의 **모든 세션을 즉시 지운다**. 출입증 명단에서 지우는 동시에 이미 발급한 출입증도 회수하는 것이다.

값 예시: 관리자가 `POST /api/admin/members/7/suspend`. 이 경로는 공개 포트의 경로이고, 흐름 0의 8번에서 관리자 역할만 통과한다(관리 포트 8081은 `/internal/**`만 받는다)

| 순서 | 파일(클래스.메서드) | 일어나는 일 | 다음으로 넘기는 것 |
|---|---|---|---|
| 1 | `AdminMemberController.suspend` | 관리자만 여기 온다(흐름 0의 8번) | `memberId = 7` |
| 2 | `MemberAdminService.findManageable` `[DB]` | 없으면 **404 `MEMBER_NOT_FOUND`**, 관리자·데모면 **`MEMBER_NOT_MANAGEABLE`**, 지금 상태가 APPROVED가 아니면 **`INVALID_MEMBER_STATUS`** | `User(7)` |
| 3 | `MemberAdminService.suspend` `[DB]` | 상태를 SUSPENDED로 바꿔 `saveAndFlush`로 바로 확정한다. 이 메서드는 트랜잭션 밖이라 여기서 커밋된다 | |
| 4 | `MemberAdminService.suspend` `[DB]` | 아이디로 색인된 세션(`findByPrincipalName("reader1")`)을 모두 지운다 | 200 응답 |

순서가 "상태 저장 → 세션 삭제"인 이유: 세션을 먼저 지우면, 상태를 바꾸기 전에 들어온 로그인이 새 세션을 만든다. 삭제는 이미 끝났으므로 상태가 이용 중지로 바뀌어도 그 세션은 남아 계속 쓸 수 있다. 지금 순서에서 겹치는 로그인은 아래처럼 어느 쪽이든 한 번은 걸린다.

```text
중지:    ① 상태를 SUSPENDED로 저장 → ② 세션 모두 삭제
로그인:  ㉠ 상태 확인 → ㉡ 세션 저장 → ㉢ 상태를 한 번 더 확인(흐름 1의 8번)

㉡이 ②보다 먼저면 → ②가 그 세션을 지운다
㉡이 ②보다 나중이면 → ①은 이미 끝났으니 ㉢이 이용 중지를 보고 세션을 지운다
```

이용 중지된 회원의 글 작업은 흐름 6의 4번에서 가져가지 않는다(`u.status = 'APPROVED'` 조건).

---

## 흐름 4. 글 하나 조회 (남의 글 막기)

**누가 무엇을 하나**: 회원이 글 번호로 글을 열면, 서버는 "그 번호이면서 **내 글**이고 삭제되지 않은 것"만 찾는다. 남의 글이면 "없다"고 답한다. 용어: **IDOR**(번호만 바꿔서 남의 데이터를 보는 공격).

값 예시: reader1이 `GET /api/articles/42`. 42번은 다른 회원의 글.

| 순서 | 파일(클래스.메서드) | 일어나는 일 | 다음으로 넘기는 것 |
|---|---|---|---|
| 1 | `ArticleController` (GET `/{articleId}`) | 세션의 `userId = 7`과 `articleId = 42`를 넘긴다 | |
| 2 | `ArticleQueryService.findMyArticle` `[DB]` | `findByIdAndUserIdAndDeletedAtIsNull(42, 7)`. 조건에 주인이 들어 있어 남의 글은 아예 찾아지지 않는다. **404 `ARTICLE_NOT_FOUND`** (남의 글과 없는 글이 같은 응답) | 내 글이면 본문·요약·태그를 붙여 200 |

"찾은 뒤 주인을 비교"가 아니라 "주인 조건으로 찾기"라서, 비교를 빠뜨리는 실수가 생길 자리가 없다.

**403이 아니라 404로 답하는 이유**: 권한 문제의 응답은 403이지만, 403을 주면 그 번호의 글이 존재한다는 사실이 알려진다. 그래서 남의 글과 없는 글을 같은 404로 답한다(SEC-07).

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
| 3 | `SaveUrlValidator.validate` | http는 80, https는 443 포트만, 주소 안 아이디·비밀번호 금지, 호스트 255자 이하, 내부 IP·`localhost` 금지(자세히는 `code-flow-stage3.md` 흐름 1). 어기면 **400 `INVALID_URL`** | |
| 4 | `UrlNormalizer.normalize` | 공백 제거 → 스킴·호스트 소문자 → 기본 포트 제거 → 빈 경로는 `/` → `utm_*`·`fbclid`·`gclid`와 `#top` 제거. 결과 `https://example.com/?id=5`. 2,000자를 넘으면 **400** | `ValidUrl(normalized="https://example.com/?id=5", source="example.com")` |
| 5 | `ArticleSaveRepository.insertIfAbsent` `[DB]` | `INSERT ... ON CONFLICT (user_id, normalized_url) WHERE deleted_at IS NULL DO NOTHING RETURNING`. 같은 주소가 이미 있으면 0건 | 새 글이면 순서 7, 아니면 순서 6 |
| 6 | `ArticleSaveRepository.findActive` `[DB]` | 이미 있던 글을 찾아 돌려준다. **한도를 쓰지 않고 작업도 만들지 않는다** | **200** + 기존 글 |
| 7 | `ArticleSaveRepository.increaseDailyCount` `[DB]` | 오늘(서울 날짜) 카운터 행을 없으면 만들고, `UPDATE ... SET count = count + 1 WHERE count < 20`. 3 → 4 | 1건 |
| 8 | `ArticleSaveService.save` | 7번이 0건이면(이미 20건) **429 `DAILY_SAVE_LIMIT_EXCEEDED`** + `dailyLimit: 20`. 예외라 트랜잭션이 되돌려져 **5번에서 넣은 글도 사라진다** | |
| 9 | `ArticleSaveRepository.insertExtractJob` `[DB][TX 끝]` | `jobs`에 `EXTRACT / PENDING / attempt 0 / next_retry_at = 지금`을 넣는다. 커밋되면 워커가 볼 수 있다 | **202** + 새 글(수집 상태 PENDING, 요약 WAITING) |

한도 검사를 "세어 보고 나서 저장"으로 하지 않고 7번 UPDATE의 조건 하나로 하는 이유: 동시에 두 건이 와도 DB가 한 건씩 줄 세워 처리하므로 20건을 넘을 수 없다(흐름 2의 2번과 같은 원리). 삭제해도 한도는 돌려주지 않는다(PRD 6.2, 2026-12-16 결정).

---

## 흐름 6. 워커 한 바퀴: 가져가기 → 처리 → 결과 반영

**누가 무엇을 하나**: 서버 안의 워커(요청 없이 스스로 도는 일꾼)가 5초마다 대기 작업을 하나 가져가 처리하고, 결과를 글에 쓴다. 결과를 쓸 때 "내가 아직 이 일의 주인인지"를 번호표로 확인한다. 세탁소에서 맡긴 옷을 찾을 때 번호표가 맞아야 내주는 것과 같다.

용어: **claim**(작업을 "내가 한다"고 가져가기), **lease**(가져간 작업을 맡아 둘 수 있는 시간. 수집 2분, 요약 30분), **lock_token**(가져갈 때마다 새로 주는 번호표), **fencing**(번호표가 바뀐 늦은 결과를 막기), **SKIP LOCKED**(다른 워커가 잠근 행은 기다리지 않고 건너뛰기).

값 예시: 흐름 5에서 만든 작업 `jobs.id = 100`(글 51번).

**먼저 볼 그림: 누가 언제 실행하나**

사용자가 부르는 API가 아니라 서버가 `@Scheduled`로 스스로 실행한다. 스레드 풀은 `JobWorker` 전용이 아니라 서버의 모든 `@Scheduled`가 함께 쓴다.

```text
서버 하나
 └ 스케줄러 스레드 풀 (4개, application.yaml의 spring.task.scheduling.pool.size)
     ├ JobWorker (객체 하나)
     │   ├ runExtract      본문 수집        5초마다
     │   ├ runSummarize    AI 요약          5초마다
     │   └ recoverExpired  멈춘 작업 복구   1분마다
     ├ LoginLimitService.deleteFinishedRecords  옛 로그인 실패 기록 삭제  매일 04:10
     └ SignupService.deleteFinishedRecords      옛 가입 신청 기록 삭제    매일 04:10
```

- **스레드가 4개인 이유:** `JobWorker`의 일 3개에, 기록 삭제 몫 1개를 더했다. 기록 삭제는 두 개지만 금방 끝나 한 자리면 된다. 기본값 1개로 두면 요약 하나가 몇 분 걸리는 동안 수집과 복구가 모두 멈춘다.
- **`JobWorker`는 스프링 빈 하나이고, 풀에서 비어 있는 스레드가 그 메서드를 실행한다.** 일마다 전담 스레드를 두지 않는다.
- **같은 메서드는 한 서버 안에서 겹쳐 돌지 않는다**(`fixedDelay`는 앞 실행이 끝난 뒤부터 센다). 서버가 둘이면 겹칠 수 있고, 그때 같은 작업을 가져가지 않게 막는 것은 스케줄러가 아니라 DB 잠금이다(아래 4번).
- 간격은 일감이 없을 때 다시 확인하는 시간이다. 일감이 있으면 쉬지 않고 이어서 처리한다.

**`runOnce`는 공통 절차이고, 실제 일은 처리기가 한다.**

```text
runExtract()   → drain(EXTRACT)   ─┐
                                   ├→ runOnce(종류): 처리기 고르기 → 작업 하나 가져가기 → handler.handle(job) → 결과 반영
runSummarize() → drain(SUMMARIZE) ─┘                                                      ├ EXTRACT   → ExtractJobHandler
                                                                                          └ SUMMARIZE → SummarizeJobHandler
```

**큐는 `jobs` 테이블 하나다.** 재시도 큐가 따로 있지 않고, 작업은 같은 줄에 남아 값만 바뀐다. `PENDING`이고 `next_retry_at`이 지난 것 중 그 시각이 가장 이른 것부터 한 개씩 가져간다. 새 작업의 `next_retry_at`은 저장한 시각이다. DB에 있으므로 서버를 껐다 켜도 남아 있다.

| 순서 | 파일(클래스.메서드) | 일어나는 일 | 다음으로 넘기는 것 |
|---|---|---|---|
| 1 | `JobWorker.runExtract` (`@Scheduled`, 5초 간격) → `drain` | 일감이 있는 동안 `runOnce`를 반복한다. 수집·요약이 따로 돈다(스케줄 스레드 4개) | `EXTRACT` |
| 2 | `JobWorker.runOnce` | 이 종류의 처리기를 찾는다. 수집은 `ExtractJobHandler`. 처리기가 없는 종류면 가져가지 않고 끝(가져가면 일 없이 점유만 하게 됨) | 처리기 |
| 3 | `JobClaimService.claim` `[TX 시작]` → `JobClaimRepository.cancelPendingOfDeletedArticles` `[DB]` | 삭제된 글의 대기 작업은 가져가지 않고 `CANCELLED`로 바꾼다 | |
| 4 | `JobClaimRepository.claimOne` `[DB]` | 대기 중이고, 재시도 시각이 지났고, 글이 안 지워졌고, 글 주인이 APPROVED인 작업 중 가장 오래된 하나를 `FOR UPDATE OF j, a SKIP LOCKED`로 잠근다(`j`는 작업, `a`는 글. 둘 중 하나라도 잠겨 있으면 건너뛴다). 바로 `PROCESSING`, 새 `lock_token = T1`, `attempt 0 → 1`, `lease_until = 지금 + 2분`으로 바꾼다 | `ClaimedJob(id=100, article=51, token=T1, attempt=1)` |
| 5 | `JobClaimRepository.markArticleProcessing` `[DB][TX 끝]` | 같은 트랜잭션에서 글 51번을 "수집 중"으로. 작업과 글 상태가 어긋나 보이는 순간이 없다 | |
| 6 | `JobHandler.handle` (처리기) | **트랜잭션 밖**에서 처리한다(외부 요청이 오래 걸려도 DB 잠금을 쥐지 않게). 결과를 쓸 함수(`ResultWriter`)를 돌려준다. 예상한 실패(`JobFailedException`)면 흐름 7로. 예상 못한 예외면 로그만 남기고 그대로 둔다(흐름 8이 회수) | `ResultWriter` |
| 7 | `JobResultService.complete` `[TX 시작]` → `JobResultRepository.lockIfOwner` `[DB]` | `status = PROCESSING AND lock_token = T1`인 작업과 그 글을 `FOR UPDATE`로 잠근다. 0건이면 번호표가 바뀐 것: **아무것도 쓰지 않고 `STALE`** | 글 삭제 여부 |
| 8 | `JobResultService.complete` | 글이 그사이 삭제됐으면 결과를 버리고 작업을 `CANCELLED` | |
| 9 | `ResultWriter.write` → `JobResultRepository.complete` `[DB][TX 끝]` | 결과를 글에 쓰고 작업을 `COMPLETED`. 잠금을 쥔 채라 다른 쪽이 끼어들 수 없다 | `COMPLETED` |

4번에서 글까지 함께 잠그는 이유: 글 삭제는 글을 먼저 잠그고 작업을 잠근다. 가져가기가 작업만 잠근 채 5번에서 글을 기다리면 둘이 서로를 기다리는 교착 상태가 된다(`code-flow-stage4.md` A-4).

요약 작업은 3번과 4번 사이에 회로 차단과 시간대 조건을 더 본다. 수집에는 해당하지 않는다(`code-flow-stage5.md` A-5).

4번에서 가져가는 순간 바로 `PROCESSING`으로 바꾸고 트랜잭션을 닫는 이유: 잠금을 처리 내내 쥐고 있으면 처리가 길어질 때 DB가 막힌다. 대신 "누가 언제까지 맡았는지(lease)"를 적어 두고, 결과를 쓸 때 번호표로 확인한다.

---

## 흐름 7. 처리 실패와 재시도 예약

**누가 무엇을 하나**: 처리기가 "이번엔 실패"라고 알리면, 서버는 오류 종류와 몇 번째 시도인지를 보고 나중에 다시 하도록 예약하거나, 정해진 횟수를 다 썼으면 포기하고 실패로 확정한다.

값 예시: 흐름 6의 작업 100이 1번째 시도에서 `JobFailedException("NETWORK_ERROR", "본문 수집 실패: NETWORK_ERROR")`(상대 서버가 응답하지 않음)

| 순서 | 파일(클래스.메서드) | 일어나는 일 | 다음으로 넘기는 것 |
|---|---|---|---|
| 1 | `JobWorker.runOnce` | 예외를 잡아 `JobFailureService.fail`로 넘긴다 | `job(token=T1, attempt=1)`, 오류 종류 |
| 2 | `JobFailureService.fail` `[TX 시작]` → `JobResultRepository.lockIfOwner` `[DB]` | 흐름 6의 7번과 같은 번호표 확인. 늦은 실패 보고면 **`STALE`, 아무것도 안 바꿈** | |
| 3 | `JobFailureService.fail` | 글이 삭제됐으면 재시도 없이 `CANCELLED` | |
| 4 | `JobRetryPolicy.maxAttempts` → `isFinal` | 오류 종류로 최대 시도 횟수를 정한다(아래 표). `NETWORK_ERROR`는 4회이고 지금 1번째라 최종 실패가 아니다 | |
| 5 | `JobRetryPolicy.nextRetryAt` | 1번째 실패 → 1분, 2번째 → 10분, 3번째 → 1시간. `HTTP_429`(요청이 너무 많음)는 상대가 알려 준 대기 시간(`Retry-After`)이 더 길면 그 값을 쓴다(최대 1시간) | 지금 + 1분 |
| 6 | `JobFailureRepository.scheduleRetry`, `markArticleWaiting` `[DB][TX 끝]` | 작업을 `PENDING` + 재시도 시각으로, 오류 내용(1,000자까지)을 남긴다. 글은 다시 "수집 대기" | `RETRY_SCHEDULED` |
| 4' | (최대 횟수에 닿았다면) `markFailed`, `markArticleFailed` | 작업 `FAILED`, 글은 수집 `FAILED` / 요약 `NOT_AVAILABLE` | `FAILED` |

아래 표의 HTTP 오류는 워커가 글을 가지러 간 **바깥 사이트가 돌려준 상태 코드**다. 횟수는 **다시 했을 때 결과가 달라질 수 있는가**로 나눈다. 그래서 같은 4XX라도 408(시간 초과)과 429(요청이 너무 많음)는 다시 시도한다.

| 오류 종류 | 최대 시도 | 이유 |
|---|---|---|
| `INVALID_URL`, `SSRF_BLOCKED`, `UNSUPPORTED_CONTENT_TYPE`, `RESPONSE_TOO_LARGE`, `HTTP_4XX`, `PARSE_FAILED`, `EMPTY_CONTENT` | 1회 | 다시 해도 결과가 같다 |
| `MODEL_INVALID_OUTPUT` | 2회 | AI 답의 형식이 틀린 경우. 한 번만 더 해 본다 |
| `NETWORK_ERROR`, `HTTP_408`, `HTTP_429`, `HTTP_5XX`, `MODEL_TIMEOUT`, `MODEL_ERROR` | 4회 | 잠깐의 문제일 수 있다 |

---

## 흐름 8. 점유 시간 만료 복구 (서버가 죽었을 때)

**누가 무엇을 하나**: 처리 중에 서버가 죽으면 작업은 "처리 중"으로 남는다. 1분마다 도는 복구가 "맡은 시간이 지났는데 아직 처리 중"인 작업을 찾아 대기로 되돌리거나, 시도 횟수를 다 썼으면 실패로 확정한다. 반납 기한이 지난 대출 도서를 찾아 서가로 돌려놓는 사서와 같다.

값 예시: 작업 100이 `PROCESSING, token=T1, attempt=1, lease_until=10:02`인 채 서버가 10:01에 죽었다. 지금 10:03.

**"만료"는 맡아 둔 시간이 끝났다는 뜻이다.** 작업을 가져가는 순간 `lease_until`에 "이때까지 안 끝나면 다른 워커에게 넘겨도 된다"를 적는다. 시간이 지나도 일하던 워커를 멈추게 하지는 않는다. 늦게 온 결과는 번호표(`lock_token`)로 막는다.

```text
10:00  작업 가져감 (수집, 10:02까지 맡음)
10:01  서버가 죽었다가 바로 다시 켜짐 → 작업은 PROCESSING, 아직 만료 전이라 그대로 둠
         ① 맡아 둔 시간이 끝나기를 기다림
10:02  만료
10:03  복구가 발견 → 대기로 되돌림
         ② 재시도 간격(1분 → 10분 → 1시간)을 기다림
10:04  이 시각부터 워커가 처음부터 다시 처리
```

- **어느 순서로 돌아가나:** 맨 앞도 맨 뒤도 아니고 `next_retry_at`(복구한 시각 + 재시도 간격) 순서다. 바로 맨 앞에 두면, 그 작업 때문에 서버가 죽었을 때 켜자마자 또 죽을 수 있다.
- **복구는 직접 다시 처리하지 않는다.** 대기로 되돌리기만 하고, 재시도는 `runExtract`나 `runSummarize`가 한다.
- **서버를 켤 때 한 번이 아니라 1분마다 보는 이유:** 서버가 켜져 있어도 만료될 수 있다. 예상 못한 오류나 결과 저장 실패는 작업을 `PROCESSING`으로 두고 복구에 맡긴다(흐름 6의 6번과 7~9번, `JobWorker.runOnce` 3·4단계). 너무 오래 걸려도 만료되지만, 일의 제한 시간(사이트 요청 15초, AI 호출 20분)이 맡아 두는 시간(수집 2분, 요약 30분)보다 짧아 드물다.
- **켜자마자 되돌리지 않는 이유:** `PROCESSING`이라는 값만으로는 서버가 죽어 멈춘 것인지, 워커가 지금 일하는 중인지 구분할 수 없다. 일하는 중인 작업을 되돌리면 같은 글을 두 번 처리한다. 서버가 한 대면 막 켰을 때 바로 되돌려도 되지만, 오류로 작업만 멈춘 경우와 서버가 둘인 경우까지 규칙 하나로 처리하려고 만료를 기다린다.
- **DB 잠금과 점유의 역할:** DB 잠금(`FOR UPDATE`)은 가져가는 짧은 트랜잭션 동안만 유지되고 커밋하면 풀린다. 점유(`lease_until`)는 테이블에 적힌 시각이라 서버가 죽어도 남고, 복구가 이 시각을 기준으로 판단한다.

**커밋하기 전에 꺼지면 사라지는 것**

| 하던 일 | 누가 | 사라지는 것 | 남는 것 | 그다음 |
|---|---|---|---|---|
| 글 저장(`ArticleSaveService.save`) | 사람이 버튼을 누름 | 그 저장 요청 | 없음 | 사람이 다시 누른다 |
| 결과 반영(`JobResultService.complete`) | 워커 | 수집·요약한 결과 | 글과 작업 | 만료 → 복구 → 워커가 처음부터 다시 한다 |

| 순서 | 파일(클래스.메서드) | 일어나는 일 | 다음으로 넘기는 것 |
|---|---|---|---|
| 1 | `JobWorker.recoverExpired` (`@Scheduled`, 1분 간격) | 서버가 다시 켜지면 이 스케줄도 다시 돈다 | |
| 2 | `LeaseRecoveryService.recoverExpired` `[TX 시작]` → `LeaseRecoveryRepository.lockExpired` `[DB]` | `PROCESSING AND lease_until < 지금`인 작업과 글을 최대 100건 `FOR UPDATE ... SKIP LOCKED`로 잠근다. 그 순간의 번호표(T1)도 같이 읽는다 | `ExpiredJob(100, token=T1, attempt=1)` |
| 3 | `LeaseRecoveryService.recoverExpired` | 글이 삭제됐으면 `CANCELLED` | |
| 4 | `JobRetryPolicy.isFinal` | 서버가 죽은 것이라 오류 종류가 없으므로 최대 4회로 본다. attempt 4면 `markFailed`(오류 "점유 시간 만료") + 글 실패. 1이라 아님 | |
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
- **다른 위험**: 흐름 1\~3은 사람이 동시에 하는 일(로그인과 중지)의 순서가 위험하고, 흐름 6\~8은 서버가 죽거나 느려지는 시간이 위험하다.
