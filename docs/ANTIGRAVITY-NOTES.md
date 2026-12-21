# ANTIGRAVITY-NOTES

## 1. 이 문서가 무엇인지

이 문서는 laterbox에서 Antigravity CLI(Google의 터미널용 AI 코딩 에이전트, 명령어 `agy`)를 쓰면서 익힌 기능과 사용법을 모은 기록이다(PRD DP-13). Claude Code의 스킬·상태줄·명령어에 해당하는 Antigravity 기능이 무엇인지, Orca(여러 에이전트를 한 화면에서 지휘하는 도구) 안에서 쓸 때 어떤 제약이 있는지를 정리한다.

- 출처: 2026-12-11 Orca로 Antigravity CLI(Gemini 4 Neon 모델)에게 맡긴 ROADMAP Task 013 조사 보고, 그리고 그 전에 Claude Code가 직접 겪은 사실(7절).
- 보고에서 "미확인"으로 표시된 항목은 그대로 "미확인"으로 둔다. 확인되면 날짜와 함께 고친다.
- 여기 적힌 경로 중 `~`는 사용자 홈 폴더를 뜻한다.

## 2. 지침 파일 자동 로드와 우선순위

지침 파일은 에이전트가 세션을 시작할 때 자동으로 읽어 들이는 규칙·스킬 파일을 말한다.

### 2.1 자동 탐색 위치

내장 문서 `agy-customizations/SKILL.md`와 `docs/rules.md` 기준이다.

1. 워크스페이스(작업 폴더): 현재 폴더에서 git 저장소 루트까지 위로 올라가며 찾는다.
   - `AGENTS.md`
   - `GEMINI.md` (그 파일이 있는 폴더와 하위 폴더에 적용)
   - `.agents/rules/*.md`, `.agents/rules.json`
   - `.agents/skills/*/SKILL.md`, `.agents/skills.json`
   - 커스터마이징 루트 폴더 이름은 `.agents/`, `.agent/`, `_agents/`, `_agent/` 중 하나를 쓸 수 있다.
   - `.agents/workflows/`: 형식 **미확인**.
2. 전역(모든 프로젝트 공통):
   - 커스터마이징(규칙·스킬·MCP): `~/.gemini/config/`
   - CLI 설정: `~/.gemini/antigravity-cli/settings.json`

### 2.2 우선순위 (높은 것부터)

1. 워크스페이스 프로젝트 파일
2. 워크스페이스 선언형 JSON(`skills.json`, `plugins.json`)
3. 전역(`~/.gemini/config/`)
4. 내장
5. 전역 선언형 JSON

### 2.3 크기 제한

- 같은 경로의 규칙은 중복 제거된다.
- 파일 하나당 24,000바이트까지.
- 규칙 합계 20,000토큰까지. 넘으면 본문 대신 파일 경로만 알려 주는 포인터로 강등된다.
- 스킬은 이름·설명만 먼저 주입되고, 필요할 때 본문을 읽는다.

### 2.4 이 프로젝트에서 실제로 확인한 것

- 프로젝트 루트 `AGENTS.md` 전문이 세션 시작 시 자동 주입된다.
- 사용자 전역 `.agents/skills/orchestration/SKILL.md`와 내장 스킬 6종(`agy-customizations`, `antigravity-guide`, `conversations`, `run-workflow`, `swarm_monitor`, `swarm_pane`)은 이름·설명만 주입된다.
- `.claude/rules/*.md`, `.claude/agents/*.md`는 자동 로드되지 않는다. 필요하면 직접 읽어야 한다.
- 결정(2026-12-11): `GEMINI.md`는 두지 않는다. 공통 규칙은 `AGENTS.md` 하나로 운영한다.

## 3. Claude Code와 Antigravity 기능 대응표

| Claude Code | Antigravity CLI | 비고 |
|---|---|---|
| 스킬 | Skills: `.agents/skills/<name>/SKILL.md`(frontmatter에 `name`·`description`) 또는 `~/.gemini/config/skills/` | |
| 슬래시 명령 | TUI(터미널 화면) 슬래시 명령: `/help`, `/plan`, `/compact`, `/config`, `/permissions`, `/statusline`, `/agents`, `/usage`, `/exit` 등. 그 밖에 `/goal`, `/learn`, `/schedule`, `/browser` 등 | |
| 서브에이전트 | 도구 `define_subagent`·`invoke_subagent`·`manage_subagents`, `agy agent`(목록), `agy --agent <이름>`, `/agents` | 기본 제공: `self`, `research`, `image-generator` |
| 훅(정해진 시점에 자동 실행되는 명령) | `hooks.json`(`.agents/hooks.json` 또는 `~/.gemini/config/hooks.json`) | 이벤트: `SessionStart`, `PreToolUse`, `PostToolUse`, `PreInvocation`, `PostInvocation`, `Stop`. `type: "command"`만 지원, 동기 실행, 오류 시 fail-open(훅이 실패해도 작업은 계속 진행) |
| 상태줄 | `settings.json`의 `statusLine`(`type: "command"`, `command`) 또는 `usageIndicators`, `/statusline` | 스크립트는 표준 입력(stdin)으로 세션·할당량 JSON을 받는다. 이 프로젝트에서는 Claude Code와 같은 2줄 형식으로 설정했다(ROADMAP Task 004) |
| 규칙 파일 | `AGENTS.md`, `GEMINI.md`, `.agents/rules/*.md` | 경로별 글롭(파일 경로 패턴) 적용 지원 여부 **미확인**. `trigger: always_on`/`model_decision` 언급만 확인 |
| 메모리 | **미확인** | 대화별 산출물은 `<appDataDir>/brain/<conversation-id>/`에 남는다. `/learn` 안내는 있으나 저장 위치 **미확인** |
| MCP(외부 도구 연결 규약) | `agy mcp add/remove/list/enable/disable`, `~/.gemini/config/mcp_config.json` | Stdio·Streamable HTTP 지원, 구형 HTTP+SSE 미지원. 현재 context7 MCP 미연결 |
| 계획 모드 | `agy --mode plan`(그 밖에 `accept-edits`, `auto`), `/plan` 또는 Shift+Tab | |
| 권한 | `settings.json`의 `permissions`(`allow`/`deny`/`ask`, `action(target)` 형식), `toolPermission`, `/permissions`, `--sandbox`, `--dangerously-skip-permissions` | 우선순위 Deny > Ask > Allow. `command(...)`는 토큰 접두사 매칭. Windows 터미널 샌드박스 기본 활성 |
| 세션 이어가기·압축 | `agy -c`(`--continue`), `agy -r <id>`, `agy conversations list/clean/compact`, `/compact` | compact는 원본 백업을 남긴다 |
| 모델 선택 | `agy models`, `agy --model <모델>`, `agy --effort <none\|low\|medium\|high\|xhigh\|max>`, 세션 중 설정 화면 | |

## 4. Google AI Pro 사용량 확인

Google AI Pro는 Antigravity를 쓰는 구독 요금제다.

### 4.1 한도 구조

- 5시간 롤링 한도(최근 5시간 기준으로 계속 다시 계산)와 주간(7일) 한도가 있다.
- 모델 풀(Gemini 계열 / 타사 모델 계열)별로 따로 계산된다.
- 정확한 수치는 비공개다(**미확인**).

### 4.2 확인 방법

1. `agy usage` (`--json`으로 JSON 출력)
2. 세션 안에서 `/usage`
3. 상태줄 설정 `usageIndicators: ["context","quota","reset"]`
4. 커스텀 상태줄 스크립트가 받는 JSON의 `quota.gemini-5h`·`quota.gemini-weekly` 항목. 각각 `remaining_fraction`(남은 비율, 0~1)과 `reset_in_seconds`(초기화까지 남은 초)를 가진다.

이 프로젝트 상태줄은 5h·7d 사용률(%)로 보여 준다.

### 4.3 소진했을 때

- 해당 모델 풀이 제한되고, 다른 풀로 바꾸거나 AI 크레딧/초과 사용(활성화한 경우)을 쓸 수 있다고 안내되어 있다.
- 실제 동작은 **미확인**.

## 5. Orca 안에서 쓸 때의 제약과 대처

### 5.1 orca 명령마다 허락 프롬프트가 뜬다

- 원인: 기본 Windows 터미널 샌드박스가 Orca 런타임 파일(`AppData\Roaming\orca\orca-runtime.json`) 읽기를 막는다. 그래서 `orca orchestration` 명령(`brief`, `send`, `check`, `ask`, `reply`)은 샌드박스를 우회해 실행되고, 그때마다 Antigravity 창에 허락 프롬프트가 뜬다.
- 2026-12-13부터 Claude(코디네이터, 작업을 나눠 주는 쪽)가 맡긴 일의 범위 안에서 `orca orchestration approve`로 허락한다. 개발자가 Orca 설정에서 허용했고, 실제로 승인해 본 적은 아직 없다(미확인). 기준은 `CLAUDE.md`에 있다. 그 전에는 거절(`orchestration deny`)만 할 수 있어 사용자가 그 Antigravity 창에서 허락했다.
- 허락 창 선택지:
  - 2번("이 대화에서는 항상 허용"): 같은 대화에서는 다시 묻지 않는다.
  - 3번(설정 파일에 저장): 저장되는 명령 접두사에 터미널 고유 번호가 들어가, 창을 새로 열면 효과가 없다.

### 5.1.1 Orca 쪽 허락을 꺼도 Antigravity 프롬프트는 계속 뜬다 (2026-12-12 확인)

- 개발자가 Orca 쪽 허락 프롬프트 설정을 껐지만, Antigravity가 `orca orchestration send`(`worker_done` 보고)를 실행할 때 Antigravity 자체의 "Run this command?" 프롬프트가 계속 뜬다.
- 선택지 2번("Yes, and always allow in this conversation for commands that start with ...")을 골라도 다음 실행에서 다시 묻는다.
- 원인: 미확인.
- 현재 대처: 사용자가 그때마다 Antigravity 창에서 허락한다.
- 5.3의 완화 후보가 이 현상에 효과가 있는지는 시도하지 않았다(미확인).

### 5.2 작업 폴더 밖을 읽지 못한다

- `~/.gemini/antigravity-cli/` 등 작업 폴더 밖 파일은 읽지 못한다.
- 대처: Antigravity에 맡길 파일은 프로젝트 폴더 안에 둔다.

### 5.3 허락 프롬프트 완화 후보

1. `permissions.allow`에 `command(orca orchestration)` 접두사 규칙을 넣는다. 샌드박스 우회 명령에도 적용되는지는 **미확인**.
2. 명령은 셸 변수·명령 치환 없이 단순 리터럴 인자(`--body-file` 등)로 쓴다.
3. `--dangerously-skip-permissions`, `toolPermission: "always-proceed"`는 "승인 후 행동" 원칙(`AGENTS.md` 2절)과 맞지 않아 쓰지 않는다.

### 5.4 PowerShell 5.1 따옴표 문제

- Orca `deny --reason` 인자에 큰따옴표가 있으면 깨진다.
- 긴 텍스트는 `--spec-file`/`--body-file`처럼 파일로 넘긴다(`.claude/rules/environment.md`).

### 5.5 Orca가 넣는 title 훅 오류

- Orca가 Antigravity `settings.json`의 `title`에 넣는 훅 명령이 따옴표 오류로 계속 실패한다.
- Orca가 관리하는 설정이라 건드리지 않는다. 상태줄과는 무관하다.

## 6. 인수인계(AGENTS.md 6절) 때 주의할 점

Claude Code 할당량이 소진되어 Antigravity가 `docs/HANDOFF.md`를 읽고 작업을 이어받을 때(DP-12) 다음을 지킨다.

1. `.claude/rules/*.md`는 Antigravity에 자동으로 읽히지 않는다(2.4절). 그래서 `docs/HANDOFF.md`의 "시작 전에 읽을 것"에 규칙 파일 목록을 넣는다.
2. Antigravity에는 context7 MCP가 연결되어 있지 않다. 라이브러리 문서는 공식 사이트에서 확인하고 출처를 적는다(`.claude/rules/versions.md`).

## 7. 출처·확인 방법

### 7.1 출처

- 2026-12-11 ROADMAP Task 013: Orca로 Antigravity CLI(Gemini 4 Neon)에게 맡긴 조사 보고. 지침 파일, 기능 대응, 사용량, Orca 제약 대부분의 근거.
- 그 전에 Claude Code가 Orca로 Antigravity 워커를 다루며 직접 겪은 사실: 허락 프롬프트와 거절만 가능한 점, 설정 폴더 읽기 불가, PowerShell 5.1 따옴표 문제.
- 2026-12-12 운용 메모(5.1.1): 개발자 확인. 이번 기간에 Antigravity에 맡긴 일은 Task 011 모델 라이선스 조사, PR 검수, 개발 순서 의견(D-경량 추천)이다.
- Antigravity 내장 문서: `agy-customizations/SKILL.md`, `docs/rules.md`.

### 7.2 공식 문서

- `https://antigravity.google/docs/cli/reference.md`
- `https://antigravity.google/docs/features.md`
- `https://antigravity.google/docs/permissions.md`
- `https://antigravity.google/docs/sandbox.md`
- `https://antigravity.google/llms.txt`

### 7.3 다시 확인하는 방법

1. 사용량: `agy usage --json` 또는 세션에서 `/usage`.
2. 자동 로드된 지침: 새 세션을 열고 주입된 규칙·스킬 목록을 Antigravity에게 보고하게 한다.
3. 명령·옵션: `/help`, 위 공식 문서.
4. "미확인" 항목을 확인하면 이 문서의 해당 자리를 날짜와 함께 고친다.
