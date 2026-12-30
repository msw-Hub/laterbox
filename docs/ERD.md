# ERD

laterbox의 데이터베이스 설계다. 요구사항은 `docs/PRD.md`, 값의 이름은 `docs/API.md` 5장을 따른다. 실제 테이블은 기능을 만드는 Task에서 Flyway 마이그레이션으로 하나씩 추가하며, 이 문서와 달라지면 이 문서를 같은 PR에서 고친다.

- 상태: 개발자 확정(2026-12-15). 결정은 5절에 있다
- 확인: 2~3절의 테이블, 제약, 인덱스를 임시 PostgreSQL 18.7에서 만들어 봤다. 같은 URL 중복, 다른 사용자의 같은 URL, 삭제 뒤 다시 저장, 잘못된 상태 조합, 활성 작업 중복이 의도대로 허용되거나 막혔다. 로그인 실패 8번을 동시에 기록해도 횟수가 빠지지 않았고, DB를 재시작해도 차단 시각이 남았다

## 1. 관계

```mermaid
erDiagram
    users ||--o{ articles : "저장한다"
    users ||--o{ daily_save_counts : "날짜마다 하나"
    articles ||--o| article_contents : "본문 수집이 끝나면"
    articles ||--o| article_summaries : "AI 요약이 끝나면"
    articles ||--o{ article_tags : "AI 키워드 최대 5개"
    articles ||--o{ jobs : "수집·요약 작업"

    users {
        bigint id PK
        varchar username UK "아이디"
        varchar password_hash "BCrypt"
        varchar name "이름"
        varchar role "ADMIN, MEMBER, DEMO"
        varchar status "PENDING, APPROVED, SUSPENDED"
        timestamptz created_at "신청일"
        timestamptz updated_at
    }
    articles {
        bigint id PK
        bigint user_id FK
        text original_url "입력한 주소"
        varchar normalized_url "중복 판정용 주소"
        varchar source "출처 호스트"
        text title "수집 전에는 없음"
        text author "없을 수 있음"
        varchar extract_status
        varchar summary_status
        varchar fallback_type "대체 요약 종류"
        boolean is_read
        timestamptz deleted_at "삭제 시각"
        timestamptz created_at "저장일"
        timestamptz updated_at
    }
    article_contents {
        bigint article_id PK, FK
        text content_html "정제한 본문"
        boolean content_truncated "길어서 잘렸는지"
        text fallback_summary "대체 요약"
        varchar content_source "AUTO, MANUAL"
    }
    article_summaries {
        bigint article_id PK, FK
        text line1
        text line2
        text line3
        text line4 "없을 수 있음"
        text line5 "없을 수 있음"
        boolean is_partial "앞부분 기반 요약인지"
        varchar model "사용한 모델"
        int prompt_tokens "입력 토큰 수"
        int output_tokens "출력 토큰 수"
        bigint duration_ms "처리 시간"
        timestamptz created_at
    }
    article_tags {
        bigint article_id PK, FK
        smallint position PK "1부터 5"
        varchar name "최대 30자"
    }
    daily_save_counts {
        bigint user_id PK, FK
        date day PK "Asia/Seoul 날짜"
        int count
    }
    jobs {
        bigint id PK
        bigint article_id FK
        varchar job_type "EXTRACT, SUMMARIZE"
        varchar status
        varchar run_mode "AUTO, MANUAL"
        int attempt_count "가져간 횟수"
        timestamptz next_retry_at "이 시각부터 가져갈 수 있음"
        varchar worker_id
        uuid lock_token "작업 소유권"
        timestamptz lease_until "점유 만료 시각"
        varchar error_type
        text last_error
        timestamptz created_at
        timestamptz updated_at
    }
    request_limits {
        varchar limit_type PK "LOGIN_ACCOUNT, LOGIN_IP, SIGNUP_IP"
        varchar limit_key PK "아이디 또는 IP"
        int count "이번 시간 구간의 횟수"
        timestamptz window_started_at "세기 시작한 시각"
        timestamptz blocked_until "차단이 풀리는 시각"
        timestamptz updated_at
    }
    circuit_breakers {
        varchar name PK "AI_SUMMARY"
        timestamptz open_until "이 시각까지 요약을 멈춤"
        varchar last_error_type
        timestamptz updated_at
    }
```

`request_limits`와 `circuit_breakers`는 다른 테이블과 잇지 않는다. 로그인 실패는 없는 아이디로도 생기고, 회로 차단은 특정 글이 아니라 요약 전체에 걸리기 때문이다.

로그인 세션 테이블(`SPRING_SESSION`, `SPRING_SESSION_ATTRIBUTES`)은 Spring Session이 정한 구조를 그대로 쓰므로 그림에 넣지 않았다. 외래 키로 `users`와 잇지 않고 아이디(principal name)로 찾는다(`docs/TECH.md` 2절).

## 2. 테이블 설명

| 테이블 | 담는 것 | 만드는 Task |
|---|---|---|
| `users` | 관리자, 회원, 데모 계정. 거절한 신청은 행을 지운다 | 022 |
| 세션 테이블 2개 | 로그인 세션 | 023 |
| `articles` | 글의 기본 정보와 상태. 목록에 필요한 값 | 029에서 최소로, 033에서 확장. 읽음 표시 칸(`is_read`)은 029의 `V4`에 이미 있고 Task 100은 API만 더한다(2026-12-16 확인). 029의 `V4`는 컬럼, 외래 키, `ux_articles_user_url_active`, 값 CHECK까지 만들었고 `ck_articles_status_pair`와 `ix_articles_user_latest`는 033의 `V5`에서 더했다(정규화 주소 컬럼도 2,000자로 맞춤) |
| `article_contents` | 정제한 본문과 대체 요약. 본문 수집이 끝났거나 본문을 직접 넣은 글에만 있다 | 057. 본문 출처 칸(`content_source`)은 111의 `V7` |
| `article_summaries` | AI 요약 3줄과 실행 기록. AI 요약이 끝난 글에만 있다 | 067 |
| `article_tags` | AI 요약의 키워드 | 067 |
| `daily_save_counts` | 사용자별 하루 저장 수 | 033 |
| `jobs` | 작업 큐 | 033 |
| `request_limits` | 로그인 실패 횟수(계정별, IP별)와 가입 요청 횟수(IP별), 차단이 풀리는 시각 | 025에서 로그인, 101에서 가입 |
| `circuit_breakers` | AI 요약을 멈춘 상태와 다시 시작할 시각 | 069 |

API의 `summaryType`은 저장하지 않고 계산한다. `summary_status`가 `COMPLETED`면 `AI`, 아니면 `fallback_type` 값이다.

## 3. 제약과 인덱스

**틀린 데이터를 막는 것**

| 이름 | 내용 | 근거 |
|---|---|---|
| `users.username` 유니크 | 같은 아이디로 두 번 가입할 수 없다 | FR-14 |
| `ux_articles_user_url_active` | `(user_id, normalized_url) WHERE deleted_at IS NULL` 유니크. 같은 글을 두 번 저장할 수 없고, 삭제한 뒤에는 다시 저장할 수 있다 | PRD 6.1 |
| `ux_jobs_article_type_active` | `(article_id, job_type) WHERE status IN ('PENDING','PROCESSING')` 유니크. 한 글에 같은 작업이 동시에 두 개 생기지 않는다 | PRD 4.3 |
| `circuit_breakers` PK | `name`. 차단은 `INSERT ... ON CONFLICT DO UPDATE` 한 문장으로 열고, 이미 열려 있으면 더 늦은 끝 시각(`GREATEST`)을 남긴다 | PRD 4.5 |
| `daily_save_counts` PK | `(user_id, day)` | PRD 6.2 |
| `request_limits` PK | `(limit_type, limit_key)`. 횟수는 `INSERT ... ON CONFLICT DO UPDATE` 한 문장으로 올려 동시에 실패해도 빠지지 않는다 | SEC-02, SEC-10 |
| `ck_articles_status_pair` | 추출 상태와 요약 상태는 PRD 4.2 표의 7가지 조합만 허용한다 | PRD 4.2 |
| `ck_article_contents_source` | 본문 출처는 `AUTO`(자동 수집)와 `MANUAL`(직접 넣기)만 허용한다. 기본값 `'AUTO'`는 남겨 두고, 자동 수집 INSERT는 `'AUTO'`를 명시하며 직접 넣기만 `'MANUAL'`로 덮어쓴다(V7) | PRD FR-18, Task 111 |
| `ck_jobs_processing_owner` | `PROCESSING` 작업에는 `worker_id`, `lock_token`, `lease_until`이 반드시 있다 | PRD 4.3 |
| `ux_article_tags_article_name` | `(article_id, name)` 유니크. 한 글에 같은 태그가 두 번 저장되지 않는다 | PRD 6.3 |
| `ck_article_tags_position`, `ck_article_tags_name` | 태그 위치는 1~5(글마다 최대 5개), 이름은 공백만일 수 없다 | PRD 6.3 |
| `article_summaries`의 CHECK | `prompt_tokens`, `output_tokens`, `duration_ms`는 0 이상이다(V8) | Task 067 |
| `ck_article_summaries_line_order` | 다섯째 문장은 넷째 문장이 있을 때만 저장한다(3~5문장, V10) | PRD FR-05, 6.3 |
| 상태·종류 컬럼의 CHECK | `docs/API.md` 5.1의 값만 허용한다. 아래 두 컬럼은 허용 값이 다르다 | API 5.1 |
| `articles.fallback_type`의 CHECK | `META_DESCRIPTION`, `EXCERPT`, `NONE`만 허용한다. `AI`는 저장하지 않고 계산한다 | API 5.1 |
| `jobs.error_type`의 CHECK | PRD 4.6의 15종을 모두 허용한다(글 삭제로 취소된 `CANCELLED_BY_DELETE` 포함). 오류가 없으면 `NULL` | PRD 4.6 |

**조회를 빠르게 하는 것**

| 이름 | 내용 | 쓰는 곳 |
|---|---|---|
| `ix_articles_user_latest` | `(user_id, created_at DESC, id DESC) WHERE deleted_at IS NULL` | 내 글 목록(최신순) |
| `ix_article_tags_name` | `(name, article_id)` | 태그로 거르기. 2026-12-18부터 대소문자를 무시하는 `lower(name)` 비교라 지금은 이 인덱스를 쓰지 않는다(글마다 태그 5개 이내라 영향 작음) |
| `ix_jobs_claim` | `(job_type, next_retry_at) WHERE status = 'PENDING'` | 작업 가져오기 |
| `ix_request_limits_updated` | `(updated_at)` | 오래된 횟수 기록 지우기 |
| `ix_jobs_lease` | `(lease_until) WHERE status = 'PROCESSING'` | 만료된 작업 복구 |

제목·출처 검색은 먼저 내 글로 좁힌 뒤 찾으므로 검색용 인덱스를 두지 않는다. 본문 검색(FR-10, 선택)을 만들 때 `pg_trgm` 인덱스를 다시 검토한다.

## 4. 공통 규칙

- PK는 `bigint` 자동 증가, 시각은 `timestamptz`, 날짜는 `date`다.
- 상태와 종류는 PostgreSQL enum 타입 대신 `varchar` + CHECK로 둔다. 값이 늘 때 바꾸기 쉽고 JPA의 `EnumType.STRING`과 맞는다.
- 외래 키는 모두 건다. 부모를 지울 때 자식을 자동으로 지우는 설정(`CASCADE`)은 쓰지 않는다. 사용자가 글을 지우면 `deleted_at`만 채우고, 30일이 지나면 작업·태그·요약·본문을 먼저 지운 뒤 글을 지운다(PRD 6.4). 거절한 가입 신청도 행을 지우지만 그 사용자에게는 글이 없다.
- `jobs`에는 사용자 ID를 두지 않는다. 이용 중지 여부와 삭제 여부는 작업을 가져올 때 `articles`, `users`를 함께 읽어 판단한다(PRD 4.3, 4.4).
- `last_error`에는 본문, 비밀 값, 주소의 쿼리스트링을 남기지 않는다(SEC-08).
- `request_limits`에는 접속 IP와 입력한 아이디가 남는다. 비밀번호는 저장하지 않는다. 세는 시간과 차단이 모두 끝나고 하루가 지난 행은 지운다(설정값). 접속 이력을 보관하는 표가 아니라 지금의 제한 상태만 담는다.

## 5. 개발자 결정 (2026-12-15)

| # | 결정 | 이유 | 고르지 않은 것 |
|---|---|---|---|
| 1 | 본문과 AI 요약은 `article_contents`, `article_summaries`로 나눈다 | 목록, 읽음 표시, 삭제가 최대 20만 자 본문을 읽지 않는다 | `articles` 한 테이블에 모두 |
| 2 | 태그는 `article_tags` 테이블 | 태그로 거르는 쿼리가 평범한 조인이 된다 | `articles`의 배열 컬럼 |
| 3 | 로그인 실패 횟수, 가입 횟수, AI 회로 차단 상태는 시각까지 DB에 저장한다 | 보안 정보라 서버를 다시 켜도 사라지면 안 된다. 실패할 때마다 바로 쓰는 이유는 아래 "실패 횟수를 DB에 바로 쓰는 이유" | 서버 메모리, Redis, 모았다가 한 번에 쓰기 |
| 4 | 저장할 주소는 정규화한 값 기준 최대 2,000자. 넘으면 `400 INVALID_URL` | 시험에서 압축되지 않는 3,000자 주소는 중복 방지 인덱스의 크기 한도(2,704바이트)를 넘어 저장이 실패했다 | 주소의 해시값으로 중복 판정 |

### 실패 횟수를 DB에 바로 쓰는 이유

실패할 때마다 DB에 쓰는 것이 부담스럽지 않은지 Redis나 모아 쓰기와 비교해 정했다.

- **모아 쓰면 기록이 사라질 수 있다.** 모아 둔 값을 쓰기 전에 서버가 꺼지면 그사이 횟수를 잃는다. 조회 수처럼 조금 잃어도 되는 값에 맞는 방식이다.
- **실패마다 DB에 새로 연결하지 않는다.** 미리 열어 둔 연결을 돌려쓰고(커넥션 풀), 로그인은 어차피 아이디를 찾느라 DB를 쓴다.
- **기록이 빠르다.** 개발 PC의 임시 PostgreSQL 18.7에서 한 번에 평균 3.2ms, 10개 동시 실행에서 평균 6.0ms였다(2026-12-15, `pgbench` 8초, 키 1,000개). 노트북 서버의 값은 재지 않았다.
- **쓰는 횟수에 한도가 있다.** 같은 IP는 20회 실패하면 5분 동안 막힌다. 막힌 동안에는 차단 여부만 읽고 횟수를 새로 쓰지 않는다.
- **Redis는 지금 규모에 이득이 적다.** 서버가 여러 대이거나 요청이 아주 많을 때 맞는다. 노트북에 컨테이너가 하나 늘고, 재시작에도 값을 남기려면 저장 설정이 더 필요하다. 서버를 여러 대로 늘리거나 이 쓰기가 실제로 느려지면 다시 검토한다.

제한이 끝난 기록은 하루 뒤 지운다. 접속 IP는 개인정보라 제한에 필요한 기간보다 오래 두지 않는다.

## 6. 구현할 때 정할 것

- 이미 요약이 끝난 글을 다시 요약하다 실패하면 이전 요약을 계속 보여 줄지(Task 070). 명세서에 없다. 요약을 별도 테이블에 두면 이전 값은 남아 있다.
- `prompt_tokens`, `output_tokens`, `duration_ms`를 측정이 끝난 뒤에도 남길지(5단계 측정 뒤).
