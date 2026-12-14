---
paths:
  - "backend/**"
---

# 백엔드 규칙 (Java · Spring Boot)

개발자가 이전 프로젝트 ottnavi와 같은 구조로 읽을 수 있게 맞췄다. 요구사항은 `docs/PRD.md`, API는 `docs/API.md`, 버전과 설계 결정은 `docs/TECH.md`가 기준이다. 주석·로그의 공통 원칙은 `AGENTS.md` 2절, 테스트는 `testing.md`를 따른다.

## 1. 읽기 쉬운 코드

- **어려운 문법을 쓰지 않는다.** 삼항 연산자, 람다(`->`), 메서드 참조(`::`), `stream()` 대신 `if`와 `for`로 풀어 쓴다. Spring Security 설정처럼 라이브러리가 람다를 요구하는 곳만 예외다.
- 여러 단계로 이어지는 메서드는 `// 1. …` 번호 주석으로 나눈다. 조회·저장·판정 흐름이 주석만 읽어도 이어져야 한다.
- public 메서드와 클래스 위에는 한국어 Javadoc을 단다. 첫 줄은 하는 일, 필요하면 아래에 이유나 "이런 입력 → 이런 출력" 예시를 쓴다.
- PRD 규칙을 구현한 곳에는 절 번호를 적는다(예: `// PRD 4.3: 시도 횟수는 가져올 때마다 1 오른다`).
- **직접 설명할 코드**(작업 큐 상태 전이와 소유권 검증, SSRF 필터, 일일 한도, 검색 쿼리. PRD 1.3)는 짧은 메서드로 나누고 SQL을 숨기지 않는다.
- **Lombok**은 아래만 쓴다. `@Data`와 `@Setter`는 쓰지 않는다. 엔티티에는 `@ToString`, `@EqualsAndHashCode`도 붙이지 않는다.
  - 컨트롤러·서비스: `@RequiredArgsConstructor`, 로그가 필요하면 `@Slf4j`
  - 엔티티: `@Getter`, `@NoArgsConstructor(access = AccessLevel.PROTECTED)`
  - 필드가 많은 응답 `record`: 필요할 때만 `@Builder`
- 쓰는 곳이 하나뿐인 인터페이스, 나중을 위한 확장 지점, 공통 부모 서비스는 만들지 않는다.

## 2. 패키지 구조

도메인별 패키지 안에 계층을 둔다. 빈 패키지를 미리 만들지 않고 필요할 때 만든다.

```
com.laterbox
├── global/
│   ├── config/            # 스프링 설정, 설정값 클래스
│   ├── security/          # 로그인 세션, CSRF, Origin 검사, 포트 구분, 401·403 응답
│   ├── error/             # ErrorCode, BusinessException, GlobalExceptionHandler
│   └── common/            # CommonResponse, 페이지 응답, BaseTimeEntity
├── infra/                 # 외부 시스템 연동
│   ├── http/              # SafeHttpClient, 주소 분류기 (PRD 5.2)
│   └── ollama/            # Ollama 호출과 응답 DTO
├── user/                  # 로그인, 회원가입, 회원 관리
├── article/               # 글 저장, 목록·검색, 읽기, 삭제, 일일 한도
├── job/                   # 작업 큐 (작업 만들기, 가져오기, 완료, 실패, 복구)
├── worker/                # 작업을 꺼내 실행하는 입구 (본문 수집, AI 요약). domain 없음
└── management/            # 관리 포트 API (/internal/**). 각 도메인 서비스를 부른다
```

도메인 안의 모양은 모두 같다.

```
{도메인}/
├── controller/
├── dto/request/, dto/response/   # 화면(JSON)과 주고받는 틀
├── service/                      # 흐름 조율: 트랜잭션, 도메인 호출
│   └── model/                    # 서버 안에서 주고받는 값 묶음 (record)
├── domain/
│   ├── entity/, enums/, repository/
│   └── rule/                     # 순수 Java 판단 (스프링·DB 없음)
└── exception/
```

- 의존 방향은 controller → service → domain 한쪽이다.
- 다른 도메인의 데이터는 그 도메인의 서비스로 얻는다. 다른 도메인의 리포지토리를 직접 쓰지 않는다.
  - 예외: 작업 큐 SQL은 삭제된 글과 이용 중지된 회원을 한 번에 걸러야 하므로(PRD 4.3, 4.4) `articles`·`users` 테이블을 함께 읽을 수 있다.
- 도메인 사이는 `article` → `job` 한 방향이다. `worker`는 둘 다 부르고, `job`은 `article`을 부르지 않는다.
- `if`가 여러 개인 판단(URL 정규화, 주소 분류, 다음 재시도 시각, 작업 시간대)은 `rule` 클래스로 뺀다. 입력값만 받아 결과를 돌려주므로 DB 없이 테스트할 수 있다. 외부 연동에 속하는 판단은 `infra` 안에 둔다.

## 3. 계층별 규칙

**Controller**
- 성공 응답은 `CommonResponse`로 감싼다. 예외는 잡지 않고 `GlobalExceptionHandler`에 맡긴다.
- 로그인한 사용자 ID는 세션의 인증 정보에서만 얻는다. 요청 값으로 받지 않는다.
- 경로, 필드, 상태 코드, `errorCode`는 `docs/API.md` 그대로다. 바꿔야 하면 코드를 쓰기 전에 보고한다.

**DTO**
- 요청과 응답은 `record`다. 요청에는 Bean Validation과 한국어 메시지를 붙인다.
- 응답은 `static XxxResponse from(...)`으로 만든다. 엔티티를 그대로 응답하지 않는다.

**Service**
- 클래스에 `@Transactional(readOnly = true)`, 쓰는 메서드에만 `@Transactional`을 붙인다.
- **외부 HTTP 요청과 AI 호출은 트랜잭션 밖에서 한다(PRD 4.3).** 그래서 `worker`에는 `@Transactional`을 붙이지 않고, 결과를 저장하는 서비스 메서드만 트랜잭션으로 묶는다.
- 같은 클래스의 메서드를 직접 부르면 `@Transactional`이 적용되지 않는다. 트랜잭션이 필요한 단계는 다른 클래스로 나눈다.
- 다른 사용자의 글은 조회 조건에 사용자 ID를 함께 넣어 찾고, 없으면 404로 처리한다(SEC-07). 먼저 찾은 뒤 주인을 비교하지 않는다.

**Entity (JPA: 글, 사용자)**
- Setter를 두지 않는다. 만들 때는 `create(...)`, 바꿀 때는 뜻이 드러나는 메서드(`approve()`, `markRead()`)를 쓴다.
- 기본 생성자는 `protected`(Lombok), PK는 `Long id` + `IDENTITY`, enum은 `EnumType.STRING`이다.
- 다른 도메인의 엔티티는 연관관계 대신 ID만 가진다. 같은 도메인 안에서는 단방향 `LAZY`를 쓴다.
- 함께 바뀌는 값(추출 상태와 요약 상태 등)은 한 메서드에서 같이 바꾼다.

**Repository**
- 작업 큐, 일일 한도, **글 저장(`INSERT ... ON CONFLICT DO NOTHING`, PRD 6.2), 글 목록·검색**은 `JdbcClient`로 SQL을 그대로 쓴다. 나머지 글 기능과 사용자는 `JpaRepository`를 쓴다(`docs/TECH.md` 2절).
- SQL에 값을 이어 붙이지 않고 항상 파라미터로 넘긴다.
- 결과를 반영하는 `UPDATE`는 갱신 건수를 돌려주고, 부르는 쪽은 0건일 때를 반드시 처리한다(PRD 4.3 fencing, 6.2 한도).
- JPA로 바꾼 값을 같은 트랜잭션의 `JdbcClient`가 읽는다면 먼저 `flush`한다.

**예외**
- 업무 오류는 `throw new BusinessException(ErrorCode.XXX)`로 던진다. 오류마다 클래스를 만들지 않고, 응답에 값을 더 담아야 할 때만(예: `dailyLimit`) 상속한 클래스를 그 도메인의 `exception/`에 둔다(2026-12-15 개발자 결정).
- `ErrorCode`에는 `docs/API.md` 6장의 코드, HTTP 상태, 응답에 나갈 한국어 문구를 함께 둔다.
- 응답의 `detail`에는 `ErrorCode`의 문구만 쓴다. 자세한 이유는 `BusinessException(ErrorCode, 로그용 설명)`으로 넘겨 로그에만 남긴다. 로그용 설명에도 비밀 값과 본문은 넣지 않는다(SEC-08).
- 오류 응답은 `ProblemDetail` + `errorCode`다. 보안 필터의 401·403도 같은 형식이다.
- 예외를 잡았으면 처리하거나 원인을 담아 다시 던진다. 로그만 남기고 삼키지 않는다.

## 4. 이름

- ID는 `articleId`, `userId`처럼 쓴다. boolean은 `isXxx`로 쓰되 API 요청·응답 필드는 `docs/API.md`의 이름을 그대로 쓴다(예: `hasNext`). 상수와 에러 코드는 `SCREAMING_SNAKE_CASE`다.
- 도메인 용어는 `docs/API.md`의 영문 이름을 그대로 쓴다(`extractStatus`, `summaryStatus`, `lockToken`, `leaseUntil`).
- 서비스는 하는 일이 드러나게 나눈다(`ArticleSaveService`, `ArticleQueryService`). 작으면 하나로 둔다.

## 5. 설정과 스키마

- 설정 파일은 YAML만 쓴다. 비밀 값은 `${ENV_VAR}`로 받고 이름만 `.env.example`에 적는다.
- 한도, 시간대, lease 같은 값은 코드에 박지 않고 `@ConfigurationProperties` record로 받는다.
- 스키마는 Flyway로만 바꾼다. `ddl-auto`는 `validate`다. 이미 병합된 마이그레이션 파일은 고치지 않고 새 파일을 더한다.
- 현재 시각은 `Clock`을 주입받아 구한다. 재시도, lease, 날짜 경계를 기다리지 않고 테스트하기 위해서다. 날짜 계산은 Asia/Seoul 기준이다.

## 6. ottnavi에서 가져오지 않은 것

| 항목 | laterbox에서는 |
|---|---|
| JWT, Refresh Token, Redis | 서버 세션(Spring Session JDBC) |
| springdoc, OpenAPI 파일 | `docs/API.md`가 계약이다. Swagger 어노테이션을 붙이지 않는다 |
| QueryDSL, Spring Batch, ShedLock, OpenFeign | 쓰지 않는다. 필요해지면 `versions.md`대로 승인받는다 |
