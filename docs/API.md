# API 계약 문서 (API.md)

- **역할**: 백엔드(Spring Boot)와 프론트엔드(React + TypeScript + Vite, 개발용 MSW 가짜 API 포함)가 공통으로 따르는 HTTP API 계약이다.
- **상태**: 개발자가 8장의 10건을 모두 추천안으로 확정함(2026-12-13). `api-contract` 에이전트의 전체 대조(API.md ↔ PRD ↔ SCREENS) 완료(2026-12-13). 9장의 11건(전체 대조 6건, PR #28 검수 5건)도 같은 날 개발자가 확정함. 전체 대조와 PR #28 검수·병합을 마쳤고, 모든 엔드포인트에 성공·오류 예시가 있다
- **근거 문서 (우선순위 순)**
  1. `docs/PRD.md`: 2장, 3장(FR-01~FR-09, FR-12, FR-14, FR-15), 4장(4.1~4.6), 5장(5.1~5.4), 6장(6.1~6.4), 7.3, 10장, 12장
  2. `docs/SCREENS.md` (화면 필드표, 2026-12-13 확정)
  3. `docs/ROADMAP.md` 3.7절(API 경로·응답 형식), Task 097
  4. `docs/mockups/` (확정 시안. 회원 기능 시안도 2026-12-13 확정)
- **계약 변경 규칙 (PRD 10장)**: 명세서 범위 안인데 구현 중 빠진 값이나 바뀌어야 할 계약이 나오면 이 문서를 먼저 고치고 개발자 확정을 받은 뒤 백엔드와 프론트엔드에 반영한다.

---

## 1. 공통 규칙

### 1.1 경로와 포트 구분

| 포트 | 경로 접두어 | 용도 | 접근 범위 |
|---|---|---|---|
| 공개 포트 | `/api/auth/**` | CSRF 토큰, 로그인, 데모 로그인, 로그아웃, 내 정보, 회원가입 | 공개 (Cloudflare Tunnel 경유) |
| 공개 포트 | `/api/articles/**` | 글 저장, 목록·검색·필터, 읽기, 읽음 변경, 삭제, 본문 직접 넣기 | 로그인한 사용자(역할별 제한) |
| 공개 포트 | `/api/admin/members/**` | 회원 관리 (목록, 승인, 거절, 이용 중지, 다시 허용) | 관리자만 (`ADMIN`, SEC-09) |
| 관리 포트 | `/internal/auth/**` | 관리 포트 전용 CSRF 토큰, 로그인, 로그아웃 | Tailscale 전용, 관리자 계정만 로그인 가능 (SEC-06) |
| 관리 포트 | `/internal/**` (위 `auth` 제외) | 작업 큐 관측, 수동 AI 요약 실행 | Tailscale 전용, 관리자 로그인 필요, 화면 없음, Cloudflare Tunnel 제외 (SEC-06) |

- **공개 포트에서 `/internal/**`은 응답하지 않는다**(SEC-06, ROADMAP Task 027). 공개 포트로 이 경로를 호출하면 어떤 엔드포인트도 처리하지 않고 `404`를 돌려준다. 관리 포트의 `/internal/**`은 이 계약의 4장만 제공한다.
- **관리 포트 골격 확인용 `GET /internal/ping`**(ROADMAP Task 027): 관리 포트에서 로그인한 관리자에게 `{"data":{"status":"OK"}}`를 돌려준다. 화면은 쓰지 않으며, 작업 큐 상태 조회(20번)가 생기면 지운다.
- **두 포트의 로그인은 이어지지 않는다**(SEC-06). 공개 주소(`/api/auth/login`)의 세션 쿠키는 관리 포트(tailnet 주소)로 보내지지 않으므로, 관리 포트에서는 4장의 로그인으로 따로 로그인한다.

### 1.2 성공 응답 형식 (`CommonResponse`)

모든 성공 JSON 응답은 `CommonResponse` 래퍼로 감싼다(ROADMAP 3.7).

```json
{
  "data": { ... }
}
```

본문이 필요 없는 성공 응답(로그아웃, 삭제, 거절, CSRF 토큰 발급 등)은 `200 OK` + `{ "data": null }`이다(개발자 확정 2026-12-13, `204`는 쓰지 않는다).

### 1.3 오류 응답 형식 (`ProblemDetail` + `errorCode`)

Spring MVC `ProblemDetail`(RFC 9457, `Content-Type: application/problem+json`)에 `errorCode`(`SCREAMING_SNAKE_CASE`)를 항상 포함한다. **보안 필터에서 나는 `401`·`403`(미로그인, CSRF·`Origin` 검증 실패, 권한 없음)도 같은 형식과 `errorCode`로 응답한다.**

```json
{
  "type": "about:blank",
  "title": "Bad Request",
  "status": 400,
  "detail": "입력값이 올바르지 않습니다.",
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
- `detail`은 `errorCode`마다 정해 둔 한국어 문구다. 예외에 담긴 자세한 이유는 서버 로그에만 남긴다(내부 정보 노출 방지, 개발자 확정 2026-12-15).
- `instance`는 넣지 않는다. Spring Framework 7.1부터 요청 경로를 자동으로 넣지 않고 화면에서도 쓰지 않는다(개발자 확정 2026-12-15).
- 추가 확장 필드: 하루 저장 한도 초과(`429 DAILY_SAVE_LIMIT_EXCEEDED`)처럼 화면이 서버 설정값을 표시해야 할 때 `dailyLimit`을 함께 내려 준다.
- 프론트엔드는 `status` 숫자를 화면 문구에 그대로 노출하지 않고 `errorCode`(및 `fieldErrors`, `dailyLimit`)를 기준으로 한국어 안내를 표시한다.
- **모든 엔드포인트에 공통으로 날 수 있는 오류**: `500 INTERNAL_SERVER_ERROR`. 로그인이 필요한 엔드포인트는 `401 UNAUTHORIZED`, 변경 요청(`POST`/`PATCH`/`DELETE`)은 `403 CSRF_INVALID`, 입력(본문·쿼리·경로 값)을 받는 엔드포인트는 `400 VALIDATION_ERROR`가 날 수 있다. 엔드포인트별 "상태 코드" 목록에는 이 코드도 빠짐없이 적는다. 다음 세 코드는 정상적인 화면에서는 나지 않으므로 엔드포인트별 목록에 적지 않는다: 없는 주소 `404 NOT_FOUND`, 틀린 요청 방식 `405 METHOD_NOT_ALLOWED`, 깨진 JSON이나 지원하지 않는 형식 `INVALID_REQUEST`(개발자 확정 2026-12-15).

### 1.4 날짜·시간대와 페이지 나눔

- **날짜·시각**: ISO-8601 오프셋 포함 문자열(`YYYY-MM-DDTHH:mm:ss+09:00`, Asia/Seoul 기준. UTC(`Z`)로 내리지 않는다, 개발자 확정 2026-12-13). 화면은 날짜 부분(`YYYY-MM-DD`)을 표시한다.
- **페이지 나눔**: 요청 쿼리는 `page`(0부터 시작, 기본 `0`)와 `size`(기본 `20`, 최소 `1`, 최대 `50` — PRD 6.2, 기본값 개발자 확정 2026-12-13). `size < 1`, `size > 50`, `page < 0`, 숫자가 아닌 값이면 `400 VALIDATION_ERROR`.
- **페이지 응답 구조**(`data` 내부): `items`, `page`, `size`, `totalElements`, `totalPages`, `hasNext`, `hasPrevious`. 글 목록은 여기에 `unfilteredTotalElements`를 더한다(3.2의 8번).

### 1.5 인증, 오류 우선순위, `401` / `403` / `404` 구분

- **인증 방식**: 서버 세션 + `HttpOnly`, `Secure`, `SameSite=Lax` 쿠키(SEC-03). 로그인 시 세션 ID를 재발급하고 로그아웃·이용 중지 시 즉시 무효화한다(SEC-03, SEC-09). 프론트엔드는 `credentials: "same-origin"`으로 요청한다. 세션은 마지막 사용 뒤 공개 주소 7일, 관리 포트 30분이 지나면 끝난다(설정값, PRD SEC-03, 개발자 확정 2026-12-13). 두 포트는 세션 저장소를 함께 쓰지만, 관리 포트는 관리 포트에서 만든 세션만 받는다. 공개 포트에서 만든 세션으로 관리 포트를 호출하면 `401 UNAUTHORIZED`다(SEC-06).
- **`401 Unauthorized`**: 로그인하지 않았거나 세션이 만료·무효화된 상태, 또는 관리 포트에 공개 포트에서 만든 세션으로 요청한 상태. 관리자가 회원을 이용 중지하면 그 회원의 모든 세션이 즉시 무효화되므로 그 회원의 다음 요청은 `401 UNAUTHORIZED`다(`ACCOUNT_SUSPENDED`가 아니다. 이 코드는 로그인 시도에서만 쓴다). 화면은 로그인 화면으로 이동한다.
- **`403 Forbidden`**: 로그인했으나 권한이 없거나(데모의 변경 API 호출, 회원·데모의 회원 관리 API 호출) CSRF·`Origin` 검증에 실패한 상태, 또는 로그인 시도 시 비밀번호는 맞았으나 계정이 `PENDING`/`SUSPENDED`인 상태.
- **`404 Not Found`**: 존재하지 않는 글 ID 또는 **다른 사용자의 글 ID**로 조회·수정·삭제한 경우(SEC-07, 존재 여부를 드러내지 않기 위해 같은 `404`와 `ARTICLE_NOT_FOUND` 반환). 회원 관리에서도 없는 회원 ID는 `404`.
- **검사 순서**: 한 요청이 여러 오류에 걸리면 다음 순서로 가장 먼저 걸리는 오류만 돌려준다. ① `Origin`·CSRF(`403 CSRF_INVALID`; Spring Security는 CSRF를 인증보다 먼저 검사하므로 **로그인 전의 토큰 없는 변경 요청도 `401`이 아니라 `403 CSRF_INVALID`다**) → ② 인증(`401`) → ③ 역할(`403 DEMO_READ_ONLY`, `403 ADMIN_REQUIRED`) → ④ 입력 검증(`400`) → ⑤ 대상 조회(`404`) → ⑥ 상태·한도(`409`, `429`). 데모가 남의 글을 삭제하려 해도 `404`가 아니라 `403 DEMO_READ_ONLY`다(SEC-05, SEC-07). 예외 세 가지: 로그인·관리 포트 로그인·가입은 횟수 제한(`429`)을 입력 검증(`400`)보다 먼저 검사한다(3.1의 3번·6번). 회원 관리 API의 `400 MEMBER_NOT_MANAGEABLE`(관리자·데모 계정)은 대상을 조회한 뒤에야 알 수 있으므로 `404 MEMBER_NOT_FOUND` 다음에 판단한다. 본문 직접 넣기(22번)에서 요청 본문이 8MB를 넘으면 본문을 읽기 전에 거절하므로 ①~③보다 먼저 `400 VALIDATION_ERROR`다(로그인 전·데모·CSRF 없음도 같다, 개발자 확정 2026-12-17).
- **이미 로그인한 상태에서 로그인·데모 로그인·가입을 호출하면** 오류로 막지 않는다. 로그인이 성공하면 기존 세션을 버리고 새 세션을 발급하고, 실패하면 기존 세션을 그대로 둔다. 가입은 로그인 여부와 상관없이 처리한다(9장 #2).
- **데모 계정**: 로그인·데모 로그인·가입·로그아웃은 데모 세션으로 호출해도 변경 API 차단 대상이 아니다. 글 저장·읽음 변경·삭제·본문 직접 넣기는 `403 DEMO_READ_ONLY`, 회원 관리 API는 `403 ADMIN_REQUIRED`다. 관리 포트 API는 공개 포트에서 만든 세션을 받지 않으므로 `401 UNAUTHORIZED`다.

---

## 2. CSRF 토큰 처리 (Spring Security 7 SPA)

- **근거 공식 문서**: Spring Security 7.0 Reference — *Single-Page Applications* (`https://docs.spring.io/spring-security/reference/7.0/servlet/exploits/csrf.html`). 2026-12-13에 context7(`/websites/spring_io_spring-security_reference`)으로 7.0 문서를 확인해 아래 내용과 맞음을 확인했다. 이 프로젝트의 버전은 7.2.0이므로 구현할 때 그 버전 문서로 다시 확인한다.
- **서버 설정 방식**: Spring Security 7의 `csrf(csrf -> csrf.spa())`를 사용한다. 문서상 이 설정은 쿠키 기반 토큰 저장소와 SPA용 토큰 해석 처리기를 함께 구성하며, 쿠키 이름은 `XSRF-TOKEN`, 요청 헤더 이름은 `X-XSRF-TOKEN`이다(JavaScript가 쿠키를 읽어야 하므로 `HttpOnly`가 아니다). 모든 변경 요청은 `Origin` 검사도 함께 수행한다(SEC-04). CSRF 쿠키의 `Secure`·`SameSite` 속성은 구현할 때 7.2 문서로 확인한다.
- **첫 화면에서 토큰 얻기**: Spring Security는 기본적으로 토큰 로딩을 지연(deferred)하므로, SPA가 처음 열릴 때(로그인·회원가입 화면 포함) `GET /api/auth/csrf`를 먼저 호출해 `Set-Cookie: XSRF-TOKEN=...` 쿠키를 발급받는다. (서버는 해당 요청에서 `CsrfToken`을 조회해 쿠키 발급을 트리거한다.)
- **로그인·데모 로그인·회원가입·로그아웃 적용**: 모두 `POST` 상태 변경 요청이므로 `X-XSRF-TOKEN` 헤더를 반드시 포함한다.
- **로그인·로그아웃 뒤 토큰 재발급**: Spring Security의 `CsrfAuthenticationStrategy`(로그인 성공)와 `CsrfLogoutHandler`(로그아웃 성공)는 기존 CSRF 토큰을 지운다(문서: 새 토큰을 받기 전에는 `POST` 같은 변경 요청을 할 수 없다). 따라서 **프론트엔드는 로그인·데모 로그인·로그아웃이 성공한 직후 다음 변경 요청 전에 `GET /api/auth/csrf`를 다시 호출해 새 `XSRF-TOKEN` 쿠키를 받는다.** 서버가 응답에서 새 토큰 쿠키를 함께 내려 주더라도 프론트엔드의 재호출은 생략하지 않는다.
- **관리 포트**: 별도 주소이므로 쿠키도 따로다. 관리 포트에서는 `GET /internal/auth/csrf`로 토큰을 받고 같은 규칙(헤더 이름, 로그인·로그아웃 뒤 재발급)을 따른다(4장).
- **`Origin` 허용 출처**: 설정값이며 포트마다 다르다(공개 주소, 관리 포트 주소). 검증 실패는 `403 CSRF_INVALID`다.

---

## 3. 공개 포트 엔드포인트 명세

### 3.1 인증 (`/api/auth/**`)

#### 1) CSRF 토큰 발급 — `GET /api/auth/csrf`
- **목적**: 지연 로딩된 CSRF 토큰을 평가해 `XSRF-TOKEN` 쿠키를 발급한다.
- **허용 역할**: 로그인 전, 관리자, 회원, 데모
- **근거**: PRD SEC-04, Spring Security 7.0 SPA CSRF 문서
- **상태 코드**: `200 OK`, `500 INTERNAL_SERVER_ERROR`
- **성공 (`200 OK`)**: `Set-Cookie: XSRF-TOKEN=...` 헤더와 함께 반환(쿠키 속성은 2장 참고).
```json
{
  "data": null
}
```
- **오류 예시 (`500 Internal Server Error`)**
```json
{
  "type": "about:blank",
  "title": "Internal Server Error",
  "status": 500,
  "detail": "일시적인 오류가 발생했습니다. 잠시 후 다시 시도해 주세요.",
  "errorCode": "INTERNAL_SERVER_ERROR"
}
```

#### 2) 현재 로그인한 사용자 조회 — `GET /api/auth/me`
- **목적**: 앱 초기화 시 로그인 상태, 역할(메뉴·버튼 표시 기준), 역할별 하루 저장 한도를 확인한다. 화면은 이 응답으로 이미 로그인한 사용자를 로그인·회원가입 주소에서 목록 화면으로 보낸다(`SCREENS.md` 2.3).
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

- **상태 코드**: `200 OK`, 미로그인·세션 만료·이용 중지로 세션 무효화 `401 UNAUTHORIZED`, `500 INTERNAL_SERVER_ERROR`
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
  "errorCode": "UNAUTHORIZED"
}
```

#### 3) 로그인 — `POST /api/auth/login`
- **목적**: 아이디와 비밀번호로 관리자 또는 승인된 회원 세션을 생성한다.
- **허용 역할**: 로그인 여부와 상관없이 호출할 수 있다(이미 로그인한 상태의 처리는 1.5절) (CSRF 토큰 필요)
- **근거**: PRD 2장, FR-01, SEC-02, SEC-03, SEC-10
- **요청 본문**

| 필드 | 형식 | 필수 | 제한 |
|---|---|---|---|
| `username` | string | 예 | 빈 값 불가 |
| `password` | string | 예 | 빈 값 불가. 앞뒤 공백을 자르지 않고 그대로 비교한다 |

- **응답 필드 (`data`)**: `GET /api/auth/me`와 동일(`id`, `username`, `name`, `role`, `dailySaveLimit`).
- **로그인 실패 제한 (SEC-02, 개발자 확정 2026-12-13)**: 5분 동안 같은 계정에서 5회, 같은 IP에서 20회 로그인에 실패하면 그 계정(또는 IP)을 5분 동안 막는다(시간 변경 2026-12-15). 모든 수치는 설정값이다. 제한에 걸리면 **맞는 비밀번호로도 `429 LOGIN_RATE_LIMITED`** 를 돌려준다.
  - **없는 아이디에도 똑같이 적용한다**: 존재하지 않는 아이디도 입력한 아이디 기준으로 실패를 세고, 같은 횟수에서 같은 `429`, 같은 `errorCode`·문구로 응답한다. 응답 형식·내용·상태 코드만으로 아이디 존재 여부를 알 수 없어야 한다(SEC-10).
  - **실패로 세는 것은 `401 INVALID_CREDENTIALS`뿐이다**(개발자 확정 2026-12-13). 빈 입력(`400`), CSRF(`403`), 승인 대기·이용 중지(`403`), 이미 막힌 요청(`429`)은 세지 않는다.
  - 클라이언트 IP는 cloudflared에서 온 요청일 때만 `CF-Connecting-IP`를 믿는다(SEC-02).
- **상태 코드와 `errorCode`**
  - `200 OK`: 로그인 성공 (세션 ID 재발급)
  - `400 VALIDATION_ERROR`: 빈 입력 등 요청 형식 오류
  - `401 INVALID_CREDENTIALS`: 아이디 없음 또는 비밀번호 불일치. UTF-8 72바이트를 넘는 비밀번호도 `400`이 아니라 이 응답으로 거절한다(개발자 확정 2026-12-13) (**모두 같은 코드·문구로 응답**, SEC-10)
  - `403 ACCOUNT_PENDING`: 아이디와 비밀번호가 모두 맞으나 승인 대기 상태 (PRD 2장)
  - `403 ACCOUNT_SUSPENDED`: 아이디와 비밀번호가 모두 맞으나 이용 중지 상태 (PRD 2장)
  - `403 CSRF_INVALID`: CSRF 토큰 누락·불일치 또는 `Origin` 검증 실패
  - `429 LOGIN_RATE_LIMITED`: 위 로그인 실패 제한 초과 (IP 또는 계정 기준)
  - `500 INTERNAL_SERVER_ERROR`
  - 검사는 CSRF(`403`) → 제한(`429`) → 입력 형식(`400`) → 자격 증명(`401`) → 계정 상태(`403`) 순이다.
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
- **오류 예시 (`401 Unauthorized` / `403 Forbidden` / `429 Too Many Requests`)**
```json
{
  "type": "about:blank",
  "title": "Unauthorized",
  "status": 401,
  "detail": "아이디 또는 비밀번호가 맞지 않습니다.",
  "errorCode": "INVALID_CREDENTIALS"
}
```
```json
{
  "type": "about:blank",
  "title": "Forbidden",
  "status": 403,
  "detail": "관리자 승인을 기다리는 계정입니다.",
  "errorCode": "ACCOUNT_PENDING"
}
```
```json
{
  "type": "about:blank",
  "title": "Too Many Requests",
  "status": 429,
  "detail": "로그인 시도가 너무 많습니다. 잠시 후 다시 시도해 주세요.",
  "errorCode": "LOGIN_RATE_LIMITED"
}
```

#### 4) 데모 로그인 — `POST /api/auth/demo`
- **목적**: 아이디·비밀번호 입력 없이 읽기 전용 데모 계정으로 로그인한다.
- **허용 역할**: 로그인 여부와 상관없이 호출할 수 있다(이미 로그인한 상태의 처리는 1.5절) (CSRF 토큰 필요)
- **근거**: PRD 1.2, 2장, FR-01
- **요청 본문**: 없음
- **상태 코드**: `200 OK`(세션 ID 재발급), `403 CSRF_INVALID`, `500 INTERNAL_SERVER_ERROR`. 비밀번호가 없으므로 로그인 실패 제한(`429`)은 적용하지 않는다.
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
- **오류 예시 (`403 Forbidden`)**
```json
{
  "type": "about:blank",
  "title": "Forbidden",
  "status": 403,
  "detail": "요청을 확인할 수 없습니다. 페이지를 새로 고친 뒤 다시 시도해 주세요.",
  "errorCode": "CSRF_INVALID"
}
```

#### 5) 로그아웃 — `POST /api/auth/logout`
- **목적**: 현재 세션을 무효화하고 세션 쿠키를 만료시킨다. Spring Security 기본 로그아웃의 리다이렉트 대신 아래 JSON으로 응답한다.
- **허용 역할**: 관리자, 회원, 데모 (CSRF 토큰 필요)
- **근거**: PRD FR-01, SEC-03
- **요청 본문**: 없음
- **상태 코드**: `200 OK`, `401 UNAUTHORIZED`(이미 세션이 없음), `403 CSRF_INVALID`, `500 INTERNAL_SERVER_ERROR`
- **성공 예시 (`200 OK`)**
```json
{
  "data": null
}
```
- **오류 예시 (`401 Unauthorized`)**
```json
{
  "type": "about:blank",
  "title": "Unauthorized",
  "status": 401,
  "detail": "로그인이 필요합니다.",
  "errorCode": "UNAUTHORIZED"
}
```

#### 6) 회원가입 신청 — `POST /api/auth/signup`
- **목적**: 새 회원 가입을 신청한다. 요청에 역할·상태 필드가 들어와도 무시하고 항상 `MEMBER` / `PENDING`으로 생성하며 바로 로그인시키지 않는다.
- **허용 역할**: 로그인 여부와 상관없이 호출할 수 있다(이미 로그인한 상태의 처리는 1.5절) (CSRF 토큰 필요)
- **근거**: PRD 2장, FR-14, SEC-01, SEC-10
- **요청 본문** (이메일·비밀번호 확인·역할·상태 필드는 받지 않음. 화면의 비밀번호 확인 칸은 서버로 보내지 않는다)

| 필드 | 형식 | 필수 | 제한 (개발자 확정 2026-12-13, PRD FR-14) |
|---|---|---|---|
| `name` | string | 예 | 앞뒤 공백을 제거한 뒤 1~50자 |
| `username` | string | 예 | 영문 소문자·숫자·`_`·`-`만, 4~32자. 이미 쓰는 아이디(관리자·데모 포함)는 거절 |
| `password` | string | 예 | 10자 이상, UTF-8 72바이트 이하(BCrypt는 72바이트까지만 쓰므로 잘라 쓰지 않고 거절, SEC-01). 영문·숫자·특수문자 조합을 강제하지 않는다. 앞뒤 공백을 자르지 않는다 |

- **가입 제한 (SEC-10, 개발자 확정 2026-12-13)**: 같은 IP에서 1시간에 5회, 승인 대기 회원이 20명이면 더 받지 않는다. 횟수에는 입력 오류(`400`)와 아이디 중복(`409`)으로 실패한 신청도 넣는다. CSRF 검사에서 막힌 요청은 세지 않는다. 모든 수치는 설정값이며 IP 판단은 로그인과 같다(SEC-02).
- **상태 코드와 `errorCode`**
  - `201 Created`: 신청 접수 완료 (승인 대기, 세션 미생성)
  - `400 VALIDATION_ERROR`: 입력 규칙 위반 (`fieldErrors` 포함)
  - `403 CSRF_INVALID`: CSRF 토큰 누락·불일치 또는 `Origin` 검증 실패
  - `409 USERNAME_ALREADY_EXISTS`: 이미 사용 중인 아이디 (`fieldErrors`에 `username` 포함)
  - `429 SIGNUP_TEMPORARILY_UNAVAILABLE`: IP 가입 횟수 제한 또는 승인 대기 인원 상한 초과 (SEC-10)
  - `500 INTERNAL_SERVER_ERROR`
  - 검사는 CSRF(`403`) → 가입 제한(`429`) → 입력 형식(`400`) → 아이디 중복(`409`) 순이다(개발자 확정 2026-12-13).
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
  "errorCode": "USERNAME_ALREADY_EXISTS",
  "fieldErrors": [
    {
      "field": "username",
      "message": "이미 사용 중인 아이디입니다. 다른 아이디를 입력해 주세요."
    }
  ]
}
```
- **오류 예시 (`429 Too Many Requests`)**
```json
{
  "type": "about:blank",
  "title": "Too Many Requests",
  "status": 429,
  "detail": "지금은 가입 신청을 받을 수 없습니다. 잠시 후 다시 시도해 주세요.",
  "errorCode": "SIGNUP_TEMPORARILY_UNAVAILABLE"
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
| `url` | string | 예 | `http`/`https`, 포트 80/443, userinfo 금지, 차단 대역 IP 직접 표기 거부, 정규화한 주소 최대 2,000자 |

- **응답 필드 (`data`)**: 목록 항목 요약과 같은 구조(`id`, `title`, `originalUrl`, `source`, `savedAt`, `isRead`, `extractStatus`, `summaryStatus`, `summaryType`, `tags`).
- **상태 코드와 `errorCode`**
  - `202 Accepted`: 새 글 저장 접수 및 추출 작업 생성 완료
  - `200 OK`: 이미 저장된 URL(사용자 + 정규화 URL, 미삭제) — 기존 글 상태 반환, 새 작업 미생성, 하루 한도 미차감
  - `400 INVALID_URL`: URL 형식 오류, 정규화한 주소 2,000자 초과(PRD 6.1), 또는 동기 SSRF 검사 실패 (**어떤 내부 주소·대역 때문에 막혔는지 상세 사유는 노출하지 않음**)
  - `400 VALIDATION_ERROR`: `url` 누락 등 요청 본문 형식 오류
  - `401 UNAUTHORIZED`
  - `403 DEMO_READ_ONLY`: 데모 계정의 변경 시도
  - `403 CSRF_INVALID`
  - `429 DAILY_SAVE_LIMIT_EXCEEDED`: 하루 저장 한도 초과 (`dailyLimit` 확장 필드 포함)
  - `500 INTERNAL_SERVER_ERROR`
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
  "errorCode": "INVALID_URL"
}
```
```json
{
  "type": "about:blank",
  "title": "Too Many Requests",
  "status": 429,
  "detail": "오늘 저장할 수 있는 개수를 모두 사용했습니다.",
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
| `q` | string | 아니오 | 제목·출처 부분 문자열 검색, 대소문자 무시, 최대 100자(앞뒤 공백을 지운 뒤 셈) (`%`·`_` 서버 이스케이프). 빈 문자열이나 공백뿐이면 없는 것으로 보고 검색하지 않는다 |
| `readStatus` | string | 아니오 | `ALL`(기본) / `UNREAD` / `READ` |
| `tag` | string | 아니오 | 단일 AI 태그 일치(대소문자 구분 안 함), 최대 30자(PRD 6.3). 넘으면 `400 VALIDATION_ERROR`. 빈 문자열이나 공백뿐이면 없는 것으로 보고 거르지 않는다 |
| `page` | number | 아니오 | 0 이상 정수, 기본 `0` |
| `size` | number | 아니오 | 1~50 정수, 기본 `20` |

- **응답 필드 (`data`)**
  - `items`: 글 요약 배열 (`id`, `title`(nullable — 수집 전·실패 시 `null`), `originalUrl`, `source`, `savedAt`, `isRead`, `extractStatus`, `summaryStatus`, `summaryType`, `tags`(AI 요약 완료 글만 최대 5개, 30자를 넘는 키워드는 저장하지 않으므로 0개일 수 있다. 나머지는 `[]`))
  - `page`, `size`, `totalElements`(검색·필터를 적용한 글 수), `unfilteredTotalElements`(검색·필터를 적용하지 않은 내 전체 글 수. 화면이 "조건에 맞는 글 X개 / 전체 Y개"를 표시한다), `totalPages`, `hasNext`, `hasPrevious`
- **상태 코드**: `200 OK`, `400 VALIDATION_ERROR`(`q` 100자 초과·NUL 문자, `tag` 30자 초과, `size` 범위 밖, `page < 0`, 잘못된 `readStatus`), `401 UNAUTHORIZED`, `500 INTERNAL_SERVER_ERROR`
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
- **오류 예시 (`400 Bad Request`)**
```json
{
  "type": "about:blank",
  "title": "Bad Request",
  "status": 400,
  "detail": "입력값이 올바르지 않습니다.",
  "errorCode": "VALIDATION_ERROR",
  "fieldErrors": [
    {
      "field": "q",
      "message": "검색어는 100자 이하로 입력해 주세요."
    }
  ]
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
| `summaryLines` | string[] | 아니오 | AI 요약 3~5문장(일반 텍스트). `summaryType`이 `AI`가 아니면 빈 배열 `[]` |
| `fallbackSummary` | string | 예 | 대체 요약(일반 텍스트, 메타 설명 또는 본문 발췌). 없으면 `null`이고 안내 문구는 화면이 정한다 |
| `tags` | string[] | 아니오 | AI 요약 완료 글의 키워드 전체(최대 5개, 30자를 넘는 키워드는 제외되므로 0개일 수 있음), 그 외 빈 배열 `[]` |
| `contentHtml` | string | 예 | Jsoup Safelist로 정제된 본문 HTML (이미지 없음, 수집 전·실패 시 `null`) |
| `contentTruncated` | boolean | 아니오 | 정제 본문이 200,000자 상한을 넘어 잘렸는지 여부 (PRD 6.2) |
| `contentSource` | string | 예 | `AUTO`(자동 수집) / `MANUAL`(직접 넣은 본문, PRD FR-18). 본문이 없으면 `null` (2026-12-17 추가) |

- **상태 코드**: `200 OK`, `400 VALIDATION_ERROR`(숫자가 아닌 `articleId`), `401 UNAUTHORIZED`, `404 ARTICLE_NOT_FOUND`(없는 글, 삭제된 글, **다른 사용자의 글** 모두 동일), `500 INTERNAL_SERVER_ERROR`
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
    "contentSource": "AUTO",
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
  "errorCode": "ARTICLE_NOT_FOUND"
}
```

#### 10) 읽음 상태 변경 — `PATCH /api/articles/{articleId}/read`
- **목적**: 글의 읽음/안 읽음 상태를 직접 바꾼다.
- **허용 역할**: 관리자, 회원 (데모 `403 DEMO_READ_ONLY`, CSRF 토큰 필요)
- **근거**: PRD FR-12, SEC-05, SEC-07
- **요청 본문**: `{ "isRead": true }` (`boolean`, 필수)
- **상태 코드**: `200 OK`, `400 VALIDATION_ERROR`(`isRead` 누락·형식 오류, 숫자가 아닌 `articleId`), `401 UNAUTHORIZED`, `403 DEMO_READ_ONLY`, `403 CSRF_INVALID`, `404 ARTICLE_NOT_FOUND`, `500 INTERNAL_SERVER_ERROR`
- **성공 예시 (`200 OK`)**
```json
{
  "data": {
    "id": 15,
    "isRead": true
  }
}
```
- **오류 예시 (`403 Forbidden`)**
```json
{
  "type": "about:blank",
  "title": "Forbidden",
  "status": 403,
  "detail": "데모 계정은 읽기 전용이므로 저장·읽음 변경·삭제는 할 수 없습니다.",
  "errorCode": "DEMO_READ_ONLY"
}
```

#### 11) 글 삭제 — `DELETE /api/articles/{articleId}`
- **목적**: 글을 소프트 삭제하고 대기 중인 추출·요약 작업을 취소한다(실행 중 작업은 결과 반영 시 fencing에서 버림).
- **허용 역할**: 관리자, 회원 (데모 `403 DEMO_READ_ONLY`, CSRF 토큰 필요)
- **근거**: PRD FR-09, 4.4, SEC-05, SEC-07
- **상태 코드**: `200 OK`, `400 VALIDATION_ERROR`(숫자가 아닌 `articleId`), `401 UNAUTHORIZED`, `403 DEMO_READ_ONLY`, `403 CSRF_INVALID`, `404 ARTICLE_NOT_FOUND`(이미 삭제한 글 포함), `500 INTERNAL_SERVER_ERROR`
- **성공 예시 (`200 OK`)**
```json
{
  "data": null
}
```
- **오류 예시 (`404 Not Found`)**
```json
{
  "type": "about:blank",
  "title": "Not Found",
  "status": 404,
  "detail": "글을 찾을 수 없습니다.",
  "errorCode": "ARTICLE_NOT_FOUND"
}
```

#### 22) 본문 직접 넣기 — `PUT /api/articles/{articleId}/content`
- **목적**: 본문 수집에 실패했거나 수집한 본문이 원문과 다른 글에, 원문에서 복사한 본문(서식 HTML이 있으면 함께, 없으면 일반 텍스트)을 넣는다. 번호는 기존 번호를 바꾸지 않으려고 마지막 다음 번호를 썼다(2026-12-17 추가).
- **허용 역할**: 관리자, 회원 (데모 `403 DEMO_READ_ONLY`, CSRF 토큰 필요)
- **근거**: PRD FR-18, 4.1(5), 6.2, SEC-05, SEC-07
- **요청 본문**

| 필드 | 형식 | 필수 | 설명 |
|---|---|---|---|
| `text` | string | 예 | 붙여넣은 본문의 일반 텍스트. 앞뒤 공백을 지운 뒤 비어 있으면 400, 1,000,000자를 넘으면 400 |
| `html` | string | 아니오 | 붙여넣을 때 클립보드에 함께 온 서식(HTML). 없거나 빈 문자열이면 `text`만 쓴다. 1,000,000자를 넘으면 400(화면은 넘으면 보내지 않는다) |
| `title` | string | 아니오 | 바꿀 제목(일반 텍스트, 최대 500자). 없거나 공백뿐이면 지금 제목을 유지한다 |

- **본문 만들기** (PRD FR-18, 2026-12-17 Gemini 검토 반영):
  1. `html`이 있으면 신뢰할 수 없는 입력으로 보고 정제 전에 다듬는다: `<base>`를 지우고 링크 기준 주소는 글의 원래 URL로 고정한다. `<div>`는 `<p>`로 바꾼다(허용 태그가 아니라 그대로 두면 문단이 한 줄로 붙는다). Google Docs가 전체를 감싸는 `<b id="docs-internal-guid-…">`는 벗긴다(그대로 두면 글 전체가 굵게 저장된다). 본문 고르기(Readability)는 돌리지 않는다.
  2. 다듬은 `html`을 자동 수집과 같은 Safelist(`ContentSanitizer`)로 정제한다. 남는 글자가 없으면 `text`로 넘어간다.
  3. `html`이 없거나 2번에서 비면 `text`를 쓴다: 빈 줄로 문단을 나누고, 문단 안 줄바꿈은 `<br>`, 글자는 HTML로 해석하지 않고 텍스트로 넣어(`<`, `>`는 글자로 보임) `<p>`로 감싼 뒤 같은 Safelist로 정제한다.
  4. 정제 후 200,000자를 넘으면 잘라 저장하고 `contentTruncated`를 `true`로 한다(PRD 6.2).
  - 깊은 중첩: jsoup 1.24.1은 파서 기본 깊이 상한(512)이 있다. 요청 본문 크기 상한은 한글 1,000,000자 두 칸을 담도록 8MB로 둔다.
- **처리**:
  - 수집 실패 글(`FAILED`/`NOT_AVAILABLE`): 하루 저장 한도를 쓰지 않는다.
  - 이미 본문이 있는 글(`COMPLETED`): 하루 저장 한도를 1개 쓴다. 한도를 넘으면 `429 DAILY_SAVE_LIMIT_EXCEEDED`이고 본문은 바뀌지 않는다.
  - 공통: 글 행을 먼저 잠그고(`FOR UPDATE`) 상태를 판정한 뒤, 하루 한도 차감(본문이 있는 글만), 본문 저장, 대체 요약을 본문 발췌로 다시 만들기, 글 상태를 `COMPLETED`/`PENDING`으로 바꾸기, AI 요약 작업 만들기를 한 트랜잭션으로 한다. 다른 오류로 실패하면 한도 차감도 되돌린다. 이전 AI 요약과 태그는 지운다.
  - 요약 작업: 같은 글에 살아 있는 `SUMMARIZE` 작업(`PENDING`, 재시도 대기 포함)이 있으면 새로 만들지 않고 그대로 둔다. 요약은 실행할 때 본문을 읽으므로 새 본문으로 요약된다. 작업 가져오기는 작업과 글을 함께 잠그되 잠긴 글은 건너뛰므로(`FOR UPDATE OF j, a SKIP LOCKED`) 글을 먼저 잠근 본문 넣기와 서로 기다리지 않는다. 가져가면 같은 트랜잭션에서 요약 상태가 `PROCESSING`이 되어 그 뒤의 본문 넣기는 409로 막힌다. 살아 있는 작업이 없을 때(수집 실패 글, 요약 완료·실패 글)만 새로 만든다(PRD 4.1(5), 4.3 중복 작업 방지).
- **응답**: `200 OK`, `data`는 글 읽기(9번)와 같은 모양이다.
- **상태 코드**: `200 OK`, `400 VALIDATION_ERROR`(`text` 누락·공백뿐·1,000,000자 초과, `html` 1,000,000자 초과, `title` 500자 초과, 숫자가 아닌 `articleId`), `401 UNAUTHORIZED`, `403 DEMO_READ_ONLY`, `403 CSRF_INVALID`, `404 ARTICLE_NOT_FOUND`, `409 ARTICLE_CONTENT_LOCKED`(수집 대기·수집 중, AI가 요약하는 중 `summaryStatus=PROCESSING`. 요약 대기 `PENDING`은 허용), `429 DAILY_SAVE_LIMIT_EXCEEDED`(이미 본문이 있는 글, `dailyLimit` 포함), `500 INTERNAL_SERVER_ERROR`
- **성공 예시 (`200 OK`, 일부 필드 생략)**
```json
{
  "data": {
    "id": 15,
    "extractStatus": "COMPLETED",
    "summaryStatus": "PENDING",
    "summaryType": "EXCERPT",
    "contentSource": "MANUAL",
    "fallbackSummary": "작업 큐에서 여러 워커가 동시에 대기 작업을 가져갈 때...",
    "contentHtml": "<p>작업 큐에서 여러 워커가 동시에 대기 작업을 가져갈 때...</p>",
    "contentTruncated": false
  }
}
```
- **오류 예시 (`409 Conflict`)**
```json
{
  "type": "about:blank",
  "title": "Conflict",
  "status": 409,
  "detail": "해당 글은 수집 또는 AI 작업 중에 있어 수정이 불가능합니다.",
  "errorCode": "ARTICLE_CONTENT_LOCKED"
}
```

---

### 3.3 회원 관리 (공개 포트, 관리자 전용, `/api/admin/members/**`)

모든 엔드포인트는 공개 포트에 두되 서버에서 `ADMIN` 역할만 허용한다(회원·데모 호출 시 `403 ADMIN_REQUIRED`, SEC-09. 데모에게도 `DEMO_READ_ONLY`가 아니라 `ADMIN_REQUIRED`다). 관리자와 데모 계정은 변경 대상이 아니며(`400 MEMBER_NOT_MANAGEABLE`) 목록에도 나오지 않는다(PRD FR-15, 개발자 확정 2026-12-13). 응답에 회원의 글 정보나 비밀번호 해시는 절대 포함하지 않는다(FR-15). 모든 변경 요청은 CSRF 토큰과 `Origin` 검사를 거친다(`403 CSRF_INVALID`).

#### 12) 회원 목록 조회 — `GET /api/admin/members`
- **목적**: 승인 대기 신청 목록과 기존 회원 목록을 조회한다.
- **허용 역할**: 관리자 (`ADMIN`)
- **근거**: PRD 2장, FR-15, SEC-09
- **응답 필드 (`data`)**
  - `pendingMembers`: 승인 대기 회원 배열 (최신 신청순)
  - `members`: 승인됨·이용 중지 회원 배열 (최신 신청순). **관리자·데모 계정은 포함하지 않는다**(개발자 확정 2026-12-13)
  - 각 항목 필드: `id`(number), `name`(string), `username`(string), `status`(`PENDING`/`APPROVED`/`SUSPENDED`), `appliedAt`(ISO-8601). PRD FR-15가 정한 값만 담는다
- **상태 코드**: `200 OK`, `401 UNAUTHORIZED`, `403 ADMIN_REQUIRED`, `500 INTERNAL_SERVER_ERROR`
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
  "errorCode": "ADMIN_REQUIRED"
}
```

#### 13) 가입 승인 — `POST /api/admin/members/{memberId}/approve`
- **목적**: `PENDING` 상태의 가입 신청을 `APPROVED`로 바꾼다.
- **허용 역할**: 관리자 (CSRF 토큰 필요)
- **근거**: PRD 2장, FR-15, SEC-09
- **상태 코드**: `200 OK`, `400 VALIDATION_ERROR`(숫자가 아닌 `memberId`), `400 MEMBER_NOT_MANAGEABLE`, `401 UNAUTHORIZED`, `403 ADMIN_REQUIRED`, `403 CSRF_INVALID`, `404 MEMBER_NOT_FOUND`, `409 INVALID_MEMBER_STATUS`(이미 승인되었거나 대기가 아닌 경우), `500 INTERNAL_SERVER_ERROR`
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
- **오류 예시 (`409 Conflict`)**
```json
{
  "type": "about:blank",
  "title": "Conflict",
  "status": 409,
  "detail": "현재 계정 상태에서는 처리할 수 없습니다.",
  "errorCode": "INVALID_MEMBER_STATUS"
}
```

#### 14) 가입 거절 — `POST /api/admin/members/{memberId}/reject`
- **목적**: `PENDING` 상태의 가입 신청을 거절하고 신청 정보를 DB에서 삭제한다. (`PENDING` 상태만 가능)
- **허용 역할**: 관리자 (CSRF 토큰 필요)
- **근거**: PRD 2장, FR-15, 6.4, SEC-09
- **상태 코드**: `200 OK`, `400 VALIDATION_ERROR`(숫자가 아닌 `memberId`), `400 MEMBER_NOT_MANAGEABLE`, `401 UNAUTHORIZED`, `403 ADMIN_REQUIRED`, `403 CSRF_INVALID`, `404 MEMBER_NOT_FOUND`(이미 거절해 지워진 신청 포함), `409 INVALID_MEMBER_STATUS`, `500 INTERNAL_SERVER_ERROR`
- **성공 예시 (`200 OK`)**
```json
{
  "data": null
}
```
- **오류 예시 (`404 Not Found`)**
```json
{
  "type": "about:blank",
  "title": "Not Found",
  "status": 404,
  "detail": "회원을 찾을 수 없습니다.",
  "errorCode": "MEMBER_NOT_FOUND"
}
```

#### 15) 이용 중지 — `POST /api/admin/members/{memberId}/suspend`
- **목적**: `APPROVED` 상태의 회원을 `SUSPENDED`로 바꾸고, 해당 회원의 활성 세션을 즉시 무효화한다(그 회원의 다음 요청은 `401 UNAUTHORIZED`). 저장한 글은 지우지 않는다. 그 회원의 대기(`PENDING`) 작업은 취소하지 않고 멈춰 두며, 중지할 때 이미 실행 중이던 작업은 끝까지 처리하고 결과를 반영한다(PRD 4.3).
- **허용 역할**: 관리자 (CSRF 토큰 필요)
- **근거**: PRD 2장, 4.3, FR-15, SEC-09
- **상태 코드**: `200 OK`, `400 VALIDATION_ERROR`(숫자가 아닌 `memberId`), `400 MEMBER_NOT_MANAGEABLE`, `401 UNAUTHORIZED`, `403 ADMIN_REQUIRED`, `403 CSRF_INVALID`, `404 MEMBER_NOT_FOUND`, `409 INVALID_MEMBER_STATUS`, `500 INTERNAL_SERVER_ERROR`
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
- **오류 예시 (`400 Bad Request`)**
```json
{
  "type": "about:blank",
  "title": "Bad Request",
  "status": 400,
  "detail": "관리할 수 없는 계정입니다.",
  "errorCode": "MEMBER_NOT_MANAGEABLE"
}
```

#### 16) 다시 허용 — `POST /api/admin/members/{memberId}/restore`
- **목적**: `SUSPENDED` 상태의 회원을 `APPROVED`로 되돌려 다시 로그인할 수 있게 한다. 멈춰 있던 대기 작업은 이어서 처리된다(PRD 4.3).
- **허용 역할**: 관리자 (CSRF 토큰 필요)
- **근거**: PRD 2장, 4.3, FR-15, SEC-09
- **상태 코드**: `200 OK`, `400 VALIDATION_ERROR`(숫자가 아닌 `memberId`), `400 MEMBER_NOT_MANAGEABLE`, `401 UNAUTHORIZED`, `403 ADMIN_REQUIRED`, `403 CSRF_INVALID`, `404 MEMBER_NOT_FOUND`, `409 INVALID_MEMBER_STATUS`, `500 INTERNAL_SERVER_ERROR`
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
- **오류 예시 (`400 Bad Request`)**
```json
{
  "type": "about:blank",
  "title": "Bad Request",
  "status": 400,
  "detail": "입력값이 올바르지 않습니다.",
  "errorCode": "VALIDATION_ERROR",
  "fieldErrors": [
    {
      "field": "memberId",
      "message": "회원 번호가 올바르지 않습니다."
    }
  ]
}
```

---

## 4. 관리 포트 API (Tailscale 전용, 화면 없음)

별도 관리 포트에서만 열리며 호스트 포트에 매핑하지 않고 Docker 내부 네트워크의 Tailscale 컨테이너를 통해 `tailscale serve`로 tailnet 안에서만 접근한다(SEC-06). 공개 포트의 회원 관리 API(`/api/admin/members/**`)와 완전히 분리된다. 백업 로그는 관리 API로 노출하지 않는다(PRD 7.3). 공개 포트로 `/internal/**`을 호출하면 응답하지 않는다(`404`, 1.1).

**관리 포트도 관리자 로그인이 필요하다**(SEC-06, 개발자 확정 2026-12-13). 공개 주소의 로그인은 이어지지 않으므로 아래 4.1의 로그인 경로로 따로 로그인한다. 회원·데모 계정은 이 포트에서 로그인할 수 없다. 응답·오류 형식, CSRF 규칙, 날짜 형식은 공개 포트와 같다.

### 4.1 관리 포트 로그인 (`/internal/auth/**`)

#### 17) 관리 포트 CSRF 토큰 발급 — `GET /internal/auth/csrf`
- **목적**: 관리 포트용 `XSRF-TOKEN` 쿠키를 발급한다(공개 포트의 1번과 같은 방식, 2장).
- **허용 역할**: 로그인 전, 관리자
- **근거**: PRD SEC-04, SEC-06
- **상태 코드**: `200 OK`, `500 INTERNAL_SERVER_ERROR`
- **성공 예시 (`200 OK`)**
```json
{
  "data": null
}
```
- **오류 예시 (`500 Internal Server Error`)**
```json
{
  "type": "about:blank",
  "title": "Internal Server Error",
  "status": 500,
  "detail": "일시적인 오류가 발생했습니다. 잠시 후 다시 시도해 주세요.",
  "errorCode": "INTERNAL_SERVER_ERROR"
}
```

#### 18) 관리 포트 로그인 — `POST /internal/auth/login`
- **목적**: 관리자 계정으로 관리 포트 세션을 만든다.
- **허용 역할**: 로그인 여부와 상관없이 호출할 수 있다(관리 포트에서 이미 로그인한 상태의 처리도 공개 포트와 같다, 1.5절) (CSRF 토큰 필요)
- **근거**: PRD SEC-02, SEC-06, SEC-10
- **요청 본문**: 3번(공개 포트 로그인)과 같다(`username`, `password`).
- **응답 필드 (`data`)**: `id`, `username`, `name`, `role`(항상 `ADMIN`). `dailySaveLimit`는 없다.
- **규칙**
  - 관리자 계정만 성공한다. 회원·데모 계정이나 없는 아이디는 구분하지 않고 `401 INVALID_CREDENTIALS`로 응답한다(SEC-10, 9장 #5).
  - 로그인 실패 제한(SEC-02)은 3번과 같은 규칙·설정값을 적용한다. 클라이언트 IP는 연결 주소를 쓰고 `CF-Connecting-IP`는 믿지 않는다(이 포트는 cloudflared 경로가 아니다).
- **상태 코드와 `errorCode`**: `200 OK`, `400 VALIDATION_ERROR`, `401 INVALID_CREDENTIALS`, `403 CSRF_INVALID`, `429 LOGIN_RATE_LIMITED`, `500 INTERNAL_SERVER_ERROR`
- **성공 예시 (`200 OK`)**
```json
{
  "data": {
    "id": 1,
    "username": "owner",
    "name": "관리자",
    "role": "ADMIN"
  }
}
```
- **오류 예시 (`401 Unauthorized`)**
```json
{
  "type": "about:blank",
  "title": "Unauthorized",
  "status": 401,
  "detail": "아이디 또는 비밀번호가 맞지 않습니다.",
  "errorCode": "INVALID_CREDENTIALS"
}
```

#### 19) 관리 포트 로그아웃 — `POST /internal/auth/logout`
- **목적**: 관리 포트 세션을 무효화한다.
- **허용 역할**: 관리자 (CSRF 토큰 필요)
- **근거**: PRD SEC-03, SEC-06
- **상태 코드**: `200 OK`, `401 UNAUTHORIZED`, `403 CSRF_INVALID`, `500 INTERNAL_SERVER_ERROR`
- **성공 예시 (`200 OK`)**
```json
{
  "data": null
}
```
- **오류 예시 (`403 Forbidden`)**
```json
{
  "type": "about:blank",
  "title": "Forbidden",
  "status": 403,
  "detail": "요청을 확인할 수 없습니다. 페이지를 새로 고친 뒤 다시 시도해 주세요.",
  "errorCode": "CSRF_INVALID"
}
```
로그아웃 뒤에는 18번 로그인 때와 같이 `GET /internal/auth/csrf`로 토큰을 다시 받는다(2장).

### 4.2 관측과 수동 실행

#### 20) 작업 큐 상태 조회 — `GET /internal/jobs/status`
- **목적**: 작업 큐의 유형·상태별 개수, 이용 중지 회원 때문에 멈춘 작업 수, 실패 유형별 개수, AI 요약 회로 차단 상태를 관측한다.
- **허용 역할**: 관리 포트에서 만든 관리자(`ADMIN`) 세션. 회원·데모는 이 포트에서 로그인할 수 없고, 미로그인이거나 공개 포트에서 만든 세션이면 `401 UNAUTHORIZED` (로그인 방법은 4.1)
- **근거**: PRD 4.3, 4.5, 4.6, 7.3, SEC-06
- **응답 필드 (`data`)**

| 필드 | 형식 | 설명 |
|---|---|---|
| `countsByTypeAndStatus` | object | 작업 유형(`EXTRACT`, `SUMMARIZE`)별 작업 상태(`PENDING`, `PROCESSING`, `COMPLETED`, `FAILED`, `CANCELLED`) 개수. **`PENDING`에는 이용 중지 회원의 작업을 포함하지 않는다**(PRD 7.3: 대기와 따로 센다) |
| `pausedBySuspensionCounts` | object | 이용 중지된 회원의 `PENDING` 작업 수를 작업 유형(`EXTRACT`, `SUMMARIZE`)별로 센 값. 다시 허용하면 `PENDING`으로 다시 세어진다(PRD 4.3). 값이 없는 유형도 `0`으로 내린다 |
| `failedCountsByErrorType` | object | `FAILED`로 끝난 작업의 오류 유형별 개수. 5.2의 14종을 모두 담고 없는 유형도 `0`으로 내린다 |
| `circuitBreaker` | object | `open`(boolean), `openUntil`(ISO-8601, 열려 있지 않으면 `null`) |

- **상태 코드**: `200 OK`, `401 UNAUTHORIZED`, `500 INTERNAL_SERVER_ERROR`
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
    "pausedBySuspensionCounts": {
      "EXTRACT": 0,
      "SUMMARIZE": 2
    },
    "failedCountsByErrorType": {
      "INVALID_URL": 0,
      "SSRF_BLOCKED": 1,
      "UNSUPPORTED_CONTENT_TYPE": 0,
      "RESPONSE_TOO_LARGE": 0,
      "HTTP_4XX": 0,
      "HTTP_429": 0,
      "HTTP_5XX": 0,
      "HTTP_408": 0,
      "NETWORK_ERROR": 0,
      "PARSE_FAILED": 0,
      "EMPTY_CONTENT": 1,
      "MODEL_TIMEOUT": 1,
      "MODEL_ERROR": 0,
      "MODEL_INVALID_OUTPUT": 0
    },
    "circuitBreaker": {
      "open": false,
      "openUntil": null
    }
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
  "errorCode": "UNAUTHORIZED"
}
```

#### 21) 수동 AI 요약 실행 — `POST /internal/articles/{articleId}/summarize`
- **목적**: 일괄 처리 시간대(01:00~07:00)와 무관하게 특정 글의 AI 요약을 수동(`MANUAL`)으로 실행 예약한다.
- **허용 역할**: 관리 포트에서 만든 관리자(`ADMIN`) 세션 (CSRF 토큰 필요). 미로그인이거나 공개 포트에서 만든 세션이면 `401 UNAUTHORIZED` (로그인 방법은 4.1)
- **근거**: PRD 4.3("수동 실행", "이용 중지된 회원의 작업"), FR-05, SEC-06
- **처리 규칙 (PRD 4.3)**:
  - 이미 `PENDING`인 `SUMMARIZE` 작업이 있으면 새로 만들지 않고 `run_mode = MANUAL`, `next_retry_at = now`로 갱신 (`202 Accepted`)
  - 이미 `PROCESSING` 중이면 아무것도 하지 않고 현재 상태 반환 (`200 OK`)
  - 활성 작업이 없으면(`FAILED` 재실행, 이미 요약이 끝난 글의 재요약 등) 새 `MANUAL` 작업 생성 (`202 Accepted`)
  - 본문 수집이 끝나지 않았거나 수집 실패한 글이면 `409 ARTICLE_NOT_SUMMARIZABLE`, 글 없음·삭제됨이면 `404 ARTICLE_NOT_FOUND`
  - **글 주인이 이용 중지된 회원이면**: 위 규칙대로 작업을 `MANUAL`로 만들거나 갱신하되 이용 중지 회원의 작업은 `MANUAL`도 가져가지 않으므로, `202 Accepted`와 함께 `paused: true`를 돌려준다. 작업은 취소되지 않고 `PENDING`으로 남아 다시 허용하면 이어서 처리된다(PRD 4.3. 9장 #4).
- **응답 필드 (`data`)**: `articleId`(number), `jobId`(number), `status`(작업 상태), `runMode`(`AUTO`/`MANUAL`), `paused`(boolean, 글 주인의 이용 중지로 작업이 멈춰 있으면 `true`, 그 밖에는 `false`)
- **상태 코드**: `200 OK`, `202 Accepted`, `400 VALIDATION_ERROR`(숫자가 아닌 `articleId`), `401 UNAUTHORIZED`, `403 CSRF_INVALID`, `404 ARTICLE_NOT_FOUND`, `409 ARTICLE_NOT_SUMMARIZABLE`, `500 INTERNAL_SERVER_ERROR`
- **성공 예시 (`202 Accepted`)**
```json
{
  "data": {
    "articleId": 15,
    "jobId": 108,
    "status": "PENDING",
    "runMode": "MANUAL",
    "paused": false
  }
}
```
- **성공 예시 — 글 주인이 이용 중지된 회원 (`202 Accepted`)**
```json
{
  "data": {
    "articleId": 27,
    "jobId": 112,
    "status": "PENDING",
    "runMode": "MANUAL",
    "paused": true
  }
}
```
- **성공 예시 — 이미 실행 중 (`200 OK`)**
```json
{
  "data": {
    "articleId": 15,
    "jobId": 108,
    "status": "PROCESSING",
    "runMode": "AUTO",
    "paused": false
  }
}
```
- **오류 예시 (`409 Conflict`)**
```json
{
  "type": "about:blank",
  "title": "Conflict",
  "status": 409,
  "detail": "본문 수집이 끝나지 않았거나 실패한 글은 요약할 수 없습니다.",
  "errorCode": "ARTICLE_NOT_SUMMARIZABLE"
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
| 작업 유형 (관리 포트) | `EXTRACT`, `SUMMARIZE` | 본문 수집 / AI 요약 (PRD 4.1) |
| 작업 상태 (관리 포트) | `PENDING`, `PROCESSING`, `COMPLETED`, `FAILED`, `CANCELLED` | PRD 4.3 |
| `runMode` (관리 포트) | `AUTO`, `MANUAL` | 일괄 처리 시간대 실행 / 수동 실행 (PRD 4.3) |

### 5.2 실패 유형(`errorType`, PRD 4.6)의 노출 범위

- **관리 포트 (`GET /internal/jobs/status`)**: PRD 4.6의 오류 유형 가운데 `FAILED`로 끝나는 14종의 집계 노출 (`INVALID_URL`, `SSRF_BLOCKED`, `UNSUPPORTED_CONTENT_TYPE`, `RESPONSE_TOO_LARGE`, `HTTP_4XX`, `HTTP_429`, `HTTP_5XX`, `HTTP_408`, `NETWORK_ERROR`, `PARSE_FAILED`, `EMPTY_CONTENT`, `MODEL_TIMEOUT`, `MODEL_ERROR`, `MODEL_INVALID_OUTPUT`). `CANCELLED_BY_DELETE`는 실패가 아니라 `CANCELLED`로 끝나므로 이 집계에 넣지 않고 `countsByTypeAndStatus`의 `CANCELLED`로 센다.
- **공개 포트 (목록·읽기 API)**: 내부망 구성이나 차단 세부 원인이 드러나지 않도록 `errorType` 원본을 노출하지 않고 `extractStatus: "FAILED"` / `summaryStatus: "FAILED"` 상태만 전달한다.

---

## 6. `errorCode` 전체 목록

| `errorCode` | HTTP | 의미 | 주요 발생 위치 |
|---|---|---|---|
| `VALIDATION_ERROR` | 400 | 요청 필드·쿼리·경로 값의 형식·길이·범위 오류 (`fieldErrors` 포함 가능) | 입력을 받는 모든 엔드포인트 |
| `INVALID_REQUEST` | 400, 그 밖의 4xx | 깨진 JSON, 지원하지 않는 요청·응답 형식 등 다른 코드에 해당하지 않는 잘못된 요청. HTTP 상태는 `415`, `406`처럼 원래 값을 유지한다 | 공통 |
| `INVALID_URL` | 400 | URL 형식 오류, 정규화한 주소 2,000자 초과, 또는 동기 SSRF 검사 실패 (내부 주소 사유 비노출) | `POST /api/articles` |
| `MEMBER_NOT_MANAGEABLE` | 400 | 관리자 또는 데모 계정을 회원 관리 대상으로 변경 시도 | `/api/admin/members/**` |
| `UNAUTHORIZED` | 401 | 미로그인, 세션 만료, 또는 이용 중지로 세션 무효화됨 | 로그인이 필요한 모든 API (공개·관리 포트) |
| `INVALID_CREDENTIALS` | 401 | 아이디 없음 또는 비밀번호 불일치 (구분하지 않음). 관리 포트 로그인에서는 관리자가 아닌 계정도 같은 응답 | `POST /api/auth/login`, `POST /internal/auth/login` |
| `ACCOUNT_PENDING` | 403 | 아이디·비밀번호 일치, 승인 대기 상태 | `POST /api/auth/login` |
| `ACCOUNT_SUSPENDED` | 403 | 아이디·비밀번호 일치, 이용 중지 상태 | `POST /api/auth/login` |
| `DEMO_READ_ONLY` | 403 | 데모 계정의 변경 API 호출 | 글 저장, 읽음 변경, 삭제, 본문 직접 넣기 |
| `ADMIN_REQUIRED` | 403 | 관리자 외 역할의 회원 관리 API 호출 (데모 포함). 관리 포트는 공개 포트 세션을 `401`로 거절하므로 이 코드를 쓰지 않는다 | `/api/admin/members/**` |
| `CSRF_INVALID` | 403 | CSRF 토큰 누락·불일치 또는 `Origin` 검증 실패 (로그인 전의 변경 요청 포함) | 모든 변경 API (로그인, 가입, 로그아웃, 관리 포트 포함) |
| `NOT_FOUND` | 404 | 없는 API 주소 | 공통 |
| `ARTICLE_NOT_FOUND` | 404 | 존재하지 않는 글, 삭제된 글, 또는 다른 사용자의 글 (SEC-07) | 글 읽기, 읽음 변경, 삭제, 본문 직접 넣기, 수동 요약 |
| `MEMBER_NOT_FOUND` | 404 | 존재하지 않는 회원 ID (거절해 지워진 신청 포함) | `/api/admin/members/**` |
| `METHOD_NOT_ALLOWED` | 405 | 주소는 맞지만 지원하지 않는 요청 방식(GET, POST 등) | 공통 |
| `USERNAME_ALREADY_EXISTS` | 409 | 이미 사용 중인 아이디(관리자·데모 포함)로 회원가입 신청 | `POST /api/auth/signup` |
| `INVALID_MEMBER_STATUS` | 409 | 현재 계정 상태에서 허용되지 않는 전이 시도(예: 승인된 계정 거절) | `/api/admin/members/**` |
| `ARTICLE_NOT_SUMMARIZABLE` | 409 | 본문 수집이 완료되지 않았거나 실패한 글의 수동 요약 시도 | `POST /internal/articles/{id}/summarize` |
| `ARTICLE_CONTENT_LOCKED` | 409 | 수집 대기·수집 중이거나 AI가 요약하는 중인 글에 본문 직접 넣기 시도 | `PUT /api/articles/{id}/content` |
| `LOGIN_RATE_LIMITED` | 429 | IP 또는 계정 기준 로그인 실패 제한 초과 (없는 아이디에도 같은 응답) | `POST /api/auth/login`, `POST /internal/auth/login` |
| `SIGNUP_TEMPORARILY_UNAVAILABLE` | 429 | IP 가입 횟수 제한 또는 승인 대기 인원 상한 초과 | `POST /api/auth/signup` |
| `DAILY_SAVE_LIMIT_EXCEEDED` | 429 | 사용자별 하루 저장 한도 초과 (`dailyLimit` 포함) | `POST /api/articles`, `PUT /api/articles/{id}/content`(본문이 있는 글) |
| `INTERNAL_SERVER_ERROR` | 500, 그 밖의 5xx | 예상하지 못한 서버 내부 오류. `503`처럼 다른 5xx는 원래 상태를 유지한다 | 공통 |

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
| 로그인·회원가입 | 이미 로그인한 상태로 들어오면 목록으로 이동 | `GET /api/auth/me` | `200`이면 이동, `401`이면 화면 표시 |
| 회원가입 | 가입 신청 (이름·아이디·비밀번호) | `POST /api/auth/signup` | 요청 `name`, `username`, `password` / 성공 `201` / 오류 `VALIDATION_ERROR`(`fieldErrors`), `USERNAME_ALREADY_EXISTS`, `SIGNUP_TEMPORARILY_UNAVAILABLE` |
| 목록 | 제목·출처 검색, 읽음 필터, 태그 필터, 최신순, 페이지 나눔 | `GET /api/articles` | 쿼리 `q`, `readStatus`, `tag`, `page`, `size` / 응답 `items[]`, `page`, `size`, `totalElements`, `unfilteredTotalElements`, `totalPages`, `hasNext`, `hasPrevious` |
| 목록 | 항목 표시 값(제목·출처·저장일·상태·요약 종류·태그·읽음) | `GET /api/articles` | `title`, `originalUrl`, `source`, `savedAt`, `extractStatus`, `summaryStatus`, `summaryType`, `tags`, `isRead` |
| 목록 | 항목 읽음 토글 | `PATCH /api/articles/{articleId}/read` | 요청 `isRead` / 응답 `id`, `isRead` / 데모 `403 DEMO_READ_ONLY` |
| 저장 창 | URL 저장 (접수·중복·주소 오류·한도 초과) | `POST /api/articles` | 요청 `url` / `202`(새 글), `200`(기존 글 `data.id`), `400 INVALID_URL`, `429 DAILY_SAVE_LIMIT_EXCEEDED`(`dailyLimit`), `403 DEMO_READ_ONLY` |
| 읽기 | 메타·원문 링크·요약 상자(앞부분 기반·대체 요약·태그 전체)·본문(자름 여부) | `GET /api/articles/{articleId}` | `title`, `originalUrl`, `source`, `author`, `savedAt`, `isRead`, `extractStatus`, `summaryStatus`, `summaryType`, `summaryPartial`, `summaryLines`, `fallbackSummary`, `tags`, `contentHtml`, `contentTruncated` / 타인·없는 글 `404 ARTICLE_NOT_FOUND` |
| 읽기 | 읽음 토글 | `PATCH /api/articles/{articleId}/read` | 요청 `isRead` / 응답 `id`, `isRead` |
| 읽기 | 본문 직접 넣기·다시 넣기 | `PUT /api/articles/{articleId}/content` | 요청 `text`, `html`, `title` / 응답 9번과 같음, `contentSource` / `400 VALIDATION_ERROR`, `409 ARTICLE_CONTENT_LOCKED`, `429 DAILY_SAVE_LIMIT_EXCEEDED`, 데모 `403 DEMO_READ_ONLY` |
| 읽기 | 글 삭제 | `DELETE /api/articles/{articleId}` | `200 OK` / 데모 `403 DEMO_READ_ONLY`, 타인·없는 글 `404 ARTICLE_NOT_FOUND` |
| 회원 관리 | 승인 대기·회원 목록 조회 (관리자·데모 제외) | `GET /api/admin/members` | `pendingMembers[]`, `members[]` (`id`, `name`, `username`, `status`, `appliedAt`) / 비관리자 `403 ADMIN_REQUIRED` |
| 회원 관리 | 승인 / 거절 / 이용 중지 / 다시 허용 | `POST /api/admin/members/{memberId}/approve`, `/reject`, `/suspend`, `/restore` | 성공 `200` / 오류 `ADMIN_REQUIRED`, `MEMBER_NOT_MANAGEABLE`, `MEMBER_NOT_FOUND`, `INVALID_MEMBER_STATUS` |

관리 포트 API(4장)는 화면이 없어 필드표와 짝지을 값이 없다.

---

## 8. 확정한 항목

2026-12-13에 개발자가 아래 10건을 모두 추천안으로 확정했다. 값은 PRD(FR-14, FR-15, SEC-01, SEC-02, SEC-06, SEC-10, 6.2)와 같고, 본문에 이미 반영했다. 검토한 선택지와 근거는 `git log`의 이전 초안(`docs/API.md` 8장)에서 볼 수 있다.

| # | 정한 것 | 확정 | 반영한 곳 |
|---|---|---|---|
| 1 | 비밀번호 규칙과 BCrypt 72바이트 제한 | A: 10자 이상, UTF-8 72바이트 이하, 조합 강제 없음, BCrypt. Argon2id 선택지는 채택하지 않음 (PRD SEC-01) | 3.1 6번 |
| 2 | 아이디·이름 형식 | A: 아이디 영문 소문자·숫자·`_`·`-` 4~32자, 이름 1~50자 | 3.1 6번 |
| 3 | 가입 요청 제한 수치 | A: 같은 IP 1시간 5회, 승인 대기 20명. 설정값 | 3.1 6번 |
| 4 | 로그인 실패 제한 수치 | A: 5분 동안 계정 5회·IP 20회 실패 시 5분 차단. 설정값 (2026-12-15 15분에서 변경) | 3.1 3번 |
| 5 | 목록 기본 페이지 크기 | A: 기본 20, 최대 50 | 1.4, 3.2 8번 |
| 6 | 회원 관리 목록에 관리자 본인 포함 여부 | A: 관리자·데모 모두 제외 | 3.3 |
| 7 | 본문 없는 성공 응답 코드 | A: `200 OK` + `{ "data": null }` | 1.2 |
| 8 | 응답 시각 시간대 | A: Asia/Seoul 오프셋(`+09:00`) | 1.4 |
| 9 | 목록 응답의 `unfilteredTotalElements` | A: 포함 | 3.2 8번 |
| 10 | 관리 포트에서 관리자를 확인하는 방법 | A: 관리 포트에도 로그인·CSRF·로그아웃 경로를 두고 따로 로그인 (PRD SEC-06) | 1.1, 2장, 4.1 |

같은 날 PRD 4.3, 7.3에서 정한 "이용 중지된 회원의 작업은 멈췄다가 다시 허용하면 이어서 처리하고, 작업 현황에서 대기와 따로 센다"를 4.2의 20·21번(`pausedBySuspensionCounts`, `paused`)과 3.3의 15·16번에 반영했다.

---

## 9. 전체 대조와 PR 검수에서 나와 확정한 항목

PRD와 8장의 값만으로 답이 정해지지 않던 항목이다(1~6번은 전체 대조, 7~11번은 PR #28 검수). 2026-12-13에 개발자가 확정했고 본문에 반영했다.

| # | 정한 것 | 확정 | 반영한 곳 |
|---|---|---|---|
| 1 | 태그 길이 | 최대 30자. 화면에서 한 줄에 담기게 한다. AI가 만든 30자 넘는 키워드는 태그로 저장하지 않는다 (PRD 6.3) | 3.2 8번 |
| 2 | 이미 로그인한 상태에서 로그인·데모 로그인·가입 호출 | 막지 않는다. 로그인이 성공하면 기존 세션을 버리고 새 세션을 발급한다. 가입은 그대로 처리한다 | 1.5 |
| 3 | 가입 횟수(1시간 5회)에 세는 요청 | 입력 오류로 실패한 신청도 포함 (PRD SEC-10) | 3.1 6번 |
| 4 | 이용 중지 회원의 글에 수동 요약 실행 | `202`와 `paused: true` (PRD 4.3) | 4.2 21번 |
| 5 | 관리자가 아닌 계정의 관리 포트 로그인 | `401 INVALID_CREDENTIALS` (PRD SEC-06) | 4.1 18번 |
| 6 | 이미 요약이 끝난 글의 수동 요약 | 허용. 새 `MANUAL` 작업을 만든다 (PRD 4.3) | 4.2 21번 |
| 7 | 로그인할 때 72바이트 초과 비밀번호, 실패로 세는 범위 | `401 INVALID_CREDENTIALS`로 거절. 실패 횟수에는 `401 INVALID_CREDENTIALS`만 센다 | 3.1 3번, 4.1 18번 |
| 8 | 가입 검사 순서 | CSRF → 가입 제한(`429`) → 입력 형식(`400`) → 아이디 중복(`409`) | 1.5, 3.1 6번 |
| 9 | 값이 없을 때의 표현과 회원 목록 순서 | `summaryLines`는 `[]`, `fallbackSummary`는 `null`, 빈 `q`·`tag`는 없는 것으로 봄, `members`는 최신 신청순 | 3.2 8번·읽기 API, 3.3 12번 |
| 10 | 오류 유형별 실패 개수 | 실패로 끝나는 14종을 0건까지 모두 내리고 `CANCELLED_BY_DELETE`는 뺀다 | 4.2, 5.2 |
| 11 | 관리 포트에 로그인한 채 다시 로그인 | 막지 않는다. 공개 포트와 같이 새 세션을 발급한다 | 4.1 18번 |
