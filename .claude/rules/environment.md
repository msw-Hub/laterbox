# 개발 환경과 Windows 함정

## 환경 구분

| 환경 | 용도 | 규칙 |
|---|---|---|
| 개발 PC (Windows 11) | 개발·테스트. Docker Desktop으로 DB와 통합 테스트를 돌린다 | 모든 구현·테스트는 여기서 먼저 끝낸다 |
| 노트북 서버 (갤럭시북3 프로, Windows 11 Home) | 운영 | Git으로 `main`을 받아 배포만 한다. 노트북에서 직접 코드를 고치지 않는다(IC-11). 명령 실행은 사용자 허락 후 |
| NAS | 백업 저장만 | 허락 없이 접근하지 않는다(`security.md`) |

명령이나 검증 절차를 쓸 때는 어느 환경에서 실행하는지 적는다.

## PowerShell 5.1 함정

터미널 명령은 PowerShell 기준으로 제시한다(사용자가 cmd를 요구하면 cmd).

- **`;`로 명령을 이으면 앞 명령의 실패가 뒤 명령의 성공에 가려진다.** 빌드·테스트·린트는 각각 따로 실행해 종료 코드를 확인한다.
- **네이티브 프로그램 인자에 큰따옴표가 들어가면 깨진다.** 긴 텍스트는 파일로 넘긴다(예: Orca `--spec-file`, `--body-file`, `git commit -F`).
- **네이티브 프로그램 사이의 바이너리 파이프가 깨진다.** `pg_dump | age`처럼 바이너리를 파이프로 넘기는 일은 컨테이너 안(bash)에서 한다(PRD 7.1, IC-12).
- **한글이 들어간 `.ps1`은 UTF-8 BOM으로 저장한다.** BOM이 없으면 PowerShell 5.1이 시스템 코드 페이지(CP949)로 읽어 한글이 깨진다.
- **git 설정 파일(`.gitignore`, `.gitattributes`)은 BOM 없이 저장한다.** BOM이 있으면 git이 첫 줄을 주석으로 알아보지 못한다(`is not a valid attribute name` 경고). PowerShell 5.1의 `Out-File -Encoding utf8`·`Set-Content -Encoding utf8`은 BOM을 붙이므로 이 파일들에는 쓰지 않는다.
- `Set-Content`·`Add-Content`는 기본 인코딩이 ANSI다. 다른 도구가 읽을 파일은 `-Encoding utf8`을 붙인다.
- 표준 입력으로 받은 UTF-8 JSON은 `[Console]::In` 대신 UTF-8 `StreamReader`로 읽는다.

## Docker

- Docker Desktop은 사용자 허락 없이 켜지 않는다. 꺼져 있으면 멈추고 켜 달라고 요청한다.
- PostgreSQL, Ollama는 호스트 포트를 공개하지 않는다(PRD 8장, IC-03, 11.1). 기본 `docker-compose.yml`에는 포트 매핑을 넣지 않는다.
- 개발 PC에서 DB 도구로 접속해야 할 때만 개발용 오버라이드 파일(`docker-compose.dev.yml`)로 `127.0.0.1`에만 매핑한다. 이 파일은 노트북 서버에서 쓰지 않는다.
- 자신이 띄운 프로세스·컨테이너만 종료한다. `node`·`java` 프로세스를 이름으로 전부 끄지 않는다(MCP 서버도 node로 돈다).

## 에이전트 도구 함정

- 새로 만든 에이전트·스킬은 세션을 다시 시작해야 로드된다(`workflow.md`).
- Antigravity CLI는 자기 설정 폴더(`~/.gemini/antigravity-cli/`)를 읽지 못한다. Antigravity에 맡길 파일은 프로젝트 폴더 안에 둔다.
- Antigravity 워커가 orca 명령을 실행할 때 Antigravity 창에 허락 프롬프트가 뜰 수 있다. 보고가 늦으면 먼저 이 프롬프트를 확인한다. 맡긴 일의 범위 안이면 Claude 메인 세션이 `orca orchestration approve`로 허락한다(`CLAUDE.md`).
