# 5단계 코드 흐름: 수동 요약 실행과 태그 필터 (요청 순서대로 읽기)

5단계 완료 판정(Task 073)의 "개발자 설명 확인" 두 가지를 **요청이 들어와 DB가 바뀌는 순서**로 따라간다. 2~4단계처럼 지금 설명을 확인하지 않고, 전체 작업이 끝난 뒤 7절 질문으로 확인한다(개발자 결정 2026-12-19). 이 문서는 2026-12-19의 develop `107b8da` 코드를 직접 읽고 썼다(그 뒤 PR #116은 이 두 흐름을 바꾸지 않았다). 설명 문서이며 근거 문서는 아니다(근거는 PRD 4.3·4.5·6.3, `docs/API.md` 3장 목록·4장 21번).

| 흐름 | 무엇 | 직접 설명할 이유(PRD 1.3) |
|---|---|---|
| A | 수동 요약 실행: 관리자 요청 → 작업 예약 → 워커가 가져가기 | 작업 큐 상태 전이와 잠금 순서 |
| B | 태그 필터: 목록 요청 → 검색 쿼리 | 검색 쿼리 |

예시는 하나로 통일한다.

```text
회원 reader1(승인됨)의 글 15번: 본문 수집 완료(COMPLETED), AI 요약 완료(COMPLETED), 태그 ["Java", "Spring Boot", "캐시"]
지금 시각: 14:00 (Asia/Seoul) → 일괄 처리 시간대(01:00~07:00) 밖
```

---

## 1. 미리 알아 둘 상태

작업(`jobs`)과 글(`articles`)은 상태를 따로 가지고, 늘 짝이 맞게 함께 바뀐다(PRD 4.2 표).

| 테이블 | 칸 | 값 | 뜻 |
|---|---|---|---|
| `jobs` | `status` | `PENDING` → `PROCESSING` → `COMPLETED` / `FAILED` / `CANCELLED` | 작업 하나의 상태 |
| `jobs` | `run_mode` | `AUTO` / `MANUAL` | 자동(밤 시간대에만) / 수동(시간대 상관없이) |
| `jobs` | `next_retry_at` | 시각 | 이 시각이 지나야 가져갈 수 있다 |
| `articles` | `summary_status` | `PENDING` → `PROCESSING` → `COMPLETED` / `FAILED` | 화면에 보이는 AI 요약 상태 |

규칙 두 개가 흐름 전체에 깔려 있다.
1. **한 글에 살아 있는(PENDING·PROCESSING) 요약 작업은 하나뿐이다.** 부분 유니크 인덱스 `ux_jobs_article_type_active`가 DB에서 막는다.
2. **잠그는 순서는 글 → 작업이다.** 글 삭제도, 수동 실행도 글 행을 먼저 잠근다. 순서가 엇갈리면 두 트랜잭션이 서로를 기다리는 교착 상태가 된다(4단계 Task 059에서 실제로 겪음).

---

## 흐름 A. 수동 요약 실행

**누가 무엇을 하나**: 관리자가 관리 포트(Tailscale 전용)에서 "이 글 지금 요약해" 버튼을 누른다. 서버는 **AI를 바로 부르지 않고 작업 예약만 한다.** 실제 요약은 워커가 예약을 가져가서 한다.

```text
POST /internal/articles/15/summarize (관리 포트, 관리자 로그인)
  └ AdminSummaryController.summarize
      └ ArticleSummarizeRequestService.request         ← 트랜잭션 시작
          1. 글 행 잠금 (lockExtractStatus)
          2. 수집 완료 확인
          3. ManualSummaryJobService.reserve            ← 같은 트랜잭션에 참여(MANDATORY)
               ├ 대기 작업 있음 → MANUAL로 바꿈
               ├ 실행 중 작업 있음 → 그대로 알려 줌
               └ 둘 다 없음 → MANUAL 작업 새로 만듦
          4. 글을 요약 대기(PENDING)로                    ← 트랜잭션 끝
  ... (최대 5초 뒤)
JobWorker → JobClaimService.claim(SUMMARIZE)            ← 다른 트랜잭션
          시간대 밖이라 MANUAL만 후보 → 15번 작업을 가져감
```

### A-1. 컨트롤러: 응답 코드만 고른다 (`AdminSummaryController`)

`request` 결과의 `status`가 `PROCESSING`이면 200(이미 요약 중), 아니면 202(예약함)다. 관리 포트와 관리자만 들어오는 것은 이 클래스가 아니라 보안 설정이 막는다(1단계). 포트와 `/internal/**` 경로가 맞는지는 `PortRoutingFilter`가 보고(아니면 404), 관리 포트 세션과 관리자 권한은 `SecurityConfig`의 `adminPortFilterChain`(`AdminSessionFilter`, `hasRole("ADMIN")`)이 본다.

### A-2. 글 잠그고 확인하기 (`ArticleSummarizeRequestService.request` 1~2단계)

```sql
SELECT extract_status FROM articles WHERE id = :articleId AND deleted_at IS NULL FOR UPDATE
```

| 상황 | 결과 |
|---|---|
| 글이 없거나 삭제됨 | 행이 없음 → `ARTICLE_NOT_FOUND`(404) |
| 본문 수집이 안 끝남(`PENDING`·`FAILED` 등) | `ARTICLE_NOT_SUMMARIZABLE` |
| 15번(수집 완료) | 다음 단계로. **이 트랜잭션이 끝날 때까지 15번 행은 잠겨 있다** |

`FOR UPDATE`로 잠그는 이유: 지금부터 작업 상태를 보고 판단하는데, 그 사이에 워커가 가져가거나 삭제가 끼어들면 판단이 틀어진다. 작업을 바꾸는 다른 흐름(가져오기, 결과 반영, 실패, 만료 복구, 삭제)은 모두 글 행도 잠그거나 고치므로, 글을 잠근 동안에는 그 글의 작업 상태가 바뀌어 확정되지 않는다(`ManualRunRepository` 클래스 주석).

### A-3. 작업 예약 세 갈래 (`ManualSummaryJobService.reserve`)

`@Transactional(propagation = MANDATORY)`: 트랜잭션 없이 부르면 예외가 난다. "글을 먼저 잠근 트랜잭션 안에서만 불러라"를 코드로 강제한 것이다.

**갈래 1. 대기 작업이 있으면 바꾼다** (`makePendingManual`)

```sql
UPDATE jobs SET run_mode = 'MANUAL', next_retry_at = :now, updated_at = :now
 WHERE article_id = :articleId AND job_type = 'SUMMARIZE' AND status = 'PENDING'
RETURNING id
```

예: 밤을 기다리던 자동 작업(AUTO, next_retry_at = 내일 01:00) → MANUAL, next_retry_at = 지금. 시도 횟수는 그대로 둔다.

**갈래 2. 실행 중이면 아무것도 바꾸지 않는다** (`findProcessing`)

실행 중인 행은 **잠그지 않고 읽기만 한다.** 결과 반영은 작업과 글을 함께 잠그므로, 글을 잠근 채 실행 중 작업까지 잠그려 하면 교착 상태가 될 수 있기 때문이다.

**갈래 3. 살아 있는 작업이 없으면 새로 만든다** (`insertManual`) — 15번이 여기다(요약이 끝나 작업이 `COMPLETED`)

```sql
INSERT INTO jobs (article_id, job_type, status, run_mode, attempt_count, next_retry_at, created_at, updated_at)
VALUES (:articleId, 'SUMMARIZE', 'PENDING', 'MANUAL', 0, :now, :now, :now)
ON CONFLICT (article_id, job_type) WHERE status IN ('PENDING', 'PROCESSING') DO NOTHING
RETURNING id
```

글을 잠근 동안이라 겹쳐 만들어질 수 없지만, 만에 하나 겹치면 유니크 인덱스가 막고 `ON CONFLICT DO NOTHING`이 빈 결과를 돌려준다. 그러면 `IllegalStateException`으로 트랜잭션 전체를 되돌린다.

**마지막: 멈춤 여부** (`isOwnerApproved`)

글 주인이 이용 중지(`SUSPENDED`)면 예약은 남지만 워커가 가져가지 않는다(A-5의 `u.status = 'APPROVED'`). 그래서 응답에 `paused = true`로 알린다. 다시 허용되면 그대로 이어서 처리된다(PRD 4.3, 결정 2026-12-13).

### A-4. 글 상태 맞추기 (`request` 4단계)

예약했으면(`PENDING`) 글을 `summary_status = 'PENDING'`으로 바꾼다. 실행 중이면 아무것도 바꾸지 않는다. 트랜잭션이 여기서 끝나며 글 잠금이 풀린다.

15번 결과:

| 테이블 | 전 | 후 |
|---|---|---|
| `jobs` | (COMPLETED 작업 하나) | + 새 행: `PENDING`, `MANUAL`, attempt 0, next_retry_at 14:00 |
| `articles` 15 | summary `COMPLETED` | summary `PENDING` |

읽기 화면에는 요약이 잠시 안 보인다. 다시 요약하는 동안 옛 요약을 보여 주지 않는 것은 개발자가 정한 동작이다(Task 070).

### A-5. 워커가 가져가기 (`JobClaimService.claim`, 다른 트랜잭션)

| 단계 | 하는 일 | 15번 |
|---|---|---|
| 1 | 삭제된 글의 대기 작업 취소 | 해당 없음 |
| 2 | **회로 차단 중이면 아무것도 안 가져감**(수동 포함, 시도 횟수도 안 오름, PRD 4.5) | 닫혀 있음 → 계속 |
| 3 | 시간대 밖이면 `manualOnly = true` | 14:00 → `true` |
| 4 | 하나를 잠그고 실행 중으로(아래 SQL) | 15번 작업을 가져감 |
| 5 | 같은 트랜잭션에서 글을 summary `PROCESSING`으로 | 화면에 "요약 중" |

```sql
WITH candidate AS (
    SELECT j.id FROM jobs j
      JOIN articles a ON a.id = j.article_id
      JOIN users u ON u.id = a.user_id
     WHERE j.job_type = 'SUMMARIZE' AND j.status = 'PENDING' AND j.next_retry_at <= :now
       AND (:manualOnly = false OR j.run_mode = 'MANUAL')   -- 시간대 밖이면 MANUAL만
       AND a.deleted_at IS NULL AND u.status = 'APPROVED'
     ORDER BY j.next_retry_at, j.id LIMIT 1
       FOR UPDATE OF j, a SKIP LOCKED                        -- 작업과 글을 함께, 잠긴 것은 건너뜀
)
UPDATE jobs SET status = 'PROCESSING', worker_id = :workerId, lock_token = :lockToken,
                lease_until = :leaseUntil, attempt_count = attempt_count + 1, updated_at = :now
  FROM candidate WHERE jobs.id = candidate.id
RETURNING jobs.id, jobs.article_id, jobs.attempt_count, jobs.run_mode
```

- `SKIP LOCKED`: 관리자가 A-2에서 15번 글을 잠그고 있는 동안에는 워커가 기다리지 않고 건너뛴다. 예약 트랜잭션이 끝나야 후보가 된다.
- `lock_token`: 가져갈 때마다 새 번호표다. 결과를 반영할 때 이 번호표가 맞아야 저장된다(늦은 결과 차단, 2단계 `code-flow-stage2.md`).
- 시간대는 **가져갈 때만** 본다. 07:00 직전에 가져간 자동 작업은 끝 시각이 지나도 끝까지 처리한다(중간에 끊으면 AI 계산을 버리고 시도 횟수만 잃기 때문, `JobClaimService` 클래스 주석).

이후 워커가 트랜잭션 밖에서 AI를 부르고(`SummarizeJobHandler`), 결과를 저장하거나 실패를 기록하는 흐름은 4단계와 같은 작업 큐 결과 반영이다. 실패 재시도 시각이 시간대 밖이면 다음 시간대로 이월하지만, `MANUAL`은 이월하지 않는다(`BatchWindow.adjustRetryAt`).

---

## 흐름 B. 태그 필터

**누가 무엇을 하나**: 회원이 목록에서 태그 칩 "java"를 누른다. 서버는 **내 글 가운데, 요약이 끝났고, 그 태그가 붙은 글**만 돌려준다.

```text
GET /api/articles?tag=java&page=0&size=20
  └ ArticleController
      └ ArticleQueryService.findMyArticles(userId=세션의 reader1, keyword=null, readStatus=ALL, tag="java")
          1. 태그 다듬기·확인 (toTagName)
          2. 한 페이지 조회 (ArticleListRepository.findPage)
          3. 그 페이지 글들의 태그 채우기 (findTagNamesByArticleIds)
          4. 전체 개수 (count)
```

### B-1. 태그 다듬기 (`ArticleQueryService.toTagName`)

| 입력 | 결과 |
|---|---|
| 없음, `""`, `"   "` | `null` → 태그로 거르지 않음 |
| `" java "` | 앞뒤 공백을 지워 `"java"`(검색어와 같은 `SearchKeyword.normalize`) |
| 31자 이상 | 400(`tag`, "태그는 30자 이하로 입력해 주세요.") — 저장할 때와 같이 **코드 포인트**로 센다 |
| NUL 문자 포함 | 400. DB가 NUL을 받으면 500을 내므로 먼저 막는다 |

### B-2. 검색 쿼리 (`ArticleListRepository.whereClause`)

모든 조건은 여기서 조립된다. **사용자와 삭제 여부는 항상 걸린다(SEC-07).** 다른 조건은 AND로 덧붙는다.

```sql
SELECT id, title, ..., EXISTS (SELECT 1 FROM article_summaries s WHERE s.article_id = articles.id) AS has_summary
  FROM articles
 WHERE user_id = :userId AND deleted_at IS NULL                       -- 항상: 내 글, 삭제 제외
   AND summary_status = 'COMPLETED'                                   -- 태그가 있을 때만 붙는 두 줄
   AND EXISTS (SELECT 1 FROM article_tags t
                 JOIN article_summaries s ON s.article_id = t.article_id
                WHERE t.article_id = articles.id AND lower(t.name) = lower(:tag))
 ORDER BY created_at DESC, id DESC
 LIMIT :size OFFSET :offset
```

한 줄씩 왜 있는지:

| 조건 | 없으면 생기는 일 |
|---|---|
| `user_id = :userId` | 남의 글이 섞인다(IDOR). `userId`는 요청 값이 아니라 세션에서만 얻는다 |
| `deleted_at IS NULL` | 지운 글이 목록에 다시 나온다 |
| `summary_status = 'COMPLETED'` | 다시 요약을 기다리거나(A-4) 실패한 글에 남은 **옛 태그**로 걸린다 |
| `JOIN article_summaries` | 요약 행 없이 태그만 남은 비정상 행으로 걸린다 |
| `lower(t.name) = lower(:tag)` | `Java`와 `java`가 다른 태그가 된다. 저장은 AI가 쓴 그대로, 비교만 대소문자 무시(2026-12-18) |
| `JOIN` 대신 `EXISTS` | 태그가 여러 줄 맞으면 글이 중복되어 개수와 페이지가 어긋난다 |

- 값은 이어 붙이지 않고 `:tag` 파라미터로만 넘긴다. 코드가 이어 붙이는 것은 조건 **글자**뿐이다.
- `LIKE`가 아니라 `=`이므로 `%`·`_`를 이스케이프할 필요가 없다(제목 검색과 다른 점).
- 검색어·읽음 필터와 함께 걸 수 있다. 세 조건이 모두 AND다.

15번 예: `user_id` 맞음, 삭제 안 됨, summary `COMPLETED`, 태그 `Java` → `lower('Java') = lower('java')` → **걸림**.
만약 흐름 A로 다시 요약을 예약한 직후라면 summary가 `PENDING`이라 **안 걸린다.** 요약이 다시 끝나면 새 태그로 걸린다.

### B-3. 태그 채우기와 개수 (`findMyArticles` 3~4단계)

- 목록 SQL은 태그를 읽지 않는다(항목의 tags는 비어 있음). 그 페이지에서 요약이 끝난 글 ID만 모아 `WHERE article_id IN (...)` 한 번으로 태그를 읽어 붙인다. 글마다 따로 읽으면 왕복이 페이지 크기만큼 늘어난다.
- 개수는 같은 `whereClause`로 센다. 그래서 목록과 개수의 조건이 어긋날 수 없다. 거르지 않은 전체 개수(`unfilteredTotal`)도 따로 센다. 조건이 하나도 없으면 두 번 세지 않는다.

---

## 7. 설명 확인 질문 (전체 작업이 끝난 뒤)

답할 때 코드 위치(클래스·메서드)를 함께 짚는다.

1. 관리자가 요약 중인 글에 수동 실행을 누르면 무엇이 바뀌고, 응답 코드는 무엇인가? 그 작업 행을 잠그지 않는 이유는?
2. `reserve`에 `MANDATORY`를 붙인 이유는? 붙이지 않고 따로 트랜잭션을 열면 어떤 경쟁이 생기는가?
3. 이용 중지된 회원의 글에 수동 실행을 하면 어떻게 되고, 다시 허용하면 어떻게 되는가?
4. 오후 2시에 자동 작업과 수동 작업이 하나씩 대기 중이다. 워커는 무엇을 가져가는가? 회로 차단이 열려 있으면?
5. 07:00 직전에 가져간 자동 요약이 07:02에 끝났다. 결과는 저장되는가? 실패했다면 다음 시도는 언제인가?
6. 태그 필터에서 `summary_status = 'COMPLETED'`를 빼면 어떤 글이 잘못 걸리는가?
7. `JOIN article_tags`로 바꾸면 어떤 숫자가 틀어지는가?
8. 태그 필터가 남의 글을 보여 주지 않는다는 것은 어느 줄이 보장하는가? `userId`는 어디서 오는가?
