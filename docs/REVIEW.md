# REVIEW.md

laterbox의 리뷰 기록이다(PRD DP-05). Antigravity CLI의 검수 결과와 Claude Code가 Antigravity 구현분을 리뷰한 결과를 남긴다. 기록은 Claude 메인 세션 또는 `review-handler`가 한다(`AGENTS.md` 5절).

- 리뷰어는 파일을 고치지 않는다. 지적 반영 여부는 개발자가 정하고, 반영은 구현 담당이 한다.
- 새 리뷰는 위에 추가한다(최신순).
- 처리 칸: `반영`(어디에 반영했는지) / `보류`(이유) / `기각`(이유) / `대기`

---

## 2026-12-13 · Task 097 API 계약 초안 대조

- 대상: `docs/API.md` 초안(Antigravity 작성, `feature/ag-097-api-contract`)
- 검수: Claude 메인 세션 1차, `api-contract` 에이전트 전체 대조(PRD, `docs/SCREENS.md`, ROADMAP과 비교). PR 검수와 별개다
- 결과: 11건 (중간 8 · 낮음 3). 모두 반영. 7~9번은 같은 날 개발자가 확정했다(`docs/API.md` 9장)
- 미확인: CSRF 설명은 Spring Security 7.0 문서로만 확인했다. 사용 버전 7.2 문서는 구현할 때 확인한다

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 중간 | 로그인 | 로그인 실패 제한(429)이 없는 아이디에도 똑같이 적용된다는 설명이 없음(SEC-10) | 반영 |
| 2 | 중간 | 1.1 | `/internal/**`이 공개 포트에서 응답하지 않는다는 조건이 없음(SEC-06) | 반영 |
| 3 | 중간 | 엔드포인트별 상태 코드 | `CSRF_INVALID`, `UNAUTHORIZED`, `VALIDATION_ERROR` 등이 빠진 곳이 있음 | 반영 |
| 4 | 중간 | 1.5, 2장 | 오류가 겹칠 때의 검사 순서가 없고, 문서로 확인되지 않은 클래스 이름과 쿠키 속성을 단정함 | 반영: 검사 순서 추가, 확인되지 않은 서술 제거 |
| 5 | 중간 | 4장 | 관리 포트의 로그인·CSRF·로그아웃 경로가 없음(SEC-06) | 반영: 17~19번 추가, 뒤 번호 조정 |
| 6 | 중간 | 작업 현황, 수동 요약 | 이용 중지 회원의 멈춘 작업을 따로 세는 값과 수동 요약 응답이 없음(PRD 4.3, 7.3) | 반영: `pausedBySuspensionCounts`, `paused` 추가 |
| 7 | 중간 | 글 목록 `tag` | 길이 제한이 없음 | 반영(개발자 확정): 최대 30자 |
| 8 | 중간 | 로그인, 가입 | 이미 로그인한 상태의 호출, 가입 횟수를 세는 범위가 PRD에 없음 | 반영(개발자 확정): 9장 2·3번 |
| 9 | 낮음 | 관리 포트 로그인, 수동 요약 | 관리자가 아닌 계정의 응답, 중지 회원 글과 요약이 끝난 글의 수동 실행 방식이 PRD에 없음 | 반영(개발자 확정): 9장 4~6번 |
| 10 | 낮음 | 1.4 | `size`가 1보다 작을 때의 오류가 빠짐 | 반영 |
| 11 | 낮음 | 상태 줄, 8장 | 개발자가 확정한 값이 확인 필요로 남아 있음 | 반영 |

## 2026-12-13 · PR #21 프론트엔드 방향 변경(HTML 시안 기준, 읽음 표시·태그 추가)

- 리뷰어: Antigravity CLI (Orca 읽기 검수, worker_done). 처리: `review-handler`. 판정: 병합 가능
- 대상: `git diff develop...feature/074-frontend-direction` (커밋 `81d89e5`, 파일 8개)
- 결과: 4건 (높음 0 · 중간 0 · 낮음 4). 보고 본문은 `orca orchestration check`로 받았다
- 처리: 4건 모두 타당, 모두 반영(소규모 건, 이 PR에 함께 커밋). 타당하지 않음 0건. 판단이 필요한 건 없음. 사용자 결정(클론 스킬 미사용, 화면 3개와 저장 창, 읽음 버튼 양쪽, 태그는 AI 키워드, 시안은 PR #20, 프론트 스택 미정, 커밋 작성자 메일)과 충돌하는 지적은 없음

### A. 보고 양식 점검 (`docs/REVIEW-FORMAT.md` 2절)

| 점검 | 결과 |
|---|---|
| 제목·절 순서·표의 열 | 맞음 (제목, 대상·판정·지적 3줄, 1~5절, 유출 점검 표 4열) |
| 빠진 항목 | 없음 (파일별 변경 8개, 유출 5항목 모두 기재) |
| 판정 기준 | 맞음 (높음 0·중간 0·유출 없음 → 병합 가능) |
| 확인 | 지적 4건의 줄 번호를 실제 파일과 대조해 모두 맞음. 허락 대기 알림이 먼저 왔고 허락 뒤 `worker_done`이 왔다 |

### B. 외부 유출 점검 (Gemini 보고와 diff 추가 줄 패턴 검색을 대조, 실제 값은 적지 않음)

| # | 항목 | 결과 | 비고 |
|---|---|---|---|
| 1 | 비밀번호·토큰·API 키·개인키·URL 인증 정보 | 없음 | `tskey`·`eyJ`·`password`·`secret` 검색 0건 |
| 2 | 실제 IP·외부 접속 주소 | 없음 | 숫자 4마디, `.ts.net`, QuickConnect, DDNS 검색 0건 |
| 3 | 이메일·사람 이름·가족 계정 이름 | 없음 | 이메일 형태 0건 |
| 4 | 실제 공유 폴더·계정 이름, SID | 없음 | SID 형태 0건 |
| 5 | 조합 시 접근에 도움 되는 정보 | 없음 | 해당 없음 |

### C. 내용 검수

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 낮음 | `.claude/agents/frontend-dev.md` 44·48줄 | 화면 규칙 요약에 FR-06의 상태 축약("AI 요약 완료")과 FR-12의 직접 전환, 읽기 화면의 읽음 전환 버튼이 빠짐 | 반영(타당): 44줄에 상태 축약·직접 전환, 48줄에 전환 버튼(CSRF 토큰, 데모는 상태만)을 추가. PRD 77·83줄과 대조 |
| 2 | 낮음 | `docs/ROADMAP.md` 454줄 | Task 024의 CSRF 참조에 Task 079(읽기 화면 읽음 버튼)가 빠짐 | 반영(타당): `Task 078·079 읽음 표시`로 수정. Task 097(388줄)·SEC-04 추적표와 일치 |
| 3 | 낮음 | `.claude/agents/roadmap-writer.md` 36·37줄 | 개발 단계 모델 표에 4단계 "읽음 표시와 필터", 5단계 "AI 키워드 태그와 태그 필터"가 빠짐 | 반영(타당): 두 줄에 추가. PRD 10장 표(391·392줄)와 일치 |
| 4 | 낮음 | `docs/guides/setup-014-aside.md` 9줄 | "6단계 프론트엔드 전에"가 오래된 표기(Task 074는 1단계) | 반영(타당): "1단계(API 계약을 만들기 전)에"로 수정 |

고친 뒤 같은 어긋남(`Task 078 읽음 표시`, `6단계 프론트엔드 전`)이 docs·.claude에 남았는지 검색했고 0건이다.

### 판단이 필요한 건

없음.

### 남은 일

- 반영분 커밋과 병합은 사용자 허락을 받음(2026-12-13)
- 반영분은 Antigravity 재검수를 받지 않았다
- 미확인(보고에서 이어짐): `infra/scripts/roadmap-view.ps1` 실제 실행, `docs/mockups/` 시안 파일 자체(PR #20 범위)

---

## 2026-12-13 · PR #20 화면 3개와 저장 창 HTML 시안 추가

- 리뷰어: Claude 메인 세션 (Gemini 구현분을 Claude가 검수, PRD 9.1). 기록: `review-handler`. 판정: 병합 가능
- 대상: `git diff develop...feature/ag-074-html-mockup` (커밋 `a6a32d0`, 파일 6개)
- 결과: 3건 (높음 0 · 중간 0 · 낮음 3)
- 기록 위치: 같은 파일(`docs/REVIEW.md`)을 두 PR 브랜치에서 고치면 충돌하므로 PR #20의 기록도 PR #21 브랜치에 함께 둔다
- 확인: 1440·390·320px에서 모든 상태를 열어 스크립트 오류 0, 가로 넘침 0. 저장 창, 필터, 읽음 변경 뒤 포커스 이동, 데모 표시 확인. 실제 휴대폰은 미확인

### A. 외부 유출 점검

| # | 항목 | 결과 | 비고 |
|---|---|---|---|
| 1 | 비밀번호·토큰·API 키·개인키·URL 인증 정보 | 없음 | |
| 2 | 실제 IP·외부 접속 주소 | 없음 | |
| 3 | 이메일·사람 이름·가족 계정 이름 | 없음 | |
| 4 | 실제 공유 폴더·계정 이름, SID | 없음 | |
| 5 | 조합 시 접근에 도움 되는 정보 | 없음 | |

### B. 지적

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 낮음 | `docs/mockups/index.html:15` | 확정됐는데 "2차 수정 시안"으로 남은 표기 | 반영: "확정 시안 (2026-12-13)"으로 수정. 커밋 `d6af7ce`, PR #20으로 병합됨 |
| 2 | 낮음 | `docs/mockups/list.html` 예시 글 `art-8`·`art-9` | 링크가 제목이 다른 읽기 예시를 엶 | 보류: 예시 데이터라 화면 기준에 영향이 없음. 사용자에게 그대로 두기를 추천한 상태 |
| 3 | 낮음 | `docs/mockups/read.html` 삭제 실행 처리 | "삭제하기"를 누른 뒤 포커스가 사라짐 | 보류: 실제 화면 구현(Task 080)에서 처리. ROADMAP에 항목이 있음 |

### 판단이 필요한 건

없음(2번은 사용자에게 그대로 두기를 추천한 상태).

### 남은 일

- 1번은 끝남(`d6af7ce`). 2·3번은 보류
- 미확인: 실제 휴대폰 화면

---

## 2026-12-13 · PR #19 0단계 완료 판정과 PR 검수 보고 양식 고정 (Task 016 최종 검수 겸함)

- 리뷰어: Antigravity CLI (Orca 읽기 검수, worker_done). 처리: `review-handler`. 판정: 수정 후 병합
- 대상: `git diff develop...feature/016-stage0-complete` (커밋 `a16d940`, `a5273cc`, `11c2bac`, 파일 11개)
- 결과: 5건 (높음 0 · 중간 2 · 낮음 3)
- 처리: 5건 모두 타당. 모두 반영(2·3번 `review-handler`, 1·4·5번 메인 세션), 타당하지 않음 0건. 판단이 필요한 건 없음. 사용자 결정(1단계 순서 074 → 095 → 020, 업로드 방식, 가족 NAS 표기, 커밋 작성자 메일)과 충돌하는 지적은 없음
- Task 016: 이 검수를 근거로 `docs/ROADMAP.md` Task 016의 "Antigravity 최종 검수" 항목을 `[x]`로 바꾸고 결과 줄의 "남은 것"을 고쳤다

### A. 보고 양식 점검 (`docs/REVIEW-FORMAT.md` 2절, 이 양식을 처음 쓴 검수)

| 점검 | 결과 |
|---|---|
| 제목·절 순서·표의 열 | 맞음 (제목, 대상·판정·지적 3줄, 1~5절, 유출 점검 표 4열) |
| 빠진 항목 | 없음 (파일별 변경 11개 모두 기재, 유출 5항목 모두 기재) |
| 판정 기준 | 맞음 (높음 0·중간 2·유출 없음 → 수정 후 병합). 개수 표기 0·2·3도 본문과 일치 |
| 어긋난 곳 | 대상 줄의 커밋을 3개 나열했는데 양식은 `<해시>` 하나라 여러 개 표기 규칙이 없었음(지적 3번과 같은 원인). 지적 위치 줄 번호는 한두 줄 어긋난 곳이 있음(예: 1번 `ROADMAP.md:337`은 Task 095 머리줄이 336줄). 내용에는 영향 없음 |

### B. 외부 유출 점검 (Gemini 보고와 추가된 줄 227줄의 패턴 검색을 대조, 실제 값은 적지 않음)

| # | 항목 | 결과 | 비고 |
|---|---|---|---|
| 1 | 비밀번호·토큰·API 키·개인키·URL 인증 정보 | 없음 | `tskey`·`eyJ`·`password`·`token`·`secret`·개인키 헤더·`://사용자:값@` 검색 결과는 `review-handler.md` 점검 목록의 패턴 이름뿐 |
| 2 | 실제 IP·외부 접속 주소 | 없음 | 숫자 4마디 일치는 Corretto 17.0.21.1 등 버전 문자열뿐. `.ts.net`·QuickConnect·DDNS 주소는 `review-handler.md`의 점검 목록에서 패턴 이름으로만 등장 |
| 3 | 이메일·사람 이름·가족 계정 이름 | 없음 | 이메일 형태 0건. 가족 이름 없음 |
| 4 | 실제 공유 폴더·계정 이름, SID | 없음 | DEVLOG·PRD 모두 `<백업폴더>`, `\\NAS\backup`(PRD 기존 예시)만. SID 형태 0건 |
| 5 | 조합 시 접근에 도움 되는 정보 | 없음 | DEVLOG에 NAS 모델·파일 시스템·스냅샷 도구와 08:00~22:00 가동 시간이 있으나 주소·계정·폴더가 없어 접근 경로가 되지 않음(PR #18 기록과 같은 판단) |

### C. 내용 검수

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 중간 | `ROADMAP.md` 336~357·388줄 | 1단계 순서 074 → 095 → 020이 진행 메모에는 있으나 Task 095가 074보다 앞에 놓이고, 074 완료 기준에 TECH.md 프론트엔드 스택 반영이 없으며, Task 020 선행에 074가 없음 | 반영(타당): 074를 095 앞으로 옮기고, 074·095 완료 기준과 095·020 선행을 맞춤 |
| 2 | 중간 | `REVIEW-FORMAT.md` 74~78줄, `AGENTS.md` 71줄 | 유출 점검의 "종류"를 표의 어느 칸에 쓰는지 안내 없음 | 반영(타당): 양식의 위치 칸을 `<파일:줄 (종류) 또는 ->`로 바꿈. `AGENTS.md` 71줄은 "있음(파일:줄)"이라 충돌하지 않아 그대로 둠 |
| 3 | 낮음 | `REVIEW-FORMAT.md` 11·48줄 | 커밋이 여러 개일 때 표기와 지적 0건일 때 쓰는 법이 모호 | 반영(타당): 48줄에 "여러 개면 쉼표로 모두 적는다", 1절 2항에 "지적 0건이면 `### [1]` 없이 `없음`만" 추가 |
| 4 | 낮음 | `ROADMAP.md` 12줄 | 명세서 버전 칸에 2026-12-13 PRD 수정(7.1·IC-10·12장)이 빠짐 | 반영(타당): 12줄에 수정 이력 추가 |
| 5 | 낮음 | `ROADMAP.md` 1049·1059줄 | 업로드 방식이 확정됐는데 Task 088은 "체크섬(또는 .sha256 …)"로 미확정 표현, Task 089는 `.sha256` 표시 파일 검증이 빠짐 | 반영(타당): PRD 7.1 확정 방식으로 두 항목 수정 |

### 판단이 필요한 건

없음. 참고: `docs/PRD.md` 7.1의 1번 항목에 "켜더"(켜면의 오타로 보임)가 PRD 수정 전부터 있다. PRD는 이 처리에서 고치지 않았다.

### 남은 일

- 반영분은 Antigravity 재검수를 받지 않았다
- 미확인(보고에서 이어짐): 예약 스냅샷 실행 여부, 보존 개수 실제 설정값, `feature/095-tech-versions`의 `docs/TECH.md` 내용

---

## 2026-12-13 · PR #18 Task 010 NAS 백업 계정·권한·스냅샷 가이드

- 리뷰어: Antigravity CLI (Orca 읽기 검수, worker_done). 처리: `review-handler`. 보고 본문은 Antigravity 작업 폴더의 보고 파일에서 읽었다(worker_done 전송이 허락 대기 중이었음)
- 대상: `git diff develop...feature/010-nas-guide` (커밋 `5475cf5`, `docs/guides/setup-010-nas-backup-account.md` 1개)
- 결과: 5건 (높음 0 · 중간 2 · 낮음 3). 위험한 안내(ext4 포맷, WriteOnce, `/savecred` 등)와 절 번호 참조는 이상 없음 확인
- 처리: 5건 중 4건 반영, 1건 보류, 타당하지 않음 0건. 판단이 필요한 4건은 2026-12-13 사용자가 결정. 사용자 결정(실제 IP·폴더 이름·접속 주소 금지, "가족 NAS" 표기, 커밋 작성자 메일, 변경할 수 없는 스냅샷 끔)과 충돌하는 지적은 없음

### A. 외부 유출 점검 (Gemini 보고와 diff 패턴 검색을 대조, 실제 값은 적지 않음)

| # | 항목 | 결과 | 비고 |
|---|---|---|---|
| 1 | 비밀번호·토큰·API 키·개인키·URL 인증 정보 | 없음 | 94줄은 `*` 대화형 입력, `/savecred` 안 씀. `password`·`token`·`tskey`·`eyJ` 검색 0건 |
| 2 | 실제 IP·외부 접속 주소 | 없음 | 28줄 `192.168.` 접두사, 29·163줄 `quickconnect` 설명, 163줄 기본 포트 5000/5001은 일반 패턴. 숫자 4마디 IP, `.ts.net` 검색 0건 |
| 3 | 이메일·사람 이름·가족 계정 이름 | 없음 | `users`·`administrators`는 기본 그룹명 |
| 4 | 실제 공유 폴더 이름·SID | 없음 | 폴더는 `<백업폴더>`·`<막은폴더>`만. 125줄 `S-1-1-0`은 Everyone 표준 SID |
| 5 | 조합 시 접근에 도움 되는 정보 | 없음 | 9줄 NAS 모델·파일 시스템, 7줄 가동 시간은 접근 경로가 되지 않음. 54·94줄의 백업 계정 이름은 B-5에서 자리표시자로 바꿈 |

### B. 내용 검수

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 중간 | 20·76~86·171~177줄 | 백업 계정의 스냅샷 삭제 불가 확인 절차와 8절 기록 항목이 빠짐 | 반영: 8절 기록 항목과 4절 시험 9번(관리 화면 로그인 거부) 추가. 2026-12-13 개발자가 실제 NAS에서 로그인 거부 확인 |
| 2 | 중간 | 125줄 | 6번 시험 `icacls` 경로에 따옴표가 없어 폴더 이름에 공백이 있으면 오판 | 반영: 명령은 NAS에서 쓴 형태로 두고 2.2에 "공백을 쓰지 않는다" 추가 |
| 3 | 낮음 | 46줄 | 2.2에 관리자 계정 읽기/쓰기 확인이 없음 | 보류: 관리자가 시험 파일을 지울 수 있음을 실제로 확인했고, 6절 3항에 확인 방법이 있음 |
| 4 | 낮음 | 7줄 | IC-10은 "이 시간 안에만 한다"인데 가이드는 느슨하게 씀 | 반영(타당): 7줄을 "가동 시간(08:00~22:00) 안에만 한다(IC-10)"로 수정 |
| 5 | 낮음 | 54·94줄 | 예시 계정 이름이 실제 계정 이름과 같음 | 반영: 두 곳 모두 `<백업계정>`으로 변경 |

### 판단이 필요한 건

없음(위 표의 1·2·3·5번은 2026-12-13 사용자 결정으로 처리).

### 남은 일

- 다른 문서의 "가족 NAS" 표기는 다음 PR에서 일괄 수정한다
- Gemini 보고의 PRD 줄 번호 일부(289, 291)는 실제 줄과 달라 근거 위치는 7.1 업로드 방식 절과 IC-10으로 확인했다
- 이번 검수를 계기로 외부 유출 점검을 모든 PR 검수의 고정 항목으로 넣었다(`AGENTS.md` 5절 2항). 이 규칙과 위 반영분은 Antigravity 재검수를 받지 않았다

---

## 2026-12-12 · PR #17 HANDOFF.md를 git 미추적 로컬 파일로 전환

- 리뷰어: Antigravity CLI (Orca 읽기 검수, worker_done). 처리: `review-handler`
- 대상: `git diff develop...feature/docs-handoff-local` (커밋 `2d4d380`, 9개 파일)
- 결과: 4건 (높음 0 · 중간 2 · 낮음 2). `.gitignore` 추가(BOM 없음), HANDOFF를 추적 대상으로 전제한 잔존 문구 없음, ROADMAP 12줄 명세서 버전 기록과 PR #16 일치는 이상 없음 확인
- 처리: 소규모 4건 반영(일부 타당 2건 포함), 판단 필요 0건, 타당하지 않음 0건. 사용자 결정 3가지와 충돌하는 지적은 없음

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 중간 | `AGENTS.md` 16줄, `.claude/rules/workflow.md` "승인 없이 해도 되는 것" | 로컬 HANDOFF 갱신은 `CLAUDE.md`·`AGENTS.md` 6절에서 승인 예외인데 승인 원칙 본문과 예외 목록에 빠짐 | 반영(타당): 두 곳에 예외 추가 |
| 2 | 중간 | `AGENTS.md` 6절 HANDOFF 문단 | "다른 worktree의 에이전트도 읽고 쓴다"는 Antigravity의 작업 폴더 밖 읽기 불가(`ANTIGRAVITY-NOTES.md` 5.2)와 `frontend-dev`의 `docs/` 읽기 전용에 어긋남 | 반영(타당): 메인 worktree에서만 읽고 쓰며 별도 worktree에는 지시문으로 상태를 넘긴다고 수정 |
| 3 | 낮음 | `.claude/agents/roadmap-writer.md` 15줄 | HANDOFF.md가 없으면 생성 Task를 넣게 되어 있음 | 반영(타당): 미추적 로컬 파일이라 생성 Task를 넣지 않는다고 덧붙임 |
| 4 | 낮음 | `.claude/agents/doc-writer.md` 3·8줄 | "기록·인수인계 문서 담당" 표기가 `docs.md` 담당 표와 어긋남 | 반영(일부 타당): 표기를 "기록 문서"로 정리. 호출 프롬프트가 맡길 때만 HANDOFF를 고치는 13줄 예외는 유지 |

### 판단이 필요한 건 (사용자 결정 대기)

없음.

### 남은 일

- 없음. `docs/HANDOFF.md`는 로컬 파일이라 이 검수에서 고치지 않았다

---

## 2026-12-12 · PR #16 PRD 1.1·1.4 포트폴리오 핵심 재정의와 12장 결정 행

- 리뷰어: Antigravity CLI (Orca 읽기 검수, worker_done). 처리: `review-handler`
- 대상: `git diff develop...feature/docs-portfolio-frame` (커밋 `826f49f`, `docs/PRD.md`·`AGENTS.md`)
- 결과: 3건 (높음 0 · 중간 0 · 낮음 3). 1.1의 장·절 참조, 1.4 검증 목표와 ROADMAP `1.4(1)~(3)` 참조, 12장 결정 행, 이전 프레임 문구 잔존 여부는 이상 없음 확인
- 처리: 소규모 2건 반영, 판단 필요 0건, 타당하지 않음 0건, 다른 담당 후속 1건. 사용자 결정 4가지와 충돌하는 지적은 없음

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 낮음 | `PRD.md` 14줄 | "수십 초가 걸리므로"가 0단계 실측(새 글 약 124초)·4.3 타임아웃(20분)보다 짧게 표현됨 | 반영(타당): "수십 초에서 수 분이 걸리므로"로 수정(이 PR이 새로 쓴 문장) |
| 2 | 낮음 | `PRD.md` 13줄 | 1항 괄호 참조에 배포 근거 장(8장)이 빠짐 | 반영(타당): "(8장, SSRF 방어 5.2)"로 수정 |
| 3 | 낮음 | `ROADMAP.md` 12줄 | "명세서 버전" 칸에 1.1·1.4·12장 변경이 없음 | 대기(타당, 결정됨): 사용자 결정 4번에 따라 다음 `roadmap-writer` 작업 때 반영 |

### 판단이 필요한 건 (사용자 결정 대기)

없음.

### 남은 일

- `roadmap-writer`: ROADMAP 1절 "명세서 버전" 칸에 2026-12-12 PRD 1.1·1.4·12장 변경 한 줄 추가
- 반영분(`docs/PRD.md`, `docs/REVIEW.md`)은 작업 트리에 있고 커밋하지 않음. 커밋은 묶음안을 보이고 허락을 받는다

---

## 2026-12-12 · PR #14 검수 결과 처리 에이전트(review-handler)와 역할 분담 정리

- 리뷰어: Antigravity CLI (Orca 읽기 검수, worker_done). 처리: `review-handler`
- 대상: `git diff develop...feature/agents-review-delegation` (커밋 `aaa00c2`, `2bbe564`, 파일 7개)
- 결과: 7건 (높음 0 · 중간 3 · 낮음 4). `roadmap-writer.md` 단계 표는 PRD 10장·IC-02와 일치, `git.md` 리뷰 절과 충돌 없음 확인
- 처리: 소규모 5건 반영, 판단 필요 1건(범위 밖 문서 포함 2건 묶음) 대기, 타당하지 않음 0건. 사용자 결정 4가지(review-handler 신설, Antigravity 메인 worktree 문서 초안, 메인 세션 지휘 중심, roadmap-writer 단계 표를 PRD 10장 문구에 맞춤)와 충돌하는 지적은 없음

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 중간 | `review-handler.md` 20·35줄 | 소규모 건이 다른 담당 파일(`ROADMAP.md` 등)에 있을 때 직접 고치는지 메인에 넘기는지 불명확 | 대기(일부 타당): 담당 표와 에이전트 호출 금지 사이의 정책 선택이라 판단 필요(아래 1) |
| 2 | 중간 | `review-handler.md` 36줄 | `REVIEW.md` 추가 위치 누락, 표 열·상태값이 실제 형식과 다름 | 반영(타당): 상단 최신순, 열 `# \| 심각도 \| 위치 \| 문제 \| 처리`, 처리 칸 `반영/보류/기각/대기`에 판정 병기로 수정 |
| 3 | 중간 | `doc-writer.md` 3줄 | description이 DEVLOG·HANDOFF를 기본 담당으로 적어 본문과 불일치 | 반영(타당): Antigravity를 쓸 수 없거나 호출 프롬프트가 맡길 때만 쓴다고 수정 |
| 4 | 낮음 | `AGENTS.md` 61·98줄 | 4절 문서 초안 예외와 6절 3항 사이 상호 참조 없음 | 반영(일부 타당): 61줄·98줄에 "인수인계 중에는 6절 3항 우선" 상호 참조 추가. 표에 예외 행을 넣자는 부분은 표 바로 아래 항목에 이미 있어 불필요 |
| 5 | 낮음 | `roadmap-writer.md` 48줄 | 서브에이전트 목록에 `review-handler` 누락 | 반영(타당) |
| 6 | 낮음 | `REVIEW.md` 3줄, `backend-dev.md` 26줄, `HANDOFF.md` 65줄 | 범위 밖 파일에 오래된 담당 표기 | 반영 2건: `REVIEW.md` 3줄("메인 세션 또는 `review-handler`"), `backend-dev.md` 26줄(담당 표를 따르고 DEVLOG·HANDOFF 초안은 Antigravity). `HANDOFF.md` 65줄은 대기(아래 1) |
| 7 | 낮음 | `ROADMAP.md` 36·117·122·125·348줄 | 로드맵에 `review-handler` 누락, 구 담당 표기 | 대기(타당): 담당이 `roadmap-writer`이고 범위 밖이라 후속 갱신(아래 남은 일) |

### 판단이 필요한 건 (사용자 결정 대기)

1. `review-handler`가 소규모 건을 고칠 때 담당이 다른 파일(`ROADMAP.md`, `HANDOFF.md`·`DEVLOG.md` 등)을 어떻게 다룰지. 현재 정의는 "다른 에이전트 호출 금지"와 "소규모 건 직접 수정"이 함께 있어 불명확하다.
   - 선택지 A: 소규모 건이면 담당과 상관없이 직접 고친다(단순, 담당 표와 어긋남).
   - 선택지 B: 자기 담당이 아닌 파일의 소규모 건은 고치지 않고 "누가 고칠지"를 보고에 적어 메인이 담당(`roadmap-writer` 등)을 부른다.
   - 선택지 C: 문구·표기 한 줄짜리는 직접, `ROADMAP.md`처럼 구조가 있는 문서는 B.
   - 추천: C. `AGENTS.md` 5절 5항("담당 에이전트를 불러도 된다")과 `docs.md` 담당 표를 지키면서 메인 컨텍스트 부담도 작다. 결정되면 `review-handler.md` 0절에 한 줄 추가. 같은 이유로 `HANDOFF.md` 65줄("검수 처리 전담 에이전트 보류 중")은 아직 고치지 않았다(2026-12-12 결정으로 "두기로 함"으로 바꿔야 함).

### 남은 일

- `docs/ROADMAP.md` 1절(36줄)·3.5절(117·125줄)·Task 074 근처(122·348줄): `review-handler` 추가, Claude 메인 세션 역할(지휘 중심)과 DEVLOG·HANDOFF 기본 담당(Antigravity) 반영을 `roadmap-writer`로 갱신할지 결정.
- `docs/HANDOFF.md` 65줄 갱신(위 1 결정 후, Antigravity 또는 `doc-writer`).
- 위 변경은 모두 작업 트리에 있고 커밋 전이다.

## 2026-12-12 · PR #13 0단계 결과 기록과 개발 순서(D-경량)

- 리뷰어: Antigravity CLI (Orca 읽기 검수, worker_done)
- 대상: `git diff origin/develop...origin/feature/docs-api-contract-first` (커밋 `3cd979a`, `319ee7b`, 파일 6개)
- 결과: 9건 (중간 5 · 낮음 4). 진행 수 합계(15/96)·Task 097~099·R-40~44 번호, D-경량 선행 관계(074→099→097, 076 선행 053), 1~3단계에 프론트 구현 없음, 민감 정보 없음 확인
- 처리: 9건 모두 소규모(문서 간 숫자·상태·사실 표기 불일치)로 바로 반영. ROADMAP은 roadmap-writer, DEVLOG·HANDOFF는 doc-writer. 함께 개발자 결정(Task 016 재확인을 당일 결과로 갈음, 개발 PC 버전 기록)도 반영

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 중간 | HANDOFF·DEVLOG | 1단계 진행 수 1/16이 ROADMAP 1/19와 불일치 | 반영: 1/19 |
| 2 | 중간 | HANDOFF | 열린 결정 R-43·R-44 누락 | 반영 |
| 3 | 중간 | ROADMAP Task 008 ↔ DEVLOG | 포트 포워딩·CNAME 프록시·실패 사례 기록이 서로 반대 | 반영: 포트 포워딩은 개발자 확인 대기(Task 016), CNAME은 "Proxied로 판단, 설정 화면 미확인", 실패 사례는 Networks → Routes 혼동 1건(가이드 보완으로 해결)으로 두 문서 통일 |
| 4 | 중간 | ROADMAP Task 008·009·012·015 | "doc-writer 갱신 중" 오래된 표기 | 반영: "DEVLOG에 기록됨" |
| 5 | 중간 | DEVLOG Task 009·012 | `docker ps` PORTS 이관, `docker volume ls`·측정 당시 전원 상태 미기록 | 반영: PORTS는 `docker compose config` 확인(PR #11)으로 갈음(개발자 결정), 나머지 둘은 미확인으로 적고 Task 016 확인 항목 |
| 6 | 낮음 | ROADMAP 2절 | 1단계 메모에 Task 097 누락 | 반영 |
| 7 | 낮음 | ROADMAP Task 015 | 병렬 운용 문구가 인수인계 때 Claude 다중 실행을 허용하는 것처럼 읽힘 | 반영: 두 문장으로 분리 |
| 8 | 낮음 | ROADMAP R-42 | "화면 필드표" 누락 | 반영 |
| 9 | 낮음 | HANDOFF 3·4절 | "커밋 전" 표기가 병합 후 사실과 어긋남 | 반영: PR #13 상태로 |

- 열린 결정 의견(Antigravity): R-42 통과 기준에 넣음, R-43 Task 053 직후, R-44 별도 `docs/SCREENS.md`. 개발자 결정 대기

## 2026-12-11 · PR #11 0단계 터널·관리 통로·모델 측정 구성과 가이드

- 리뷰어: Antigravity CLI (Orca 읽기 검수, worker_done)
- 대상: `git diff origin/develop...origin/feature/008-stage0-tunnel-admin` (`infra/stage0/`, 가이드 008·009·012)
- 결과: 8건 (중간 5 · 낮음 3). 호스트 포트 없음, 비밀 값 없음, 이미지 태그 고정, 가이드·compose·스크립트 이름 일치, BOM·종료 코드 확인, 미확인 표기 정직 확인
- 처리: 소규모 4건 바로 반영, 설계·동작이 바뀌는 3건은 개발자 승인 후 반영, 1건은 병합 순서로 해소

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 중간 | `infra/stage0/ollama/bench.ps1` 필수 필드 검사 | `response`가 빠져 오류 응답에서 StrictMode 예외로 스크립트가 중단됨(PowerShell 5.1 재현) | 반영(개발자 승인): 검사 배열에 `response` 추가 |
| 2 | 중간 | `infra/stage0/compose.yaml` 4개 서비스 | `restart: unless-stopped`라 Docker를 다시 켜면 통로가 저절로 열림(IC-07과 어긋남) | 반영(개발자 승인): `restart: "no"` |
| 3 | 중간 | `infra/stage0/compose.yaml` 네트워크 | 공개·관리 서비스가 같은 기본 네트워크, 관리 테스트 서버가 `0.0.0.0:8080` → 라우트 실수 시 cloudflared가 관리 창구에 닿을 수 있음(SEC-06) | 반영(개발자 승인): `public`·`admin` 네트워크 분리, 관리 테스트 서버 `127.0.0.1:8080` |
| 4 | 중간 | 가이드 008·009·012 | `architecture-and-concepts.md` 참조가 이 브랜치에 없음 | 해소: 그 문서는 PR #12로 먼저 병합(2026-12-11) |
| 5 | 중간 | `setup-008` 13줄 | "이미지 3개"가 compose와 다름 | 반영: "Task 008은 2개, 009까지 4개" |
| 6 | 낮음 | `ollama/README.md`, `bench.ps1` 예시 | 가이드의 `-ExecutionPolicy Bypass` 실행과 다름 | 반영: 예시 통일 |
| 7 | 낮음 | `setup-009` 막혔을 때 표 | "(미확인, 9절)"이 가리키는 절이 틀림 | 반영: "출처 절" |
| 8 | 낮음 | `setup-012` 준비물 | 790GB 근거가 없음 | 반영: 개발자 확인 날짜·명령 표기 |

---

## 2026-12-11 · PR #9 노트북 운영 방식 변경과 Task 006·007 결과 반영

- 리뷰어: Antigravity CLI (Orca 읽기 검수, worker_done)
- 대상: `git diff develop...origin/feature/laptop-on-demand` (PRD, ROADMAP, DEVLOG, HANDOFF 신규, 가이드 006·007)
- 결과: 4건 (중간 2 · 낮음 2). 진행 숫자(0단계 8/16, 1단계 1/16, 필수 9/93) 일치, 지어낸 수치 없음, 미확인 표기 정직, 민감 정보 없음 확인
- 처리: 3건은 오래된 상태 표기라 소규모로 바로 반영(같은 브랜치). PRD 문구 1건은 개발자 확인을 받아 반영

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 중간 | `ROADMAP.md` Task 007 메모, Task 016 | 노트북 WSL·Docker·Compose 버전을 "Task 007에서 받지 않음"으로 둠. DEVLOG·HANDOFF에는 기록됨 | 반영: "2026-12-11 DEVLOG 기록됨"으로, Task 016은 개발 PC 쪽·에이전트 도구 버전만 남김 |
| 2 | 중간 | `ROADMAP.md` 1절 현재 상태 표, Task 018 | `HANDOFF.md`를 이 PR에서 만들었는데 "미생성", `[ ]`로 남음 | 반영: "생성됨(2026-12-11)", `[x]` |
| 3 | 낮음 | `PRD.md` IC-04 | "(Docker Desktop은 로그인 후 시작)"이 Docker 설정을 바꾸지 않고 서버로 켤 때 직접 실행하는 방침과 어긋나 보임 | 반영: 개발자 확인(재부팅 후 Docker Desktop은 직접 켬)에 따라 "서버로 쓸 때 Docker Desktop을 실행해 서비스를 다시 띄운다"로 수정 |
| 4 | 낮음 | `HANDOFF.md` 3절 | 두 브랜치를 "아직 커밋하지 않았다. 곧 PR 예정"으로 둬서 병합 뒤 실제와 다름 | 반영: PR #9·#10 번호로 바꾸고 최신 상태는 `git log`·PR 목록으로 확인하도록 정리 |

---

## 2026-12-11 · PR #10 리뷰 규칙 원본을 AGENTS.md로 모으고 정합

- 리뷰어: Antigravity CLI (Orca 읽기 검수, worker_done)
- 대상: `git diff develop...origin/feature/review-rule-align` (`AGENTS.md`, `.claude/rules/git.md`·`workflow.md`·`docs.md`)
- 결과: 1건 (낮음 1). 이전 규칙 충돌 5건(원본 일원화, 승인 예외, REVIEW.md 기록 주체, main 대상 PR 구분, 근거 우선순위 예외) 해소 확인, 규칙 파일 간 충돌 없음
- 처리: 원본(`AGENTS.md`)과 요약(`git.md`)의 명백한 어긋남이라 소규모로 바로 반영(`feature/review-rule-align`). PR #10의 기록도 이 파일 충돌을 피하려고 PR #9 쪽 `REVIEW.md`에 함께 남긴다

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 낮음 | `AGENTS.md` 5절 1·2항 | `git.md`에는 `main` 대상 PR도 `git diff main...<브랜치>`로 검수한다고 있으나 원본인 `AGENTS.md`에는 `develop` 대상만 있음 | 반영: 1항에 `main` 대상 PR도 같다고, 2항에 `main` 대상 diff를 추가 |

---

## 2026-12-11 · PR #6 DEVLOG 생성과 0단계 진행 결과 기록

- 리뷰어: Antigravity CLI (Orca 읽기 검수, worker_done)
- 대상: `docs/DEVLOG.md`(신규 전체), `docs/ROADMAP.md` 변경 영역 (`git diff develop...feature/devlog-stage0`)
- 결과: 4건 (중간 2 · 낮음 2). Task 005·013·017 완료 기준 충족, 진행 숫자·리스크 참조 일치, 민감 정보 없음 확인
- 처리: 4건 모두 문서 간 불일치를 맞추는 소규모 건이라 바로 반영(같은 브랜치 `feature/devlog-stage0`)

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 중간 | `DEVLOG.md` 0단계 절 | 1단계 Task 017이 0단계 절에 섞여 ROADMAP의 단계 구분(0단계 6/16, 1단계 1/16)과 어긋남 | 반영: `## 1단계 (진행 중)` 절을 만들어 Task 017 이동(doc-writer) |
| 2 | 중간 | `ROADMAP.md` 1절 현재 상태 표, Task 013 | `REVIEW.md`·`ANTIGRAVITY-NOTES.md`·`docs/guides/`가 "작성 중/커밋 전"으로 남아 실제 병합 이력(PR #1, #4)과 어긋남 | 반영: 병합 완료로 갱신(roadmap-writer) |
| 3 | 낮음 | `ROADMAP.md` Task 016·018 | DEVLOG가 "(신규)", "(Task 016에서 생성)"으로 남음 | 반영: "2026-12-11 생성됨"으로 갱신(roadmap-writer) |
| 4 | 낮음 | `DEVLOG.md` 0단계 남은 문제 | 미완료 0단계 Task 10건과 R-36이 빠짐 | 반영: 한 줄 추가(doc-writer) |

---

## 2026-12-11 · 0단계 문서 검수 반영분 재검수

- 리뷰어: Antigravity CLI (Gemini 4 Neon), Orca 위임 (Task `task_52ce48e2527b`)
- 대상: 아래 "0단계 문서 읽기 검수" 19건의 반영분(`feature/docs-review-fixes`, 커밋 전 `git diff`)과 이 파일
- 결과: 19건 중 18건 해결, 1건 일부(5번: ROADMAP에 AGENTS.md 자동 로드 확인 미반영 → 아래 새 지적 3과 같음). R-29·R-31은 PRD와 어긋나지 않음. 진행 현황 숫자와 Task 017·018의 [x] 표시는 실제 상태와 일치
- 새 지적: 3건 (높음 1 · 중간 2)

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 높음 | 작업 폴더 현재 브랜치 | 체크아웃 브랜치가 `main`이라 그대로 커밋하면 `main` 직접 커밋 금지(`git.md`) 위반 | 반영: 커밋 전에 `feature/docs-review-fixes`로 전환(수정 내용은 그대로 옮겨짐) |
| 2 | 중간 | `ROADMAP.md` 1절, Task 017 | 원격 저장소가 연결 안 됨으로 적힘(실제로는 `origin` = GitHub `msw-Hub/laterbox` 연결, `main`·`develop` 푸시됨) | 반영: roadmap-writer |
| 3 | 중간 | `ROADMAP.md` 1절, Task 018, R-03d, R-12 | AGENTS.md 자동 로드 확인 결과가 미반영되어 `AGENTS.md` 7절·이 파일과 모순 | 반영: roadmap-writer |

---

## 2026-12-11 · 0단계 문서 읽기 검수

- 리뷰어: Antigravity CLI (Gemini 4 Neon), Orca 위임 (Task `task_cc4800b006c6`)
- 기준: `docs/PRD.md`
- 대상(14개): `docs/ROADMAP.md`, `AGENTS.md`, `CLAUDE.md`, `.claude/rules/` 6개(workflow, docs, git, security, environment, versions), `.claude/agents/` 5개(roadmap-writer, backend-dev, frontend-dev, infra-dev, doc-writer)
- 기준 커밋: `86efec8` (main 첫 커밋)
- 함께 확인한 것: Antigravity 세션 시작 시 `AGENTS.md`가 자동으로 읽힌다 → PRD 12장 확인 항목 해결, `GEMINI.md` 불필요
- 결과: 19건 (높음 5 · 중간 10 · 낮음 4)
- 반영 브랜치: `feature/docs-review-fixes`

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 높음 | `git.md`, `doc-writer.md`, `ROADMAP.md` 3.4절·단계 리뷰 Task | `REVIEW.md` 기록 주체가 문서마다 다름(AGENTS.md는 Claude 기록, 나머지는 리뷰어 직접 기록) | 반영: `git.md`, `doc-writer.md`, `roadmap-writer.md`, `docs.md`를 "worker_done 보고 → Claude 기록"으로 통일. ROADMAP은 roadmap-writer |
| 2 | 높음 | `ROADMAP.md` Task 072 | 5단계에서 아직 배포 전인 앱의 API 응답 시간을 노트북에서 측정하게 되어 있음(배포는 6단계 Task 081, IC-11) | 반영(결정): 5단계는 개발 PC 또는 노트북 Ollama 단독으로 1차 수치, 노트북 API 응답 시간은 Task 081 배포 후. ROADMAP은 roadmap-writer |
| 3 | 높음 | `frontend-dev.md` | 화면 3개로 남아 있음(PRD 1.2는 4개). FR-01·08·09 근거와 로그인 화면 규칙 누락 | 반영: 화면 4개, 근거에 FR-01·02·06~09, 로그인·검색·삭제 화면 규칙 추가 |
| 4 | 높음 | `ROADMAP.md` 3.5절, Task 008·009·081·085~088 | `infra-dev` 담당이 Task 096에만 한정, 운영 스크립트 Task 담당이 Claude로 남음(PRD 9.1과 어긋남) | 반영: ROADMAP은 roadmap-writer |
| 5 | 높음 | `ROADMAP.md` Task 016·018, 1절 | 0단계 Task 016이 1단계 Task 018에서 만드는 `REVIEW.md`에 기록. 이미 있는 `AGENTS.md`·`CLAUDE.md`가 미생성으로 표시 | 반영: 이 검수 기록으로 `REVIEW.md` 생성. ROADMAP 현재 상태는 roadmap-writer |
| 6 | 중간 | `ROADMAP.md` 7단계 | 백업 보관 개수·기간과 NAS 관리자 정리 절차 Task 없음(PRD 6.4, 7.1) | 반영(결정): PRD에 수치가 없으므로 "보관 개수·기간 결정 [H]" 항목 추가, 런북·README에 기록. ROADMAP은 roadmap-writer |
| 7 | 중간 | `ROADMAP.md` Task 029·059·061·094 | 수정 IDOR 테스트 참조가 틀림, FR-12(Task 094)에 SEC-07 테스트 없음 | 반영: ROADMAP은 roadmap-writer |
| 8 | 중간 | `ROADMAP.md` Task 026·027 | Task 026이 뒤의 Task 027에서 만드는 관리 API 접근 차단을 검증 | 반영: ROADMAP은 roadmap-writer |
| 9 | 중간 | `environment.md`, `ROADMAP.md` Task 021 | 127.0.0.1 매핑 허용과 Task 021 "포트 미공개" 기준이 충돌 | 반영: 기본 Compose는 포트 없음, 필요 시 `docker-compose.dev.yml`로만 매핑(`environment.md`). ROADMAP은 roadmap-writer |
| 10 | 중간 | `ROADMAP.md` 3.5절, Task 089·090, `backend-dev.md` | 역할 표에 backend-dev·doc-writer 없음, 기록 Task 담당 불일치, backend-dev의 `docs/` 쓰기 권한이 `docs.md`와 충돌 | 반영: `backend-dev.md`의 `docs/`를 읽기 전용으로. ROADMAP은 roadmap-writer |
| 11 | 중간 | `AGENTS.md`, `git.md` | `feature/ag-*` 브랜치가 `git.md` 이름 규칙에 없음 | 반영: `git.md` 브랜치 이름 절에 추가 |
| 12 | 중간 | `ROADMAP.md` Task 006 | IC-07 "덮개를 열고 거치대에 둔다" 누락 | 반영: ROADMAP은 roadmap-writer |
| 13 | 중간 | 에이전트 정의, `AGENTS.md` | 주석 규칙이 전역 `~/.claude/CLAUDE.md`에만 있어 Antigravity가 볼 수 없음 | 반영: `AGENTS.md` 2절에 "코드 주석과 로그" 추가, 에이전트 정의의 참조를 이 절로 변경 |
| 14 | 중간 | `AGENTS.md` 6절, `git.md` | 이어받기 영역·문서 범위·승인 단위·브랜치 기준이 모호 | 반영(결정): `AGENTS.md` 6절에 기준 추가(백엔드 기본, HANDOFF "다음 할 일"은 승인된 것으로 봄, 문서는 HANDOFF 작업 기록만, 브랜치 유지). `git.md` 절 제목을 "에이전트 작업 규칙"으로 |
| 15 | 중간 | `versions.md`, `AGENTS.md`, `docs.md` | context7을 못 쓸 때 대안 없음, Claude의 리뷰 결과 기록 위치 불명확 | 반영(결정): `versions.md`에 공식 문서·출처 기록 대안, `AGENTS.md` 5절·`docs.md`에 Claude 리뷰도 `REVIEW.md`에 기록 |
| 16 | 낮음 | `ROADMAP.md` Task 037·039·040·067 | `articles` 추출·요약 상태 갱신 누락(PRD 4.2) | 반영: ROADMAP은 roadmap-writer |
| 17 | 낮음 | `roadmap-writer.md`, `ROADMAP.md` 1절·R-21 | 옛 역할 표기와 "작성 중" 메모가 남음 | 반영: `roadmap-writer.md` 역할 표기 갱신. ROADMAP은 roadmap-writer |
| 18 | 낮음 | `git.md` | 브랜치 예시의 Task 번호가 실제와 다름 | 반영: 037·045로 수정 |
| 19 | 낮음 | `ROADMAP.md` Task 024, 7장 추적표 | CSRF 연동 참조 번호와 추적표 요구사항 ID 불일치 | 반영: ROADMAP은 roadmap-writer |
