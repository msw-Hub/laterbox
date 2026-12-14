# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

공통 규칙의 원본은 `AGENTS.md`다(PRD DP-01). 아래는 Claude Code에만 해당하는 내용이다.

@AGENTS.md

## 규칙 파일 (`.claude/rules/`)

| 파일 | 내용 |
|---|---|
| `workflow.md` | 승인 후 행동, 작업 주체는 사용자가 정함, 새 에이전트·스킬이 로드되지 않으면 재시작 요청 |
| `docs.md` | 문서 체계, 근거 우선순위, 문서별 담당, 갱신 규칙 |
| `git.md` | 브랜치·worktree·커밋·PR·배포 규칙 |
| `security.md` | 비밀 값, 애플리케이션 보안 요약, 사람의 장비·계정 접근 금지 |
| `environment.md` | 개발 PC·노트북·NAS 구분, PowerShell 5.1 함정, Docker, 에이전트 도구 함정 |
| `versions.md` | 버전 정하기·고정하기·확인하기, 에이전트가 기억으로 버전을 쓰지 않기 |
| `backend.md` | 백엔드 패키지 구조, 계층별 규칙, 쉬운 문법, Lombok 범위 (`backend/` 작업 때 로드) |
| `frontend.md` | 프론트 폴더 구조, 쓰는 것과 쓰지 않는 것, 상태·API 규칙 (`frontend/` 작업 때 로드) |
| `testing.md` | 핵심만 테스트하는 기준, 쓰지 않는 테스트, 느려지지 않게 하는 방법 (`backend/`·`frontend/` 작업 때 로드) |

## 서브에이전트 (`.claude/agents/`)

| 에이전트 | 쓰는 때 | 작업 공간 |
|---|---|---|
| `roadmap-writer` | `docs/ROADMAP.md` 작성·갱신, PRD 변경 후 재정렬 | `docs/ROADMAP.md`만 |
| `backend-dev` | `[B]` Task 구현, "계획만" 호출로 설계 계획 받기 | `backend/` |
| `frontend-dev` | `[F]` Task 구현(확정한 HTML 시안 기준), 브라우저 확인 | `frontend/` |
| `infra-dev` | `[O]` Task의 Compose·Ollama·백업 스크립트 작성. Docker Compose 뼈대 포함(DP-11) | `infra/` |
| `doc-writer` | ANTIGRAVITY-NOTES, 복구 런북, README. DEVLOG는 Antigravity를 쓸 수 없을 때만 | 기록 문서만 |
| `api-contract` | `docs/API.md` 작성·갱신. 구현이 계약대로인지 대조하는 일은 Antigravity가 맡고, 이 에이전트는 Antigravity가 구현한 API만 대조한다 | `docs/API.md`만 |
| `review-handler` | Antigravity 검수 보고 대조, 소규모 건 반영, `docs/REVIEW.md` 기록, 판단 필요 건 요약 | 검수 대상 PR 브랜치 |

- **메인 세션은 지휘만 한다(2026-12-12 사용자 결정).** 계획·위임·결과 확인·사용자 보고를 맡고, 구현은 `backend-dev`·`frontend-dev`·`infra-dev`, 검수 결과 처리는 `review-handler`, DEVLOG와 사용자가 맡긴 개념 문서 초안은 Antigravity(Orca)에 맡긴다. 로컬 파일인 HANDOFF는 메인 세션이 직접 짧게 쓴다. 몇 줄짜리 수정이나 맡길 곳이 없는 일만 직접 한다.
- 검수 보고가 오면(`You have N orchestration message`) 메인 세션이 보고를 읽지 말고 `review-handler`에 `check` 명령, PR 번호·브랜치를 넘긴다.
- 모델(2026-12-11, 할당량 관리): 계획 문서를 쓰는 `roadmap-writer`는 opus, 구현·기록·검수 처리 담당(`backend-dev`, `frontend-dev`, `infra-dev`, `doc-writer`, `api-contract`, `review-handler`)은 sonnet. 메인 세션은 계획 단계에서 Opus, 구현 단계에서 Sonnet으로 사용자가 `/model`로 바꾼다. 에이전트 정의의 모델 변경은 세션을 다시 시작해야 반영된다.
- 읽기 검수(리뷰)용 Claude 에이전트는 두지 않는다. 검수는 Antigravity가 맡는다(`AGENTS.md` 5절). `review-handler`는 검수자가 아니라 검수 결과를 처리하는 담당이다. API 계약 대조도 Antigravity의 `api-contract`가 커밋 전에 맡는다(2026-12-13 사용자 결정, `AGENTS.md` 3절).
- 에이전트를 쓰기 전에 계획에 "누가 할지"를 적고 승인받는다(`workflow.md`).

## Orca로 Antigravity에 맡길 때

- 지시문은 파일로 만들어 `orca orchestration worker-start --environment local --spec-file <파일> --agent antigravity`로 넘긴다. 열려 있는 Antigravity 창을 쓰려면 `--terminal <handle>`을 붙인다(`orca terminal list`로 확인).
- **API 계약 대조를 맡길 때**: `--agent antigravity --model gemini-4-neon-high`로 새 워커를 띄운다(`--model`은 `--terminal`과 함께 쓸 수 없다). 지시 첫 줄에 ".agents/agents/api-contract.md를 읽고 그 역할대로 한다"를 적고, Task 번호, 대조 종류, 대상 브랜치나 파일, 실행할 테스트를 적는다.
- 검수 지시에는 대상 파일, 근거 PRD 절, "파일을 고치지 말고 결과를 worker_done으로 보고"를 적는다. 읽는 범위(`AGENTS.md` 5절 2항)가 넓어지지 않게 아래도 적는다(2026-12-15 사용자 결정).
  - 참고할 문서는 파일 이름만 쓰지 않고 절이나 Task 번호까지 적는다.
  - 이미 확인한 항목과 그 방법·결과를 적는다. 실제로 실행해 확인한 것만 적는다.
  - 중점은 3개 이내로 적는다. 보안·작업 큐·DB 마이그레이션 코드나 설정이 바뀐 PR은 필요한 만큼 적는다.
  - 실행해도 되는 테스트와 스크립트를 적는다. 없으면 "없음"이라고 쓴다.
- **Antigravity의 허락 요청은 메인 세션이 승인한다(2026-12-13 사용자 결정).** `orca orchestration approve --dispatch <id> --prompt <승인 id> --reason <이유>`를 쓴다(두 id는 Orca 알림에 있다). 그 요청 한 번만 허용된다. 요청한 명령을 읽고 맡긴 일의 범위 안일 때만 승인한다(보고 전송, 읽기, 지시한 테스트). 범위 밖이면 `deny`로 거절하고, 파일 삭제, 커밋·푸시, 설치, 사람의 장비·계정 접근(`security.md`)은 승인하지 않고 사용자에게 묻는다. Orca가 승인을 거부하면 사용자에게 그 창에서 허락해 달라고 알린다.
- `approve --reason`, `deny --reason`처럼 파일로 넘길 수 없는 인자에는 큰따옴표를 넣지 않는다(PowerShell 5.1).

## 인수인계 대비

- `docs/HANDOFF.md`는 git에 올리지 않는 로컬 파일이다(`AGENTS.md` 6절, 2026-12-12 결정). Task를 하나 끝낼 때마다, 그리고 브랜치·다음 할 일이 바뀔 때마다 메인 세션이 직접 짧게 고친다. 커밋·PR이 필요 없으므로 따로 승인을 받지 않는다.
- 사용자가 사용량이 높다고 알리면 안전한 지점에서 멈추고 `HANDOFF.md`를 최종 갱신한다.
