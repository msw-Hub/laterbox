# 버전 관리 규칙

버전을 잘못 고르거나 모르는 사이에 바뀌는 일을 막는다. 기준은 `docs/TECH.md`의 버전 표다(1단계 Task 095에서 생성).

## 1. 정하기

- 라이브러리·도구 버전은 `docs/TECH.md` 버전 표에 근거와 함께 기록한다: 라이브러리 / 버전 / Spring Boot BOM 관리 여부 / 호환 조건(Java 버전 등) / 근거(context7 ID, 공식 문서 주소) / 확인일.
- 버전 표에 없는 라이브러리를 새로 추가하려면 후보와 근거를 표로 올려 승인받은 뒤 버전 표에 먼저 넣는다.
- 버전을 올리거나 내리는 일은 별도 Task로 만들고 승인을 받는다.

## 2. 고정하기

- Spring Boot BOM이 관리하는 라이브러리는 버전을 직접 적지 않고 BOM을 따른다.
- BOM 밖 라이브러리는 Gradle 버전 카탈로그 `gradle/libs.versions.toml` 한 곳에만 버전을 적는다. `build.gradle`에 버전 문자열을 흩어 쓰지 않는다.
- Gradle wrapper 버전과 JDK 버전(toolchain)을 고정한다.
- Docker 이미지는 `latest`를 쓰지 않고 태그를 고정한다(PostgreSQL, Ollama, 백업 컨테이너 등).
- 동적 버전(`+`, `latest.release`, 범위 지정)을 쓰지 않는다.
- Gradle 의존성 잠금(lockfile)은 쓰지 않는다(2026-12-11 사용자 결정).

## 3. 확인하기

- 실제로 쓰이는 버전과 선택 이유는 `.\gradlew.bat dependencyInsight --dependency <이름> --configuration runtimeClasspath`로 확인한다.
- `infra/scripts/check-versions.ps1`(Task 095 이후 생성)로 Java, Gradle, Docker·Compose, 컨테이너 이미지, Claude Code·Antigravity CLI·Orca 버전을 출력해 버전 표와 비교한다.
- 단계를 마칠 때마다 이 결과를 `docs/DEVLOG.md`에 남긴다(DP-15). 노트북에 배포할 때도 실행해 개발 PC 결과와 비교한다(IC-11).

## 4. 에이전트가 지킬 것

- 코드를 쓰기 전에 `docs/TECH.md` 버전 표와 빌드 파일의 실제 버전을 확인한다. 기억으로 버전이나 API를 단정하지 않는다.
- 라이브러리 API·설정은 context7로 그 버전의 문서를 확인한다. 버전 지정 ID(`/org/project/vX.Y`)가 있으면 우선 쓴다.
- context7을 쓸 수 없는 에이전트(Antigravity 등)나 context7에 문서가 없을 때는 공식 문서 사이트에서 해당 버전 문서를 확인하고, 보고나 기록에 출처 주소를 적는다. 둘 다 안 되면 "미확인"으로 두고 진행 여부를 사용자에게 묻는다.
- 확인하지 못한 것은 "미확인"으로 쓰고, 확인된 것처럼 쓰지 않는다.
- 메이저 버전이 바뀐 라이브러리(예: Spring Boot 4.x)는 이전 메이저의 예제를 그대로 쓰지 않는다.
