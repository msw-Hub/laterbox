# 문서 체계와 갱신 규칙

## 근거 우선순위

문서끼리 어긋나면 아래 순서로 따른다. 임의로 고르지 말고 어긋난 곳을 사용자에게 올린다. 예외: 어느 쪽이 맞는지 명백한 어긋남(상위 문서나 확정된 결정과 다른 하위 문서, 오래된 상태 표기)은 리뷰의 소규모 건으로 바로 고치고 보고한다(`AGENTS.md` 5절 4항).

1. `docs/PRD.md` — 요구사항 명세서. 기능·보안·운영 요구사항과 수용 기준의 단일 기준
2. `docs/TECH.md` — 버전 표와 PRD에 없는 설계 결정
3. `docs/ROADMAP.md` — 단계·Task 진행표와 완료 기준
4. `AGENTS.md`, `.claude/rules/*.md` — 작업 방식 규칙

## 문서와 담당

| 문서 | 역할 | 고치는 주체 |
|---|---|---|
| `docs/PRD.md` | 요구사항 기준 | 개발자. AI는 승인받은 수정만 한다 |
| `docs/TECH.md` | 버전 표, 설계 결정 | Claude (승인 후) |
| `docs/ROADMAP.md` | 진행표 | 상태 표시와 부분 수정은 Claude 메인 세션. PRD가 크게 바뀌어 다시 짤 때만 `roadmap-writer` |
| `docs/SCREENS.md` | 화면 필드표: 화면마다 보여 줄 값과 상태별 표시(Task 099) | 초안은 Antigravity, 확정은 개발자. 확정 뒤 수정은 Claude (승인 후) |
| `docs/API.md` | 백엔드와 프론트엔드가 함께 따르는 API 계약(Task 097) | Claude 메인 세션. 계약 변경은 개발자 확정이 필요하다 |
| `docs/ERD.md` | 데이터베이스 설계: 테이블, 제약, 인덱스와 정한 이유. 실제 스키마의 기준은 Flyway 마이그레이션이고 둘이 달라지면 같은 PR에서 맞춘다 | Claude (승인 후) |
| `docs/REVIEW-FORMAT.md` | PR 검수 보고의 고정 양식(심각도·판정 기준, 유출 점검 표). 절차의 원본은 `AGENTS.md` 5절 | Claude (승인 후) |
| `docs/REVIEW.md` | 리뷰 기록 (DP-05). Antigravity의 검수 결과와 Claude가 Antigravity 구현분을 리뷰한 결과를 모두 남긴다 | Claude 메인 세션(예외는 `AGENTS.md` 5절 3항) |
| `docs/DEVLOG.md` | 단계 기록 | Claude 메인 세션 |
| `docs/PENDING-DOCS.md` | 미룬 문서 작업: 아직 진행표·DEVLOG·REVIEW·TECH에 옮기지 않은 상태와 결정. **git에 올리지 않는 로컬 파일**(`.git/info/exclude`). 진행 상태는 이 파일이 `ROADMAP.md`·`DEVLOG.md`보다 최신이므로, 진행표를 봐야 할 때 이 파일을 먼저 본다(Antigravity 포함) | Claude 메인 세션. 세션 전환·하루 마무리 때 문서 PR로 옮긴 뒤 비운다 |
| `docs/HANDOFF.md` | 인수인계 메모(지금 상태만). **git에 올리지 않는 로컬 파일**(`.gitignore`) | Claude 메인 세션이 직접. 인수인계 중에는 Antigravity(`AGENTS.md` 6절) |
| `docs/ANTIGRAVITY-NOTES.md`, `docs/RECOVERY_RUNBOOK.md`, `README.md` | 기록·복구 절차·소개 | Claude 메인 세션. 테스트 결과, 로그, 기존 문서에서 확인한 사실로만 쓴다 |
| `docs/AGENT-RULES-LOG.md` | 에이전트 규칙을 바꾼 이유, 바꾼 내용, 효과 측정 | Claude 메인 세션 |
| `docs/mockups/` | 확정한 HTML 화면 시안(DP-07, Task 074). 프론트 구현의 화면 기준이며, PRD와 다르면 PRD를 따른다 | 초안은 Antigravity. 바꾸려면 개발자 확정이 필요하다 |
| `docs/guides/` | 사용자가 요청한 설명·학습 문서. 근거 문서가 아니다 | 요청받은 에이전트(Antigravity가 초안을 쓰면 Claude가 검수) |

## 갱신 규칙

- **PRD가 바뀌면 ROADMAP을 같이 맞춘다.** PRD 수정이 끝나면 영향받는 Task를 어디까지 고칠지 사용자에게 묻는다.
- 결정이 나면 결정된 곳에 날짜와 함께 남긴다(예: PRD 12장 "결정(2026-12-11): …", ROADMAP 리스크 절 "결정됨"). 기존 항목은 지우지 않고 결정됨으로 표시한다. 규칙 파일(`AGENTS.md`, `CLAUDE.md`, `.claude/`)에는 현재 규칙과 이유만 쓰고, 바꾼 날짜와 경위는 `docs/AGENT-RULES-LOG.md`에 남긴다.
- PRD에 없는 기능·수치·일정을 다른 문서에 지어내지 않는다. 필요하면 "확인 필요"로 두고 사용자에게 올린다.
- 문서 파일명은 영어로 짓는다(예: `ROADMAP.md`, `HANDOFF.md`). 문서 본문은 한국어로 쓴다.
- 문서에 비밀번호, 토큰, 개인키, URL의 인증 정보, 개인 이메일을 쓰지 않는다(`security.md`).
