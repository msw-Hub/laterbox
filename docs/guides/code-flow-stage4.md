# 4단계 코드 흐름: 글 삭제와 제목·출처 검색 (요청 순서대로 읽기)

4단계의 핵심 코드 두 가지를 **요청이 들어와 DB가 바뀌거나 결과가 나오는 순서**로 따라간다. 2026-12-22의 develop `3298c80` 코드 기준으로 정리했다. 설명 문서이며 근거 문서는 아니다(근거는 PRD FR-08·FR-09·FR-12·4.4·6.2, `docs/API.md` 3.2).

| 흐름 | 무엇 | 핵심인 이유(PRD 1.3) |
|---|---|---|
| A | 글 삭제: 삭제 요청 → 대기 작업 취소 → 실행 중 작업의 결과 버리기 | 작업 큐 상태 전이와 잠금 순서 |
| B | 검색과 읽음 필터: 목록 요청 → 검색 쿼리 | 검색 쿼리 |

예시는 하나로 통일한다.

```text
회원 reader1 (users.id = 7)
글 42: 제목 "Spring Boot 4 정리", 출처 blog.example.com, 안 읽음
글 43: 다른 회원의 글
```

작업 가져오기(claim), 번호표(`lock_token`), 점유 시간(lease)은 `code-flow-stage2.md`, 태그 필터는 `code-flow-stage5.md`에 있다.

---

## 흐름 A. 글 삭제

**누가 무엇을 하나**: 회원이 자기 글을 지운다. 서버는 글 행을 없애지 않고 **삭제 시각만 찍는다**(소프트 삭제). 그 글에 걸린 작업은 상태에 따라 다르게 정리한다.

```text
DELETE /api/articles/42
  └ ArticleController.deleteArticle          사용자 ID는 세션에서만 얻는다(7)
      └ ArticleDeleteService.delete          ← 트랜잭션 시작
          1. 글에 삭제 시각 찍기 (softDelete)          → 글 42 행이 잠긴다
          2. 대기 작업 취소 (cancelPendingByArticleDelete)
                                             ← 트랜잭션 끝, 글과 작업이 함께 확정
  ... 실행 중이던 작업이 있으면
워커가 끝나고 결과를 반영하려 할 때 삭제를 보고 결과를 버린다 (A-3)
```

### A-1. 삭제 시각 찍기 (`ArticleDeleteRepository.softDelete`)

```sql
UPDATE articles SET deleted_at = :now, updated_at = :now
 WHERE id = :id AND user_id = :userId AND deleted_at IS NULL
```

먼저 글을 찾아 주인을 비교하지 않고, **조건에 사용자 ID를 넣어 한 번에 바꾼다.** 바뀐 건수로 결과를 안다.

| 요청 | 바뀐 건수 | 응답 |
|---|---|---|
| 내 글 42 | 1 | 200 |
| 남의 글 43 | 0 | 404 `ARTICLE_NOT_FOUND` |
| 없는 글 | 0 | 같은 404 |
| 이미 지운 글 42 | 0 | 같은 404 |

세 경우의 응답이 같아서, 남의 글 번호를 넣어 봐도 그 글이 있는지 알 수 없다(IDOR 방어, SEC-07).

### A-2. 대기 작업 취소 (`JobCancelRepository.cancelPendingOfArticle`)

```sql
UPDATE jobs SET status = 'CANCELLED', error_type = 'CANCELLED_BY_DELETE', updated_at = :now
 WHERE article_id = :articleId AND status = 'PENDING'
```

| 삭제할 때 작업 상태 | 바로 하는 일 | 이유 |
|---|---|---|
| `PENDING`(대기) | `CANCELLED`로 바꿈 | 아직 아무도 시작하지 않았다 |
| `PROCESSING`(실행 중) | **그대로 둔다** | 워커가 이미 외부 요청이나 AI 호출을 하는 중이라 DB만 바꿔서는 멈출 수 없다. 결과를 반영할 때 버린다 |
| `COMPLETED`·`FAILED` | 그대로 둔다 | 이미 끝났다 |

삭제와 취소가 한 트랜잭션이라, 글만 지워지고 대기 작업이 남는 중간 상태가 확정되지 않는다.

### A-3. 삭제는 모든 길목에서 확인한다 (PRD 4.4)

실행 중인 작업은 여러 갈래로 끝날 수 있다. 어느 갈래로 끝나도 지운 글이 되살아나거나 다시 처리되지 않아야 한다.

| 길목 | 코드 | 글이 삭제됐으면 |
|---|---|---|
| 작업을 가져가기 전 | `JobClaimService.claim` 1단계 | 남아 있는 대기 작업을 취소한다 |
| 작업을 고를 때 | `JobClaimRepository.claimOne`의 `a.deleted_at IS NULL` | 후보에서 뺀다 |
| 성공 결과를 반영할 때 | `JobResultService.complete` 2단계 | 결과를 저장하지 않고 취소한다 |
| 실패를 기록할 때 | `JobFailureService`의 삭제 확인 | 재시도를 예약하지 않고 취소한다 |
| 점유 시간이 끝나 복구할 때 | `LeaseRecoveryService.recoverExpired` 2단계 | 다시 시도하지 않고 취소한다 |

성공 결과를 반영할 때는 먼저 이 SQL로 작업과 글을 **함께 잠그고** 삭제 여부를 읽는다(`JobResultRepository.lockIfOwner`).

```sql
SELECT a.deleted_at IS NOT NULL AS deleted
  FROM jobs j JOIN articles a ON a.id = j.article_id
 WHERE j.id = :jobId AND j.status = 'PROCESSING' AND j.lock_token = :lockToken
   FOR UPDATE OF j, a
```

글까지 잠그는 이유: 작업만 잠그면 "삭제 안 됨"을 확인한 뒤 결과를 쓰기 직전에 삭제가 끼어들어, 지운 글에 본문이나 요약이 붙을 수 있다.

### A-4. 잠그는 순서와 교착 상태

**교착 상태**는 두 트랜잭션이 서로 상대가 쥔 잠금을 기다려 둘 다 멈추는 것이다. 처음 만든 작업 가져오기는 작업만 먼저 잠그고 나중에 글을 고쳤다. 삭제는 순서가 반대라 둘이 겹치면 이렇게 된다.

```text
삭제:          글 42 잠금 ──────────→ 글 42의 작업을 기다림
작업 가져오기:  글 42의 작업 잠금 ───→ 글 42를 기다림
                         서로 기다림 → 교착 상태
```

Task 059(글 삭제) 검수에서 드러나, 가져오기가 **작업과 글을 한꺼번에 잠그고, 하나라도 잠겨 있으면 기다리지 않고 건너뛰게** 고쳤다(`JobClaimRepository.claimOne`의 `FOR UPDATE OF j, a SKIP LOCKED`).

| 겹치는 순서 | 결과 |
|---|---|
| 삭제가 글을 먼저 잠금 | 가져오기는 그 작업을 건너뛴다. 삭제가 끝나면 작업은 `CANCELLED`다 |
| 가져오기가 먼저 잠금 | 삭제가 잠깐 기다렸다가 글을 지운다. 작업은 이미 `PROCESSING`이라 그대로 두고, 결과를 반영할 때 버린다(A-3) |

### A-5. 지운 뒤

- 목록·검색·읽기의 조건에 모두 `deleted_at IS NULL`이 있어 지운 글은 보이지 않는다.
- 같은 주소를 다시 저장하면 새 글이 된다. 중복을 막는 유니크 인덱스 `ux_articles_user_url_active`가 **지우지 않은 글에만** 걸려 있기 때문이다(`V4__create_articles.sql`).
- 행은 DB와 백업에 남는다.

---

## 흐름 B. 제목·출처 검색과 읽음 필터

**누가 무엇을 하나**: 회원이 검색창에 `spring`을 넣고 "안 읽음"을 고른다. 서버는 **내 글 가운데, 제목이나 출처에 그 글자가 있고, 아직 안 읽은 글**을 최신순으로 한 페이지 돌려준다.

```text
GET /api/articles?q=spring&readStatus=UNREAD&page=0&size=20
  └ ArticleController.findArticles           page·size 범위 확인, 틀리면 400
      └ ArticleQueryService.findMyArticles(7, "spring", UNREAD, null, 0, 20)
          1. 검색어 다듬기 (toPattern)                 "spring" → "%spring%"
          2. 한 페이지 조회 (ArticleListRepository.findPage)
          3. 그 페이지 글들의 태그 채우기 (5단계에서 추가)
          4. 개수 세기 (count)
```

### B-1. 검색어 다듬기 (`ArticleQueryService.toPattern`, `SearchKeyword`)

| 순서 | 하는 일 | 예 |
|---|---|---|
| 1 | 앞뒤 공백을 지운다. 남는 것이 없으면 검색하지 않는다 | `" spring "` → `"spring"`, `"  "` → 전체 목록 |
| 2 | 100자를 넘으면 400 | 공백을 지운 **뒤에** 센다. 먼저 세면 지우면 100자인 검색어가 거절된다 |
| 3 | NUL 문자가 있으면 400 | PostgreSQL이 담지 못해 그대로 넘기면 500이 된다 |
| 4 | `\`, `%`, `_` 앞에 `\`를 붙이고 양쪽을 `%`로 감싼다 | `100%` → `%100\%%` |

- `%`와 `_`는 `LIKE`에서 "아무 글자"라는 뜻이다. 바꾸지 않으면 `%` 하나만 검색해도 내 글이 모두 나온다.
- **`\`를 가장 먼저 바꾼다.** 나중에 바꾸면 `%`를 바꾸며 붙인 `\`까지 한 번 더 바뀐다.

### B-2. 검색 쿼리 (`ArticleListRepository.whereClause`)

```sql
SELECT id, title, ...
  FROM articles
 WHERE user_id = :userId AND deleted_at IS NULL                      -- 항상 걸린다
   AND (title ILIKE :pattern ESCAPE '\' OR source ILIKE :pattern ESCAPE '\')   -- 검색어가 있을 때
   AND is_read = false                                               -- 안 읽음을 골랐을 때
 ORDER BY created_at DESC, id DESC
 LIMIT :size OFFSET :offset
```

| 부분 | 없거나 다르면 생기는 일 |
|---|---|
| `user_id = :userId` | 남의 글이 섞인다. 값은 요청이 아니라 세션에서만 얻는다 |
| `deleted_at IS NULL` | 지운 글이 다시 나온다 |
| `OR`를 묶은 **괄호** | `AND`가 `OR`보다 먼저 묶여, 출처만 맞으면 **남의 글과 지운 글까지** 나온다 |
| `ILIKE` | `LIKE`면 `spring`으로 `Spring`을 찾지 못한다 |
| `ESCAPE '\'` | B-1에서 붙인 `\`가 이스케이프 글자라는 것을 분명히 적는다 |
| `id DESC` | 저장 시각이 같은 글의 순서가 조회마다 달라져, 페이지를 넘길 때 글이 겹치거나 빠질 수 있다 |

- 값은 이어 붙이지 않고 `:pattern`, `:userId` 같은 파라미터로만 넘긴다. 코드가 이어 붙이는 것은 조건 글자뿐이라 SQL 주입이 되지 않는다.
- 제목이 아직 없는(수집 전) 글은 `title` 비교가 `NULL`이지만, 출처가 맞으면 `OR` 덕분에 나온다.
- 읽음 필터의 기본값은 `ALL`이고 이때는 조건을 붙이지 않는다. `ALL`·`UNREAD`·`READ` 밖의 값은 400이다.
- 인덱스 `ix_articles_user_latest`는 사용자, 저장 시각, id 순서이고 지우지 않은 글만 담는다. 내 글로 좁히고 최신순으로 읽는 데 맞춘 것이다. `%spring%`처럼 앞이 열린 검색은 이 인덱스로 찾지 못하고, 좁힌 내 글을 하나씩 비교한다. 1인~소수가 쓰는 규모라 제목·출처용 인덱스는 따로 두지 않았다(`search-scenarios.md` 4절).

글 42는 내 글이고, 지우지 않았고, 제목에 `Spring`이 있고, 안 읽었으므로 **나온다.** 읽음으로 바꾸면 같은 검색에서 빠진다.

### B-3. 개수 세기 (`findMyArticles` 4단계)

| 값 | 뜻 | 쓰임 |
|---|---|---|
| `totalElements` | 조건에 맞는 내 글 수 | 페이지 수 계산 |
| `unfilteredTotalElements` | 조건을 뺀 내 글 전체 수 | 조건을 걸었을 때 목록 위에 "조건에 맞는 글 1개 / 전체 6개"처럼 보여 준다 |

목록과 개수가 같은 `whereClause`를 쓰므로 조건이 서로 어긋나지 않는다. 아무 조건도 걸지 않았으면 두 값이 같아 한 번만 센다.

---

## 테스트로 확인한 것

| 무엇 | 테스트 |
|---|---|
| 삭제 뒤 읽기 404, 대기 작업만 취소, 다시 지우면 404 | `ArticleDeleteIntegrationTest` |
| 삭제와 작업 가져오기가 겹쳐도 멈추지 않음 | `JobClaimIntegrationTest` |
| 검색 시나리오(와일드카드, 남의 글, 지운 글, 길이) | `ArticleSearchIntegrationTest`, 시나리오는 `search-scenarios.md` |
| 다른 사용자의 글 접근 | `ArticleIdorIntegrationTest` |
