# API 계약 문서 (API.md)

- **역할**: 백엔드(Spring Boot)와 프론트엔드(React + TypeScript + Vite, 개발용 MSW 가짜 API 포함)가 공통으로 따르는 HTTP API 계약이다.
- **상태**: 초안, 개발자 확정 전 (Claude 메인 세션이 2026-12-13에 백엔드 관점으로 한 번 검수하고 보완함. API 담당 에이전트 `api-contract`의 전체 대조 → 개발자 확정이 남음)
- **근거 문서 (우선순위 순)**
  1. `docs/PRD.md`: 2장, 3장(FR-01~FR-09, FR-12, FR-14, FR-15), 4장(4.1~4.6), 5장(5.1~5.4), 6장(6.1~6.4), 7.3, 10장, 12장
  2. `docs/SCREENS.md` (화면 필드표 초안)
  3. `docs/ROADMAP.md` 3.7절(API 경로·응답 형식), Task 097
  4. `docs/mockups/` (확정 시안. 회원 기능 시안도 2026-12-13 확정)
- **계약 변경 규칙 (PRD 10장)**: 명세서 범위 안인데 구현 중 빠진 값이나 바뀌어야 할 계약이 나오면 이 문서를 먼저 고치고 개발자 확정을 받은 뒤 백엔드와 프론트엔드에 반영한다.

---

## 1. 공통 규칙

### 1.1 경로와 포트 구분

| 포트 | 경로 접두어 | 용도 | 접근 범위 |
|---|---|---|---|
| 공개 포트 | `/api/auth/**` | CSRF 토큰, 로그인, 데모 로그인, 로그아웃, 내 정보, 회원가입 | 공개 (Cloudflare Tunnel 경유) |
| 공개 포트 | `/api/articles/**` | 글 저장, 목록·검색·필터, 읽기, 읽음 변경, 삭제 | 로그인한 사용자(역할별 제한) |
| 공개 포트 | `/api/admin/members/**` | 회원 관리 (목록, 승인, 거절, 이용 중지, 다시 허용) | 관리자만 (`ADMIN`, SEC-09) |
| 관리 포트 | `/internal/**` | 작업 큐 관측, 수동 AI 요약 실행 | Tailscale 전용, 화면 없음, Cloudflare Tunnel 제외 (SEC-06) |

### 1.2 성공 응답 형식 (`CommonResponse`)

모든 성공 JSON 응답은 `CommonResponse` 래퍼로 감싼다(ROADMAP 3.7).

```json
{
  "data": { ... }
}
```

본문이 필요 없는 성공 응답(로그아웃, 삭제, 거절 등)도 일관성을 위해 `200 OK` + `{ "data": null }`을 기본으로 둔다(204 사용 여부는 8장 확인 필요).

### 1.3 오류 응답 형식 (`ProblemDetail` + `errorCode`)

Spring MVC `ProblemDetail`(RFC 9457, `Content-Type: application/problem+json`)에 `errorCode`(`SCREAMING_SNAKE_CASE`)를 항상 포함한다.

```json
{
  "type": "about:blank",
  "title": "Bad Request",
  "status": 400,
  "detail": "입력값이 올바르지 않습니다.",
  "instance": "/api/auth/signup",
  "errorCode": "VALIDATION_ERROR",
  "fieldErrors": [
    {
      "field": "username",
      "message": "아이디가 정해진 규칙에 맞지 않습니다."
    }
  ]
}
```

- `fieldErrors`: 입력칸별 검증 오류가 있을 때만 포함하는 배열(`field`, `message`). 없으면 생략한다.
- 추가 확장 필드: 하루 저장 한도 초과(`429 DAILY_SAVE_LIMIT_EXCEEDED`)처럼 화면이 서버 설정값을 표시해야 할 때 `dailyLimit`을 함께 내려 준다.
- 프론트엔드는 `status` 숫자를 화면 문구에 그대로 노출하지 않고 `errorCode`(및 `fieldErrors`, `dailyLimit`)를 기준으로 한국어 안내를 표시한다.

### 1.4 날짜·시간대와 페이지 나눔

- **날짜·시각**: ISO-8601 오프셋 포함 문자열(`YYYY-MM-DDTHH:mm:ss+09:00`, Asia/Seoul 기준. UTC 사용 여부는 8장 확인 필요). 화면은 날짜 부분(`YYYY-MM-DD`)을 표시한다.
- **페이지 나눔**: 요청 쿼리는 `page`(0부터 시작, 기본 `0`)와 `size`(기본값은 8장 확인 필요, 최소 `1`, 최대 `50` — PRD 6.2). `size > 50` 또는 `page < 0`이면 `400 VALIDATION_ERROR`.
- **페이지 응답 구조**(`data` 내부): `items`, `page`, `size`, `totalElements`, `totalPages`, `hasNext`, `hasPrevious`.

### 1.5 인증과 `401` / `403` / `404` 구분

- **인증 방식**: 서버 세션 + `HttpOnly`, `Secure`, `SameSite=Lax` 쿠키(SEC-03). 로그인 시 세션 ID를 재발급하고 로그아웃·이용 중지 시 즉시 무효화한다(SEC-03, SEC-09). 프론트엔드는 `credentials: "same-origin"`으로 요청한다.
- **`401 Unauthorized`**: 로그인하지 않았거나 세션이 만료·무효화된 상태. 화면은 로그인 화면으로 이동한다.
- **`403 Forbidden`**: 로그인했으나 권한이 없거나(데모의 변경 API 호출, 회원·데모의 회원 관리 API 호출) CSRF·`Origin` 검증에 실패한 상태, 또는 로그인 시도 시 비밀번호는 맞았으나 계정이 `PENDING`/`SUSPENDED`인 상태.
- **`404 Not Found`**: 존재하지 않는 글 ID 또는 **다른 사용자의 글 ID**로 조회·수정·삭제한 경우(SEC-07, 존재 여부를 드러내지 않기 위해 같은 `404`와 `ARTICLE_NOT_FOUND` 반환). 회원 관리에서도 없는 회원 ID는 `404`.

---

## 2. CSRF 토큰 처리 (Spring Security 7 SPA)

- **근거 공식 문서**: Spring Security 7.0 Reference — *Single-Page Applications* (`https://docs.spring.io/spring-security/reference/7.0/servlet/exploits/csrf.html`, 이 프로젝트의 버전은 7.2.0이므로 구현할 때 그 버전 문서로 다시 확인한다, `CsrfConfigurer.spa()`, `CsrfLogoutHandler`)
- **서버 설정 방식**: Spring Security 7의 `csrf(csrf -> csrf.spa())`를 사용한다. 쿠키 이름은 `XSRF-TOKEN`(`HttpOnly=false`), 요청 헤더 이름은 `X-XSRF-TOKEN`이며 `SpaCsrfTokenRequestHandler`가 BREACH 마스킹과 SPA 원본 토큰 비교를 함께 처리한다. 모든 변경 요청은 `Origin` 검사도 함께 수행한다(SEC-04).
- **첫 화면에서 토큰 얻기**: Spring Security는 기본적으로 토큰 로딩을 지연(deferred)하므로, SPA가 처음 열릴 때(로그인·회원가입 화면 포함) `GET /api/auth/csrf`를 먼저 호출해 `Set-Cookie: XSRF-TOKEN=...` 쿠키를 발급받는다. (서버는 해당 요청에서 `CsrfToken`을 조회해 쿠키 발급을 트리거한다.)
- **로그인·데모 로그인·회원가입·로그아웃 적용**: 모두 `POST` 상태 변경 요청이므로 `X-XSRF-TOKEN` 헤더를 반드시 포함한다.
- **로그인·로그아웃 뒤 토큰 재발급**: Spring Security의 `CsrfAuthenticationStrategy`(로그인 성공)와 `CsrfLogoutHandler`(로그아웃 성공)는 기존 CSRF 토큰 쿠키를 지운다. 따라서 로그인·데모 로그인·로그아웃이 성공한 직후에는 다음 변경 요청 전에 `GET /api/auth/csrf`를 다시 호출해 새 `XSRF-TOKEN` 쿠키를 받아야 한다(또는 서버가 로그인·로그아웃 응답 직후 새 토큰을 평가해 쿠키를 내려 준다).

---

## 3. 공개 포트 엔드포인트 명세

### 3.1 인증 (`/api/auth/**`)

#### 1) CSRF 토큰 발급 — `GET /api/auth/csrf`
- **목적**: 지연 로딩된 CSRF 토큰을 평가해 `XSRF-TOKEN` 쿠키를 발급한다.
- **허용 역할**: 로그인 전, 관리자, 회원, 데모
- **근거**: PRD SEC-04, Spring Security 7.0 SPA CSRF 문서
- **성공 (`200 OK`)**: `Set-Cookie: XSRF-TOKEN=...; Path=/; SameSite=Lax; Secure` 헤더와 함께 반환.
```json
{
  "data": null
}
```

#### 2) 현재 로그인한 사용자 조회 — `GET /api/auth/me`
- **목적**: 앱 초기화 시 로그인 상태, 역할(메뉴·버튼 표시 기준), 역할별 하루 저장 한도를 확인한다.
- **허용 역할**: 관리자, 회원, 데모
- **근거**: PRD 2장, FR-01, 6.2, `SCREENS.md` 1장·5.3
- **응답 필드 (`data`)**

| 필드 | 형식 | null 가능 | 설명 |
|---|---|---|---|
| `id` | number | 아니오 | 사용자 ID |
| `username` | string | 아니오 | 로그인 아이디 |
| `name` | string | 아니오 | 표시 이름 |
| `role` | string | 아니오 | `ADMIN` / `MEMBER` / `DEMO` |
| `dailySaveLimit` | number | 예 | 하루 저장 한도(설정값: 기본 관리자 `50`, 회원 `20`, 데모 `null`) |

- **상태 코드**: `200 OK`, 미로그인·세션 만료 `401 UNAUTHORIZED`
- **성공 예시 (`200 OK`)**
```json
{
  "data": {
    "id": 1,
    "username": "owner",
    "name": "관리자",
    "role": "ADMIN",
    "dailySaveLimit": 50
  }
}
```
- **오류 예시 (`401 Unauthorized`)**
```json
{
  "type": "about:blank",
  "title": "Unauthorized",
  "status": 401,
  "detail": "로그인이 필요합니다.",
  "instance": "/api/auth/me",
  "errorCode": "UNAUTHORIZED"
}
```

#### 3) 로그인 — `POST /api/auth/login`
- **목적**: 아이디와 비밀번호로 관리자 또는 승인된 회원 세션을 생성한다.
- **허용 역할**: 로그인 전 (CSRF 토큰 필요)
- **근거**: PRD 2장, FR-01, SEC-02, SEC-03, SEC-10
- **요청 본문**

| 필드 | 형식 | 필수 | 제한 |
|---|---|---|---|
| `username` | string | 예 | 빈 값 불가 |
| `password` | string | 예 | 빈 값 불가. 앞뒤 공백을 자르지 않고 그대로 비교한다 |

- **응답 필드 (`data`)**: `GET /api/auth/me`와 동일(`id`, `username`, `name`, `role`, `dailySaveLimit`).
- **상태 코드와 `errorCode`**
  - `200 OK`: 로그인 성공 (세션 ID 재발급)
  - `400 VALIDATION_ERROR`: 빈 입력 등 요청 형식 오류
  - `401 INVALID_CREDENTIALS`: 아이디 없음 또는 비밀번호 불일치 (**둘을 같은 코드·문구로 응답**, SEC-10)
  - `403 ACCOUNT_PENDING`: 아이디와 비밀번호가 모두 맞으나 승인 대기 상태 (PRD 2장)
  - `403 ACCOUNT_SUSPENDED`: 아이디와 비밀번호가 모두 맞으나 이용 중지 상태 (PRD 2장)
  - `429 LOGIN_RATE_LIMITED`: IP 또는 계정 기준 로그인 실패 제한 초과 (SEC-02, 수치는 8장 확인 필요)
- **성공 예시 (`200 OK`)**
```json
{
  "data": {
    "id": 2,
    "username": "sample_member",
    "name": "회원예시",
    "role": "MEMBER",
    "dailySaveLimit": 20
  }
}
```
- **오류 예시 (`401 Unauthorized` / `403 Forbidden`)**
```json
{
  "type": "about:blank",
  "title": "Unauthorized",
  "status": 401,
  "detail": "아이디 또는 비밀번호가 맞지 않습니다.",
  "instance": "/api/auth/login",
  "errorCode": "INVALID_CREDENTIALS"
}
```
```json
{
  "type": "about:blank",
  "title": "Forbidden",
  "status": 403,
  "detail": "관리자 승인을 기다리는 계정입니다.",
  "instance": "/api/auth/login",
  "errorCode": "ACCOUNT_PENDING"
}
```

#### 4) 데모 로그인 — `POST /api/auth/demo`
- **목적**: 아이디·비밀번호 입력 없이 읽기 전용 데모 계정으로 로그인한다.
- **허용 역할**: 로그인 전 (CSRF 토큰 필요)
- **근거**: PRD 1.2, 2장, FR-01
- **요청 본문**: 없음
- **성공 예시 (`200 OK`)**
```json
{
  "data": {
    "id": 999,
    "username": "demo",
    "name": "데모 사용자",
    "role": "DEMO",
    "dailySaveLimit": null
  }
}
```

#### 5) 로그아웃 — `POST /api/auth/logout`
- **목적**: 현재 세션을 무효화하고 세션 쿠키를 만료시킨다.
- **허용 역할**: 관리자, 회원, 데모 (CSRF 토큰 필요)
- **근거**: PRD FR-01, SEC-03
- **요청 본문**: 없음
- **성공 예시 (`200 OK`)**
```json
{
  "data": null
}
```

#### 6) 회원가입 신청 — `POST /api/auth/signup`
- **목적**: 새 회원 가입을 신청한다. 요청에 역할·상태 필드가 들어와도 무시하고 항상 `MEMBER` / `PENDING`으로 생성하며 바로 로그인시키지 않는다.
- **허용 역할**: 로그인 전 (CSRF 토큰 필요)
- **근거**: PRD 2장, FR-14, SEC-01, SEC-10
- **요청 본문** (이메일·비밀번호 확인·역할·상태 필드는 받지 않음)

| 필드 | 형식 | 필수 | 제한 |
|---|---|---|---|
| `name` | string | 예 | 세부 길이 규칙은 8장 확인 필요 |
| `username` | string | 예 | 세부 문자·길이 규칙은 8장 확인 필요 |
| `password` | string | 예 | 세부 규칙·BCrypt 72바이트 상한은 8장 확인 필요 |

- **상태 코드와 `errorCode`**
  - `201 Created`: 신청 접수 완료 (승인 대기, 세션 미생성)
  - `400 VALIDATION_ERROR`: 입력 규칙 위반 (`fieldErrors` 포함)
  - `409 USERNAME_ALREADY_EXISTS`: 이미 사용 중인 아이디 (`fieldErrors`에 `username` 포함)
  - `429 SIGNUP_TEMPORARILY_UNAVAILABLE`: IP 가입 횟수 제한 또는 승인 대기 인원 상한 초과 (SEC-10)
- **성공 예시 (`201 Created`)**
```json
{
  "data": {
    "username": "sample_applicant",
    "status": "PENDING"
  }
}
```
- **오류 예시 (`409 Conflict`)**
```json
{
  "type": "about:blank",
  "title": "Conflict",
  "status": 409,
  "detail": "이미 사용 중인 아이디입니다.",
  "instance": "/api/auth/signup",
  "errorCode": "USERNAME_ALREADY_EXISTS",
  "fieldErrors": [
    {
      "field": "username",
      "message": "이미 사용 중인 아이디입니다. 다른 아이디를 입력해 주세요."
    }
  ]
}
```

---

### 3.2 글 (`/api/articles/**`)

#### 7) URL 저장 — `POST /api/articles`
- **목적**: 외부 웹 페이지 URL을 정규화해 저장하고 본문 추출 작업을 큐에 넣는다.
- **허용 역할**: 관리자, 회원 (데모 `403 DEMO_READ_ONLY`, CSRF 토큰 필요)
- **근거**: PRD FR-02, 4.1, 5.2(SSRF-01~03), 6.1, 6.2, SEC-05
- **요청 본문** (URL 하나만 받음)

| 필드 | 형식 | 필수 | 제한 |
|---|---|---|---|
| `url` | string | 예 | `http`/`https`, 포트 80/443, userinfo 금지, 차단 대역 IP 직접 표기 거부 |

- **응답 필드 (`data`)**: 목록 항목 요약과 같은 구조(`id`, `title`, `originalUrl`, `source`, `savedAt`, `isRead`, `extractStatus`, `summaryStatus`, `summaryType`, `tags`).
- **상태 코드와 `errorCode`**
  - `202 Accepted`: 새 글 저장 접수 및 추출 작업 생성 완료
  - `200 OK`: 이미 저장된 URL(사용자 + 정규화 URL, 미삭제) — 기존 글 상태 반환, 새 작업 미생성, 하루 한도 미차감
  - `400 INVALID_URL`: URL 형식 오류 또는 동기 SSRF 검사 실패 (**어떤 내부 주소·대역 때문에 막혔는지 상세 사유는 노출하지 않음**)
  - `403 DEMO_READ_ONLY`: 데모 계정의 변경 시도
  - `429 DAILY_SAVE_LIMIT_EXCEEDED`: 하루 저장 한도 초과 (`dailyLimit` 확장 필드 포함)
- **성공 예시 — 새 글 접수 (`202 Accepted`)**
```json
{
  "data": {
    "id": 42,
    "title": null,
    "originalUrl": "https://blog.example.com/posts/postgres-skip-locked",
    "source": "blog.example.com",
    "savedAt": "2026-12-13T05:10:00+09:00",
    "isRead": false,
    "extractStatus": "PENDING",
    "summaryStatus": "WAITING",
    "summaryType": "NONE",
    "tags": []
  }
}
```
- **성공 예시 — 이미 저장된 글 (`200 OK`)**
```json
{
  "data": {
    "id": 15,
    "title": "PostgreSQL SKIP LOCKED로 작업 큐를 안전하게 소비하는 방법",
    "originalUrl": "https://blog.example.com/posts/postgres-skip-locked",
    "source": "blog.example.com",
    "savedAt": "2026-12-12T10:00:00+09:00",
    "isRead": true,
    "extractStatus": "COMPLETED",
    "summaryStatus": "COMPLETED",
    "summaryType": "AI",
    "tags": ["PostgreSQL", "작업 큐", "동시성", "fencing"]
  }
}
```
- **오류 예시 — 형식/SSRF 실패 (`400 Bad Request`) / 한도 초과 (`429 Too Many Requests`)**
```json
{
  "type": "about:blank",
  "title": "Bad Request",
  "status": 400,
  "detail": "올바르지 않거나 허용되지 않는 주소입니다.",
  "instance": "/api/articles",
  "errorCode": "INVALID_URL"
}
```
```json
{
  "type": "about:blank",
  "title": "Too Many Requests",
  "status": 429,
  "detail": "오늘 저장할 수 있는 개수를 모두 사용했습니다.",
  "instance": "/api/articles",
  "errorCode": "DAILY_SAVE_LIMIT_EXCEEDED",
  "dailyLimit": 20
}
```

#### 8) 글 목록 조회 (검색·읽음·태그 통합) — `GET /api/articles`
- **목적**: 자기 글(데모는 데모 샘플)을 최신순으로 조회한다. 제목·출처 검색, 읽음 필터, AI 태그 필터를 하나의 엔드포인트에서 함께 적용한다.
- **허용 역할**: 관리자, 회원, 데모
- **근거**: PRD FR-05, FR-06, FR-08, FR-12, 4.2, 6.2
- **쿼리 파라미터**

| 파라미터 | 형식 | 필수 | 제한·기본값 |
|---|---|---|---|
| `q` | string | 아니오 | 제목·출처 부분 문자열 검색, 최대 100자 (`%`·`_` 서버 이스케이프) |
| `readStatus` | string | 아니오 | `ALL`(기본) / `UNREAD` / `READ` |
| `tag` | string | 아니오 | 단일 AI 태그 정확 일치 |
| `page` | number | 아니오 | 0 이상 정수, 기본 `0` |
| `size` | number | 아니오 | 1~50 정수, 기본값은 8장 확인 필요(추천 `20`) |

- **응답 필드 (`data`)**
  - `items`: 글 요약 배열 (`id`, `title`(nullable — 수집 전·실패 시 `null`), `originalUrl`, `source`, `savedAt`, `isRead`, `extractStatus`, `summaryStatus`, `summaryType`, `tags`(AI 요약 완료 글만 3~5개, 나머지는 `[]`))
  - `page`, `size`, `totalElements`, `unfilteredTotalElements`(필터 없는 내 전체 글 수, 8장 확인 필요), `totalPages`, `hasNext`, `hasPrevious`
- **상태 코드**: `200 OK`, `400 VALIDATION_ERROR`(`q` 100자 초과, `size > 50`, 잘못된 `readStatus`), `401 UNAUTHORIZED`
- **성공 예시 (`200 OK`)**
```json
{
  "data": {
    "items": [
      {
        "id": 15,
        "title": "PostgreSQL SKIP LOCKED로 작업 큐를 안전하게 소비하는 방법",
        "originalUrl": "https://blog.example.com/posts/postgres-skip-locked",
        "source": "blog.example.com",
        "savedAt": "2026-12-12T10:00:00+09:00",
        "isRead": false,
        "extractStatus": "COMPLETED",
        "summaryStatus": "COMPLETED",
        "summaryType": "AI",
        "tags": ["PostgreSQL", "작업 큐", "동시성", "fencing"]
      }
    ],
    "page": 0,
    "size": 20,
    "totalElements": 1,
    "unfilteredTotalElements": 11,
    "totalPages": 1,
    "hasNext": false,
    "hasPrevious": false
  }
}
```

#### 9) 글 읽기 상세 조회 — `GET /api/articles/{articleId}`
- **목적**: 한 글의 메타 정보, 요약(AI 요약 우선, 없으면 대체 요약), 태그 전체, 정제된 본문을 조회한다. 조회만으로는 `isRead`가 바뀌지 않는다.
- **허용 역할**: 관리자, 회원, 데모
- **근거**: PRD FR-03~05, FR-07, FR-12, 4.2, 5.3, 6.2, 6.3, SEC-07
- **응답 필드 (`data`)**

| 필드 | 형식 | null 가능 | 설명 |
|---|---|---|---|
| `id` | number | 아니오 | 글 ID |
| `title` | string | 예 | 추출된 제목 (수집 전·실패 시 `null`) |
| `originalUrl` | string | 아니오 | 사용자가 저장한 원래 URL |
| `source` | string | 아니오 | 출처 호스트명 |
| `author` | string | 예 | 작성자 (없으면 `null`) |
| `savedAt` | string | 아니오 | 저장 시각 (ISO-8601) |
| `isRead` | boolean | 아니오 | 읽음 여부 |
| `extractStatus` | string | 아니오 | `PENDING` / `PROCESSING` / `COMPLETED` / `FAILED` |
| `summaryStatus` | string | 아니오 | `WAITING` / `PENDING` / `PROCESSING` / `COMPLETED` / `FAILED` / `NOT_AVAILABLE` |
| `summaryType` | string | 아니오 | `AI` / `META_DESCRIPTION` / `EXCERPT` / `NONE`. 수집이 끝나지 않았거나 실패한 글도 `NONE`이므로, 화면은 `extractStatus`가 `COMPLETED`일 때만 요약 종류를 보여 준다(FR-06) |
| `summaryPartial` | boolean | 아니오 | 본문 앞부분 기반 AI 요약 여부 (`true`이면 화면에 "앞부분 기반 요약" 표시) |
| `summaryLines` | string[] | 예 | AI 요약 핵심 3줄(일반 텍스트, `summaryType == AI`일 때만 값 있음) |
| `fallbackSummary` | string | 예 | 대체 요약(일반 텍스트, 메타 설명 또는 본문 발췌) |
| `tags` | string[] | 아니오 | AI 요약 완료 글의 키워드 전체(3~5개), 그 외 빈 배열 `[]` |
| `contentHtml` | string | 예 | Jsoup Safelist로 정제된 본문 HTML (이미지 없음, 수집 전·실패 시 `null`) |
| `contentTruncated` | boolean | 아니오 | 정제 본문이 200,000자 상한을 넘어 잘렸는지 여부 (PRD 6.2) |

- **상태 코드**: `200 OK`, `401 UNAUTHORIZED`, `404 ARTICLE_NOT_FOUND`(없는 글, 삭제된 글, **다른 사용자의 글** 모두 동일)
- **성공 예시 (`200 OK`)**
```json
{
  "data": {
    "id": 15,
    "title": "PostgreSQL SKIP LOCKED로 작업 큐를 안전하게 소비하는 방법",
    "originalUrl": "https://blog.example.com/posts/postgres-skip-locked",
    "source": "blog.example.com",
    "author": null,
    "savedAt": "2026-12-12T10:00:00+09:00",
    "isRead": false,
    "extractStatus": "COMPLETED",
    "summaryStatus": "COMPLETED",
    "summaryType": "AI",
    "summaryPartial": false,
    "summaryLines": [
      "FOR UPDATE SKIP LOCKED로 여러 워커가 겹치지 않게 작업을 가져옵니다.",
      "외부 요청과 AI 추론은 DB 트랜잭션 밖에서 실행합니다.",
      "완료 시 lock_token 조건부 갱신으로 늦은 결과 덮어쓰기를 막습니다."
    ],
    "fallbackSummary": "PostgreSQL 작업 큐에서 SKIP LOCKED와 fencing을 함께 쓰는 패턴을 설명합니다.",
    "tags": ["PostgreSQL", "작업 큐", "동시성", "fencing"],
    "contentHtml": "<p>작업 큐에서 여러 워커가 동시에 대기 작업을 가져갈 때...</p>",
    "contentTruncated": false
  }
}
```
- **오류 예시 (`404 Not Found`)**
```json
{
  "type": "about:blank",
  "title": "Not Found",
  "status": 404,
  "detail": "글을 찾을 수 없습니다.",
  "instance": "/api/articles/9999",
  "errorCode": "ARTICLE_NOT_FOUND"
}
```

#### 10) 읽음 상태 변경 — `PATCH /api/articles/{articleId}/read`
- **목적**: 글의 읽음/안 읽음 상태를 직접 바꾼다.
- **허용 역할**: 관리자, 회원 (데모 `403 DEMO_READ_ONLY`, CSRF 토큰 필요)
- **근거**: PRD FR-12, SEC-05, SEC-07
- **요청 본문**: `{ "isRead": true }` (`boolean`, 필수)
- **상태 코드**: `200 OK`, `400 VALIDATION_ERROR`, `401 UNAUTHORIZED`, `403 DEMO_READ_ONLY`, `404 ARTICLE_NOT_FOUND`
- **성공 예시 (`200 OK`)**
```json
{
  "data": {
    "id": 15,
    "isRead": true
  }
}
```

#### 11) 글 삭제 — `DELETE /api/articles/{articleId}`
- **목적**: 글을 소프트 삭제하고 대기 중인 추출·요약 작업을 취소한다(실행 중 작업은 결과 반영 시 fencing에서 버림).
- **허용 역할**: 관리자, 회원 (데모 `403 DEMO_READ_ONLY`, CSRF 토큰 필요)
- **근거**: PRD FR-09, 4.4, SEC-05, SEC-07
- **상태 코드**: `200 OK`, `401 UNAUTHORIZED`, `403 DEMO_READ_ONLY`, `404 ARTICLE_NOT_FOUND`
- **성공 예시 (`200 OK`)**
```json
{
  "data": null
}
```

---

### 3.3 회원 관리 (공개 포트, 관리자 전용, `/api/admin/members/**`)

모든 엔드포인트는 공개 포트에 두되 서버에서 `ADMIN` 역할만 허용한다(회원·데모 호출 시 `403 ADMIN_REQUIRED`, SEC-09). 관리자와 데모 계정은 변경 대상이 아니며(`400 MEMBER_NOT_MANAGEABLE`), 응답에 회원의 글 정보나 비밀번호 해시는 절대 포함하지 않는다(FR-15).

#### 12) 회원 목록 조회 — `GET /api/admin/members`
- **목적**: 승인 대기 신청 목록과 기존 회원 목록을 조회한다.
- **허용 역할**: 관리자 (`ADMIN`)
- **근거**: PRD 2장, FR-15, SEC-09
- **응답 필드 (`data`)**
  - `pendingMembers`: 승인 대기 회원 배열 (최신 신청순)
  - `members`: 승인됨·이용 중지 회원 배열 (관리자 본인 포함 여부는 8장 확인 필요)
  - 각 항목 필드: `id`(number), `name`(string), `username`(string), `status`(`PENDING`/`APPROVED`/`SUSPENDED`), `appliedAt`(ISO-8601). PRD FR-15가 정한 값만 담는다
- **상태 코드**: `200 OK`, `401 UNAUTHORIZED`, `403 ADMIN_REQUIRED`
- **성공 예시 (`200 OK`)**
```json
{
  "data": {
    "pendingMembers": [
      {
        "id": 10,
        "name": "신청자예시",
        "username": "sample_applicant",
        "status": "PENDING",
        "appliedAt": "2026-12-13T04:00:00+09:00"
      }
    ],
    "members": [
      {
        "id": 2,
        "name": "회원예시",
        "username": "sample_member",
        "status": "APPROVED",
        "appliedAt": "2026-12-10T11:00:00+09:00"
      }
    ]
  }
}
```
- **오류 예시 (`403 Forbidden`)**
```json
{
  "type": "about:blank",
  "title": "Forbidden",
  "status": 403,
  "detail": "관리자만 접근할 수 있습니다.",
  "instance": "/api/admin/members",
  "errorCode": "ADMIN_REQUIRED"
}
```

#### 13) 가입 승인 — `POST /api/admin/members/{memberId}/approve`
- **목적**: `PENDING` 상태의 가입 신청을 `APPROVED`로 바꾼다.
- **허용 역할**: 관리자 (CSRF 토큰 필요)
- **근거**: PRD 2장, FR-15, SEC-09
- **상태 코드**: `200 OK`, `400 MEMBER_NOT_MANAGEABLE`, `401 UNAUTHORIZED`, `403 ADMIN_REQUIRED`, `404 MEMBER_NOT_FOUND`, `409 INVALID_MEMBER_STATUS`(이미 승인되었거나 대기가 아닌 경우)
- **성공 예시 (`200 OK`)**
```json
{
  "data": {
    "id": 10,
    "name": "신청자예시",
    "username": "sample_applicant",
    "status": "APPROVED",
    "appliedAt": "2026-12-13T04:00:00+09:00"
  }
}
```

#### 14) 가입 거절 — `POST /api/admin/members/{memberId}/reject`
- **목적**: `PENDING` 상태의 가입 신청을 거절하고 신청 정보를 DB에서 삭제한다. (`PENDING` 상태만 가능)
- **허용 역할**: 관리자 (CSRF 토큰 필요)
- **근거**: PRD 2장, FR-15, 6.4, SEC-09
- **상태 코드**: `200 OK`, `400 MEMBER_NOT_MANAGEABLE`, `401 UNAUTHORIZED`, `403 ADMIN_REQUIRED`, `404 MEMBER_NOT_FOUND`, `409 INVALID_MEMBER_STATUS`
- **성공 예시 (`200 OK`)**
```json
{
  "data": null
}
```

#### 15) 이용 중지 — `POST /api/admin/members/{memberId}/suspend`
- **목적**: `APPROVED` 상태의 회원을 `SUSPENDED`로 바꾸고, 해당 회원의 활성 세션을 즉시 무효화한다. 저장한 글은 지우지 않는다.
- **허용 역할**: 관리자 (CSRF 토큰 필요)
- **근거**: PRD 2장, FR-15, SEC-09
- **상태 코드**: `200 OK`, `400 MEMBER_NOT_MANAGEABLE`, `401 UNAUTHORIZED`, `403 ADMIN_REQUIRED`, `404 MEMBER_NOT_FOUND`, `409 INVALID_MEMBER_STATUS`
- **성공 예시 (`200 OK`)**
```json
{
  "data": {
    "id": 2,
    "name": "회원예시",
    "username": "sample_member",
    "status": "SUSPENDED",
    "appliedAt": "2026-12-10T11:00:00+09:00"
  }
}
```

#### 16) 다시 허용 — `POST /api/admin/members/{memberId}/restore`
- **목적**: `SUSPENDED` 상태의 회원을 `APPROVED`로 되돌려 다시 로그인할 수 있게 한다.
- **허용 역할**: 관리자 (CSRF 토큰 필요)
- **근거**: PRD 2장, FR-15, SEC-09
- **상태 코드**: `200 OK`, `400 MEMBER_NOT_MANAGEABLE`, `401 UNAUTHORIZED`, `403 ADMIN_REQUIRED`, `404 MEMBER_NOT_FOUND`, `409 INVALID_MEMBER_STATUS`
- **성공 예시 (`200 OK`)**
```json
{
  "data": {
    "id": 2,
    "name": "회원예시",
    "username": "sample_member",
    "status": "APPROVED",
    "appliedAt": "2026-12-10T11:00:00+09:00"
  }
}
```

---

## 4. 관리 포트 API (Tailscale 전용, 화면 없음)

별도 관리 포트에서만 열리며 호스트 포트에 매핑하지 않고 Docker 내부 네트워크의 Tailscale 컨테이너를 통해 `tailscale serve`로 tailnet 안에서만 접근한다(SEC-06). 공개 포트의 회원 관리 API(`/api/admin/members/**`)와 완전히 분리된다. 백업 로그는 관리 API로 노출하지 않는다(PRD 7.3).

#### 17) 작업 큐 상태 조회 — `GET /internal/jobs/status`
- **목적**: 작업 큐의 유형·상태별 개수, 실패 유형별 개수, AI 요약 회로 차단 상태를 관측한다.
- **허용 역할**: 관리자 (`ADMIN`) 세션. 회원·데모는 `403 ADMIN_REQUIRED`, 미로그인은 `401 UNAUTHORIZED` (관리 포트에서 로그인하는 방법은 8장 #10)
- **근거**: PRD 4.3, 4.5, 4.6, 7.3, SEC-06
- **성공 예시 (`200 OK`)**
```json
{
  "data": {
    "countsByTypeAndStatus": {
      "EXTRACT": {
        "PENDING": 1,
        "PROCESSING": 0,
        "COMPLETED": 24,
        "FAILED": 2,
        "CANCELLED": 1
      },
      "SUMMARIZE": {
        "PENDING": 3,
        "PROCESSING": 1,
        "COMPLETED": 18,
        "FAILED": 1,
        "CANCELLED": 0
      }
    },
    "failedCountsByErrorType": {
      "SSRF_BLOCKED": 1,
      "EMPTY_CONTENT": 1,
      "MODEL_TIMEOUT": 1
    },
    "circuitBreaker": {
      "open": false,
      "openUntil": null
    }
  }
}
```

#### 18) 수동 AI 요약 실행 — `POST /internal/articles/{articleId}/summarize`
- **목적**: 일괄 처리 시간대(01:00~07:00)와 무관하게 특정 글의 AI 요약을 수동(`MANUAL`)으로 실행 예약한다.
- **허용 역할**: 관리자 (`ADMIN`) 세션. 회원·데모는 `403 ADMIN_REQUIRED`, 미로그인은 `401 UNAUTHORIZED` (관리 포트에서 로그인하는 방법은 8장 #10)
- **근거**: PRD 4.3("수동 실행"), FR-05, SEC-06
- **처리 규칙 (PRD 4.3)**:
  - 이미 `PENDING`인 `SUMMARIZE` 작업이 있으면 새로 만들지 않고 `run_mode = MANUAL`, `next_retry_at = now`로 갱신 (`202 Accepted`)
  - 이미 `PROCESSING` 중이면 아무것도 하지 않고 현재 상태 반환 (`200 OK`)
  - 활성 작업이 없으면(`FAILED` 재실행 등) 새 `MANUAL` 작업 생성 (`202 Accepted`)
  - 본문 수집이 끝나지 않았거나 수집 실패한 글이면 `409 ARTICLE_NOT_SUMMARIZABLE`, 글 없음·삭제됨이면 `404 ARTICLE_NOT_FOUND`
- **성공 예시 (`202 Accepted`)**
```json
{
  "data": {
    "articleId": 15,
    "jobId": 108,
    "status": "PENDING",
    "runMode": "MANUAL"
  }
}
```

---

## 5. 상태 값 정의

### 5.1 열거형 목록

| 구분 | 값 | 설명 (화면 표기는 `SCREENS.md` 따름) |
|---|---|---|
| `extractStatus` | `PENDING`, `PROCESSING`, `COMPLETED`, `FAILED` | 수집 대기 / 본문 수집 중 / 수집 완료 / 수집 실패 (PRD 4.2) |
| `summaryStatus` | `WAITING`, `PENDING`, `PROCESSING`, `COMPLETED`, `FAILED`, `NOT_AVAILABLE` | 요약 대기 / AI 요약 대기 / AI 요약 중 / 요약 완료 / AI 요약 실패 / 요약 불가 (PRD 4.2) |
| `summaryType` | `AI`, `META_DESCRIPTION`, `EXCERPT`, `NONE` | AI 요약 / 메타 설명 / 본문 발췌 / 요약 없음 (PRD FR-04, FR-05) |
| `role` | `ADMIN`, `MEMBER`, `DEMO` | 관리자(소유자) / 승인된 회원 / 데모(읽기 전용) (PRD 2장) |
| `accountStatus` | `PENDING`, `APPROVED`, `SUSPENDED` | 승인 대기 / 승인됨 / 이용 중지 (PRD 2장) |

### 5.2 실패 유형(`errorType`, PRD 4.6)의 노출 범위

- **관리 포트 (`GET /internal/jobs/status`)**: PRD 4.6의 오류 유형 15종 전체 집계 노출 (`INVALID_URL`, `SSRF_BLOCKED`, `UNSUPPORTED_CONTENT_TYPE`, `RESPONSE_TOO_LARGE`, `HTTP_4XX`, `HTTP_429`, `HTTP_5XX`, `HTTP_408`, `NETWORK_ERROR`, `PARSE_FAILED`, `EMPTY_CONTENT`, `MODEL_TIMEOUT`, `MODEL_ERROR`, `MODEL_INVALID_OUTPUT`, `CANCELLED_BY_DELETE`).
- **공개 포트 (목록·읽기 API)**: 내부망 구성이나 차단 세부 원인이 드러나지 않도록 `errorType` 원본을 노출하지 않고 `extractStatus: "FAILED"` / `summaryStatus: "FAILED"` 상태만 전달한다.

---

## 6. `errorCode` 전체 목록

| `errorCode` | HTTP | 의미 | 주요 발생 위치 |
|---|---|---|---|
| `VALIDATION_ERROR` | 400 | 요청 필드 형식·길이·범위 오류 (`fieldErrors` 포함 가능) | 회원가입, 로그인, 목록, 읽음 변경 |
| `INVALID_URL` | 400 | URL 형식 오류 또는 동기 SSRF 검사 실패 (내부 주소 사유 비노출) | `POST /api/articles` |
| `MEMBER_NOT_MANAGEABLE` | 400 | 관리자 또는 데모 계정을 회원 관리 대상으로 변경 시도 | `/api/admin/members/**` |
| `UNAUTHORIZED` | 401 | 미로그인, 세션 만료, 또는 이용 중지로 세션 무효화됨 | 인증 필요한 모든 API |
| `INVALID_CREDENTIALS` | 401 | 아이디 없음 또는 비밀번호 불일치 (구분하지 않음) | `POST /api/auth/login` |
| `ACCOUNT_PENDING` | 403 | 아이디·비밀번호 일치, 승인 대기 상태 | `POST /api/auth/login` |
| `ACCOUNT_SUSPENDED` | 403 | 아이디·비밀번호 일치, 이용 중지 상태 | `POST /api/auth/login` |
| `DEMO_READ_ONLY` | 403 | 데모 계정의 변경 API 호출 | 글 저장, 읽음 변경, 삭제 |
| `ADMIN_REQUIRED` | 403 | 관리자 외 역할의 회원 관리 API 호출 | `/api/admin/members/**` |
| `CSRF_INVALID` | 403 | CSRF 토큰 누락·불일치 또는 `Origin` 검증 실패 | 모든 변경 API |
| `ARTICLE_NOT_FOUND` | 404 | 존재하지 않는 글, 삭제된 글, 또는 다른 사용자의 글 (SEC-07) | 글 읽기, 읽음 변경, 삭제, 수동 요약 |
| `MEMBER_NOT_FOUND` | 404 | 존재하지 않는 회원 ID | `/api/admin/members/**` |
| `USERNAME_ALREADY_EXISTS` | 409 | 이미 사용 중인 아이디로 회원가입 신청 | `POST /api/auth/signup` |
| `INVALID_MEMBER_STATUS` | 409 | 현재 계정 상태에서 허용되지 않는 전이 시도(예: 승인된 계정 거절) | `/api/admin/members/**` |
| `ARTICLE_NOT_SUMMARIZABLE` | 409 | 본문 수집이 완료되지 않았거나 실패한 글의 수동 요약 시도 | `POST /internal/articles/{id}/summarize` |
| `LOGIN_RATE_LIMITED` | 429 | IP 또는 계정 기준 로그인 실패 제한 초과 | `POST /api/auth/login` |
| `SIGNUP_TEMPORARILY_UNAVAILABLE` | 429 | IP 가입 횟수 제한 또는 승인 대기 인원 상한 초과 | `POST /api/auth/signup` |
| `DAILY_SAVE_LIMIT_EXCEEDED` | 429 | 사용자별 하루 저장 한도 초과 (`dailyLimit` 포함) | `POST /api/articles` |
| `INTERNAL_SERVER_ERROR` | 500 | 예상하지 못한 서버 내부 오류 | 공통 |

---

## 7. 화면 필드표 (`docs/SCREENS.md`) 대조표

| 화면 | 필드표 항목·동작 | 연결 엔드포인트 | 사용 필드 / `errorCode` |
|---|---|---|---|
| 공통 | 역할별 메뉴·데모 판별·하루 저장 한도 | `GET /api/auth/me` | `data.role`, `data.dailySaveLimit` |
| 공통 | CSRF 토큰 확보·재발급 | `GET /api/auth/csrf` | `XSRF-TOKEN` 쿠키, `X-XSRF-TOKEN` 헤더 |
| 공통 | 세션 만료·이용 중지 즉시 무효화 | 보호된 모든 API | `401 UNAUTHORIZED` |
| 공통 | 로그아웃 | `POST /api/auth/logout` | `200 OK` |
| 로그인 | 아이디·비밀번호 로그인 | `POST /api/auth/login` | 요청 `username`, `password` / 오류 `INVALID_CREDENTIALS`, `ACCOUNT_PENDING`, `ACCOUNT_SUSPENDED`, `LOGIN_RATE_LIMITED` |
| 로그인 | 원클릭 데모 로그인 | `POST /api/auth/demo` | 응답 `data.role == DEMO` |
| 회원가입 | 가입 신청 (이름·아이디·비밀번호) | `POST /api/auth/signup` | 요청 `name`, `username`, `password` / 성공 `201` / 오류 `VALIDATION_ERROR`(`fieldErrors`), `USERNAME_ALREADY_EXISTS`, `SIGNUP_TEMPORARILY_UNAVAILABLE` |
| 목록 | 제목·출처 검색, 읽음 필터, 태그 필터, 최신순, 페이지 나눔 | `GET /api/articles` | 쿼리 `q`, `readStatus`, `tag`, `page`, `size` / 응답 `items[]`, `page`, `size`, `totalElements`, `unfilteredTotalElements`, `totalPages`, `hasNext`, `hasPrevious` |
| 목록 | 항목 표시 값(제목·출처·저장일·상태·요약 종류·태그·읽음) | `GET /api/articles` | `title`, `originalUrl`, `source`, `savedAt`, `extractStatus`, `summaryStatus`, `summaryType`, `tags`, `isRead` |
| 목록 | 항목 읽음 토글 | `PATCH /api/articles/{articleId}/read` | 요청 `isRead` / 응답 `id`, `isRead` / 데모 `403 DEMO_READ_ONLY` |
| 저장 창 | URL 저장 (접수·중복·주소 오류·한도 초과) | `POST /api/articles` | 요청 `url` / `202`(새 글), `200`(기존 글 `data.id`), `400 INVALID_URL`, `429 DAILY_SAVE_LIMIT_EXCEEDED`(`dailyLimit`), `403 DEMO_READ_ONLY` |
| 읽기 | 메타·원문 링크·요약 상자(앞부분 기반·대체 요약·태그 전체)·본문(자름 여부) | `GET /api/articles/{articleId}` | `title`, `originalUrl`, `source`, `author`, `savedAt`, `isRead`, `extractStatus`, `summaryStatus`, `summaryType`, `summaryPartial`, `summaryLines`, `fallbackSummary`, `tags`, `contentHtml`, `contentTruncated` / 타인·없는 글 `404 ARTICLE_NOT_FOUND` |
| 읽기 | 읽음 토글 | `PATCH /api/articles/{articleId}/read` | 요청 `isRead` / 응답 `id`, `isRead` |
| 읽기 | 글 삭제 | `DELETE /api/articles/{articleId}` | `200 OK` / 데모 `403 DEMO_READ_ONLY`, 타인·없는 글 `404 ARTICLE_NOT_FOUND` |
| 회원 관리 | 승인 대기·회원 목록 조회 | `GET /api/admin/members` | `pendingMembers[]`, `members[]` (`id`, `name`, `username`, `status`, `appliedAt`) / 비관리자 `403 ADMIN_REQUIRED` |
| 회원 관리 | 승인 / 거절 / 이용 중지 / 다시 허용 | `POST /api/admin/members/{memberId}/approve`, `/reject`, `/suspend`, `/restore` | 성공 `200` / 오류 `ADMIN_REQUIRED`, `MEMBER_NOT_MANAGEABLE`, `MEMBER_NOT_FOUND`, `INVALID_MEMBER_STATUS` |

---

## 8. 확인 필요 목록

| # | 무엇을 정해야 하는지 | 선택지 | 추천 | 이유·근거 |
|---|---|---|---|---|
| 1 | **비밀번호 규칙과 BCrypt 72바이트 제한** (PRD FR-14, SEC-01, 12장) | A) 최소 10자 이상·최대 UTF-8 72바이트(BCrypt 사용 시) 또는 Argon2id 채택 시 최대 64~128자, 공백 허용, 복잡도 강제 없음 / B) 최소 8자 + 영문·숫자·특수문자 조합 강제 | **A** (BCrypt면 10~72바이트, Argon2id면 10~128자) | OWASP Password Storage Cheat Sheet는 BCrypt의 72바이트 자동 잘림 위험 때문에 애플리케이션에서 72바이트 상한을 검증하거나 신규 시스템에 Argon2id를 권장한다. NIST SP 800-63B는 단독 비밀번호 최소 길이 강화(최소 8자 이상, 단독 시 15자 권고)와 최소 64자 허용, 임의 문자 조합 강제 폐지를 권고한다. |
| 2 | **아이디·이름 형식 규칙** (PRD FR-14, 12장) | A) 아이디: 영문 소문자·숫자·`_`·`-` 4~32자(대소문자 구분 없이 중복 검사), 이름: 공백 제거 후 1~50자 / B) 아이디 3~20자 | **A** | 예약어(`admin`, `demo`, `owner`)·유사 아이디 혼동을 줄이고 긴 이름·아이디도 안전하게 수용 |
| 3 | **가입 요청 제한 수치** (PRD SEC-10, 12장) | A) IP당 시간당 5회 + 승인 대기 인원 상한 20명 / B) IP당 일 10회 + 대기 상한 50명 | **A** (모두 설정값으로 분리) | 노트북 1대 소수 승인 서비스이므로 대기 상한을 낮게 잡아 DB·관리 부담을 막음 |
| 4 | **로그인 실패 제한 수치** (PRD SEC-02) | A) IP당 15분 20회 + 계정당 15분 5회 실패 시 15분 제한 / B) IP당 5분 10회만 | **A** (설정값) | 무차별 대입과 단일 계정 잠금을 함께 방어 |
| 5 | **목록 기본 페이지 크기** (PRD 6.2, `SCREENS.md` 8장 #7) | A) 기본 20개 (최대 50개) / B) 기본 30개 | **A** | 확정 시안(`list.html`)과 일치 |
| 6 | **회원 관리 목록에 관리자 본인 포함 여부** (`SCREENS.md` 8장 #1) | A) `GET /api/admin/members`에서 관리자·데모 모두 제외 / B) 관리자 본인만 포함하고 변경 API에서 `400 MEMBER_NOT_MANAGEABLE` | **A** | PRD FR-15("관리자와 데모 계정은 대상이 아니다")와 정확히 일치 |
| 7 | **본문 없는 성공 응답 코드** (로그아웃·삭제·거절) | A) `200 OK` + `{ "data": null }` (`CommonResponse` 통일) / B) `204 No Content` | **A** | 프론트엔드 공통 fetch 래퍼가 모든 성공 응답을 `CommonResponse`로 일관 파싱 가능 |
| 8 | **응답 시각 시간대 형식** | A) Asia/Seoul 오프셋 포함(`+09:00`) / B) UTC(`Z`) | **A** | 서비스 일일 한도·배치 시간대가 모두 Asia/Seoul 기준(PRD 4.3, 6.2) |
| 9 | **목록 응답의 `unfilteredTotalElements` 포함 여부** | A) 포함 (필터 적용 시 "조건에 맞는 글 X개 / 전체 Y개" 표시) / B) `totalElements`만 반환하고 화면 문구 단순화 | **A** | 확정 시안(`list.html`)의 건수 표시와 일치하며 쿼리 비용도 작음 |
| 10 | **관리 포트에서 관리자를 확인하는 방법** (ROADMAP Task 027은 관리 포트도 관리자 세션만 응답하게 정했지만, 공개 주소의 로그인 쿠키는 관리 포트의 tailnet 주소로 보내지지 않음) | A) 관리 포트에도 로그인·CSRF API를 열어 따로 로그인 / B) 세션 없이 Tailscale 접근만으로 허용 / C) 관리 포트 전용 인증 값 사용 | **A** (Tailscale에 연결된 다른 기기가 있어도 관리자만 쓸 수 있고, 새 비밀 값을 관리하지 않아도 됨) | SEC-06, ROADMAP Task 027 |
