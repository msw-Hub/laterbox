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

## 리더는 이 메인 세션이다

개발자와 대화하는 Claude Code 메인 세션이 여러 에이전트의 작업을 이끄는 유일한 리더다(`AGENTS.md` 3절). 일을 나누고, 맡기고, 결과를 확인해 개발자에게 보고한다. 최종 결정은 개발자가 한다. 서브에이전트로 실행된 Claude는 리더가 아니며, 맡은 일만 하고 메인 세션에 보고한다.

## 서브에이전트 (`.claude/agents/`)

| 에이전트 | 쓰면 이득인 때 | 작업 공간 |
|---|---|---|
| `backend-dev` | 여러 파일에 걸친 `[B]` Task 구현 | `backend/` |
| `frontend-dev` | `[F]` 화면 구현과 브라우저 확인 | `frontend/` |
| `infra-dev` | 여러 파일에 걸친 `[O]` Task의 Compose·스크립트 작성 | `infra/` |
| `roadmap-writer` | PRD가 크게 바뀌어 진행표를 다시 짤 때. 상태 표시나 몇 줄 수정에는 쓰지 않는다 | `docs/ROADMAP.md`만 |

- 문서 수정, 진행표 상태 변경, 검수 결과 처리, 몇 개 파일의 수정은 메인 세션이 직접 한다. 에이전트는 매번 프로젝트를 처음부터 다시 읽으므로 작은 일에는 손해다.
- 맡길 때는 목표, 범위, 근거 문서의 절 번호, 완료 기준, 이미 정한 것을 적는다. 계획에 "누가 할지"를 적어 승인받은 뒤 부른다(`workflow.md`).
- 모델은 각 정의 파일의 `model:`에 있다. 계획을 다루는 `roadmap-writer`는 opus, 구현 담당은 sonnet이다(할당량 관리). 메인 세션은 사용자가 `/model`로 바꾼다. 정의를 바꾸면 세션을 다시 시작해야 반영된다.
- 메인 세션의 대화가 길어질수록 요청마다 다시 읽는 양이 늘어난다. Task 묶음이 끝나면 `docs/HANDOFF.md`를 갱신하고 새 세션으로 옮기자고 제안한다.

## Orca로 Antigravity에 맡길 때

- 지시문은 파일로 만들어 `orca orchestration worker-start --environment local --spec-file <파일> --agent antigravity`로 넘긴다. 열려 있는 Antigravity 창을 쓰려면 `--terminal <handle>`을 붙인다(`orca terminal list`로 확인).
- 검수 지시에 적을 것은 `AGENTS.md` 5절 2항을 따르고, 읽는 범위가 넓어지지 않게 아래도 적는다.
  - 참고할 문서의 절이나 Task 번호
  - 이미 실행해 확인한 항목과 그 방법·결과
  - 중점 3개 이내. 보안·작업 큐·DB 마이그레이션 코드나 설정이 바뀐 PR은 필요한 만큼 적는다
  - 실행해도 되는 테스트와 스크립트. 없으면 "없음"
- API를 만들거나 바꾼 PR과 화면에 API를 연결한 PR은 `--agent antigravity --model gemini-4-neon-high`로 새 워커를 띄운다(`--model`은 `--terminal`과 함께 쓸 수 없다).
- **Antigravity의 허락 요청은 메인 세션이 처리한다.** 명령을 읽고 맡긴 범위 안(보고 전송, 읽기, 지시한 테스트)이면 `orca orchestration approve --dispatch <id> --prompt <승인 id> --reason <이유>`로 승인하고, 밖이면 `deny`로 거절한다. 파일 삭제, 커밋·푸시, 설치, 사람의 장비·계정 접근(`security.md`)은 사용자에게 묻는다. Orca가 승인을 거부하면 사용자에게 그 창에서 허락해 달라고 알린다.
- `--reason`처럼 파일로 넘길 수 없는 인자에는 큰따옴표를 넣지 않는다(PowerShell 5.1).

## 인수인계 대비

- `docs/HANDOFF.md`는 git에 올리지 않는 로컬 파일이다(`AGENTS.md` 6절). Task를 하나 끝낼 때마다, 그리고 브랜치·다음 할 일이 바뀔 때마다 메인 세션이 직접 짧게 고친다. 커밋·PR이 필요 없으므로 따로 승인을 받지 않는다.
- 사용자가 사용량이 높다고 알리면 안전한 지점에서 멈추고 `HANDOFF.md`를 최종 갱신한다.
