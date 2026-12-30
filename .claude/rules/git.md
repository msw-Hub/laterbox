> laterbox의 브랜치 전략과 커밋·병합 규칙이다. Git Flow를 1인 개발에 맞게 줄였다(release 브랜치 없음).
> 커밋·푸시·PR·병합·태그·브랜치 삭제는 사용자가 요청할 때만 한다.
> 근거: 명세서 DP-03(에이전트별 worktree), DP-09(한국어 Conventional Commits), IC-11(개발 PC에서 개발하고 Git으로 노트북에 배포).

## 브랜치

| 브랜치 | 역할 | 만드는 곳 | 합치는 곳 | 배포 |
|---|---|---|---|---|
| `main` | 노트북 서버에 배포된 상태. 직접 커밋하지 않는다 | — | — | 노트북에서 `main`을 받아 배포 |
| `develop` | 개발 통합. 항상 개발 PC에서 문제없이 기동되는 상태를 유지한다 | `main` | `main` (배포할 때) | 배포하지 않음 |
| `feature/*` | 기능 개발, 문서 작업 | `develop` | `develop` | 없음 |
| `hotfix/*` | 운영 중 긴급 수정 | `main` | `main`과 `develop` 둘 다 | `main` 병합 후 노트북 배포 |

- `main`과 `develop`에는 직접 커밋하지 않는다. 항상 작업 브랜치에서 합친다.
- GitHub 보호 규칙(ruleset `main-develop 보호`)이 두 브랜치를 지킨다: 삭제 금지, 강제 푸시 금지, PR로만 병합(승인 0명), CI 검사 3개 통과 필수. 관리자도 예외가 없다. 규칙을 끄거나 바꾸는 일은 개발자가 한다.

## 브랜치 이름

- 형식: `{종류}/{Task번호}-{짧은-설명}` (소문자 kebab-case, 영문)
- Task 번호는 `docs/ROADMAP.md`의 `Task XXX` 세 자리 번호를 쓴다. 여러 Task를 묶으면 첫 번호를 쓴다. 해당 Task가 없으면 생략한다.
- 예: `feature/037-job-queue-claim`, `feature/045-ssrf-address-classifier`, `hotfix/session-cookie-secure`
- 문서만 고치는 작업도 `feature/`를 쓴다 (예: `feature/docs-roadmap`).
- **Antigravity가 자기 worktree(`laterbox-ag`)에서 맡은 작업**은 `feature/ag-{Task번호}-{짧은-설명}`을 쓴다(예: `feature/ag-089-runbook-draft`). Claude 작업을 이어받을 때는 새 브랜치를 만들지 않고 Claude가 쓰던 브랜치를 그대로 쓴다(`AGENTS.md` 6절).

## 에이전트별 worktree (DP-03)

- 여러 에이전트(Claude Code 세션, 서브에이전트, Antigravity CLI)가 동시에 코드를 고칠 때는 에이전트마다 git worktree를 나눠 작업 공간이 겹치지 않게 한다.
- worktree 하나에 작업 브랜치 하나를 둔다. 같은 브랜치를 두 worktree에서 동시에 체크아웃하지 않는다.
- Orca로 워커를 띄울 때는 `--worktree new-child --name <짧은-이름>`으로 worktree를 만들게 하고, 직접 `git worktree add`로 만들지 않는다.
- 읽기 검수만 하는 에이전트(리뷰어)는 별도 worktree가 필요 없다. 리뷰어는 파일을 고치지 않고 결과를 Orca `worker_done`으로 보고하며, Claude가 `docs/REVIEW.md`에 기록한다(DP-05, `AGENTS.md` 5절).
- 할당량 소진으로 작업을 넘길 때는 같은 브랜치를 이어받기 전에 `HANDOFF.md`를 먼저 갱신한다(DP-02, DP-12). `docs/HANDOFF.md`는 로컬 파일이라 커밋하지 않는다(`.gitignore`).

## 작업 흐름

**기능 개발 (feature)**
1. `develop`을 최신으로 받은 뒤 `feature/*`를 만든다.
2. 작업 단위로 커밋한다.
3. `develop` 대상 PR을 연다. 테스트가 통과해야 병합한다.
4. **Squash merge**로 병합한다. `develop` 이력은 기능 단위 커밋 하나씩 남는다. 브랜치 삭제는 별도로 요청받은 경우에만 한다.
5. **병합 뒤 할 일도 병합 묶음안에 적어 허락을 받는다.** 개발자가 병합 뒤 상태를 직접 정하기 때문이다.
   - 메인 worktree 최신화: 커밋 안 된 변경이 있으면 멈추고 알린다. `git fetch origin` → `git switch develop` → `git merge --ff-only origin/develop`
   - 로드맵 페이지 재생성(`infra/scripts/roadmap-view.ps1 -NoOpen`, `docs/roadmap.html`, git 미추적)은 개발자가 요청할 때만 한다. 문서 PR이 병합되어 진행표가 바뀐 뒤 다시 만들면 된다.
   - Task 정리 기록(허락 없이 한다, `workflow.md`): Task 하나를 끝내는 정리로 `docs/HANDOFF.md`를 병합 후 상태로 고치고(`AGENTS.md` 6절), 진행표가 바뀌는 내용(Task 완료 표시, 진행 숫자)은 `docs/ROADMAP.md`를 바로 고치지 않고 로컬 `docs/PENDING-DOCS.md`에 적어 문서 PR로 옮긴다.

**배포 (develop → main)**
1. `develop`이 개발 PC에서 기동되고 테스트가 통과하며 해당 단계의 완료 기준(ROADMAP)을 만족하면 `main` 대상 PR을 연다.
2. **Merge commit**으로 병합한다(이력 보존).
3. 노트북에서 `main`을 받아 서비스를 다시 띄운다. 노트북에서 직접 코드를 고치지 않는다(IC-11).
4. 공개 도메인 접속, 로그인, 데모 계정 확인 등 스모크 확인 뒤 `main`에 태그를 단다.

**긴급 수정 (hotfix)**
1. `main`에서 `hotfix/*`를 만든다.
2. 수정 후 `main` 대상 PR을 열어 병합한다(Merge commit). 노트북에 배포한다.
3. 같은 수정을 `develop`에도 반영한다. 빠뜨리면 다음 배포 때 수정이 사라진다.
4. 패치 버전 태그를 단다.

## 태그

- `main`에만 단다. 형식: `vMAJOR.MINOR.PATCH`
- 첫 공개 배포(6단계 완료)를 `v0.1.0`으로 하고, 이후 기능 배포는 MINOR, hotfix는 PATCH를 올린다.
- 태그는 배포 확인을 마친 뒤 병합 커밋 해시를 지정해 단다(`git tag -a v0.1.0 -m "v0.1.0" <해시>`).

## 커밋 메시지

- 한국어, Conventional Commits, 이모지 없음 (DP-09).
- 형식: `{type}({scope}): {요약}` — scope는 `backend`, `frontend`, `infra`, `docs`, `ci` 중 하나 또는 생략.
- type: `feat`, `fix`, `refactor`, `test`, `docs`, `chore`, `ci`, `build`, `perf`, `style`
- 예: `feat(backend): 작업 큐 claim 쿼리 추가`, `fix(infra): 백업 스크립트 종료 코드 확인 누락 수정`
- Squash merge 커밋 메시지도 같은 형식으로 쓰고, PR 번호를 끝에 붙인다(예: `(#12)`).
- 커밋에 Claude 서명(`Co-Authored-By`)은 넣지 않는다. 어떤 에이전트가 무엇을 했는지는 README에 기록한다(DP-10).
- 커밋 메시지·커밋 내용에 비밀번호, 토큰, 개인키, URL의 인증 정보를 넣지 않는다.

## PR

- PR 생성과 병합은 REST API로 한다. `gh pr create`는 GraphQL 504 오류가 잦다. 본문은 파일로 넘긴다.
  - 생성: `gh api -X POST repos/msw-Hub/laterbox/pulls -f base=develop -f head=<브랜치> -f title=<제목> -F body=@<파일> --jq .number`
  - 병합: `gh api -X PUT repos/msw-Hub/laterbox/pulls/<번호>/merge -f merge_method=squash -f sha=<검수한 커밋> -f commit_title=<제목 (#번호)>`. 푸시 직후에는 405가 나므로 PR의 `mergeable_state`가 `clean`이 된 뒤 한다.
- Claude Code에서는 푸시, PR 생성·병합 명령마다 허락 창이 뜬다(`.claude/settings.json`). 허락 창은 명령 글자를 보고 뜨므로 위 형태 그대로 쓰고, `git -C <폴더> push`처럼 창을 피해 가는 형태로 바꾸지 않는다. 창을 허락받아도 묶음안을 먼저 보이는 규칙은 그대로다.
- 허락 창이 뜨는 명령은 다른 명령과 이어 붙이지 않고 따로 짧게 실행한다. 명령 설명에는 무슨 작업인지와 왜 허락이 필요한지를 쓴다(명령 글자는 개발자가 읽기 어렵다). PR은 번호만 쓰지 않고 뒤 괄호에 작업 이름을 붙인다(예: PR #61(작업 워커 실행 루프)).
- PR 본문에는 관련 Task 번호, 바꾼 내용, 실행한 테스트와 결과를 적는다.
- **GitHub Actions 검사 3개(백엔드, 프론트엔드, 비밀 값)가 모두 통과한 것을 확인한 뒤 병합한다.** 통과하기 전에는 보호 규칙이 병합을 막는다. 막혔을 때 규칙을 우회하지 않고 원인을 고친다. 결과는 이렇게 본다: `gh api repos/msw-Hub/laterbox/commits/<커밋>/check-runs --jq ".check_runs[] | [.name, .status, .conclusion] | @tsv"`
- **병합 전 리뷰와 지적 처리는 `AGENTS.md` 5절을 따른다.**
- 반영분 커밋과 병합은 각각 묶음안을 보이고 허락을 받은 뒤 한다.
- 위 PR 규칙(검수 대상 `git diff develop...<브랜치>`, Squash 병합 `merge_method=squash`)은 `feature/*` → `develop` PR 기준이다. `main` 대상 PR(배포 `develop` → `main`, `hotfix/*` → `main`)은 `git diff main...<브랜치>`로 검수하고 Merge commit으로 병합한다("작업 흐름" 절).

## 에이전트 작업 규칙

Claude Code와 Antigravity CLI 모두 지킨다(Antigravity가 Claude 작업을 이어받을 때 포함).

- 새 작업을 시작할 때 현재 브랜치를 확인하고, `main`이나 `develop`이면 위 규칙대로 작업 브랜치를 먼저 만든다(브랜치 생성도 승인 후, `workflow.md`).
- feature는 `develop`에서, hotfix는 `main`에서 만든다.
- 커밋, 푸시, PR 생성, 병합, 브랜치 삭제, 태그는 사용자가 요청할 때만 한다.
- 커밋·PR은 기능 단위로 나눈다. 성격이 다른 변경(예: 작업 가이드, 정책 반영, 에이전트 설정)을 한 커밋·한 PR에 섞지 않고 기능마다 브랜치·커밋·PR을 따로 만든다. 작업 PR에는 코드와 테스트만 넣는다. 예외로 그 PR의 코드와 어긋나면 안 되는 문서는 함께 넣는다: PRD에 새로 정한 결정 줄(모든 작업의 기준), Flyway 마이그레이션과 맞추는 `docs/ERD.md`(`docs.md`), 개발자가 확정한 `docs/API.md` 계약 변경(`AGENTS.md` 3절). 진행표·DEVLOG·REVIEW·TECH처럼 바로 고치지 않아도 되는 문서는 로컬 `docs/PENDING-DOCS.md`에 그때그때 적어 두고, 세션을 바꾸거나 개발자가 그날 작업을 마칠 때 문서 PR 하나로 반영한다(`.claude/rules/docs.md`). 문서 PR도 평소처럼 검수한다.
- 커밋·PR·병합은 실행 직전에 묶음안(브랜치, 파일 목록, 커밋 메시지)을 보이고 사용자 허락을 받는다. 작업 계획 승인에 커밋이 포함돼 있어도 실행 직전에 다시 묻는다.
- hotfix를 `main`에 병합했다면 `develop` 반영이 남아 있는지 사용자에게 알린다.
- `.env`, 개인키, 백업 파일(`*.age`), 덤프 파일은 커밋하지 않는다. 발견하면 커밋 전에 사용자에게 알린다.
