# AGENTS.md

laterbox(나중에 읽기 서비스)에서 일하는 모든 AI 에이전트(Claude Code, Antigravity CLI)가 함께 지키는 규칙의 원본이다(PRD DP-01). Claude Code는 `CLAUDE.md`에서 이 파일을 가져오고, Antigravity CLI도 이 파일을 읽는다.

## 1. 프로젝트

외부 웹 콘텐츠를 수집해 비동기 작업으로 가공하고 로컬 AI로 요약하는 개인용 아카이빙 서비스다. 신입 백엔드 포트폴리오용이며, 핵심은 클라우드 없이 집 노트북에 직접 배포(그래서 필요한 SSRF 방어), 로컬 LLM(그래서 필요한 중단·재시작에도 일관된 작업 큐), NAS 백업과 실제 복구, 여러 AI 도구 협업이다(PRD 1.1).

- 요구사항: `docs/PRD.md` (유일한 기준)
- 진행표: `docs/ROADMAP.md` (단계 0~7, Task 번호)
- 문서 체계와 근거 우선순위: `.claude/rules/docs.md`
- 언어: 문서·주석·로그·UI 문자열은 한국어, 식별자는 영어. 커밋은 한국어 Conventional Commits(DP-09)
- 폴더 구조(2026-12-11 개발자 결정, Task 017). `backend/`와 `frontend/`는 각 프로젝트를 만들 때 생긴다
  - `backend/`: Spring Boot
  - `frontend/`: React + TypeScript + Vite
  - `infra/`: docker-compose, 스크립트
  - `docs/`: 문서, 확정 시안(`docs/mockups/`)

## 2. 공통 작업 원칙

- **승인 후 행동**: 파일 생성·수정·삭제, 상태를 바꾸는 명령, 다른 에이전트 시작은 사용자 승인을 받은 뒤에 한다. 먼저 무엇을, 누가, 어디에 할지 계획을 보이고 멈춘다. Orca로 위임받은 작업은 위임된 범위가 곧 승인 범위이며, 그 밖은 하지 않는다. 예외: 병합 전 검수 맡기기, 리뷰의 소규모 지적 반영(5절), 로컬 `docs/HANDOFF.md` 갱신(6절).
- **한국어로 답한다(2026-12-13 사용자 결정)**: 사용자에게 하는 답변, 진행 설명, 질문, 작업 계획, 명령 실행 허락을 요청하는 이유, Orca 보고는 모두 한국어로 쓴다. 지시나 도구 출력이 영어여도 같다(Orca가 자동으로 넣는 영어 안내 포함). 파일 경로, 명령어, 코드 식별자, 오류 메시지 원문은 그대로 둔다.
- **사실만 쓴다**: PRD에 없는 기능·수치·일정을 지어내지 않는다. 확인하지 못한 것은 "미확인"으로 쓴다. 라이브러리 API는 기억이 아니라 공식 문서로 확인한다(`.claude/rules/versions.md`).
- **실행해서 확인한다**: 구현 후 테스트를 실제로 돌리고 결과(실패 포함)를 있는 그대로 보고한다.
- **보안**: 비밀 값을 쓰지 않고, NAS·노트북 서버·사용자 PC 프로그램은 허락 없이 건드리지 않는다(`.claude/rules/security.md`).
- **커밋·푸시·PR·병합·태그·브랜치 삭제는 사용자가 요청할 때만** 한다(`.claude/rules/git.md`).
- 환경별 함정(PowerShell 5.1 등)은 `.claude/rules/environment.md`를 따른다.

### 코드 주석과 로그

Claude와 Antigravity가 같은 기준으로 쓰도록 여기에 둔다. 코드를 쓰거나 검수할 때는 `.claude/rules/backend.md`(백엔드), `frontend.md`(프론트엔드), `testing.md`(테스트)를 먼저 읽고 함께 따른다. Antigravity는 이 파일들을 자동으로 읽지 않으므로 직접 연다.

- 주석·로그·예외 메시지·UI 문자열은 한국어, 클래스·함수·변수명은 영어.
- 자명한 코드(단순 getter/setter 등)에는 주석을 달지 않는다.
- 메서드·함수 위에 "무엇을 하는지" 한 줄 요약을 단다.
- 여러 단계로 이어지는 로직은 단계마다 번호 주석으로 흐름을 나눈다(예: `// 1. 대기 작업 하나를 잠그고 가져온다`, `// 2. 외부 요청은 트랜잭션 밖에서 한다`). 번호는 메서드 안에서 1부터 위에서 아래로 센다. "이 단계가 흐름에서 맡은 일"을 쓴다.
- 필드나 코드 묶음 옆에는 의미를 짧게 적는다(예: `leaseUntil // 작업 점유 만료 시각`).
- 동작이 직관적이지 않으면 "왜 그런지"를 남긴다.
- 쓰지 않게 된 코드는 삭제보다 주석 처리로 남긴다.
- 로그는 심각도를 구분한다: 정상 흐름 `info` / 예상 가능한 실패 `warn` / 예외 상황 `error`. 비밀 값·본문은 남기지 않는다(SEC-08).

## 3. 역할 분담 (PRD 9.1)

| 주체 | 맡는 일 | 하지 않는 일 |
|---|---|---|
| 개발자 | 설계·검증·핵심 판단, 테스트 시나리오 확정(DP-06), 백엔드·프론트엔드 프로젝트 생성(DP-11), 승인 | — |
| Claude Code (메인 세션) | 지휘: 계획, 서브에이전트·Antigravity에 작업 위임, 결과 확인, 사용자 보고. 구현·기록·검수 결과 처리는 직접 하지 않고 맡긴다(2026-12-12 사용자 결정, 메인 컨텍스트 절약). 맡길 곳이 없거나 몇 줄짜리 수정이면 직접 한다 | 사용자 승인 없는 실행 |
| Claude 서브에이전트 | `backend-dev`(백엔드), `frontend-dev`(프론트), `infra-dev`(운영), `doc-writer`(기록), `roadmap-writer`(로드맵), `api-contract`(API 계약 문서 작성·수정), `review-handler`(검수 결과 처리·`docs/REVIEW.md` 기록, 5절) — 정의는 `.claude/agents/` | 맡은 작업 공간 밖 수정, 리뷰 |
| Antigravity CLI | 읽기 검수(Claude 결과물 리뷰), API 계약 대조(`api-contract`), 문서 초안(`docs/DEVLOG.md`, 사용자가 맡긴 `docs/guides/` 문서. 4절 "메인 worktree 문서 초안"), 자잘한 작업(조사, 단순 수정), Claude 할당량 소진 시 작업 이어받기(6절) | 리뷰하면서 코드 고치기(DP-05), 위임 범위 밖 작업 |

- Antigravity가 구현한 부분은 Claude가 리뷰한다(9.1).
- 리뷰어는 코드를 고치지 않는다. 지적만 하고, 반영은 구현 담당이 한다(DP-05).
- **API 계약 대조(2026-12-13 사용자 결정).** API를 만들거나 바꾼 Task, 화면에 API를 연결한 Task는 커밋 전에 `docs/API.md`와 대조한다. **대조는 Antigravity의 `api-contract`(`.agents/agents/api-contract.md`, 모델 Gemini 4 Neon (High))가 맡고**, `docs/API.md` 작성·수정은 Claude의 `api-contract`(`.claude/agents/api-contract.md`)가 맡는다. Antigravity가 구현한 API는 Claude의 `api-contract`가 대조한다(자기 구현을 스스로 대조하지 않는다). 어긋난 곳은 구현 담당이 고치고 다시 대조한다. 계약을 바꿔야 하면 개발자가 확정한 뒤 `docs/API.md`를 먼저 고친다. 이 대조는 PR 검수(5절)를 대신하지 않는다.

## 4. 작업 공간 (git worktree, DP-03)

git 저장소를 만든 뒤 적용한다. 브랜치 규칙은 `.claude/rules/git.md`.

| worktree | 쓰는 주체 | 브랜치 | 언제 |
|---|---|---|---|
| `laterbox` (메인) | Claude 메인 세션과 그 서브에이전트 | `develop`, `feature/*` | 항상 |
| `laterbox-ag` | Antigravity | `feature/ag-*` | Antigravity가 파일을 고치는 자잘한 작업을 맡을 때 |
| `laterbox-fe` | `frontend-dev` | `feature/*` (프론트) | 백엔드 작업과 프론트 작업을 동시에 진행할 때만 |

- **한 worktree에는 한 번에 한 주체만 쓴다.** 같은 브랜치를 두 worktree에서 동시에 체크아웃하지 않는다.
- worktree는 Orca가 만들게 한다(`worker-start --worktree new-child --name <이름>`). 직접 `git worktree add`로 만들지 않는다.
- **읽기 검수는 worktree를 따로 두지 않는다.** Antigravity는 검수 대상 파일을 읽기만 한다.
- **메인 worktree 문서 초안(2026-12-12 사용자 결정).** Antigravity가 `docs/DEVLOG.md`·사용자가 맡긴 `docs/guides/` 문서 초안을 쓸 때는 `laterbox-ag`를 만들지 않고 메인 worktree의 현재 작업 브랜치에서 그 파일만 고친다. 조건: Claude가 지시를 보낸 뒤 결과 보고(`worker_done`)를 받을 때까지 메인 worktree를 고치지 않는다(한 worktree 한 주체). Antigravity는 브랜치를 바꾸지 않고, 커밋하지 않으며, 지시에 적힌 파일 밖은 고치지 않는다. Claude는 `git diff`로 확인한 뒤 커밋 묶음안을 올린다. 인수인계 중(6절)에는 6절 3항의 문서 제한이 우선한다.

## 5. 리뷰 흐름 (DP-05)

리뷰 규칙의 원본은 이 절이다. `.claude/rules/git.md` PR 절은 이 절을 따른다(Antigravity는 `.claude/rules/`를 자동으로 읽지 않는다).

1. **병합 전 리뷰가 기본이다(2026-12-11 사용자 결정).** `develop` 대상 PR을 만들면 병합 전에 다른 에이전트의 읽기 검수를 받는다. `main` 대상 PR(배포 `develop` → `main`, `hotfix/*` → `main`)도 같다. 사용자가 "병합 전 리뷰를 받는다"고 정했으므로, PR을 만든 뒤 검수를 맡기는 일은 따로 승인을 받지 않는다. 사용자가 특정 PR을 "리뷰 없이"라고 하면 그 PR은 검수를 맡기지 않는다.
   - Claude가 구현한 PR은 Orca로 Antigravity에 맡긴다.
   - Antigravity가 구현한 PR(`feature/ag-*`, 인수인계 중 작업)은 Claude가 리뷰한다(PRD 9.1).
2. 검수 지시에는 대상 diff(`develop` 대상은 `git diff develop...<브랜치>`, `main` 대상은 `git diff main...<브랜치>`), 근거 문서(PRD 절), "파일을 고치지 말 것", "`docs/REVIEW-FORMAT.md`를 읽고 그 양식대로 보고할 것"을 적는다. 화면 파일이 바뀐 PR이면 `.agents/skills/ui-review/SKILL.md`의 점검표로도 보라고 적는다(2026-12-13 사용자 결정). Antigravity는 결과를 Orca 보고(`worker_done`)로 돌려준다. **보고는 `docs/REVIEW-FORMAT.md` 2절 양식을 그대로 채운다(2026-12-13 사용자 결정).** 제목·순서·표의 열을 바꾸지 않고, 내용이 없으면 "없음"이라고 쓴다.
   - **외부 유출 점검은 모든 PR 검수에 넣는다(2026-12-13 사용자 결정).** 리뷰어는 아래 항목마다 "없음" 또는 "있음(파일:줄)"으로 보고한다. 찾은 값은 보고와 기록에 그대로 옮기지 않고 종류와 위치만 적는다. 커밋 작성자 메일은 점검 대상이 아니다.
     1. 비밀번호, 토큰, API 키, 개인키, URL 속 인증 정보
     2. 실제 IP 주소와 외부 접속 주소(QuickConnect, DDNS, tailnet 전체 주소)
     3. 문서·코드 속 이메일, 사람 이름, 가족 계정 이름
     4. NAS의 실제 공유 폴더·계정 이름, Windows SID(모든 Windows에서 같은 표준 SID는 제외)
     5. 하나로는 무해해도 합치면 집 네트워크나 장비에 접근하는 데 도움이 되는 정보
   - **읽는 범위: 바뀐 부분을 중심으로 읽고, 판단에 필요한 만큼 넓힌다(2026-12-15 사용자 결정).**
     1. diff를 먼저 읽고, 바뀐 줄이 속한 절이나 함수를 읽는다.
     2. 다른 파일은 바뀐 내용이 맞는지 판단하는 데 필요할 때 읽는다. 검색으로 해당 절이나 함수를 찾아 그 부분만 읽는다.
     3. 파일을 통째로 읽는 것은 새 파일이거나, 구조가 크게 바뀌었거나, 일부만 읽어서는 판단할 수 없을 때다.
     4. 보안(인증·권한·세션·CSRF·외부 URL 요청·본문 정제(XSS)·포트 분리·백업 암호화 등), 작업 큐, DB 마이그레이션 관련 코드나 설정이 바뀌면 그 코드를 부르는 쪽(마이그레이션은 해당 테이블을 쓰는 엔티티·쿼리, 보안 설정은 보호 대상 경로)과 관련 테스트까지 읽는다. 시간을 줄이려고 이 범위를 좁히지 않는다.
     5. 지시에 "이미 확인함"으로 적힌 항목은 전부 다시 하지 않고 일부만 골라 확인한다. 어긋난 것이 나오면 전부 확인한다. 보안 항목과 외부 유출 점검은 줄이지 않는다.
     6. 저장소의 테스트와 스크립트는 지시에 적힌 것만 실행한다(지시에 "없음"이면 실행하지 않는다).
3. Claude 쪽이 그 결과와 처리 내용을 `docs/REVIEW.md`에 기록한다. 두 에이전트가 같은 폴더에 동시에 쓰는 일을 막기 위해서다. 보통은 메인 세션이 `review-handler` 서브에이전트에 보고 대조·소규모 건 반영·기록을 맡기고, 짧은 요약만 받아 사용자에게 보고한다(2026-12-12 사용자 결정). 그 밖의 담당(다른 서브에이전트, Antigravity)은 `REVIEW.md`를 직접 고치지 않는다.
4. 사용자가 Antigravity에 직접 검수를 시킨 경우에는, Claude가 그 worktree에서 작업 중이 아닐 때만 Antigravity가 `docs/REVIEW.md`에 직접 쓴다.
5. **지적 처리 기준(2026-12-11 사용자 결정).** 지적은 둘로 나눈다. 애매하면 판단이 필요한 건으로 본다.
   - **소규모 건 → 바로 고치고 보고한다.** 사용자 승인 없이 고쳐도 된다(`.claude/rules/workflow.md`의 예외). 그 PR 브랜치에서 고치고, 고칠 파일의 담당 에이전트(`.claude/rules/docs.md` 담당 표)를 불러도 된다.
     - 문서: 오타, 숫자·번호·상태 표기 불일치, 확인된 사실로 고치는 표현, 어느 쪽이 맞는지 명백한 어긋남(상위 문서나 확정된 결정과 다른 것, 이미 병합된 파일을 "작성 중"으로 둔 것 같은 오래된 상태 표기)
     - 코드: 동작·API·보안·테스트 결과를 바꾸지 않는 것(주석·로그 문구의 오타, 이름 오타, 사용하지 않는 import)
   - **사용자가 알아야 하거나 판단이 필요한 건 → 고치지 않고 선택지와 추천을 붙여 묻는다.**
     - 요구사항·범위·설계 결정, PRD 변경, 보안 정책, 일정, 규칙 파일끼리의 충돌, 어느 쪽이 맞는지 판단이 필요한 문서 간 어긋남(`.claude/rules/docs.md` 근거 우선순위)
     - 코드의 로직·API·테스트를 바꾸는 것, 버그 수정, 리팩터링
     - 지적이 타당한지 애매한 것
6. 반영분 커밋과 병합은 각각 묶음안(브랜치, 파일, 커밋 메시지)을 보이고 사용자 허락을 받은 뒤 한다(`.claude/rules/git.md`).

## 6. 인수인계: Claude 할당량이 소진될 때 (DP-02, DP-12)

할당량이 완전히 바닥나면 Claude는 문서를 쓸 수 없다. 그래서 **미리 써 두는 것**이 원칙이다.

**`docs/HANDOFF.md`는 git에 올리지 않는 로컬 파일이다(2026-12-12 사용자 결정, `.gitignore`).** 커밋·PR·검수 없이 바로 고친다. 같은 PC의 메인 worktree(`laterbox`)에 하나만 두고, 인수인계(6절) 때도 메인 worktree에서 읽고 쓴다. 별도 worktree(`laterbox-ag`·`laterbox-fe`)에는 이 파일이 없고 Antigravity는 작업 폴더 밖을 읽지 못하므로, 필요한 상태는 지시문에 담아 넘긴다. 담는 것은 지금 상태(브랜치·worktree, 진행 중인 Task, 다음 할 일, 커밋 안 된 변경, 주의할 점)뿐이다. 결정·진행 숫자는 ROADMAP·PRD에, 남길 만한 인수인계 사례와 결과는 `docs/DEVLOG.md`에 적는다. 파일이 없으면 새로 만든다.

**Claude가 평소에 하는 것**
1. Task를 하나 끝낼 때마다 `docs/HANDOFF.md`를 최신으로 유지한다(작업 중 브랜치·worktree, 진행 중인 Task 번호, 다음 할 일 순서, 주의할 점, 건드리면 안 되는 것).
2. 사용자가 사용량이 높다고 알려 주면(상태줄 5h 사용량 80% 이상 기준) 진행 중인 단위를 안전한 지점에서 멈추고 `docs/HANDOFF.md`를 최종 갱신한 뒤 작업을 멈춘다.
3. 커밋되지 않은 변경이 있으면 `HANDOFF.md`에 파일 목록과 상태를 적는다. 커밋은 사용자 요청이 있을 때만 한다.

**Antigravity가 이어받을 때**
1. 사용자가 Antigravity에 "HANDOFF.md 읽고 이어가"라고 지시한다. Claude는 이때 작업하지 않으므로 Claude가 쓰던 worktree와 브랜치를 그대로 이어서 쓴다.
2. 시작 전에 `AGENTS.md`(이 파일), `docs/HANDOFF.md`, `docs/ROADMAP.md`의 해당 Task, 관련 `docs/PRD.md` 절을 읽는다.
3. 이어받는 범위와 판단 기준:
   - **영역**: PRD 9.1에 따라 백엔드 작업(`[B]` Task)을 이어받는다. 프론트·운영 Task는 사용자가 이어받으라고 직접 지시한 경우에만 한다.
   - **승인**: 사용자가 "HANDOFF.md 읽고 이어가"라고 지시하면 `HANDOFF.md`의 "다음 할 일"에 적힌 일은 승인된 것으로 본다. 그 밖의 일, 새 Task 시작, 범위 변경, 새 설계 결정은 멈추고 사용자에게 묻는다.
   - **문서**: `docs/HANDOFF.md`의 "Antigravity 작업 기록" 절에만 쓴다. `ROADMAP.md`, `DEVLOG.md`, `TECH.md`, `REVIEW.md`는 고치지 않고 반영할 내용을 작업 기록에 적어 둔다. Claude가 돌아온 뒤 반영한다(평소의 문서 초안 예외는 4절이지만 인수인계 중에는 이 항이 우선한다).
   - **브랜치**: Claude가 쓰던 브랜치를 그대로 쓴다. 다음 Task로 넘어가야 하면 새 브랜치를 만들지 말고 멈추고 사용자에게 묻는다(`.claude/rules/git.md` "에이전트 작업 규칙").
   - **문서 확인**: context7을 쓸 수 없으면 공식 문서 사이트에서 확인하고 출처를 적는다(`.claude/rules/versions.md` 4절).
4. 이 파일의 2절(승인, 사실, 실행 확인, 보안, 커밋 규칙, 주석)을 Claude와 똑같이 지킨다. `.claude/rules/*.md`도 읽고 따른다.
5. 한 일은 `docs/HANDOFF.md`의 "Antigravity 작업 기록" 절에 남긴다(날짜, Task 번호, 바꾼 파일, 실행한 테스트와 결과, 남은 일, 다른 문서에 반영할 내용).
6. Antigravity가 구현한 코드는 Claude가 돌아온 뒤 리뷰하고, 결과를 `docs/REVIEW.md`에 기록한다.

**Claude가 돌아왔을 때**
1. 사용자가 Claude에게 복귀를 알리면, Antigravity는 진행 중인 단위를 마무리하고 `HANDOFF.md`를 갱신한 뒤 멈춘다.
2. Claude는 `HANDOFF.md`와 Antigravity가 바꾼 내용(`git diff`, `git status`)을 읽고 이어서 작업한다. Antigravity 작업분은 리뷰해 결과를 사용자에게 보고한다.

## 7. Antigravity CLI 참고

- 자기 설정 폴더(`~/.gemini/antigravity-cli/`)를 읽지 못한다. 필요한 파일은 프로젝트 폴더 안에 둔다.
- Orca 명령을 실행할 때마다 허락 프롬프트가 뜬다. 허락은 Claude 메인 세션이 맡긴 일의 범위 안에서 하거나(2026-12-13 사용자 결정, `CLAUDE.md`), 사용자가 그 창에서 한다.
- 이 파일은 Antigravity 세션이 시작될 때 자동으로 읽힌다(2026-12-11 검수에서 확인, PRD 12장). 그래서 `GEMINI.md`는 두지 않는다.
- 익힌 기능과 사용법은 `docs/ANTIGRAVITY-NOTES.md`에 남긴다(DP-13).
