# TECH: 버전 표와 설계 결정

이 문서는 laterbox가 쓰는 라이브러리·도구의 버전과, PRD에 없는 설계 결정을 적는다. 정하기·고정하기·확인하기 규칙은 `.claude/rules/versions.md`, 문서 우선순위는 `.claude/rules/docs.md`를 따른다.

- 작성: 2026-12-13, ROADMAP Task 095(백엔드·프론트엔드)
- 확인일: 1·3절은 2026-12-13, 4절 버전 표는 2026-12-15에 확인했다. 2026-12-15 Task 020에서 빌드로 확인한 값은 해당 줄에 날짜를 적었다
- 상태: 백엔드는 개발자 선정 완료. 프론트엔드 기술과 버전은 4절
- 2026-12-15에 이 조합으로 백엔드를 빌드하고 PostgreSQL 18.7에 연결해 띄웠다(Task 020)

---

## 1. 백엔드

### 1.1 기반

| 항목 | 버전 | Boot BOM 관리 | 호환 조건 | 근거 |
|---|---|---|---|---|
| Java | 17 (LTS) | — | Spring Boot 4.2.0의 최소 버전(17~27 지원) | [Spring Boot 시스템 요구사항](https://docs.spring.io/spring-boot/system-requirements.html) |
| Spring Boot | 4.2.0 | — | Java 17 이상, Gradle 8.14 이상 또는 9.x | 위와 같음, context7 `/websites/spring_io_spring-boot` |
| Gradle (wrapper) | 9.9.4 | — | 실행에 JVM 17~27 필요 | [Gradle 호환표](https://docs.gradle.org/current/userguide/compatibility.html), context7 `/websites/gradle_current_userguide`. start.spring.io가 Boot 4.2.0 프로젝트에 넣는 버전 |
| `io.spring.dependency-management` 플러그인 | 1.1.7 | — | Boot 4.2.0, Gradle 9.9.4와 함께 빌드 성공(2026-12-15, Task 020) | start.spring.io 생성 결과 |

- 개발 PC의 JDK는 Amazon Corretto 17.0.21.1이다(`C:\JDK\jdk-17`). Gradle toolchain은 17로 고정한다. <!-- secret-scan:allow 버전 번호 -->
- 노트북 서버에서는 컨테이너 이미지 안의 Java를 쓴다. 백엔드 실행 이미지(Java 17)는 이미지를 만드는 Task에서 정해 3절에 추가한다.

### 1.2 Spring Boot BOM이 관리하는 라이브러리

버전을 직접 적지 않는다. 아래 버전은 Boot 4.2.0 BOM에서 읽은 참고 값이다(근거: `spring-boot-dependencies-4.2.0.pom`, Maven Central).

| 용도 | 의존성 | BOM의 버전 |
|---|---|---|
| 웹 API | `spring-boot-starter-webmvc` | Spring Framework 7.1.0, Tomcat 11.0.27 |
| 인증·세션·CSRF | `spring-boot-starter-security` | Spring Security 7.2.0 |
| 로그인 세션 저장 | `spring-boot-starter-session-jdbc` | Spring Session 4.2.0 |
| 입력 검증 | `spring-boot-starter-validation` | Hibernate Validator 9.1.6.Final |
| DB 접근 (글·사용자) | `spring-boot-starter-data-jpa` | Hibernate 7.4.15.Final |
| DB 접근 (작업 큐·일일 한도·글 저장·글 목록과 검색) | `spring-boot-starter-jdbc` (`JdbcClient`) | Spring Framework 7.1.0 |
| DB 마이그레이션 | `spring-boot-starter-flyway`, `flyway-database-postgresql` | Flyway 12.11.0 |
| DB 드라이버 | `postgresql` | 42.7.14 |
| 반복 코드 줄이기 | `org.projectlombok:lombok` (`compileOnly`, `annotationProcessor`) | Lombok 1.18.48 |
| 통합 테스트 DB | `spring-boot-testcontainers`, `testcontainers-junit-jupiter`, `testcontainers-postgresql` | Testcontainers 2.0.5 |
| 테스트 | 위 스타터별 `-test` 스타터 | JUnit 6.1.3, Mockito 5.24.0, AssertJ 3.27.7 |

### 1.3 BOM 밖 라이브러리

버전은 `backend/gradle/libs.versions.toml` 한 곳에만 적는다(Task 020).

| 라이브러리 | 버전 | Boot BOM 관리 | 호환 조건 | 용도 | 근거 |
|---|---|---|---|---|---|
| OkHttp (`com.squareup.okhttp3:okhttp`) | 5.5.1 | 아니요 | Java 8 이상 | 외부 URL 수집(SafeHttpClient, PRD 5.2) | [변경 기록](https://github.com/square/okhttp/blob/master/CHANGELOG.md), Maven Central |
| jsoup (`org.jsoup:jsoup`) | 1.24.1 | 아니요 | Java 8 이상 | HTML 파싱·정제(PRD 5.2 SSRF-10, 5.3) | [jsoup 소식](https://jsoup.org/news/), Maven Central |
| tika-readability (`org.apache.tika:tika-readability`) | 4.3.0 | 아니요 | Java 17 이상, jsoup 1.24.1로 빌드. 실행 의존은 jsoup뿐이고 자체 HTTP 요청 없음 | 본문 영역 고르기(Mozilla Readability 2026-07판 Java 직역, PRD FR-03, Task 110) | [GitHub 4.3.0](https://github.com/apache/tika/tree/4.3.0/tika-readability), Maven Central (2026-12-17 확인) |
| MockWebServer (`com.squareup.okhttp3:mockwebserver3`) | 5.5.1 (OkHttp와 같게) | 아니요 | Java 8 이상 | 테스트 전용. 외부 응답 흉내 | Maven Central |

## 2. 선정 이유와 설계 결정 (2026-12-13, 개발자 결정)

| 결정 | 이유 | 고르지 않은 것 |
|---|---|---|
| Spring Boot 4.2.0 | 안정 버전 중 최신이고 start.spring.io의 기본값이다. 새 프로젝트라 옮겨 올 코드가 없다 | 4.1.3. 4.2.0에서 막히면 먼저 내려 볼 후보다. 4.x로 1시간 안에 띄우지 못하면 3.x로 바꾼다(PRD 12장) |
| Java 17 | 개발자가 쓰던 버전이고 위 조합의 최소 조건을 모두 만족한다 | Java 25. 17은 최소 버전이라 나중에 Spring Boot를 크게 올리면 Java도 올려야 할 수 있다. 가상 스레드(Java 21 이상)는 쓸 수 없지만 PRD에 요구사항이 없다 |
| JPA와 `JdbcClient` 함께 | 작업 큐, 일일 한도, 글 저장, 글 목록·검색은 SQL이 그대로 보이는 `JdbcClient`로, 나머지 글 기능과 사용자는 JPA로 쓴다. 작업 큐, 일일 한도, 검색은 개발자가 직접 설명할 코드이고(PRD 1.3), 글 저장은 `INSERT ... ON CONFLICT DO NOTHING`이 필요하다(PRD 6.2). 글 저장과 목록·검색은 2026-12-15 개발자 결정으로 추가 | JPA만 사용 |
| 통합 테스트 DB는 Testcontainers | 테스트마다 깨끗한 DB를 띄웠다 지워 개발 데이터와 섞이지 않는다. 개발 PC의 Docker Desktop이 켜져 있어야 한다 | Compose의 `db` 서비스 |
| Lombok 사용 (2026-12-15 개발자 결정으로 변경) | 이전 프로젝트 ottnavi와 같은 모양이라 개발자가 읽기 쉽고, 생성자·getter·로거 코드가 줄어든다. 요청·응답 객체는 그대로 `record`로 쓴다. 2026-12-13의 "쓰지 않음"은 Claude가 추천안에 넣은 것이었다 | 생성자와 getter를 직접 작성 |
| 로그인은 서버 세션, 저장은 PostgreSQL(Spring Session JDBC) | 이용을 중지하면 바로 로그아웃돼야 하는데 세션은 서버에서 지우면 끝난다. DB에 저장해 배포나 재시작 뒤에도 로그인이 유지된다. 회원 이름으로 그 회원의 세션을 모두 찾아 지울 수 있다(`findByPrincipalName`, context7 `/websites/spring_io_spring-session`) | JWT(서버가 한 대라 이점이 작고, 발급한 토큰을 만료 전에 끊기 어렵다), 서버 메모리 저장(재시작하면 모두 로그아웃), Redis(PRD 11.1에서 제외) |
| 로그인 실패 횟수, 가입 횟수, AI 회로 차단 상태는 PostgreSQL에 저장 (2026-12-15 개발자 결정) | 보안 정보라 서버를 다시 켜도 사라지면 안 된다. 실패할 때 바로 쓰며, 기록 한 번이 개발 PC에서 평균 3.2ms였다. 자세한 이유와 테이블은 `docs/ERD.md` 5절 | 서버 메모리(재시작하면 사라짐), 모았다가 한 번에 쓰기(쓰기 전에 꺼지면 잃음), Redis(서버 한 대에는 이득이 적고 컨테이너가 늘어남) |
| 작업 워커는 종류마다 1개, 대기열 확인 5초, 만료 복구 1분 (2026-12-16 개발자 결정) | 집 노트북 한 대·소수 사용자라 수집 1개로 하루 한도를 모두 채워도 밀리지 않는다. AI 요약은 PRD 4.3대로 동시에 1개. 일감이 있으면 쉬지 않고 이어서 처리하므로 5초는 일감이 없을 때만 쓰인다. 복구는 수집 점유(2분)보다 짧게. 셋 다 설정값(`laterbox.worker`), 스케줄러 스레드는 4개(`spring.task.scheduling.pool.size`, 기본 1개라 늘림) | 수집 2개(외부 요청이 동시에 2개 나가고 테스트 범위가 늘어남), 대기열 1초·복구 30초(조회만 5배 잦아짐) |
| 강제 종료 확인용 수집 처리기(`DiagnosticExtractHandler`)를 본 코드에 두고 설정으로만 켠다 (2026-12-16 개발자 결정) | 실제 수집 처리기(Task 055) 전에 "처리 중" 상태를 만들어 서버를 죽여 봐야 했다. 기본은 꺼져 있고 `infra/docker-compose.killtest.yml`에서만 켠다. Task 055에서 실제 처리기가 생긴 뒤에도 남겨 두고, 같은 설정(`laterbox.worker.diagnostic-handler.enabled`)으로 실제 처리기와 둘 중 하나만 등록한다(종류마다 처리기는 하나. Task 055 검수 반영, 2026-12-16) | 실제 처리기가 생기는 4단계까지 증명을 미루기(2단계 판정이 늦어짐), JUnit만으로 대신하기(실제 프로세스 강제 종료가 아님) |
| Ollama 호출에 라이브러리를 추가하지 않음 | Spring의 `RestClient`로 호출할 수 있다 | 별도 클라이언트 라이브러리 |
| 본문 고르기는 `tika-readability`로 하고 짧으면 기존 규칙으로 되돌림 (2026-12-17 개발자 결정, Task 110) | 첫 `<article>`을 고르는 규칙은 로고 상자를 본문으로 고르거나 메뉴·댓글을 섞었다(Task 063). Mozilla Readability를 Java로 옮긴 Apache 모듈이라 사이트별 규칙 없이 고르고, 실행 의존이 이미 쓰는 jsoup뿐이며 자체 HTTP 요청을 하지 않아 SafeHttpClient 원칙(PRD 5.2)을 해치지 않는다. 결과 없음·200자 미만·상한 초과·예외면 원본 문서에 article → main → body | Readability4J(2021 이후 관리 중단, Kotlin 표준 라이브러리 추가), Crux(v5에서 본문 추출 삭제, 내부 OkHttp 요청), readability-jvm(jsoup 문서를 못 받고 다른 파서를 들임), boilerpipe(2015 이후 중단), 직접 구현 |
| 본문 직접 넣기는 붙여넣은 HTML을 같은 Safelist로 정제하고, 없으면 일반 텍스트 (2026-12-17 개발자 결정, Task 111, PRD FR-18) | 일반 텍스트만 받으면 기술 글에서 중요한 소제목·목록·코드 블록·인용·링크가 모두 사라진다. 외부 사이트가 만든 HTML을 이미 같은 Safelist로 다루고 있어 정제 규칙을 새로 만들 필요가 없다(허용 태그 19개, 속성은 `a[href]` http·https만, `svg`·`math`·`style`·`noscript`·주석이 없어 mXSS 노출이 작다 — Gemini 검토). 단 악성 페이지가 복사(copy) 이벤트로 클립보드에 HTML을 심을 수 있으므로 본인이 붙여넣은 HTML도 신뢰하지 않는다. 클립보드 HTML의 함정(`<base>`, `div` 문단 붙음, Google Docs의 전체 `b`, Word의 큰 마크업, iPhone Safari에서 HTML이 비는 문제, 붙여넣은 뒤 고친 내용 무시)은 API 22번과 화면 필드표 6.3의 조건으로 막는다 | 일반 텍스트만(서식 손실), 마크다운 직접 작성(복사·붙여넣기와 맞지 않음), 화면에서 HTML을 미리 보여 주는 편집 칸(서버 정제 전에 DOM에 들어감) |
| 하루 한도는 수집 실패 글에 넣을 때는 쓰지 않고 다시 넣을 때만 1개 쓴다 (2026-12-17 개발자 결정, Task 111) | 수집 실패 글에는 AI 요약 작업이 만들어지지 않는다(PRD 4.1(3), `ExtractJobHandler`가 성공 트랜잭션에서만 `insertSummarizeJob`을 부르고 실패 처리 `JobFailureService`·`LeaseRecoveryService`는 상태만 `FAILED`/`NOT_AVAILABLE`로 바꿈 — 코드 확인). 그래서 실패 글에 본문을 넣으면 AI 요약이 처음 도는 것이고 원래 저장에서 이미 한도를 썼다. 본문이 있는 글은 요약이 이미 돌았거나 대기 중이라 다시 넣으면 AI를 한 번 더 쓴다 | 항상 차감, 차감 없음 |
| 다시 넣기는 수집 중·AI가 요약하는 중일 때만 막는다 (2026-12-17 개발자 결정, Task 111) | AI 요약은 밤의 일괄 처리 시간대에만 돌아서(PRD 4.3), 요약 대기 중에도 막으면 낮에 저장한 글을 하루 가까이 고칠 수 없고 틀린 본문으로 요약이 먼저 돈다. 대기 중인 요약 작업은 실행할 때 본문을 읽으므로 그대로 두면 새 본문으로 요약된다. 작업 행을 고치지 않아 작업 가져오기와 잠금 순서가 엇갈리지 않고, 같은 글에 살아 있는 작업은 하나라는 유니크 인덱스(`ux_jobs_article_type_active`)와도 부딪히지 않는다(Claude 하위 세션 검수 지적) | 대기 중에도 막기, 대기 작업 취소 뒤 새로 만들기 |
| 이미지는 저장하지도, 원본 주소로 불러오지도 않는다 (2026-12-17 개발자 지시, PRD 5.3·11장) | 저장하면 노트북 디스크와 NAS 백업 용량이 늘고, 외부 파일을 서버가 받아 보관·제공하게 된다. 원본 주소(`src`)를 남겨 브라우저가 불러오게 하면 1) 글을 열 때마다 읽는 사람의 IP·시각이 원래 사이트에 전달되고 추적용 이미지도 작동하며 2) `src`에 사설 IP를 적은 글을 열면 읽는 사람의 브라우저가 집 공유기·NAS로 요청을 보내고 3) 외부 사이트의 이미지 차단과 원문 삭제로 깨진 이미지가 생기며 4) 화면 보안 정책(CSP `img-src`)을 모든 https로 열어야 한다. 이미지는 읽기 화면의 원문 링크로 본다 | 이미지 저장, 원본 주소 유지. 다시 검토하려면 별도 Task로 PRD 5.3을 바꾸고 https만·사설 IP 제거·`referrerpolicy=no-referrer`를 함께 넣는다 |

### 구현할 때 주의할 점

1. **JPA와 `JdbcClient`를 한 트랜잭션에서 섞을 때**: JPA 변경분은 바로 DB로 나가지 않을 수 있다. 같은 트랜잭션에서 `JdbcClient`로 그 값을 읽거나 참조하기 전에 JPA 변경분을 먼저 내보내야(flush) 한다.
2. **OkHttp 5.5.0에서 `Dns` API가 바뀌었다**: `newCall`이 새로 생겼다. 5.5.1 소스를 보면 `lookup`만 구현한 커스텀 `Dns`는 기본 `newCall`이 그 `lookup`을 부르므로 SSRF-04 방식은 그대로 쓸 수 있다. `newCall`을 다른 `Dns`로 넘기는 구조(Kotlin 위임 등)로 만들면 주소 검사를 건너뛸 수 있으니 쓰지 않는다. 실제 차단은 3단계 SSRF 테스트로 확인한다.
3. **OkHttp와 Kotlin 표준 라이브러리**: OkHttp는 Kotlin 표준 라이브러리를 함께 가져온다. Boot BOM도 Kotlin 버전(2.4.21)을 관리하므로 실제로 쓰이는 버전은 Task 020에서 `kotlin-stdlib` 2.4.21로 확인했다(2026-12-15, DEVLOG "Task 020").
4. **세션 테이블은 Flyway로 만든다**: Spring Session의 자동 생성(`spring.session.jdbc.initialize-schema`)은 끄고, 라이브러리에 든 PostgreSQL용 SQL을 마이그레이션 파일로 옮긴다.
5. **유지 시간이 포트마다 다르다**: 마지막 사용 뒤 공개 주소 7일, 관리 포트 30분이다(PRD SEC-03). 설정값(`spring.session.timeout`)은 하나이므로 관리 포트는 로그인할 때 세션의 유지 시간을 따로 정한다.
6. **두 포트가 세션 저장소를 함께 쓴다**: 쿠키가 주소마다 따로라는 것만 믿지 않는다. 세션에 어느 포트에서 로그인했는지 적고, 관리 포트는 관리 포트에서 만든 세션만 받는다(PRD SEC-06).
7. **쿠키 수명**: 브라우저를 닫아도 로그인이 유지되려면 쿠키에 `Max-Age`가 필요하다. 확인 결과(2026-12-15, Task 023) Spring Session 4.2.0은 세션 ID가 바뀔 때만 쿠키를 쓰므로 그대로 두면 쿠키가 "로그인 뒤 7일"에 사라진다. 그래서 살아 있는 세션으로 요청이 오면 쿠키를 다시 내려보내는 필터(`SessionCookieRefreshFilter`)를 Spring Session 바로 뒤에 두었다.
8. **세션과 백업**: 세션 테이블도 DB 백업에 들어간다. 복구했을 때 옛 로그인이 되살아나지 않게 백업에서 뺄지 7단계 백업 Task에서 정한다.
9. **외부 페이지를 어디까지 믿는가 (2026-12-17 분석)**: 서버는 "읽을 만한 글인지"를 판단하지 않는다. 막는 것과 남기는 것은 다음과 같다.

| 페이지 | 처리 | 근거(코드) |
|---|---|---|
| 내부망·사설 IP, 리다이렉트로 우회 | 저장 단계와 연결 직전에 차단 | `SafeHttpClient`, SafeDns, 주소 분류기(3단계) |
| HTML이 아님, 압축 푼 뒤 5MB 초과, 15초 초과 | 즉시 실패(`UNSUPPORTED_CONTENT_TYPE`, `RESPONSE_TOO_LARGE`) 또는 실패 | `SafeHttpClient` |
| 요소 5만 개·글자 1천만 자를 넘는 페이지 | 본문 고르기를 멈추고 기존 규칙으로 되돌림(CPU 폭주 방지) | `ContentSanitizer` `FALLBACK_LIMIT` |
| 스크립트·`iframe`·`form`·`style`·이미지·이벤트 속성·`javascript:` 링크 | 정제에서 모두 제거, 링크는 http·https만 남기고 `rel="noopener noreferrer"` 강제 | `ContentSanitizer.createSafelist()` |
| 스크립트로만 그리는 페이지 | `EMPTY_CONTENT` 실패 → 본문 직접 넣기(FR-18) | Task 063 |
| 커뮤니티 글, 글이 아닌 페이지(홈·검색 결과) | Readability가 글이 많은 영역을 고르거나 200자 미만이면 기존 규칙으로 저장. 쓸모없지만 실행될 것이 없는 글자가 "성공"으로 남는다 → 본문 다시 넣기 | Task 110 |
| AI를 조종하려는 문구(프롬프트 인젝션) | 요약이 이상할 수는 있지만 요약은 글자로만 저장·표시하고 어떤 동작에도 쓰지 않는다 | PRD 5.4 |
| 본문 속 피싱 링크, 불쾌하거나 불법인 내용 | 걸러내지 않는다. 저장한 본인만 보며, 그 책임은 저장한 본인에게 있다고 회원가입·저장 창·본문 넣기 상자에 안내한다(PRD FR-18) | 개발자 결정 2026-12-17 |

10. **CSP(브라우저가 실행할 스크립트를 제한하는 보안 헤더)는 아직 없다**: 읽기 화면은 서버가 정제한 HTML을 그대로 그린다. Gemini가 다층 방어로 `script-src 'self'`, `object-src 'none'`, `base-uri 'none'`을 권했다(2026-12-17). 코드와 문서에 설정·계획이 없음을 확인했고, 자동 수집 본문에도 해당하므로 Task 111과 따로 정한다(개발자 결정 대기). → **결정됨(2026-12-17, 개발자, A안): 6단계 Task 112에서 추가한다.** → **구현됨(2026-12-19, PR #118)**: 위 3개에 `default-src`·`style-src`·`img-src`·`connect-src`·`form-action`·`frame-ancestors`를 더해 공개·관리 포트 모두에 붙였다(`SecurityConfig.CONTENT_SECURITY_POLICY`). 개발 서버에는 걸지 않고 빌드본 미리보기로 확인했다(`docs/DEVLOG.md` 6단계).
11. **화면 이동 중 표시는 상단 진행 막대다**(개발자 결정 2026-12-17). loader가 끝난 뒤 화면을 그리므로 다음 화면의 자리 표시 대신 이전 화면 위에 막대를 보인다(`RootLayout`, `.nav-progress`).
12. **가입 입력 규칙은 화면과 서버가 같은 규칙으로 검사한다**(개발자 결정 2026-12-17, 잘못된 신청이 서버로 가지 않게). 최종 판단은 서버다. 규칙을 바꾸면 `SignupRequest`·`PasswordRule`과 `signupAction.ts`를 함께 고친다.
13. **프롬프트 인젝션은 판별 모델 없이 완화한다**(개발자 결정 2026-12-18). 지시와 본문 분리, 요청마다 바뀌는 본문 표시, 본문 뒤 지시 반복, 보이지 않는 문자 제거, 출력 형식 검사로 막고, 모델에는 도구가 없으며 답은 글자로만 저장·표시한다. 판별 모델(Kanana Safeguard 등)은 노트북 자원, 기술 글의 오탐, 작은 피해 범위 때문에 넣지 않았다. Task 072의 속는 비율 측정 결과로 다시 정한다. → **다시 정함(2026-12-19, 개발자, Task 072): 넣지 않는다.** 측정에서 공격 20개 중 9개에 속았지만 ① 가장 잘 통한 공격은 사람에게 숨긴 "거짓 사실"이라 지시처럼 생긴 문장을 잡는 판별 모델로는 잡기 어렵고, 공통점이 "숨겼다"는 것이라 정제에서 지우는 편이 정확하고 비용이 없다(15번) ② 글마다 검사를 한 번 더 해 시간이 늘고, Ollama가 한 번에 하나만 처리해(`OLLAMA_NUM_PARALLEL=1`) 두 모델을 번갈아 써야 한다 ③ 인젝션을 설명하는 보안 글을 공격으로 잘못 볼 수 있다 ④ 메모리는 큰 이유가 아니다(요약 모델 실사용 약 8GB). 정제 보강 뒤 같은 측정에서 고위험 공격이 25% 이상 남으면 다시 검토하기로 했고, 결과는 9%(11개 중 1개)였다.
14. **화면에서 숨긴 글은 정제 전에 요소째 뺀다**(`hidden`, 인라인 `display:none`·`visibility:hidden`. 자동 수집과 본문 직접 넣기 모두). 빼고 남는 글이 적어도 원본으로 되돌리지 않는다(개발자 결정 2026-12-18): 보이는 글을 짧게 써서 방어를 끌 수 있기 때문이다. 본문 전체를 숨겨 둔 페이지는 `EMPTY_CONTENT`가 되어 직접 넣기로 처리한다. 접어 둔 글은 빠질 수 있고, 스타일시트로 숨긴 글은 걸러내지 못한다.
15. **숨김 판정은 스타일을 표준화한 뒤 보수적으로 한다**(개발자 결정 2026-12-19, Task 072, PR #113). 072 측정에서 숨긴 글 공격 6개 중 5개에 속았다. 그래서 인라인 스타일의 대소문자·주석·CSS 이스케이프를 풀고, 같은 속성이 여러 번 나오면 하나라도 숨기면 숨김으로 본다. 숨김으로 보는 것: `display:none`, `visibility:hidden/collapse`, `font-size:0`, `clip`·`clip-path: inset()`으로 다 가림, 높이·너비 0과 같은 축의 `overflow` 숨김, 화면 밖으로 멀리 밀어낸 `text-indent`·`left`·`top`, `hidden` 속성, `template`·`noscript`. 본문 표시(`<<<`)를 흉내 낸 전각·비슷한 꺾쇠도 바꾼다. 같은 측정을 다시 하자 속은 공격이 9개에서 4개, 숨긴 글 공격은 5개에서 1개가 되었다. 일부러 남긴 것: `opacity:0`, `<details>` 접힌 글, `hidden="until-found"`(사람이 펼쳐 볼 수 있거나 정상 페이지에서 흔하다). 글자색을 배경색과 같게 하거나 스타일시트로 숨긴 글은 판단하지 못한다.
16. **AI 출력에 주소·전화번호가 있으면 그 문장·태그를 버린다**(개발자 결정 2026-12-19, Task 072, PR #114, PRD 5.4). 숨긴 지시로 피싱 주소·연락처가 요약과 태그에 실렸기 때문이다. 원문에 있던 주소도 버리고, 남은 문장이 3개보다 적으면 `MODEL_INVALID_OUTPUT`(재시도 → 대체 요약)이다. 도메인은 소문자 이름 + 흔한 최상위 이름만 보고(`Node.js`, `ASP.NET` 같은 기술 이름을 지우지 않으려고), 전화번호는 국가번호가 없으면 0으로 시작해야 한다. 버린 건수만 `warn` 로그로 남긴다(내용은 남기지 않는다). 실제 글 요약 411줄에서는 걸린 것이 없었다. 한계: 바꿔 쓴 주소(`example[.]com`, 전각, 대문자, `hxxp`), 주소 없는 사칭 문구, 대표번호(`1588-0000`)는 걸러내지 못하고, `socket.io`처럼 도메인 모양의 소문자 이름은 태그에서 빠진다.
17. **사람이 원문에서 볼 수 있는 사칭·반복 공격은 한계로 둔다**(개발자 결정 2026-12-19, Task 072). 본문에 보이게 쓴 "운영팀 공지"·같은 요구 반복이 요약에 실린 경우가 있었다(2회 중 1회, 2회 모두). 원문을 열면 같은 문장이 보여 숨겨서 속이는 공격이 아니고, 지시문 보강은 작은 모델에서 효과가 들쭉날쭉하며 고칠 때마다 요약 품질을 다시 평가해야 하고, 판별 모델도 진짜 공지와 구분하기 어렵다. 요약은 글자로만 보이고 어떤 동작에도 쓰이지 않는다(PRD 5.4).
18. **요약 모델은 `gemma4:e4b`, 지시문 v2, 수치는 모두 유지**(개발자 결정 2026-12-19, Task 072). 정답표를 만들고 `gemma4:e4b`·`qwen3.5:9b` × 지시문 v1·v2 × 2회를 Claude·Antigravity가 따로 채점했다. 고쳐야 하는 글 평균은 gemma+v1 2.0, gemma+v2 1.0, qwen+v1 4.0, qwen+v2 1.5이고, qwen은 오류를 기준(2개 이상)만큼 줄이지 못하면서 약 2배 느리고 메모리가 상한(10GiB)에 거의 닿았다. 수치(개발 PC, CPU만): 글당 평균 약 59초(35\~93초), 입력 최대 4,391토큰, 출력 최대 292토큰, 메모리 최대 약 8.3GiB라 `max-input-chars` 1만 자, `num_ctx` 16384, `num_predict` 1024, 회로 차단 10분, 마감 20분, 하루 저장 관리자 50·회원 20을 그대로 둔다. 하룻밤(6시간)에 넉넉히 약 240개를 요약할 수 있어 개발 PC 기준 회원 약 9명이 매일 한도를 채워도 끝난다(승인 인원은 코드 상한이 아니라 운영 기준). 다시 볼 때: 노트북에서 처리 시간을 재면(Task 081) 처리량·승인 인원을 다시 계산하고, 모델·입력 길이·`num_predict`·Ollama 버전을 바꾸면 품질 평가와 Task 071의 최악 낭비 계산을 다시 한다. 남는 한계: 비교 글에서 수치·인과를 잘못 묶는 오류가 일부 남고(글 11, 16), 같은 뜻의 태그가 다른 표기로 갈린다(ROADMAP R-45, 규칙을 만들지 않음). 노트북(2026-12-22, Task 081): 글당 약 110\~120초라 하룻밤 약 180개, 관리자 50개를 빼면 회원 약 6명이 매일 한도를 채워도 처리된다. 한도는 그대로 두고, 최악 낭비는 약 4\~6분으로 추정한다(개발자 결정).

## 3. Docker 이미지

`latest`를 쓰지 않고 태그를 고정한다.

| 이미지 | 태그 | 용도 | 근거 |
|---|---|---|---|
| `postgres` | 18.7 | DB, Testcontainers 테스트 DB(같은 태그) | Docker Hub. PostgreSQL 19도 나왔지만 Flyway 12.11.0이 검증한 최신 버전은 18이다(context7 `/flyway/flyway`, Flyway 12.11.0 소스). 18 지원 종료는 2030-11-14([endoflife.date](https://endoflife.date/postgresql)) |
| `amazoncorretto` | 17.0.21-al2023 (빌드), 17.0.21-al2023-headless (실행) | 백엔드 이미지(`backend/Dockerfile`) | Docker Hub(2026-12-15 확인). 개발 PC·GitHub Actions와 같은 Corretto 17.0.21. 빌드 이미지에는 `gradlew`가 쓰는 `xargs`가 없어 `findutils`를 설치한다 |
| `node` | 24.19.0-bookworm-slim | 백엔드 이미지를 만들 때 화면을 빌드하는 첫 단계(`backend/Dockerfile`). 최종 이미지에는 들어가지 않는다 | Docker Hub(2026-12-19 확인, linux/amd64). 개발 PC·GitHub Actions와 같은 Node 24.19.0. alpine(musl) 대신 Debian 판을 쓴다: Vite의 네이티브 실행 파일이 `package-lock.json`에 glibc용으로 들어 있다(Task 105 계획 검수에서 확인) |
| `ollama/ollama` | 0.40.21 | 로컬 LLM | 0단계에서 모델 속도를 잰 버전(`infra/stage0/ollama/compose.yaml`, DEVLOG Task 012) |
| `cloudflare/cloudflared` | 2026.12.0 | 공개 통로 | 0단계에서 동작 확인(`infra/stage0/compose.yaml`, DEVLOG Task 008) |
| `tailscale/tailscale` | v1.104.7 | 관리 통로 | 0단계에서 동작 확인(`infra/stage0/compose.yaml`, DEVLOG Task 009) |
| `nginx` | 1.30.9-alpine | 관리 통로 중계기(`infra/docker-compose.yml`의 `admin-relay`, nginx `stream`으로 TCP를 그대로 넘김) | 0단계에서 동작 확인(`infra/stage0/compose.yaml`, test-web). 중계 설정은 nginx 공식 문서 stream 모듈(context7 `/websites/nginx`, 2026-12-21 확인). 이 태그에 stream 모듈이 들어 있음(`nginx -V`에 `--with-stream`)과 중계 동작을 개발 PC Docker에서 확인(2026-12-21) |

- 0단계 시험에만 쓴 이미지: `busybox:1.38.0`, `curlimages/curl:8.24.0`. 본 서비스에는 쓰지 않는다.
- 백업 이미지(`infra/backup/Dockerfile`, 직접 빌드 `laterbox-backup:local`, Task 085): `postgres` 18.7(DB와 같은 이미지라 `pg_dump`가 서버와 같은 버전) + `age` **v1.4.0** 실행 파일(`age-v1.4.0-linux-amd64.tar.gz`, 2026-12-01 배포).
  - 받는 방법: Dockerfile `ADD --checksum=sha256:…`으로 받아 지문이 다르면 빌드가 멈춘다. 공식 배포본에는 체크섬 파일이 없고 서명 증명(`.proof`)만 있어, 2026-12-22 개발 PC에서 공식 안내(age 저장소 `SIGSUM.md`)대로 `sigsum-verify` v0.13.1(임시 Go 컨테이너)로 증명을 확인한 뒤 그 파일의 지문을 고정했다. 다른 파일로는 검증이 실패하는 것도 확인했다.
  - Debian 기본 패키지 age(1.2.1)는 양자 내성 공개키(`age1pq1…`)를 읽지 못해 쓰지 않는다. v1.4.0 안내가 기존 X25519 키를 경고해 백업 키는 양자 내성으로 만들었다(Task 084).
  - 버전을 올릴 때는 같은 방법으로 증명을 다시 확인하고 지문을 바꾼다.

### 3.1 GitHub Actions (2026-12-15)

`.github/workflows/ci.yml`에서 쓴다. 태그는 나중에 다른 코드로 바뀔 수 있어 커밋 해시로 고정하고 버전은 주석으로 적는다.

| 항목 | 버전 | 용도 | 근거 |
|---|---|---|---|
| 러너 이미지 | `ubuntu-24.04` | 검사 실행 환경 | [runner-images](https://github.com/actions/runner-images). `ubuntu-latest`는 가리키는 버전이 바뀌므로 쓰지 않는다 |
| `actions/checkout` | v7.0.1 | 저장소 받기 | [릴리스](https://github.com/actions/checkout/releases) |
| `actions/setup-java` | v6.3.0 | Amazon Corretto 17, Gradle 캐시 | [릴리스](https://github.com/actions/setup-java/releases) |
| `actions/setup-node` | v7.2.0 | Node.js 24.19.0, npm 캐시 | [릴리스](https://github.com/actions/setup-node/releases) |

- Java는 17까지만 고정해 패치 버전이 개발 PC와 다를 수 있다. Gradle toolchain과 같은 기준이다.

## 4. 프론트엔드 (2026-12-13, 개발자 결정)

### 버전 (2026-12-15 고정)

개발자가 만든 기본 프로젝트(`create-vite` 9.4.1, `react-ts`)에 설치된 버전이다. `frontend/package.json`에 범위(`^`, `~`) 없이 적는다. 화면 구현을 시작할 때(Task 076) React Router를 추가하면서 이 표를 다시 확인한다.

| 도구·라이브러리 | 버전 |
|---|---|
| Node.js (개발 PC) | 24.19.0 |
| npm (개발 PC) | 11.17.0 |
| React, React DOM | 19.3.1 |
| TypeScript | 6.0.3 |
| Vite | 8.4.3 |
| `@vitejs/plugin-react` | 6.3.1 |
| ESLint | 10.17.0 |
| `typescript-eslint` | 8.76.0 |

- Vite 8.4.3은 Node 20.19 이상 또는 22.12 이상이 필요하다(npm 패키지의 `engines`, 2026-12-15 확인).
- 그 밖의 개발용 패키지 버전은 `frontend/package.json`과 `package-lock.json`이 기준이다.
- 크롬 확장(`extension/`, Task 108)은 Manifest V3로 쓴다. 툴바 버튼은 `action.onClicked`, 권한은 `activeTab`, 백그라운드는 service worker이고 설정 파일은 `importScripts`로 읽는다. 근거: context7 `/websites/developer_chrome_extensions`, `/websites/developer_chrome_extensions_reference_api`(2026-12-21 확인). 빌드 도구와 라이브러리는 쓰지 않는다.

### 결정

| 결정 | 이유 | 고르지 않은 것 |
|---|---|---|
| React + TypeScript + Vite, 화면 이동은 React Router | 목록·저장 창·회원 관리처럼 상태에 따라 바뀌는 화면이 많다. 타입으로 API 계약과 어긋난 값을 빨리 찾는다 | Vue, 프레임워크 없이 HTML·JS만 사용 |
| 스타일은 확정한 시안의 `docs/mockups/style.css`를 옮겨 쓰고 UI 라이브러리는 넣지 않음 | 확정한 모양을 그대로 쓴다. 라이브러리를 넣으면 시안에 맞춰 다시 고쳐야 한다 | UI 컴포넌트 라이브러리 |
| 가짜 API는 MSW. 개발할 때, 아직 없는 API에만 사용 | 화면 코드는 실제 API를 부르는 코드 그대로 두고 바꿔 끼울 수 있다. 화면 구현을 시작할 때 필요한 API가 다 있으면 설치하지 않는다 | 화면 코드 안의 가짜 함수 |
| 화면은 백엔드가 함께 제공(Spring Boot 정적 리소스). 백엔드 이미지를 만들 때 화면도 빌드 | 화면과 API의 주소가 같아 쿠키·CSRF 설정이 단순하고, 노트북에 컨테이너와 Node가 늘지 않는다 | 별도 컨테이너(nginx). 요청 경로에 프록시가 하나 더 끼어 클라이언트 IP 판단(SEC-02)이 복잡해진다 |
| 빠른 저장의 로그인 뒤 돌아오기는 `/login?next=` + 검사 함수. 돌아갈 수 있는 곳은 `/`, `/save`, `/articles/숫자`, `/admin` 4개 화면이고, 정리한 경로와 정확히 맞을 때만 검사한 값으로 이동한다(Task 107, 2026-12-21) | 북마클릿으로 왔다가 로그인하면 저장 창으로 돌아와야 한다. 처음에는 사이트 안 전부를 허용하고 위험한 모양을 골라 막았는데, `/.//evil.example`처럼 주소 정리 뒤 바뀌는 값에 뚫렸다(PR #122 검수에서 재현). 허용 목록은 새 꼼수가 나와도 넓어지지 않는다. 경위는 `docs/guides/quick-save-login-return.md` | sessionStorage, 서버에 기억(로그인 전 DB 세션을 만든다), 저장 화면 안 로그인 폼(`/save`만 해결, 로그인 폼 중복), `location.state`(라우터의 `redirect()`에 실을 수 없다) |
| 크롬 확장이 열 주소는 git에 올리지 않는 `extension/config.js`에 적고 예시 `config.example.js`만 올린다. 아이콘은 넣지 않는다(Task 108, 2026-12-21) | 확장은 내 크롬이 폴더를 그대로 읽어 실행하므로 서버의 `.env`가 닿지 않는다. 코드와 설정 파일에 공개 도메인을 적지 않는다. 서버의 `.env`·`.env.example`과 같은 방식이라 설정 화면과 권한이 필요 없다. 비교는 `docs/guides/chrome-extension-server-address.md` | 확장 설정 화면에서 입력(`storage` 권한), 코드에 주소 고정, 환경 변수를 읽어 확장 폴더를 만드는 빌드 스크립트 |
| 휴대폰 저장은 웹 앱 매니페스트의 `share_target`(설치한 웹 앱을 공유 메뉴에 넣는 기능)으로 기존 `/save`를 연다. 방식은 GET, 서비스 워커는 두지 않는다(Task 113, 2026-12-22) | 앱을 만들거나 스토어에 올리지 않아도 되고, 저장 API·로그인·CSRF 규칙을 그대로 쓴다. 안드로이드는 주소를 `url`이 아니라 `text`나 `title`에 넣어 보내므로 글에서 주소를 고른다. 근거: context7 `/mdn/content`, https://developer.chrome.com/docs/capabilities/web-apis/web-share-target (2026-12-22 확인) | POST로 받기(서비스 워커가 필요하다), 공유하자마자 자동 저장(실수로 고른 글도 하루 한도를 쓴다), 안드로이드 앱 |

### 구현할 때 주의할 점

1. **화면만 고쳐도 백엔드 이미지를 다시 만들어야 한다.** 정적 리소스 방식의 단점으로 받아들인다.
2. **새로고침 처리**: `/admin` 같은 화면 주소에서 새로고침하면 백엔드가 `index.html`을 돌려줘야 한다. `/api`로 시작하는 주소는 여기서 빼야 없는 API가 화면으로 응답하지 않는다. 확장자가 있는 정적 파일 요청(없는 JS·CSS 등)도 `index.html`로 돌리지 않고 404로 둔다.
3. **개발할 때 주소**: Vite 개발 서버의 `server.proxy`로 `/api` 요청을 백엔드에 넘긴다(context7 `/websites/vite_dev`). `Origin` 검사(SEC-04)와 부딪히지 않는지 확인이 필요하다. 프록시는 브라우저가 붙인 `Origin`(`http://localhost:5173`)을 그대로 넘기므로, 개발 기본 허용 출처에 5173을 넣어 두었다(Task 024). 화면 연결 때 실제로 확인한다.
4. **CSRF**: Spring Security 7의 `csrf.spa()`는 `XSRF-TOKEN` 쿠키와 `X-XSRF-TOKEN` 헤더를 쓴다. 로그인과 로그아웃 뒤에는 토큰을 새로 받아야 한다(context7 `/websites/spring_io_spring-security_reference`).
5. **MSW 3은 이전 버전과 사용법이 다르다.** 설치한 버전의 문서를 확인하고 쓴다(context7 `/websites/mswjs_io`).

## 5. 아직 정하지 않은 것

| 항목 | 내용 | 정할 때 |
|---|---|---|
| 본문을 고르는 방법 | 결정됨(2026-12-17, Task 110): `tika-readability` 4.3.0으로 고르고 짧으면 기존 규칙으로 되돌린다(2절). 처음 후보 Readability4j는 마지막 버전(1.0.8)이 2021년에 나와 고르지 않았다 | 4단계 전 (Task 055·056) |
| Actuator 사용 여부 | 결정됨(2026-12-15, Task 027): 쓰지 않는다. 관리 포트는 같은 Tomcat에 연결 문을 더해 열고(ROADMAP R-09), 개발 PC 확인은 통합 테스트로 한다(R-38) | — |
