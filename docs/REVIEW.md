# REVIEW.md

laterbox의 리뷰 기록이다(PRD DP-05). Antigravity CLI의 검수 결과와 Claude Code가 Antigravity 구현분을 리뷰한 결과를 남긴다. 기록은 Claude 메인 세션이 한다(`AGENTS.md` 5절).

- 리뷰어는 파일을 고치지 않는다. 지적 반영 여부는 개발자가 정하고, 반영은 구현 담당이 한다.
- 새 리뷰는 위에 추가한다(최신순).
- 처리 칸: `반영`(어디에 반영했는지) / `보류`(이유) / `기각`(이유) / `대기`

---

## 2026-12-17 · Task 111(본문 직접 넣기) 설계 문서 — 커밋 전 검수 2건

- 1차 리뷰어: Claude 하위 세션(Opus, Gemini 대신). 처리: Claude 메인 세션. 대상: 커밋 전 작업 트리(PRD, API, SCREENS, 시안, ROADMAP). 판정: 수정 후 병합. 지적 6건(중간 2, 낮음 4). API 계약 대조 어긋남 2건([1], [3]). 외부 유출 점검 5항목 모두 없음
- 2차 리뷰어: Antigravity CLI(Gemini neon-high, 개발자 지시로 입력 형식 한 건만). 판정: B안(붙여넣은 HTML + 텍스트 폴백) 조건부 추천. 조건은 아래 7~13번
- 재검수: Claude 하위 세션(Opus). 1~12번 반영 확인, 판정 병합 가능, 낮음 4건(14~17번) 반영. 외부 유출 점검 5항목 모두 없음

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 중간 | API 22번, PRD 4.1(5) | 다시 넣기 때 이미 대기 중인 요약 작업이 있어 새로 만들면 유니크 인덱스 위반(500). 5단계 전에는 성공 글이 모두 이 상태 | 개발자 결정: 수집 중·AI가 요약하는 중만 409(버튼 잠금), 대기 중이면 허용하고 살아 있는 작업은 그대로 씀. 글 행을 먼저 잠그고 한도 차감까지 한 트랜잭션 |
| 2 | 중간 | API 22번 | 텍스트를 이어 붙이면 붙여넣은 `<a>` 같은 글자가 태그가 됨(이스케이프 누락) | 반영: 텍스트로 넣어 이스케이프, 문단 안 줄바꿈은 `<br>` |
| 3 | 낮음 | PRD 3장, ROADMAP, API 목록 | 필수 기능 수, FR-18 대응표, 기능·데모 차단 목록 누락 | 반영 |
| 4 | 낮음 | API 22번 | 이전 AI 요약·태그 삭제가 PRD 근거 없이 확정처럼 적힘, 한도 차감의 원자성 미기재 | 개발자 확정(지움) → FR-18에 추가. 한도 차감을 같은 트랜잭션에 명시 |
| 5 | 낮음 | SCREENS 6.3 | 길이 초과 문구, 저장 중 버튼 비활성 누락 | 반영 |
| 6 | 낮음 | 시안 `read.html` | 다시 넣기 버튼에 `btn` 클래스 누락 | 반영 |
| 7 | (Gemini) | API 22번 | 붙여넣은 `<base>`가 링크 기준 주소를 바꿈(Readability 경로의 제거가 이 경로에는 없음) | 반영: 정제 전 제거, 기준 주소는 글의 원래 URL |
| 8 | (Gemini) | API 22번 | `div`가 허용 태그가 아니라 Notion·React 사이트의 문단이 한 줄로 붙음 | 반영: `div`→`p` |
| 9 | (Gemini) | API 22번 | Google Docs 복사 HTML의 전체 `b` 래퍼로 글 전체가 굵게 저장됨 | 반영: 그 래퍼만 벗김 |
| 10 | (Gemini) | API 22번 | 깊은 중첩·큰 Word 마크업 | 반영: jsoup 1.24.1 깊이 상한 512 기본(메인 세션 확인), html·text 각 1,000,000자, 요청 8MB |
| 11 | (Gemini) | SCREENS 6.3 | 붙여넣은 뒤 고쳐도 숨겨 둔 HTML이 저장되면 고친 내용이 무시됨 | 반영: 빈 칸에 한 번 붙여넣은 HTML만 보관, 고치면 버림, 저장 형식 한 줄 표시 |
| 12 | (Gemini) | SCREENS 6.3 | iPhone Safari는 입력 칸 붙여넣기에서 HTML이 비는 일이 흔함 | 반영: 비면 텍스트로 저장(기능은 유지) |
| 14 | 낮음(재검수) | API 22번 목적, 시안 주석 | B안 이전 문구("일반 텍스트") 남음 | 반영 |
| 15 | 낮음(재검수) | API 22번 요약 작업 | 잠금 근거를 "작업 → 글 순서"로 잘못 적음(실제는 `FOR UPDATE OF j, a SKIP LOCKED`) | 반영: 결론(교착·인덱스 위반 없음)은 같고 근거만 고침 |
| 16 | 낮음(재검수) | PRD FR-18 | 수집 중에도 잠긴 버튼처럼 적힘(화면은 숨김) | 반영 |
| 17 | 낮음(재검수) | ROADMAP Task 111 | 요약·태그 삭제, 본문 행 갱신, 요청 크기 상한 구현 항목 누락 | 반영 |
| 13 | (Gemini) | 프론트 렌더링 | 정제 HTML을 그대로 그리므로 CSP를 다층 방어로 권함 | 보류: 현재 CSP 설정·계획 없음(메인 세션 확인). 자동 수집 본문에도 해당해 Task 111과 따로 개발자 결정 (`docs/TECH.md` 2절 주의 10) |

---

## 2026-12-17 · PR #86(4단계 Task 063·110·111 문서 반영) 문서

- 리뷰어: Claude 하위 세션(Opus, Gemini 대신). 처리: Claude 메인 세션. 대상: 커밋 전 작업 트리. 판정: 수정 후 병합. 지적 6건(중간 1, 낮음 5) 모두 반영. 진행 숫자(Task 헤더 수·✅ 73개)와 코드 대조(상수, `PickMethod`, 로그 심각도) 일치. 외부 유출 점검 5항목 모두 없음

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 중간 | `docs/DEVLOG.md` 결정 4 | "라이브러리 쓰지 않음"이 결정 20으로 바뀐 표시가 없어 둘 다 유효해 보임 | 반영: "결정 20으로 바뀜" 표시 |
| 2 | 낮음 | `docs/ROADMAP.md` 3.1a·4단계 설명·6단계 목표 | 프론트 묶음 목록에 Task 111 누락 | 반영 |
| 3 | 낮음 | `docs/ROADMAP.md` Task 111 | 서버 세부(20만 자 초과 거부, 한도 차감 없음 등)가 PRD 근거 없이 확정처럼 보임 | 반영: "안, 명세서 FR 결정 줄 확정 때 함께 정함" 표시 |
| 4 | 낮음 | `docs/ROADMAP.md` Task 063, `docs/DEVLOG.md` | PRD 11장 인용이 원문과 다름 | 반영: 원문으로 |
| 5 | 낮음 | `docs/ROADMAP.md` Task 063 | AI타임스 "본문 0"과 "76자" 표기 섞임 | 반영: 통일 |
| 6 | 낮음 | `docs/ROADMAP.md` Task 111 | 앞뒤 빈 줄 모양 | 반영 |

- 참고(지적 아님): 7.1 추적표 FR-03 행에 056·110·111이 없음 → 다음 문서 PR(Task 064 반영)에서 추가

---

## 2026-12-17 · PR #85(본문 고르기 개선) Task 110

- 리뷰어: Claude 하위 세션(Opus, Gemini 할당량 소진으로 대신함, 개발자 지시). 처리: Claude 메인 세션. 대상: 커밋 `c015d16`(PR 전 검수). 판정: 조건부 승인. 지적 4건(중간 1, 낮음 3). 외부 유출 점검 5항목 모두 없음. 검수자가 확인하지 못한 "실행 의존 jsoup뿐"은 메인 세션이 runtimeClasspath로 확인(tika-readability → jsoup 1.24.1)
- 계획 검토(구현 전, 같은 방식): 고친 뒤 진행. 높음 1(Readability가 문서의 `<base>` 기준으로 링크를 미리 절대 주소로 바꿔, 기존에 막아 둔 base 공격이 새 경로에서 뚫림 → 복사본에서 base 제거·documentUri 명시·테스트), 중간 3(되돌림은 원본 문서로, 고른 방법을 결과에 남겨 로그, 글자 상한은 운영 로그로 관측), 낮음 2 → 모두 반영
- 라이브러리 선정 교차 조사: Gemini(Antigravity)가 메인 세션이 놓친 Apache `tika-readability` 4.3.0을 찾아 1순위로 추천. 메인 세션이 Maven 메타데이터·POM·jar API로 확인하고 같은 10개로 시험해 채택. Codex는 계정에서 gpt-5.5를 쓸 수 없어 참여하지 못함

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 중간 | `ContentSanitizer` 예외 처리, `ExtractJobHandler` 로그 | 처리량 상한 초과(예상 가능한 실패)와 라이브러리 버그(예외 상황)가 같은 `FALLBACK_ERROR`·warn으로 남아 원인을 구분할 수 없음 | 반영(`dfb3d52`): `FALLBACK_LIMIT`(warn)과 `FALLBACK_ERROR`(error)로 나누고 예외 클래스 이름을 로그에 남김 |
| 2 | 낮음 | `정제는_넘겨받은_문서를_바꾸지_않는다` | Readability 경로를 탔는지 확인하지 않아 복사를 빼도 통과할 수 있음 | 반영: 경로 확인 추가 |
| 3 | 낮음 | XSS 표 테스트의 긴 본문 경로 | 일부 항목은 Safelist가 아니라 Readability가 먼저 지워 통과 | 기각: 두 경로 모두 정제를 거치고 짧은 경로가 Safelist를 직접 검증 |
| 4 | 낮음 | 되돌림 테스트 | 200자 기준(`FALLBACK_SHORT`)을 직접 짚는 테스트가 없음 | 반영: 150자 남짓 본문으로 확인하는 테스트 추가 |

---

## 2026-12-17 · PR #84(4단계 Task 059~062·100 문서 반영) 문서

- 리뷰어: Claude 하위 세션(Opus, Gemini 대신). 처리: Claude 메인 세션. 대상: 커밋 전 작업 트리. 판정: 병합 가능. 지적 2건(낮음 2). 외부 유출 점검 5항목 모두 없음

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 낮음 | `docs/ROADMAP.md` Task 062 결과 | 시나리오 S31(페이지 사이 삭제)을 테스트하지 않은 이유가 없음 | 반영: 이유 한 줄 추가 |
| 2 | 낮음 | `docs/REVIEW.md` PR #82 절 | 옮겨진 로컬 커밋 해시 표기가 PR #83 절과 다름 | 반영: "(PR 전 검수, 뒤에 develop 위로 옮김)" 추가 |

---

## 2026-12-16 · PR #83(읽음 표시 API와 읽음 필터) Task 100

- 리뷰어: Claude 하위 세션(Opus, Gemini 주간 할당량 부족으로 대신함). 처리: Claude 메인 세션. 대상: 로컬 커밋 `b66f4f8`(PR 전 검수, 뒤에 develop 위로 옮김). 판정: 병합 가능. 지적 1건(낮음 1). 계획 검토(구현 전): 그대로 진행, 낮음 4건 반영(테스트 값 정확히 적기, 문자열 true·숫자 1 실제 동작 확인 등). API 계약 일치. 외부 유출 점검 5항목 모두 없음

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 낮음 | `DemoReadOnlyIntegrationTest` | 데모 403 뒤 읽음 상태가 그대로인지 확인하지 않음 | 기각: 보안 필터가 컨트롤러보다 먼저 막아 상태가 바뀔 수 없다 |

---

## 2026-12-16 · PR #82(제목·출처 검색) Task 062

- 리뷰어: Claude 하위 세션(Opus, Gemini 대신). 처리: Claude 메인 세션. 대상: 로컬 커밋 `aeca3e0`(PR 전 검수, 뒤에 develop 위로 옮김). 판정: 병합 가능. 지적 2건(낮음 2). 계획 검토(구현 전): 고친 뒤 진행, 중간 2건 반영(Java 텍스트 블록에서 `ESCAPE '\'`가 깨지는 문제, 공용 관리자·데모 계정 글을 지우는 테스트 준비 대신 무작위 표식). 외부 유출 점검 5항목 모두 없음

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 낮음 | `docs/API.md` 8번 상태 코드 | NUL 문자 검색어의 400 사유가 계약에 없음 | 반영: 개발자 확정 뒤 `da74aa4`에서 400 사유에 추가 |
| 2 | 낮음 | `ArticleSearchIntegrationTest` | S26·S27·S29를 검색어와 함께 확인하지 않음 | 기각: 같은 정렬·페이지 계산을 `ArticleListIntegrationTest`가 확인(겹치는 테스트) |

---

## 2026-12-16 · PR #81(글 읽기 API에 정제 본문과 대체 요약 반영) Task 061

- 리뷰어: Claude 하위 세션(Opus, Gemini 대신). 처리: Claude 메인 세션. 대상: 로컬 커밋 `a3ef72f`(뒤에 Squash 병합). 판정: 병합 가능. 지적 2건(낮음 2), 모두 반영(`98a4451`). 계획 검토(구현 전): 고친 뒤 진행, 중간 1건 반영(본문 조회를 `JdbcClient` 대신 JPA로, `backend.md` 3절). API 계약 일치. 외부 유출 점검 5항목 모두 없음

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 낮음 | `ArticleIdorIntegrationTest` | 본문 행을 넣었지만 남의 본문이 새지 않는지 실제로 확인하지 않음 | 반영: 404 응답에 `data`가 없는지, 내 글은 본문이 나오는지 확인 |
| 2 | 낮음 | `ArticleIdorIntegrationTest` | import 순서 | 반영 |

---

## 2026-12-16 · PR #80(내 글 목록 API) Task 060

- 리뷰어: Antigravity CLI(Gemini neon-high). 처리: Claude 메인 세션. 대상: 로컬 커밋 `9b01e22`. 판정: 병합 가능. 지적 없음. API 계약 일치(Task 060 범위). 외부 유출 점검 5항목 모두 없음
- 계획 검토(구현 전, Gemini): 고친 뒤 진행, 지적 4건(중간 2, 낮음 2) 모두 구현에 반영

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 중간 | 계획(페이지 계산) | 큰 page 값에서 건너뛸 개수·다음 페이지 여부가 int로 넘침, 0건일 때 전체 페이지 수가 1이 됨 | 반영: long 계산, 0건이면 0 |
| 2 | 중간 | 계획(테스트) | 0건, 나누어떨어지는 경계, int 최댓값, `+09:00`, 미로그인 401 테스트 빠짐 | 반영 |
| 3 | 낮음 | 계획(개수 쿼리) | 같은 개수 쿼리를 두 번 실행할 수 있음 | 반영: 한 번 센 값을 함께 씀 |
| 4 | 낮음 | 계획(문서) | 아직 받지 않는 파라미터 안내와 기동 확인 | 반영: 컨트롤러 Javadoc, 기동 확인은 통합 테스트로 갈음(개발자 승인) |

---

## 2026-12-16 · PR #79(글 소프트 삭제와 대기 작업 취소) Task 059

- 리뷰어: Antigravity CLI(Gemini neon-high). 처리: Claude 메인 세션. 대상: 로컬 커밋 `3d6db09`. 판정: 수정 후 병합. 지적 1건(중간 1), 반영(`a59bf2e`). API 계약 일치. 외부 유출 점검 5항목 모두 없음
- 반영분 재확인(`3d6db09..a59bf2e`, Gemini): 병합 가능, 지적 없음. 작업 가져오기의 보장(중복 방지, 삭제 글·이용 중지 회원 제외, 순서)이 유지되고 새 교착 경로가 없음을 확인

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 중간 | `JobClaimRepository.claimOne` | 삭제는 글 → 작업, 가져오기는 작업 → 글 순서로 잠가 동시에 겹치면 교착 상태 | 반영: 개발자 승인(추천안 A) 뒤 `FOR UPDATE OF j, a SKIP LOCKED`와 겹침 테스트. 옛 SQL은 같은 테스트에서 deadlock으로 실패함을 확인 |

---

## 2026-12-16 · PR #78(4단계 Task 054~058 문서 반영)

- 리뷰어: Antigravity CLI(Gemini neon-high). 처리: Claude 메인 세션. 대상: 커밋 전 작업 트리. 판정: 수정 후 병합. 지적 4건(중간 1, 낮음 3), 모두 반영. 외부 유출 점검 5항목 모두 없음

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 중간 | `docs/ROADMAP.md` | Task 054 결과 줄이 같은 문장을 가진 Task 031 아래에 잘못 들어감 | 반영: Task 054로 옮김 |
| 2 | 낮음 | `docs/REVIEW.md` | 표의 '같은 파일' 위치 표기 | 반영: 파일 이름으로 |
| 3 | 낮음 | `docs/guides/search-scenarios.md` | 제목·상태 문장·5절 제목이 확정 전 표현 | 반영 |
| 4 | 낮음 | `docs/ROADMAP.md` | 1단계 칸의 "다음은 Task 054", Task 061의 "컬럼이 생기는 Task 100" 문구 | 반영 |

---

## 2026-12-16 · PR #77(오류 유형별 최대 시도 횟수와 Retry-After) Task 058

- 리뷰어: Antigravity CLI(Gemini neon-high). 처리: Claude 메인 세션. 대상: 로컬 커밋 `090295c`(PR 전 검수). 판정: 병합 보류. 지적 5건(높음 1, 중간 2, 낮음 2), 모두 반영(`8427598`). 외부 유출 점검 5항목 없음

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 높음 | `JobFailureService.fail` | 모르는 오류 유형을 그대로 `jobs.error_type`에 넣으면 `ck_jobs_error_type` 위반으로 전체가 되돌아가 작업이 PROCESSING에 남음 | 반영: 저장값은 null, 원래 이름은 경고 로그와 `last_error` 앞에. 실제 DB 통합 테스트 추가 |
| 2 | 중간 | `JobRetryPolicy.maxAttempts`·`isKnownType` | null이면 `Set.of(...).contains(null)`에서 예외 | 반영: null 가드(모르는 유형 4회) |
| 3 | 중간 | `ExtractJobHandlerIntegrationTest` | 워커가 Retry-After를 실패 처리로 넘기는지 검증하는 테스트 없음 | 반영: 429 테스트에 다음 시도 시각 = 실패 시각 + 120초 단언 |
| 4 | 낮음 | `JobRetryPolicy` | 삼항 연산자 2곳(`backend.md` 1절) | 반영: `if`로 |
| 5 | 낮음 | `ExtractJobHandlerIntegrationTest` | EMPTY_CONTENT 테스트가 작업 FAILED를 확인하지 않음 | 반영 |

---

## 2026-12-16 · PR #76(대체 요약과 본문 저장 단일 트랜잭션) Task 057

- 리뷰어: Antigravity CLI(Gemini neon-high). 처리: Claude 메인 세션. 대상: 로컬 커밋 `8292105`. 판정: 병합 가능. 지적 4건(낮음 4), 모두 반영(`6158f1a`). 외부 유출 점검 5항목 없음

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 낮음 | `ExtractJobHandlerIntegrationTest` 롤백 테스트 | 아무 예외나 났는지만 확인 | 반영: `DataIntegrityViolationException`과 제약 이름 `ux_jobs_article_type_active` 단언 |
| 2 | 낮음 | `JobWorker` | 결과 반영 중 예외가 워커 반복을 끊음 | 반영: 잡아서 error 로그 후 다음 작업(작업은 점유 만료 뒤 복구) |
| 3 | 낮음 | `ArticleExtractRepository` 주석 | PRD 4.1(3) 표기 | 반영: 4.1(2) |
| 4 | 낮음 | `FallbackSummaryPicker` | 보이지 않는 nbsp 문자를 그대로 씀 | 반영: `\u00A0` |

---

## 2026-12-16 · PR #75(본문 정제와 20만 자 자르기) Task 056

- 리뷰어: Antigravity CLI(Gemini neon-high). 처리: Claude 메인 세션. 대상: 로컬 커밋 `6f61519`(다시 쌓기 전). 판정: 수정 후 병합. 지적 5건(중간 3, 낮음 2), 모두 반영(`144b30c`). 외부 유출 점검 5항목 없음

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 중간 | `ContentSanitizer.truncate` | 닫는 태그가 많으면 다음 자를 위치가 음수가 되어 예외. 상한 0 이하도 막지 않음 | 반영: 상한 0 이하는 설정 오류, 음수면 위치를 절반으로 |
| 2 | 중간 | `ContentSanitizer.sanitize` | 잘라낸 앞부분이 공백뿐이어도 빈 본문으로 걸리지 않음 | 반영: 자른 뒤 다시 검사 |
| 3 | 중간 | `ContentSanitizerTest` | 숨긴 스킴(공백·제어 문자·엔티티)·vbscript, 허용 태그의 href·src·srcdoc, base 태그, 깊은 중첩·이모지·잘린 뒤 빈 본문 테스트 없음 | 반영: 테스트 추가(base 태그는 상대 링크 기준으로 쓰이지 않음을 확인) |
| 4 | 낮음 | `ContentSanitizer` | 보이지 않는 nbsp 문자를 그대로 씀 | 반영: `\u00A0` |
| 5 | 낮음 | `ContentSanitizer` 주석 | 근거를 R4·R8로 적음 | 반영: PRD 절 번호로 |

---

## 2026-12-16 · PR #74(EXTRACT 처리기) Task 055

- 리뷰어: Antigravity CLI(Gemini neon-high). 처리: Claude 메인 세션. 대상: 로컬 커밋 `f2a47fe`. 판정: 수정 후 병합. 지적 4건(중간 1, 낮음 3), 모두 반영(`36c9e32`). 외부 유출 점검 5항목 없음

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 중간 | `DiagnosticExtractHandler`, `ExtractJobHandler` | 강제 종료 확인 설정이 실제 처리기를 돌려 확인 스크립트가 깨짐 | 반영: 확인용 처리기를 되살리고 같은 설정으로 서로 배타 등록. `docs/TECH.md` 문구도 고침 |
| 2 | 낮음 | `ExtractJobHandler` | ResultWriter를 람다로 씀(`backend.md` 1절) | 반영: 익명 클래스 |
| 3 | 낮음 | 같은 파일 | 쓰지 않는 `@Slf4j` | 반영: 파싱 실패 때 예외 클래스 이름만 warn |
| 4 | 낮음 | 테스트 | 테스트 HTML을 파일 경로로 읽음 | 반영: 클래스패스로 |

---

## 2026-12-16 · Task 054 검색 테스트 시나리오 초안(`docs/guides/search-scenarios.md`)

- 리뷰어: Antigravity CLI(Gemini neon-high). 처리: Claude 메인 세션. 판정: 고친 뒤 확정. 지적 8건(중간 6, 낮음 2), 모두 반영. D1~D4 모두 동의. 외부 유출 점검 5항목 없음
- 반영: 결과를 최신순으로 표기, B2 글과 태그 열 추가, page·readStatus 400 검증, D4는 공백을 지운 뒤 길이, 0건만 보는 조합 보완, OR 괄호 누락을 잡는 시나리오, `%` 100자, 응답 메타 필드

---

## 2026-12-16 · PR #73(3단계 완료 판정과 SSRF 문서 반영) Task 053

- 리뷰어: Antigravity CLI(Gemini neon-high). 처리: Claude 메인 세션. 판정: 수정 후 병합. 지적 4건(중간 2, 낮음 2), 모두 반영. 외부 유출 점검 5항목 없음(`secret-scan:allow` 줄은 차단 대역 경계·문서용 대역·공인 예시·Docker 기본 주소·Java 버전 번호만임을 확인)

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 중간 | `docs/guides/code-flow-stage3.md`, `docs/ROADMAP.md` Task 055, `docs/guides/ssrf-scenarios.md` 시나리오 54 | 본문을 바이트로 넘기는 결정(PRD SSRF-10, PR #71) 뒤에도 `Jsoup.parse(String)`·문자열 본문 문구가 남음 | 반영: `Jsoup.parse(InputStream, charsetName, baseUri)`와 바이트·문자 집합으로 고침 |
| 2 | 중간 | `docs/guides/ssrf-reading-guide.md` 4절 표 | 리바인딩을 막는 겹을 연결 직전 검사(겹3)로 적음. 실제로는 리다이렉트로 다시 물을 때 SafeDns(겹2)가 막음 | 반영: 겹2로 고치고 겹3 설명을 "앞 겹을 건너뛴 연결·해석 안 된 주소·허용 밖 포트를 막는 마지막 문"으로 |
| 3 | 낮음 | 같은 문서 3절 | 저장 API가 공인 IP 직접 표기까지 400으로 막는 것처럼 읽힘 | 반영: 차단 대역·비표준 표기만 400, 공인 IP 직접 표기는 통과 |
| 4 | 낮음 | `docs/guides/ssrf-scenarios.md` 5절 | 리바인딩 시나리오 번호가 #21(보강 뒤 #27) | 반영 |

---

## 2026-12-16 · PR #72(SSRF 통합 시나리오) Task 052

- 리뷰어: Antigravity CLI(Gemini neon-high). 처리: Claude 메인 세션. 판정: 수정 후 병합. 지적 2건(중간 2), 모두 반영. 외부 유출 점검 5항목 없음
- PR 전에 로컬 브랜치 diff로 검수받고 반영한 뒤 PR을 열었다

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 중간 | `SafeHttpClientWiringIntegrationTest` | 운영 빈 테스트가 모두 주소 글자 검사에서 먼저 막혀 운영 DNS·소켓·실제 운영체제 DNS 경로를 지나지 않음. 테스트 부품이 섞여도 통과, Connection: close 확인 없음 | 반영: 정확한 클래스·같은 인스턴스 확인, 인터셉터 확인, 운영 OkHttp 빈 직접 호출, `localhost` 실제 DNS 결과 차단 확인, 127.0.0.2 운영 차단 추가 |
| 2 | 중간 | `SsrfScenarioReportTest` | 차단 시나리오(직접 표기, 공인+사설)에 테스트 서버를 허용하는 분류기가 섞임 | 반영: 운영 분류기만 쓰는 DNS·소켓으로 분리, `mixed.test`는 공인 예시 주소 + 사설 |

---

## 2026-12-16 · PR #71(응답 형식·크기 제한) Task 051

- 리뷰어: Antigravity CLI(Gemini neon-high). 처리: Claude 메인 세션. 판정: 병합 가능. 지적 1건(낮음), 개발자 결정으로 반영. 외부 유출 점검 5항목 없음
- PR 전에 로컬 브랜치 diff로 검수받고 반영한 뒤 PR을 열었다

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 낮음 | `SafeHttpClient.readBody` | 헤더에 문자 집합이 없는 EUC-KR 페이지를 UTF-8로 바꿔 넘겨, 문서 안 meta 태그로 되살릴 수 없음 | 반영(개발자 결정): 본문을 바이트와 헤더 문자 집합으로 넘기고 PRD SSRF-10 문구 변경, 테스트 1건 추가 |

---

## 2026-12-16 · PR #70(수동 리다이렉트와 15초 공유 마감) Task 050

- 리뷰어: Antigravity CLI(Gemini neon-high). 처리: Claude 메인 세션. 판정: 수정 후 병합. 지적 3건(중간 2, 낮음 1), 모두 반영. 외부 유출 점검 5항목 없음
- PR 전에 로컬 브랜치 diff로 검수받고 반영한 뒤 PR을 열었다

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 중간 | `SafeHttpClient.hasUserInfoMark` | 빈 사용자 정보 검사가 쿼리 안 `//…@`를 잘못 잡고, 섞인 슬래시와 첫 주소의 `http://@host/`를 놓침 | 반영: 스킴 뒤 구분자가 둘 이상일 때만 호스트 부분으로 보고, 첫 주소에도 적용 |
| 2 | 중간 | `SafeHttpClientRedirectTest` | 상태 코드 → 실패 유형 매핑(408, 429, 5xx, 4xx) 테스트 없음 | 반영: 매개변수 테스트와 429 Retry-After 테스트 추가 |
| 3 | 낮음 | `application.yaml` | 하루 저장 한도 주석이 fetch 설정 위로 밀려남 | 반영 |

---

## 2026-12-16 · PR #69(수집용 OkHttp 클라이언트) Task 049

- 리뷰어: Antigravity CLI(Gemini neon-high). 처리: Claude 메인 세션. 판정: 수정 후 병합. 지적 1건(중간), 반영. 외부 유출 점검 5항목 없음
- PR 전에 로컬 브랜치 diff로 검수받고 반영한 뒤 PR을 열었다

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 중간 | `SafeHttpClientConfigTest` | JVM 프록시 테스트가 클라이언트를 만든 뒤 프록시를 바꿔, 운영 코드에서 NO_PROXY를 지워도 통과(OkHttp가 build 때 프록시를 고정) | 반영: 프록시를 바꾼 뒤 클라이언트를 만든다 |

---

## 2026-12-16 · PR #68(연결 직전 검사 SocketFactory) Task 048

- 리뷰어: Antigravity CLI(Gemini neon-high). 처리: Claude 메인 세션. 판정: 병합 가능. 지적 1건(낮음), 반영. 외부 유출 점검 5항목 없음
- PR 전에 로컬 브랜치 diff로 검수받고 반영한 뒤 PR을 열었다

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 낮음 | `TestCertificates` | keytool 출력을 먼저 읽어 60초 제한이 동작하지 않고, 실패 시 임시 폴더가 남음 | 반영: 출력 버림, 제한 시간 넘으면 강제 종료, finally로 정리 |

---

## 2026-12-16 · PR #67(SafeDns) Task 047

- 리뷰어: Antigravity CLI(Gemini neon-high). 처리: Claude 메인 세션. 판정: 수정 후 병합. 지적 1건(중간), 검수자 제안 중 한 안으로 처리. 외부 유출 점검 5항목 없음
- PR 전에 로컬 브랜치 diff로 검수받고 반영한 뒤 PR을 열었다

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 중간 | `SsrfBlockedException` | `UnknownHostException`을 상속해 부르는 쪽 IOException 처리에 흡수되면 재시도로 잘못 분류될 수 있음 | 반영: 상속은 유지하고 `SafeHttpClient`가 이 예외를 먼저 잡아 SSRF_BLOCKED로 바꾼다(PR #70). OkHttp가 다음 주소로 붙는 문제는 SafeDns가 첫 주소만 넘기도록 막음(PR #69) |

---

## 2026-12-16 · PR #66(IP 직접 표기 검사) Task 046

- 리뷰어: Antigravity CLI(Gemini neon-high). 처리: Claude 메인 세션. 판정: 수정 후 병합. 지적 3건(중간 3), 모두 반영. 외부 유출 점검 5항목 없음
- PR 전에 로컬 브랜치 diff로 검수받고 반영한 뒤 PR을 열었다

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 중간 | `TargetUrlPolicy.checkHost` | 대괄호 없는 IPv6(`::1`)를 도메인으로 통과. OkHttp `HttpUrl.host()`가 대괄호를 떼므로 리다이렉트 검사에서 구멍 | 반영: 콜론이 있으면 IPv6 경로로 판정 |
| 2 | 중간 | 같은 메서드 | 대괄호를 벗겨 해석해 `[]`가 루프백으로 오판되고, `[example.com]`은 실제 DNS 조회 | 반영: IPv6 글자만 허용하고 대괄호를 붙인 채 해석 |
| 3 | 중간 | `SaveUrlValidatorTest` | 전각 점 주소 테스트 누락 | 반영 |

---

## 2026-12-16 · PR #65(SSRF 주소 분류기) Task 045

- 리뷰어: Antigravity CLI(Gemini neon-high). 처리: Claude 메인 세션. 판정: 병합 가능. 지적 1건(낮음), 반영. 외부 유출 점검 5항목 없음
- PR 전에 로컬 브랜치 diff로 검수받고 반영한 뒤 PR을 열었다

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 낮음 | `AddressClassifier.isBlocked(byte[])` | null이면 NullPointerException | 반영: null이면 차단, 테스트 추가 |

---

## 2026-12-16 · PR #64(2단계 완료 판정과 밀린 문서 반영) Task 043

- 리뷰어: Antigravity CLI. 처리: Claude 메인 세션. 판정: 병합 가능. 지적 4건(낮음), 모두 반영. 외부 유출 점검 5항목 없음

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 낮음 | `docs/ROADMAP.md` 1단계 행 | "다음은 042다"가 남아 2단계 완료 행과 어긋남 | 반영: "2단계 완료, 다음은 3단계 Task 044" |
| 2 | 낮음 | `docs/guides/code-flow-stage2.md` 흐름 3 | 이용 중지 회원 작업을 거르는 단계를 흐름 6의 2번으로 적음(실제 4번) | 반영 |
| 3 | 낮음 | 같은 문서 흐름 8 | `markArticleWaiting`의 클래스가 `LeaseRecoveryRepository`처럼 보임 | 반영: `JobFailureRepository` 명시 |
| 4 | 낮음 | `docs/TECH.md` 2절 | 새 결정 행에 "고르지 않은 것" 열이 빠짐 | 반영 |

---

## 2026-12-16 · PR #63(강제 종료 후 lease 복구와 fencing 증명) Task 042

- 리뷰어: Antigravity CLI. 처리: Claude 메인 세션. 판정: 수정 후 병합. 지적 3건(중간 2, 낮음 1), 모두 반영. 외부 유출 점검 5항목 없음

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 중간 | `infra/scripts/kill-recovery-test.ps1` | 정리(`down -v`)가 기본 프로젝트 이름(laterbox)을 써서 개발용 DB·Ollama 모델 볼륨까지 지움. 중간 실패 시 정리 안 됨 | 반영: 전용 프로젝트 `-p laterbox-killtest`, `try/finally`. 첫 실행에서 실제로 지워졌음(교차 검수 사례) |
| 2 | 중간 | 같은 파일 | 최종 상태를 출력만 하고 판정하지 않아 실패해도 종료 코드 0 | 반영: `COMPLETED|2`, `FAILED|4`가 아니면 실패로 끝냄. 다시 실행해 통과 |
| 3 | 낮음 | 같은 파일 | 기동 3분 초과를 감지하지 못하고 SQL 오류로 끝남 | 반영: 원인을 알리고 멈춤 |

---

## 2026-12-16 · PR #62(문서는 모아서 한 번에 반영하는 규칙)

- 리뷰어: Antigravity CLI. 처리: Claude 메인 세션. 판정: 수정 후 병합. 지적 4건(중간 2, 낮음 2), 모두 반영. 외부 유출 점검 5항목 없음

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 중간 | `AGENTS.md` 6절, `git.md` | 인수인계 때 Antigravity가 PENDING-DOCS를 읽는지·쓰는지가 빠지거나 어긋남. 별도 작업 폴더에는 이 파일이 없음 | 반영: 시작 전 읽을 목록에 추가, 고치지 않는 문서 목록에 추가, 작업 폴더에 없음 명시 |
| 2 | 중간 | `git.md`, `docs.md` | "작업 PR은 코드·테스트만"이 "ERD는 마이그레이션과 같은 PR"과 어긋남 | 반영: 예외에 ERD와 확정된 API 계약 변경 추가 |
| 3 | 낮음 | `AGENTS.md` 2절, `workflow.md` | 승인 없이 해도 되는 일에 PENDING-DOCS 갱신이 없음 | 반영 |
| 4 | 낮음 | `docs/AGENT-RULES-LOG.md` | 절 번호 위치가 실제 바뀐 내용과 어긋남 | 반영 |

---

## 2026-12-16 · PR #61(작업 워커 실행 루프) Task 041

- 리뷰어: Antigravity CLI. 처리: Claude 메인 세션. 판정: 병합 가능. 지적 없음. 외부 유출 점검 5항목 없음

---

## 2026-12-16 · PR #60(lease 만료 복구) Task 040

- 리뷰어: Antigravity CLI. 처리: Claude 메인 세션. 판정: 병합 가능. 지적 1건(낮음), 반영. 외부 유출 점검 5항목 없음

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 낮음 | `docs/ROADMAP.md` Task 040·041 | 주기적 호출이 041로 넘어갔는데 040은 완료 표시, 041 체크리스트에 항목 없음 | 반영: 040에 "(연결은 041)", 041에 주기 호출 항목 추가 |

---

## 2026-12-16 · PR #59 Task 039 실패 처리와 재시도 예약

- 리뷰어: Antigravity CLI. 처리: Claude 메인 세션. 판정: 병합 가능. 지적 없음. 외부 유출 점검 5항목 없음

---

## 2026-12-16 · PR #58 Task 038 결과 반영과 늦은 결과 차단(fencing)

- 리뷰어: Antigravity CLI. 처리: Claude 메인 세션. 판정: 병합 가능. 지적 1건(낮음), 반영. 외부 유출 점검 5항목 없음

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 낮음 | `JobResultIntegrationTest` 이용 중지 테스트 주석 | 주석은 "끝나기 전 재허용"인데 코드는 중지 중 반영 뒤 재허용 | 반영: 주석을 실제 순서(E4, 반영 뒤 재허용 E8)로 고침 |

---

## 2026-12-16 · PR #57 Task 037 작업 가져오기(claim)

- 리뷰어: Antigravity CLI. 처리: Claude 메인 세션. 판정: 병합 가능. 지적 4건(모두 낮음), 모두 반영. 외부 유출 점검 5항목 없음

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 낮음 | `JobClaimRepository` 삭제 글 취소 | `error_type`을 비워 둠(PRD 4.6 `CANCELLED_BY_DELETE`) | 반영, 테스트에 확인 추가 |
| 2 | 낮음 | `JobClaimIntegrationTest` 동시 실행 도우미 | 스레드가 모두 출발선에 섰는지 기다리지 않아 순차 통과 여지 | 반영: `ready` 래치 추가 |
| 3 | 낮음 | `JobClaimService`, 테스트 | 람다·`stream()` 사용(backend.md 1절) | 반영: `if`·`for`로 풀어 씀 |
| 4 | 낮음 | 주석, DEVLOG | 패키지 규칙 출처를 backend.md 1절로 적음(실제 2절) | 반영 |

---

## 2026-12-16 · PR #56 Task 035·036 URL 저장 API와 하루 저장 한도

- 리뷰어: Antigravity CLI(`gemini-4-neon-high`, API 계약 대조 포함). 처리: Claude 메인 세션. 판정: 병합 가능. API 계약 대조 일치(`POST /api/articles`). 지적 1건(낮음), 반영. 외부 유출 점검 5항목 없음

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 낮음 | `DailyLimitExceededException` 주석 | `dailyLimit` 근거를 API.md 2절(CSRF)로 적음 | 반영: 1.3절, 3.2절 7번 |

---

## 2026-12-16 · PR #55 Task 034 주소 정규화

- 리뷰어: Antigravity CLI. 처리: Claude 메인 세션. 대상 커밋 `9ac8924`. 판정: 수정 후 병합. 지적 3건(중간 2, 낮음 1), 모두 반영(PRD 6.1에 없는 규칙이라 개발자 결정). 외부 유출 점검 5항목 없음

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 중간 | `UrlNormalizer` 쿼리 | 끝·연속 `&`가 남아 `?a=1&`과 `?a=1`이 다른 글로 저장 | 반영: 빈 조각 제거 |
| 2 | 중간 | `UrlNormalizer` 경로 | 빈 경로와 `/`가 달라 `https://example.com`과 `https://example.com/`이 두 번 저장 | 반영: 빈 경로만 `/`로 |
| 3 | 낮음 | `UrlNormalizer` 인코딩 | `%ed`와 `%ED`가 다른 문자열 | 반영: 16진수만 대문자(디코딩 없음). PRD 6.1에 세 가지를 한 줄로 추가(결정 2026-12-16) |

---

## 2026-12-16 · PR #54 Task 033 저장·작업 큐 스키마(031·032 시나리오 포함)

- 리뷰어: Antigravity CLI. 처리: Claude 메인 세션. 판정: 병합 가능. 지적 1건(낮음), 반영. 외부 유출 점검 5항목 없음

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 낮음 | `docs/DEVLOG.md` 032 시나리오 10번 | 추출 성공 시 요약 작업 생성의 근거 절이 PRD 4.2로 적힘(실제 4.1) | 반영 |

---

## 2026-12-15 · PR #53 Task 030 1단계 완료 판정

- 리뷰어: Antigravity CLI. 처리: Claude 메인 세션. 판정: 병합 가능. 지적 1건(낮음), 반영. 외부 유출 점검 5항목 없음

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 낮음 | `docs/DEVLOG.md` IDOR 행 | "9가지 조합 모두 404"인데 본인 글 1건은 200 | 반영: "본인 200, 남의 글·없는 글 8건 404"로 고침 |

---

## 2026-12-15 · PR #52 Task 102 회원 승인·관리 API

- 리뷰어: Antigravity CLI(gemini-4-neon-high). 처리: Claude 메인 세션. 대상 커밋 `cedfe96`
- 판정: 수정 후 병합. 지적 1건(중간), 반영. 외부 유출 점검 5항목 없음. API 계약 대조: 일치

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 중간 | `MemberAdminService.suspend`, `AuthController.login` | 로그인이 "승인됨"을 읽고 비밀번호를 비교하는 사이 이용이 중지되면, 중지 쪽 세션 삭제가 먼저 끝나고 그 뒤 새 세션이 저장돼 살아남음 | 반영: 세션을 즉시 DB에 쓰고(`flush-mode: immediate`) 로그인 직후 상태를 다시 읽어 아니면 세션 삭제 후 403. 비밀번호 비교 중 다른 스레드로 중지하는 테스트가 수정 전 200(실패), 수정 뒤 403·세션 0건 |

---

## 2026-12-15 · PR #51 Task 101 회원가입 API

- 리뷰어: Antigravity CLI(gemini-4-neon-high). 처리: Claude 메인 세션. 대상 커밋 `f97fb6b`
- 판정: 수정 후 병합. 지적 3건(중간 2, 낮음 1), 모두 반영. 외부 유출 점검 5항목 없음. API 계약 대조: 일치

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 중간 | `SignupService.recordAttempt`, `RequestLimitRepository` | 차단 확인과 횟수 증가가 따로라 같은 IP 동시 요청이 모두 통과해 5회를 넘겨 가입 가능 | 반영: 막혀 있지 않을 때만 세는 조건부 증가(`increaseUnlessBlocked`), 0건이면 429. 동시 8건 테스트를 수정 전 코드로 돌려 8건 모두 201(실패) 확인, 수정 뒤 5건만 201 |
| 2 | 중간 | `SignupIntegrationTest` | 같은 아이디 동시 가입 테스트 없음 | 반영: 다른 IP 6건 동시 → 201 하나, 409 다섯, DB 한 행 |
| 3 | 낮음 | `SignupIntegrationTest` | 데모 세션의 가입 허용 테스트 없음 | 반영: 데모 세션으로 201, 세션은 데모 그대로 |

---

## 2026-12-15 · PR #50 Task 096 버전 확인 스크립트

- 리뷰어: Antigravity CLI. 처리: Claude 메인 세션. 대상 커밋 `9e28661`
- 판정: 수정 후 병합. 지적 2건(중간 2), 모두 타당해 반영. 외부 유출 점검 5항목 없음

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 중간 | `check-versions.ps1` `Get-CommandLine` | 출력을 동기로 먼저 읽어 멈춘 명령에서 15초 제한에 닿지 못하고 스크립트가 멈춤 | 반영: 비동기로 읽기 시작한 뒤 제한 시간 대기 |
| 2 | 중간 | `check-versions.ps1` `Add-Result` | 표에 없는 도구가 설치되지 않아도 "확인 불가"가 아니라 "표에 없음" | 반영: 실제 값이 없으면 먼저 "확인 불가". PATH를 비워 실행해 "확인 불가 8" 확인 |

---

## 2026-12-15 · PR #49 Task 027 관리 포트 분리

- 리뷰어: Antigravity CLI(gemini-4-neon-high). 처리: Claude 메인 세션. 대상 커밋 `bed64c3`
- 판정: 병합 보류. 지적 2건(높음 1, 중간 1), 모두 타당해 반영
- 외부 유출 점검: 5항목 모두 없음. API 계약 대조: 어긋남 2건(아래 1·2)
- 재검수(반영분 `8c06a2c`, 같은 모델): 병합 가능, 지적 없음, 유출 점검 5항목 없음

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 높음 | `PortRoutingFilter`, 공개 보안 규칙 | 원문 경로를 `startsWith("/internal/")`로만 비교해 `/%69nternal/ping`, `/internal`이 공개 포트에서 필터를 지나 공개 세션으로 관리 API에 닿을 수 있음 | 반영: 테스트로 재현(401) 뒤, Spring MVC와 같은 방식(`ServletRequestPathUtils` + `PathPattern "/internal/**"`)으로 비교하고 깨진 인코딩은 400. 공개 규칙에 `/internal/**` `denyAll` 추가. 재현 테스트 4가지(로그인 없이·회원 세션) 404 |
| 2 | 중간 | `AdminPortIntegrationTest` | 관리 포트 로그아웃(API 19) 테스트 없음 | 반영: 로그인 흐름 끝에 로그아웃 200과 그 뒤 401 확인 |

---

## 2026-12-15 · PR #48 데모 안내 투어와 빠른 저장 요구사항

- 리뷰어: Antigravity CLI. 처리: Claude 메인 세션. 대상 커밋 `1ff8d27`
- 판정: 수정 후 병합. 지적 5건(중간 3, 낮음 2), 모두 타당해 반영
- 외부 유출 점검: 5항목 모두 없음. API 계약 대조: 해당 없음

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 중간 | PRD FR-16 | 데모 화면에 없는 저장 버튼을 투어가 강조하게 적음(2장은 버튼 숨김) | 반영: 2장 유지, 마지막 단계는 버튼 강조 없이 "읽기 전용, 회원이 되면 저장" 안내 |
| 2 | 중간 | ROADMAP Task 107, 추적표 | 저장 창을 Task 079로 적음(실제 080) | 반영 |
| 3 | 중간 | ROADMAP Task 105·083 | 새 Task가 선행 목록에 빠짐 | 반영: 105에 107·109, 083에 107·108·109 |
| 4 | 낮음 | PRD 3장 | 필수 개수 12 그대로 | 반영: 14 |
| 5 | 낮음 | ROADMAP 추적표 | FR-02·SEC-04·DP-07·2장 데모 데이터 행에 새 Task 빠짐 | 반영 |

---

## 2026-12-15 · Task 029 글 조회 골격과 IDOR (로컬 브랜치, PR 전)

- 리뷰어: Antigravity CLI. 처리: Claude 메인 세션. 대상 커밋 `2862ff6`(기준 `feature/028-log-masking`)
- 판정: 병합 가능. 지적 2건(낮음 2), 모두 타당해 반영
- 외부 유출 점검: 5항목 모두 없음. API 계약 대조: 3.2의 9) 응답 필드 16개 일치

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 낮음 | `ArticleDetailResponse.java` | 나중에 채울 Task 번호가 틀림(049·033) | 반영: 본문·대체 요약은 057·061, AI 요약·태그는 067 |
| 2 | 낮음 | `docs/DEVLOG.md` | ERD 표 위치를 4절로 잘못 적음 | 반영: 2절 |

---

## 2026-12-15 · Task 028 로그 가리기 (로컬 브랜치, PR 전)

- 리뷰어: Antigravity CLI. 처리: Claude 메인 세션. 대상 커밋 `d9c1006`(기준 `feature/026-demo-read-only`)
- 판정: 병합 가능. 지적 1건(낮음 1), 타당해 반영
- 외부 유출 점검: 5항목 모두 없음. API 계약 대조: 해당 없음

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 낮음 | `LogMasking.java` | 스킴 없는 `//사용자:비밀번호@주소`는 인증 정보가 가려지지 않음 | 반영: `//`로 시작하면 같은 방식으로 가리고 시험 사례 추가 |

---

## 2026-12-15 · Task 026 데모 변경 차단 (로컬 브랜치, PR 전)

- 리뷰어: Antigravity CLI. 처리: Claude 메인 세션. 대상 커밋 `f9f1971`(기준 `feature/025-login-rate-limit`)
- 판정: 수정 후 병합. 지적 1건(중간 1), 타당해 반영
- 외부 유출 점검: 5항목 모두 없음. API 계약 대조: 1.5 데모 계정 항목과 `DEMO_READ_ONLY` 일치

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 중간 | `DemoReadOnlyIntegrationTest.java` | 검사 순서(CSRF·Origin → 401 → 데모)를 확인하는 테스트가 없음 | 반영: 미로그인 401, 데모라도 토큰 없음·허용되지 않은 출처는 `CSRF_INVALID`인지 확인하는 테스트 추가 |

---

## 2026-12-15 · Task 025 로그인 실패 제한 (로컬 브랜치, PR 전)

- 리뷰어: Antigravity CLI. 처리: Claude 메인 세션. 대상 커밋 `72d9255`(기준 `feature/024-csrf-origin`)
- 판정: 수정 후 병합. 지적 2건(중간 1 · 낮음 1), 모두 타당해 반영
- 외부 유출 점검: 5항목 모두 없음. API 계약 대조: 3.1의 3) 실패 제한과 `429 LOGIN_RATE_LIMITED` 일치
- 처음 보낸 검수 지시는 커밋이 비밀 값 검사(테스트의 사설 IP)에 걸린 채 나가 멈췄다(`worker-stop`). 문서용 주소로 바꿔 커밋한 뒤 다시 맡겼다

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 중간 | `LoginLimitIntegrationTest.java` | 꾸민 `CF-Connecting-IP`가 무시되는지 통합 테스트가 없음(진행표 항목은 완료 표시) | 반영: IP 20회 테스트에서 요청마다 다른 `CF-Connecting-IP`를 붙여도 출발지 주소로 막히는지 확인 |
| 2 | 낮음 | `LoginLimitService.java` | 주석이 ERD 6절을 가리킴 | 반영: 4·5절 |

---

## 2026-12-15 · Task 024 CSRF·Origin (로컬 브랜치, PR 전)

- 리뷰어: Antigravity CLI. 처리: Claude 메인 세션. 대상 커밋 `68124fb`(기준 `feature/023-login-session`)
- 판정: 병합 가능. 지적 2건(낮음 2), 모두 타당해 반영
- 외부 유출 점검: 5항목 모두 없음. API 계약 대조: 2장, 1.5의 `CSRF_INVALID`·검사 순서 일치

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 낮음 | `infra/docker-compose.yml` | Compose 기본 허용 출처에 Vite 5173이 없어 문서와 다름 | 반영: 개발용 `docker-compose.dev.yml`에만 5173 추가(운영 파일은 그대로) |
| 2 | 낮음 | `CsrfOriginIntegrationTest.java` | 로그인이 필요한 변경 요청에서 401보다 403이 먼저인지 확인이 없음 | 반영: 로그인 전 로그아웃 요청이 `403 CSRF_INVALID`인지 확인 추가 |

---

## 2026-12-15 · Task 023 로그인·세션 (로컬 브랜치, PR 전)

- 리뷰어: Antigravity CLI. 처리: Claude 메인 세션. 대상 커밋 `f69e759`(기준 `feature/022-users-schema`)
- 판정: 병합 가능. 지적 3건(낮음 3), 모두 타당해 반영
- 외부 유출 점검: 5항목 모두 없음. API 계약 대조: 3.1의 1)~5) 일치(Origin·CSRF_INVALID는 Task 024, 429는 Task 025 범위)

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 낮음 | `SecurityConfig.java` | `/error` 주소를 열어 밖에서 직접 부르면 500과 error 로그가 남음 | 반영: ERROR 디스패치만 열고, 직접 호출은 401임을 테스트에 추가 |
| 2 | 낮음 | `docs/DEVLOG.md` | 새 테스트 메서드 수를 6개로 잘못 셈 | 반영: 7개 |
| 3 | 낮음 | `docs/DEVLOG.md` | 1단계 남은 문제에 Task 023으로 해결된 항목이 남음 | 반영: 해결됨 한 줄로 정리 |

---

## 2026-12-15 · Task 022 사용자 테이블과 관리자·데모 계정 (로컬 브랜치, PR 전)

- 리뷰어: Antigravity CLI. 처리: Claude 메인 세션. 대상 커밋 `8d0fc9a`, 파일 18개
- 판정: 수정 후 병합. 지적 2건(중간 1 · 낮음 1), 모두 타당
- 외부 유출 점검: 5항목 모두 없음. API 계약 대조: 데모 계정 아이디·이름 일치
- 사용자가 자리를 비운 동안 "추천안으로 진행, 커밋까지 허락"(2026-12-15)에 따라 중간 건도 추천안대로 고쳤다

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 중간 | `AccountInitializer.java` | 관리자 아이디를 `demo`로 설정하면 관리자가 먼저 만들어지고 데모 계정은 조용히 생기지 않음 | 반영: 관리자 아이디가 `demo`이면 기동을 멈추고, 데모 존재는 역할로 확인. 재현 단위 테스트 추가 |
| 2 | 낮음 | `docs/ROADMAP.md:57` | 끝난 Task 022가 "지금 시작할 수 있는 것"에 남음 | 반영: 023, 028, 096으로 고침 |

---

## 2026-12-15 · PR #40 Docker Compose 실행 환경 추가

- 리뷰어: Antigravity CLI. 처리: Claude 메인 세션. 대상 커밋 `2a9e778`, 파일 8개
- 판정: 병합 가능. 지적 2건(낮음 2), 모두 타당해 소규모 건으로 반영
- 외부 유출 점검: 5항목 모두 없음. API 계약 대조: 해당 없음

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 낮음 | `docs/ROADMAP.md:57` | "지금 시작할 수 있는 것" 문구에 끝난 Task 021이 남음 | 반영: 022, 028, 096으로 고침 |
| 2 | 낮음 | `docs/ROADMAP.md:1388` | R-39가 "개발자 판단"으로 남아 Task 021의 결정과 어긋남 | 반영: 결정됨(Task 081에서 합침) |

---

## 2026-12-15 · PR #39 푸시·PR·병합 명령에 허락 창 추가

- 리뷰어: Antigravity CLI. 처리: Claude 메인 세션. 대상 커밋 `70bc399`, `c145b4d`, 파일 5개
- 판정: 병합 가능. 지적 1건(높음 0 · 중간 0 · 낮음 1), 타당
- 외부 유출 점검: 5항목 모두 없음. API 계약 대조: 해당 없음

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 낮음 | `.claude/settings.json:10` | `gh api --method …`처럼 옵션이 바로 오는 형태와 `-F`·`--input`만 쓰는 쓰기 요청이 허락 창에 걸리지 않음 | 반영: 빠진 형태를 규칙에 추가 |

---

## 2026-12-15 · PR #38 PR 자동 빌드·테스트와 비밀 값 검사 추가

- 리뷰어: Antigravity CLI. 처리: Claude 메인 세션. 대상 커밋 `13ea356`, 파일 5개
- 판정: 병합 가능. 지적 0건
- 외부 유출 점검: 5항목 모두 없음. API 계약 대조: 해당 없음
- GitHub Actions 검사 3개 통과. 일부러 실패하는 PR로 검사가 실패하는지는 시험하지 않았다

---

## 2026-12-15 · PR #37 커밋 전 비밀 값 검사 추가

- 리뷰어: Antigravity CLI. 처리: Claude 메인 세션. 대상 커밋 `62a663b`, 파일 6개
- 판정: 수정 후 병합. 지적 3건(높음 0 · 중간 2 · 낮음 1), 모두 타당. 검사 동작을 바꾸는 수정이라 개발자 허락을 받고 반영했다(2026-12-15)
- 외부 유출 점검: 5항목 모두 없음. API 계약 대조: 해당 없음

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 중간 | `infra/scripts/check-secrets.sh:83` | 헤더가 짧은 JWT와 앞부분에 `+`·`/`가 있는 Base64 토큰을 놓침 | 반영: 두 형식을 패턴에 추가 |
| 2 | 중간 | `infra/scripts/check-secrets.sh:95` | QuickConnect 주소 가운데 `direct`가 없는 형식을 놓침 | 반영: `quickconnect.to`로 끝나는 주소 모두 검사 |
| 3 | 낮음 | `infra/scripts/check-secrets.sh:93` | 대문자 도메인 메일을 놓침 | 반영: 대소문자 구분 없이 검사 |

---

## 2026-12-15 · PR #36 리더 명시와 에이전트 작업 순서 단순화

- 리뷰어: Antigravity CLI. 처리: Claude 메인 세션. 대상 커밋 `cc21ed2`, 파일 24개
- 판정: 수정 후 병합. 지적 4건(높음 0 · 중간 1 · 낮음 3), 모두 타당해 소규모 건으로 반영
- 외부 유출 점검: 5항목 모두 없음. API 계약 대조: 해당 없음

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 중간 | `.claude/agents/infra-dev.md:27` | 관리 포트를 `127.0.0.1`에 매핑하라고 적혀 PRD SEC-06·8장(호스트에 매핑하지 않음)과 어긋남. 이번에 생긴 것이 아니라 이전 정의에서 옮겨 온 문장이다 | 반영: PRD 문구에 맞춤 |
| 2 | 낮음 | `AGENTS.md:50` | 개발자가 Antigravity에 직접 시킨 일의 결과를 어디에 남기는지 없음 | 반영: 답변에 요약해 개발자가 리더에게 전한다 |
| 3 | 낮음 | `.claude/rules/git.md:80` | 바꾼 REST 명령과 달리 `gh pr merge --squash`가 남음 | 반영: `merge_method=squash` |
| 4 | 낮음 | `CLAUDE.md:49`, `docs/ROADMAP.md:129` | 모델을 지정할 PR에 "화면에 API를 연결한 PR"이 빠짐 | 반영: `AGENTS.md` 5절과 같은 조건으로 맞춤 |

---

## 2026-12-15 · PR #35 공통 응답·오류 형식 추가

- 리뷰어: Antigravity CLI (Orca 읽기 검수, worker_done). 처리: `review-handler`. 판정: 병합 가능
- 대상: `git diff develop...feature/019-common-response` (커밋 `d1bc424`, 파일 13개)
- 결과: 3건 (높음 0 · 중간 0 · 낮음 3). 보고 본문은 `orca orchestration check`로 받았다
- 처리: 소규모 반영 1건(3번), 사용자 결정(2026-12-15) 반영 2건(1, 2번). 타당하지 않음 0건

### A. 보고 양식 점검 (`docs/REVIEW-FORMAT.md` 2절)

| 점검 | 결과 |
|---|---|
| 제목·절 순서·표의 열 | 맞음 |
| 빠진 항목 | 없음 (파일별 변경 13개, 유출 5항목 모두 기재) |
| 판정 기준 | 맞음 (낮음 3건, 유출 없음 → 병합 가능) |
| 확인 | 지적 위치를 `GlobalExceptionHandler.java`, `ErrorCode.java`, `docs/API.md` 오류 예시, `docs/ROADMAP.md:27`과 직접 대조. Jackson은 `jackson-core` 3.1.8 소스 jar로 확인 |

### B. 외부 유출 점검 (보고와 diff 추가 줄 패턴 검색 대조, 실제 값은 적지 않음)

| # | 항목 | 결과 | 비고 |
|---|---|---|---|
| 1 | 비밀번호·토큰·API 키·개인키·URL 인증 정보 | 없음 | `tskey`·`eyJ` 0건 |
| 2 | 실제 IP·외부 접속 주소 | 없음 | IP 형태·`.ts.net`·QuickConnect·DDNS 0건 |
| 3 | 이메일·사람 이름·가족 계정 이름 | 없음 | 이메일 형태 0건 |
| 4 | 실제 공유 폴더·계정 이름, SID | 없음 | SID 형태 0건 |
| 5 | 조합 시 접근에 도움 되는 정보 | 없음 | 해당 없음 |

### C. 내용 검수

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 낮음 | `backend/src/main/java/com/laterbox/global/error/GlobalExceptionHandler.java:275-277` | `toFieldName`이 속성 이름이 없는 경로 요소에 인덱스가 `-1`이어도 `[-1]`을 붙임 | 반영(사용자 결정): 인덱스가 0 이상일 때만 `[n]`을 붙인다. 타당(`jackson-core` 3.1.8의 기본값이 `-1`이고 라이브러리 `toString`도 같은 기준). 실제 요청으로 재현하지는 못함 |
| 2 | 낮음 | `ErrorCode.java:29`, `docs/API.md` 오류 예시 | `API.md:62`는 `detail`이 코드마다 정한 문구라 하나, 오류 예시 `detail`과 `ErrorCode` 문구가 10개 코드에서 다름(`INVALID_URL`, `INVALID_CREDENTIALS`, `DEMO_READ_ONLY`, `ADMIN_REQUIRED`, `CSRF_INVALID`, `SIGNUP_TEMPORARILY_UNAVAILABLE`, `DAILY_SAVE_LIMIT_EXCEEDED`, `INTERNAL_SERVER_ERROR`, `INVALID_MEMBER_STATUS`, `ARTICLE_NOT_SUMMARIZABLE`) | 반영(사용자 결정): 먼저 확정한 `docs/API.md`에 `ErrorCode` 문구 9개를 맞췄다. `INVALID_MEMBER_STATUS`만 API 예시를 코드의 공통 문구로 고쳤다(예시가 승인 전용 문구였음). 고친 뒤 예시와 코드의 문구가 모두 같은지 다시 비교함 |
| 3 | 낮음 | `docs/ROADMAP.md:27` | `DEVLOG.md` 행의 완료 Task 목록에 019 빠짐 | 반영(소규모). 타당. "017·018·019·020·074·095·097·099"로 고침. DEVLOG에 Task 019 기록 있음을 확인 |

### D. 사용자 결정 (2026-12-15)

1. 지적 1: 순서를 알 때만 `[n]`으로 적는다.
2. 지적 2: API 문서를 기준으로 코드 문구를 맞추고, `INVALID_MEMBER_STATUS`만 문서를 고친다.

고친 뒤 `gradlew build` 성공, 테스트 18개 통과.

---

## 2026-12-15 · PR #34 프론트엔드 기본 프로젝트 추가

- 기록 위치: 두 PR이 `docs/REVIEW.md`를 함께 고쳐 충돌하는 일을 막으려고 #33 브랜치(`feature/020-backend-setup`)에 함께 적었다
- 리뷰어: Antigravity CLI (Orca 읽기 검수, worker_done). 처리: `review-handler`. 판정: 병합 가능
- 대상: `git diff develop...feature/076-frontend-setup` (커밋 `45fe22b`, 파일 21개)
- 결과: 1건 (높음 0 · 중간 0 · 낮음 1). 보고 본문은 `orca orchestration check`로 받았다
- 처리: 1건 반영(#34 브랜치에서 메인 세션이 고침). 타당하지 않음 0건. #34 파일은 직접 고치지 않았다

### A. 보고 양식 점검 (`docs/REVIEW-FORMAT.md` 2절)

| 점검 | 결과 |
|---|---|
| 제목·절 순서·표의 열 | 맞음 |
| 빠진 항목 | 없음 (파일별 변경, 유출 5항목 모두 기재) |
| 판정 기준 | 맞음 (낮음 1건, 유출 없음 → 병합 가능) |
| 확인 | `git show origin/feature/076-frontend-setup:docs/TECH.md`의 6~8줄과 4절, `frontend/package.json`을 직접 대조해 맞음 |

### B. 외부 유출 점검 (보고와 diff 추가 줄 패턴 검색 대조, 실제 값은 적지 않음)

| # | 항목 | 결과 | 비고 |
|---|---|---|---|
| 1 | 비밀번호·토큰·API 키·개인키·URL 인증 정보 | 없음 | `tskey`·`eyJ` 0건. `package-lock.json`의 해시 값(integrity)만 걸림 |
| 2 | 실제 IP·외부 접속 주소 | 없음 | 숫자 4마디는 SVG 경로 좌표뿐, `.ts.net`·QuickConnect·DDNS 0건 |
| 3 | 이메일·사람 이름·가족 계정 이름 | 없음 | 이메일 형태 0건 |
| 4 | 실제 공유 폴더·계정 이름, SID | 없음 | SID 형태 0건 |
| 5 | 조합 시 접근에 도움 되는 정보 | 없음 | 해당 없음 |

`git diff --check origin/develop...origin/feature/076-frontend-setup`는 통과했다.

### C. 내용 검수

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 낮음 | `docs/TECH.md:6-8` (#34) | 4절에 프론트엔드 버전 표(2026-12-15 고정)를 추가했으나 첫머리 6줄(확인일 2026-12-13)과 7줄("정확한 버전은 Task 076에서 정한다")이 그대로라 4절과 어긋남 | #34 브랜치에서 #33 병합 뒤 고침. 타당. 6~8줄은 #33도 고쳐서 #33 병합 뒤 #34를 맞출 때 충돌한다. #33을 먼저 병합하고 #34에서 고치기로 함(2026-12-15 사용자 승인) |

### D. 남은 일

- #34 브랜치에서 `docs/TECH.md` 6~8줄을 #33 병합 뒤 상태 기준으로 고친다(이전·이후 문구는 처리 보고에 적었다).

---

## 2026-12-15 · PR #33 백엔드 프로젝트 골격과 ERD 추가

- 리뷰어: Antigravity CLI (Orca 읽기 검수, worker_done). 처리: `review-handler`. 판정: 수정 후 병합
- 대상: `git diff develop...feature/020-backend-setup` (커밋 `2a7240d`, 파일 26개)
- 결과: 5건 (높음 0 · 중간 2 · 낮음 3). 보고 본문은 `orca orchestration check`로 받았다
- 처리: 소규모 반영 2건(2번은 일부만, 3번), 사용자 결정(2026-12-15) 3건(1, 4번 반영, 5번은 Task 021에서). 타당하지 않음 0건(2번의 ROADMAP 부분만 기각)

### A. 보고 양식 점검 (`docs/REVIEW-FORMAT.md` 2절)

| 점검 | 결과 |
|---|---|
| 제목·절 순서·표의 열 | 맞음 |
| 빠진 항목 | 없음 (파일별 변경 26개, 유출 5항목 모두 기재) |
| 판정 기준 | 맞음 (중간 2건, 유출 없음 → 수정 후 병합) |
| 확인 | 지적 위치를 `docs/ERD.md`, `docs/TECH.md`, `docs/ROADMAP.md`, `docs/PRD.md` 4.6, `docs/API.md` 5장, `application.yaml`과 직접 대조 |

### B. 외부 유출 점검 (보고와 diff 추가 줄 패턴 검색 대조, 실제 값은 적지 않음)

| # | 항목 | 결과 | 비고 |
|---|---|---|---|
| 1 | 비밀번호·토큰·API 키·개인키·URL 인증 정보 | 없음 | `tskey`·`eyJ` 0건 |
| 2 | 실제 IP·외부 접속 주소 | 없음 | IP 형태·`.ts.net`·QuickConnect·DDNS 0건(숫자 4마디는 JDK·Corretto 버전뿐) |
| 3 | 이메일·사람 이름·가족 계정 이름 | 없음 | 이메일 형태 0건 |
| 4 | 실제 공유 폴더·계정 이름, SID | 없음 | SID 형태 0건 |
| 5 | 조합 시 접근에 도움 되는 정보 | 없음 | 해당 없음 |

### C. 내용 검수

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 중간 | `docs/ERD.md:139` | 상태·종류 CHECK 행이 "API 5장의 값만"이라고만 적어, `jobs.error_type`을 14종으로 만들면 `CANCELLED_BY_DELETE`(PRD 4.6)가 막히고, `articles.fallback_type`은 API 5.1에 없는 이름이라 `AI`를 뺀 3종이어야 하는 점이 빠짐 | 반영(사용자 결정, `docs/ERD.md` 3절). 타당(PRD 4.6은 15종이고 API 5.2는 실패 집계용 14종, ERD.md:124 계산 규칙과 일치) |
| 2 | 중간 | `docs/TECH.md:6-7,71,94`, `docs/ROADMAP.md:32` | TECH 7줄이 "프론트엔드 기술과 버전은 4절"이라 하나 4절에 버전 표가 없음. 6줄 확인일과 71줄 `dependencyInsight` 확인 예정 문구가 Task 020 결과와 안 맞음. ROADMAP:32도 어긋난다는 주장 | 반영(소규모). 일부 타당. `docs/TECH.md` 7줄을 "기술만 정했고 정확한 버전은 Task 076에서 정한다(4절)"로, 6줄에 2026-12-15 확인분 안내, 71줄을 `kotlin-stdlib` 2.4.21 확인됨(Task 020, DEVLOG)으로 고침. ROADMAP:32는 Task 076에서 버전을 정한다는 뜻이라 TECH와 어긋나지 않아 기각 |
| 3 | 낮음 | `docs/ROADMAP.md:12,27,31,1253` | DEVLOG 행에 Task 020·ERD 기록 없음, Task 090 README 데이터 정책에 PRD 6.4의 접속 IP·입력 아이디 삭제 항목 없음, 명세서 버전 요약에 2026-12-15 PRD 변경 없음, `.claude/rules/` 행에 `backend.md`·`frontend.md`·`testing.md` 없음 | 반영(`roadmap-writer`). 타당(네 곳 모두 확인) |
| 4 | 낮음 | `docs/ERD.md:63-67,130-139` | `article_tags`에 `(article_id, name)` 유니크가 없어 같은 글에 같은 태그 이름이 다른 `position`으로 저장되면 태그 필터 조인 결과에 글이 중복될 수 있음 | 반영(사용자 결정, `docs/ERD.md` 3절에 `ux_article_tags_article_name` 추가). 타당 |
| 5 | 낮음 | `backend/src/main/resources/application.yaml:6-8` | `DB_URL`·`DB_USERNAME`·`DB_PASSWORD`를 새로 받는데 `.env.example`이 없음(`backend.md:106`, `security.md:6`). 확인: 0단계용 `infra/stage0/.env.example`만 있고 이 변수를 적은 파일은 없음 | Task 021에서 만든다(사용자 결정, ROADMAP Task 021에 항목 추가). 타당. 사용자 요청으로 `.gitignore`에 `*.env`, `.envrc`도 추가 |

### D. 사용자 결정 (2026-12-15)

1. 지적 1: 실패 종류는 PRD 4.6의 15종을 모두 허용하고, 대체 요약 종류 3종을 따로 적는다.
2. 지적 4: 한 글의 같은 태그는 DB 유니크 제약으로 막는다.
3. 지적 5: `.env.example`은 Task 021에서 이름만 적어 만든다. 환경 변수 파일이 git에서 확실히 제외되게 한다.

---

## 2026-12-15 · PR #32 백엔드·프론트엔드·테스트 규칙 추가

- 리뷰어: Antigravity CLI (Orca 읽기 검수, worker_done). 처리: `review-handler`. 판정: 수정 후 병합
- 대상: `git diff develop...feature/coding-rules` (커밋 `1fa5175`, 파일 9개)
- 결과: 5건 (높음 0 · 중간 3 · 낮음 2). 보고 본문은 `orca orchestration check`로 받았다
- 처리: 5건 모두 반영(이 PR 브랜치). 소규모 3건(1, 4, 5번), 사용자 결정 2건(2, 3번, 2026-12-15). 타당하지 않음 0건

### A. 보고 양식 점검 (`docs/REVIEW-FORMAT.md` 2절)

| 점검 | 결과 |
|---|---|
| 제목·절 순서·표의 열 | 맞음 |
| 빠진 항목 | 없음 (파일별 변경 9개, 유출 5항목 모두 기재) |
| 판정 기준 | 맞음 (중간 3건, 유출 없음 → 수정 후 병합) |
| 확인 | 지적 줄 번호를 `origin/feature/coding-rules`의 `frontend.md:66-71`, `backend.md:88,100`, `testing.md:24,30,52`와 대조해 맞음. 근거 `docs/API.md:63-64,362-363`, `docs/PRD.md` 6.2와도 대조 |

### B. 외부 유출 점검 (보고와 diff 추가 줄 패턴 검색 대조, 실제 값은 적지 않음)

| # | 항목 | 결과 | 비고 |
|---|---|---|---|
| 1 | 비밀번호·토큰·API 키·개인키·URL 인증 정보 | 없음 | `tskey`·`eyJ` 0건 |
| 2 | 실제 IP·외부 접속 주소 | 없음 | 숫자 4마디, `.ts.net` 0건 |
| 3 | 이메일·사람 이름·가족 계정 이름 | 없음 | 이메일 형태 0건 |
| 4 | 실제 공유 폴더·계정 이름, SID | 없음 | SID 형태 0건 |
| 5 | 조합 시 접근에 도움 되는 정보 | 없음 | 해당 없음 |

### C. 내용 검수

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 중간 | `.claude/rules/frontend.md:66,68,71` | API 공통부 규칙이 `docs/API.md`와 어긋남. (1) 성공 시 `data`만 돌려주면 `POST /api/articles`의 `202`(새 글)와 `200`(이미 저장)을 구분할 수 없다(API.md 362-363). (2) 오류에 `dailyLimit`을 담지 않아 한도 숫자를 API 값으로 표시할 수 없다(API.md 63-64). (3) 모든 `401`을 로그인 화면으로 보내면 최상위 `loader`의 `/api/auth/me` 401 때문에 `/signup` 진입이 막히고 `/login`에서 무한 이동이 날 수 있다 | 반영(소규모). 타당. 상위 계약(API.md)과 다른 하위 규칙의 명백한 어긋남. |
| 2 | 중간 | `.claude/rules/backend.md:88` | "글과 사용자는 `JpaRepository`"라고만 적혀 있어 PRD 6.2의 글 `INSERT ... ON CONFLICT DO NOTHING`과 맞지 않음. `JpaRepository.save()`는 이 SQL을 쓰지 않는다 | 반영(사용자 결정, D절 1번). 타당 |
| 3 | 중간 | `.claude/rules/testing.md:15,18,24,30,52` | 테스트 축소 규칙의 빈틈 세 가지. (1) "Bean Validation 어노테이션 자체" 미작성이 입력 규칙 경계·72바이트 테스트(ROADMAP Task 101·022)까지 생략하는 것으로 읽힐 수 있다. (2) 요약 표와 줄이지 않는 대상(24줄)에 삭제 취소·이용 중지 보류, 로그인·가입 제한, `Origin`, 로그 마스킹, 작업 큐가 빠져 있다. (3) `@TestPropertySource` 금지 때문에 설정값 변경 확인(Task 023·025)을 어떻게 할지 기준이 없다 | 반영(사용자 결정, D절 2번). 일부 타당 |
| 4 | 낮음 | `.claude/rules/frontend.md:67` | CSRF 규칙에 앱 첫 진입 시 `GET /api/auth/csrf`, 데모 로그인 뒤 재발급, `credentials: "same-origin"`이 빠져 첫 로그인·가입이 `403 CSRF_INVALID`로 실패할 수 있음 | 반영(소규모). 타당(API.md 1.5절·2장이 명시) |
| 5 | 낮음 | `.claude/rules/backend.md:100` | "boolean은 `isXxx`"인데 API 필드는 `hasNext`, `hasPrevious`, `summaryPartial`, `open`, `paused` 등 `is` 없는 것이 대부분 | 반영(소규모). 일부 타당(`record`의 `isRead` 직렬화 키 이름은 프로젝트 생성 뒤 확인 필요, 미확인). API 필드는 계약 이름을 그대로 쓰게 문구 보완 |

### D. 사용자 결정 (2026-12-15)

1. 글 저장 도구(지적 2): 글 저장과 목록·검색만 `JdbcClient`로 SQL을 그대로 쓰고, 나머지 글 기능은 JPA로 둔다. `.claude/rules/backend.md`와 `docs/TECH.md` 1.2절·2절을 함께 고쳤다.
2. 테스트 규칙(지적 3): PRD·ROADMAP이 요구한 보안·작업 큐 확인은 빼지 않는다고 적는다. 입력 경계값은 매개변수 테스트 하나로 묶고, 설정값 변경 확인은 단위 테스트를 먼저 쓰고 스프링이 필요한 것은 한 클래스에 모은다. 테스트 수를 늘리는 결정이 아니다.

### E. 남은 확인

- Lombok 1.18.48: 리뷰어는 확인하지 못했지만 Claude가 `spring-boot-dependencies-4.2.0.pom`에서 확인했다. 실제 빌드는 Task 020에서 확인한다.
- `record`의 `isRead` 직렬화 이름과 `@Builder` 조합: 미확인. 프로젝트 생성 뒤 확인한다.

---

## 2026-12-15 · PR #31 Task 018 에이전트 공통 규칙 확인 완료

- 리뷰어: Antigravity CLI (Orca 읽기 검수, worker_done). 처리: `review-handler`. 판정: 병합 가능
- 대상: `git diff develop...feature/018-agent-rules-check` (커밋 `2a1d7d2`, 파일 3개: `AGENTS.md`, `docs/DEVLOG.md`, `docs/ROADMAP.md`)
- 결과: 1건 (높음 0 · 중간 0 · 낮음 1). 보고 본문은 `orca orchestration check`로 받았다
- 처리: 1건 타당, 소규모로 반영(이 PR 브랜치, 커밋 전). 타당하지 않음 0건. 판단이 필요한 건 없음

### A. 보고 양식 점검 (`docs/REVIEW-FORMAT.md` 2절)

| 점검 | 결과 |
|---|---|
| 제목·절 순서·표의 열 | 맞음 |
| 빠진 항목 | 없음 (파일별 변경 3개, 유출 5항목 모두 기재) |
| 판정 기준 | 맞음 (높음 0·중간 0·유출 없음 → 병합 가능) |
| 확인 | 지적 위치 `docs/ROADMAP.md:27`을 실제 파일과 대조해 맞음 |

### B. 외부 유출 점검 (보고와 추가 줄 패턴 검색 대조, 실제 값은 적지 않음)

| # | 항목 | 결과 | 비고 |
|---|---|---|---|
| 1 | 비밀번호·토큰·API 키·개인키·URL 인증 정보 | 없음 | 고친 줄에 없음 |
| 2 | 실제 IP·외부 접속 주소 | 없음 | 해당 없음 |
| 3 | 이메일·사람 이름·가족 계정 이름 | 없음 | 해당 없음 |
| 4 | 실제 공유 폴더·계정 이름, SID | 없음 | 해당 없음 |
| 5 | 조합 시 접근에 도움 되는 정보 | 없음 | 해당 없음 |

### C. 내용 검수

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 낮음 | `docs/ROADMAP.md:27` | 1절 표의 `DEVLOG.md` 행이 1단계 Task 018 완료 기록을 반영하지 않아 36줄과 어긋남 | 반영. 타당. "0단계 완료 판정과 1단계 Task 017·018·074·095·097·099 완료 기록까지 있음(2026-12-15)"로 고침(리뷰어 제안 그대로) |

### D. 판단이 필요한 건

없음.

### E. 남은 일

- 반영분 커밋·병합은 사용자 허락 필요. 병합 뒤 `infra/scripts/roadmap-view.ps1 -NoOpen` 재생성
- 미확인(리뷰어 보고): 새 세션 질의 응답 원문 대조, 실제 화면 PR 검수에서의 `ui-review` 스킬 사용(Task 076으로 이관)

---

## 2026-12-15 · PR #30 검수할 때 읽는 범위 규칙 추가

- 리뷰어: Antigravity CLI (Orca 읽기 검수, worker_done). 처리: `review-handler`. 판정: 수정 후 병합
- 대상: `git diff develop...feature/review-read-scope` (커밋 `2fa6bac`, 파일 2개: `AGENTS.md`, `CLAUDE.md`)
- 결과: 2건 (높음 0 · 중간 1 · 낮음 1). 보고 본문은 `orca orchestration check`로 받았다
- 처리: 2건 모두 타당. 작업 규칙의 뜻·범위가 달라지는 건이라 사용자에게 물었고, 2건 모두 추천안(A)으로 승인받아 반영했다(2026-12-15). 오타·절 번호·참조 표기 같은 소규모 건은 없었다

### A. 보고 양식 점검 (`docs/REVIEW-FORMAT.md` 2절)

| 점검 | 결과 |
|---|---|
| 제목·절 순서·표의 열 | 맞음 |
| 빠진 항목 | 없음 (파일별 변경 2개, 유출 5항목 모두 기재) |
| 판정 기준 | 맞음 (중간 1건, 유출 없음 → 수정 후 병합) |
| 확인 | 지적 줄 번호를 `AGENTS.md:83,85`, `CLAUDE.md:47,48`과 대조해 맞음 |

### B. 외부 유출 점검 (보고와 변경 파일 대조, 실제 값은 적지 않음)

| # | 항목 | 결과 | 비고 |
|---|---|---|---|
| 1 | 비밀번호·토큰·API 키·개인키·URL 인증 정보 | 없음 | 변경은 규칙 문장뿐 |
| 2 | 실제 IP·외부 접속 주소 | 없음 | 해당 없음 |
| 3 | 이메일·사람 이름·가족 계정 이름 | 없음 | 해당 없음 |
| 4 | 실제 공유 폴더·계정 이름, SID | 없음 | 해당 없음 |
| 5 | 조합 시 접근에 도움 되는 정보 | 없음 | 해당 없음 |

### C. 내용 검수

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 중간 | `AGENTS.md:83`, `CLAUDE.md:47` | 좁혀 읽기 예외의 핵심 영역이 불완전하다. (1) 보안 괄호 목록에 본문 정제·XSS(PRD 5.3), 포트 분리(SEC-06, 8장), 백업 암호화(7.1)가 없어 한정 목록으로 읽히면 범위가 좁아질 수 있다. (2) 마이그레이션·보안 설정이 바뀔 때 함께 읽을 대상(테이블을 쓰는 엔티티·쿼리, 보호 대상 경로)이 "그 코드를 부르는 쪽"만으로는 모호하다. (3) `AGENTS.md:83`은 보안·작업 큐·DB 마이그레이션 3가지인데 `CLAUDE.md:47`의 중점 예외에는 DB 마이그레이션이 빠졌다 | 반영. 타당. 사용자 승인 뒤 D절 1번 A안으로 고침 |
| 2 | 낮음 | `AGENTS.md:85`, `CLAUDE.md:48` | `CLAUDE.md:48`은 "테스트와 스크립트"를 지시에 적으라고 하는데 Antigravity가 읽는 `AGENTS.md:85` 6번은 "스크립트"만 적어 테스트 실행 제한이 빠졌다 | 반영. 타당. 사용자 승인 뒤 D절 2번 A안으로 고침 |

### D. 사용자가 판단한 건 (2026-12-15, 둘 다 A안)

1. 좁혀 읽기 예외 범위(지적 1)
   - 선택지 A: 보안 괄호를 예시로 읽게 "등"을 붙이고 XSS·포트 분리·백업 암호화를 넣는다. 마이그레이션·보안 설정은 읽을 대상을 적는다. `CLAUDE.md:47`에 DB 마이그레이션도 넣는다
   - 선택지 B: 지금 문구를 유지한다(핵심 영역은 지시문의 "중점"에서 메인 세션이 보충)
   - 추천 A. 새로 생길 백엔드 PR에서 보안 결함을 놓칠 위험이 가장 크다. 문구 초안: `AGENTS.md:83` "4. 보안(인증·권한·세션·CSRF·외부 URL 요청·본문 정제(XSS)·포트 분리·백업 암호화 등), 작업 큐, DB 마이그레이션 관련 코드나 설정이 바뀌면 그 코드를 부르는 쪽(마이그레이션은 해당 테이블을 쓰는 엔티티·쿼리, 보안 설정은 보호 대상 경로)과 관련 테스트까지 읽는다. 시간을 줄이려고 이 범위를 좁히지 않는다." / `CLAUDE.md:47` "중점은 3개 이내로 적는다. 보안·작업 큐·DB 마이그레이션 코드나 설정이 바뀐 PR은 필요한 만큼 적는다."
2. 테스트 실행 제한(지적 2)
   - 선택지 A: `AGENTS.md:85`를 "저장소의 테스트와 스크립트는 지시에 적힌 것만 실행한다(지시에 '없음'이면 실행하지 않는다)."로 고쳐 `CLAUDE.md:48`과 맞춘다
   - 선택지 B: 테스트는 리뷰어가 필요하면 돌리게 두고 `CLAUDE.md:48`에서 "테스트"를 뺀다
   - 추천 A. 2026-12-15 사용자 결정 문구(테스트와 스크립트를 적는다)와 일치하고, 검수가 DB·Docker를 임의로 건드리는 것을 막는다

### E. 남은 일

- 미확인(리뷰어 보고): 새 규칙을 실제 코드 PR 검수에 적용했을 때의 소요 시간과 누락 여부(코드 PR이 생긴 뒤 확인)

---

## 2026-12-15 · PR #29 API 오류 응답 예시 추가, 비밀번호 확인 칸 확정, 1단계 문서 Task 상태·기록 갱신

- 리뷰어: Antigravity CLI (Orca 읽기 검수, worker_done). 처리: `review-handler`. 판정: 병합 가능
- 대상: `git diff develop...feature/docs-stage1-status` (커밋 `274aa9f`, `5c36dfc`, 파일 4개)
- 결과: 3건 (높음 0 · 중간 0 · 낮음 3). 보고 본문은 `orca orchestration check`로 받았다
- 처리: 3건 모두 타당, 모두 소규모로 반영(이 PR 브랜치). 타당하지 않음 0건. 판단이 필요한 건 없음. 사용자 결정과 충돌하는 지적 없음

### A. 보고 양식 점검 (`docs/REVIEW-FORMAT.md` 2절)

| 점검 | 결과 |
|---|---|
| 제목·절 순서·표의 열 | 맞음 |
| 빠진 항목 | 없음 (파일별 변경 4개, 유출 5항목 모두 기재) |
| 판정 기준 | 맞음 (높음 0·중간 0·유출 없음 → 병합 가능) |
| 확인 | 지적 3건의 위치를 실제 파일과 대조해 모두 맞음 |

### B. 외부 유출 점검 (보고와 변경 파일 패턴 검색 대조, 실제 값은 적지 않음)

| # | 항목 | 결과 | 비고 |
|---|---|---|---|
| 1 | 비밀번호·토큰·API 키·개인키·URL 인증 정보 | 없음 | `tskey`·`eyJ` 검색 0건 |
| 2 | 실제 IP·외부 접속 주소 | 없음 | 고친 줄에 없음 |
| 3 | 이메일·사람 이름·가족 계정 이름 | 없음 | 고친 줄에 없음 |
| 4 | 실제 공유 폴더·계정 이름, SID | 없음 | 해당 없음 |
| 5 | 조합 시 접근에 도움 되는 정보 | 없음 | 해당 없음 |

### C. 내용 검수

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 낮음 | `docs/DEVLOG.md:339-349` | Task 095 후보 대조표에 `docs/TECH.md` 2절의 3개 항목(Lombok, 로그인 세션 저장, Ollama 호출)이 빠지고, 349줄이 표와 중복 | 반영. 타당(TECH.md 55-63줄). 표에 3행 추가, 중복된 349줄 삭제 |
| 2 | 낮음 | `docs/ROADMAP.md:389` | 11건 확정이 모두 PR #27로 병합된 것처럼 읽힘(11번은 그 뒤에 추가) | 반영. 타당. "10건은 PR #27로 병합, 11번 비밀번호 확인 칸은 PR #27 뒤에 추가"로 고침 |
| 3 | 낮음 | `docs/DEVLOG.md:438`, `docs/ROADMAP.md:27,1354` | 병합 전 브랜치 표기, DEVLOG 행의 오래된 상태, R-47 시안 파일 목록에서 PR #25의 두 파일 누락 | 반영. 타당. 브랜치 표기 삭제, 27줄에 1단계 Task 완료 기록 반영, R-47에 `signup.html`·`admin.html` 추가 |

### D. 판단이 필요한 건

없음.

### E. 남은 일

- 반영분 커밋·병합은 사용자 허락 필요
- 병합 뒤 `infra/scripts/roadmap-view.ps1 -NoOpen` 재생성
- 리뷰어 미확인: `docs/DEVLOG.md` Task 074 참고 사이트 비교표의 측정값은 원문 자료가 없어 대조하지 못함. Claude 메인 세션이 Aside 조사 답변 원문과 같음을 확인했다

---

## 2026-12-13 · PR #28 API 계약 문서 작성 및 확정 값 반영(Task 097)

- 리뷰어: Antigravity CLI (Orca 읽기 검수, worker_done). 처리: `review-handler`. 판정: 수정 후 병합
- 대상: `git diff feature/ag-099-screens...feature/ag-097-api-contract` (커밋 `0408f32`, `c4d753f`, `dc6d31f`, 파일 2개)
- 결과: 6건 (높음 0 · 중간 4 · 낮음 2). 보고 본문은 `orca orchestration check`로 받았다. 허락 대기 알림이 먼저 왔고 허락 뒤 `worker_done`이 왔다
- 처리: 6건 모두 타당(일부 포함). 소규모로 `docs/API.md`에 반영(1번 전부, 3번 일부, 4번 일부, 5번 1항), 계약 값을 새로 정해야 하는 부분은 개발자가 추천대로 확정해 반영했다(2·3·4·5·6번 일부). 이번에 개발자가 확정한 세션 결정(공개 주소 7일, 관리 포트 30분, 관리 포트는 관리 포트에서 만든 세션만, 공개 포트 세션이면 `401 UNAUTHORIZED`, SEC-03·SEC-06)도 `docs/API.md`에 넣었다

### A. 보고 양식 점검 (`docs/REVIEW-FORMAT.md` 2절)

| 점검 | 결과 |
|---|---|
| 제목·절 순서·표의 열 | 맞음 |
| 빠진 항목 | 없음 (파일별 변경 2개, 유출 5항목 모두 기재) |
| 판정 기준 | 맞음 (중간 4건, 유출 없음 → 수정 후 병합) |
| 확인 | 지적 줄 번호를 `docs/API.md`와 대조해 맞음 |

### B. 외부 유출 점검 (보고와 파일 패턴 검색 대조, 실제 값은 적지 않음)

| # | 항목 | 결과 | 비고 |
|---|---|---|---|
| 1 | 비밀번호·토큰·API 키·개인키·URL 인증 정보 | 없음 | `tskey`·`eyJ` 검색 0건 |
| 2 | 실제 IP·외부 접속 주소 | 없음 | 숫자 4마디, `.ts.net` 0건 |
| 3 | 이메일·사람 이름·가족 계정 이름 | 없음 | 이메일 형태 0건 |
| 4 | 실제 공유 폴더·계정 이름, SID | 없음 | 해당 없음 |
| 5 | 조합 시 접근에 도움 되는 정보 | 없음 | 해당 없음 |

### C. 내용 검수

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 중간 | `docs/API.md:80-81,154,223,255,675` | 1.5절은 로그인한 상태에서 로그인·가입을 막지 않는다고 했는데 엔드포인트의 허용 역할은 `로그인 전`이고, 데모 예외 목록에도 빠짐 | 반영. 타당(9장 #2). 허용 역할을 "로그인 여부와 상관없이 호출", 데모 예외에 로그인·가입 추가. 관리 포트 로그인의 재호출도 공개 포트와 같다(개발자 확정) |
| 2 | 중간 | `docs/API.md:161,164,176,677,681` | 로그인에서 72바이트 초과 비밀번호의 응답 코드, 로그인 실패 횟수에 세는 오류의 범위가 없음 | 반영. 타당. 새로 정할 계약 값이라 개발자가 확정(아래 1번) |
| 3 | 중간 | `docs/API.md:79,176,265` | 공통 검사 순서와 로그인·가입·회원 관리의 순서가 어긋남 | 반영. 타당. 로그인 429 우선과 `MEMBER_NOT_MANAGEABLE`은 조회 뒤라는 예외를 79줄에 적음. 가입의 검사 순서는 개발자가 확정(아래 2번) |
| 4 | 중간 | `docs/API.md:408,459-461,486` | `summaryLines`·`fallbackSummary`의 비어 있을 때 값, 태그 3~5개와 30자 제외의 충돌 | 반영. 타당. 태그는 "최대 5개, 30자 초과 제외로 0개 가능"으로 고침(PRD 6.3). 빈 값 표현은 개발자가 확정(아래 3번) |
| 5 | 낮음 | `docs/API.md:401-410,544-545` | 목록 400 목록에 `tag` 30자 초과 누락, 빈 `q`·`tag` 처리, `members` 정렬 없음 | 반영. 타당. 400 목록에 `tag` 30자 초과 추가. 나머지는 개발자가 확정(아래 3번) |
| 6 | 낮음 | `docs/API.md:699,720,748-752,829` | 관리 포트 로그아웃에 `403 ADMIN_REQUIRED` 누락, `failedCountsByErrorType` 0건 키와 `CANCELLED_BY_DELETE` 해석 | 반영. 1항은 세션 결정으로 해소(관리 포트는 공개 포트 세션을 `401`로 거절하므로 `403 ADMIN_REQUIRED` 자체를 관리 포트 문서에서 뺌, 로그아웃은 원래 `401`만). 2항은 개발자가 확정(아래 4번) |

### D. 판단이 필요한 건 (2026-12-13 개발자가 모두 추천대로 확정, `docs/API.md` 9장 7~11번)

1. 로그인 비밀번호 72바이트 초과와 실패 횟수 범위. 추천: 72바이트 초과도 `401 INVALID_CREDENTIALS`로 거절하고 실패 횟수에 세며, 횟수에는 `401 INVALID_CREDENTIALS`만 센다
2. 가입 검사 순서. 추천: CSRF → IP 횟수·승인 대기 상한(`429`) → 입력 검증(`400`) → 아이디 중복(`409`)
3. 목록·요약의 빈 값 표현. 추천: `summaryLines`는 AI 요약이 아니면 `[]`, `fallbackSummary`는 없으면 `null`(문구는 화면이 정함), 빈 문자열·공백 `q`·`tag`는 없는 것으로 보고 필터를 걸지 않음, `members`는 최신 신청순
4. `failedCountsByErrorType`. 추천: `FAILED`로 끝나는 오류 유형 14종은 0건도 `0`으로 내리고, `CANCELLED_BY_DELETE`는 `CANCELLED`로 끝나므로 이 집계에서 빼고 5.2의 "15종"을 고침

### E. 남은 일

- 없음. 판단 건까지 `docs/API.md`에 반영했고 병합은 2026-12-13에 사용자가 허락했다
- `docs/SCREENS.md`(PR #27)는 고치지 않았다. 바꿀 문장 없음
- 미확인(리뷰어 보고): Spring Security 7.2.0 `csrf.spa()` 쿠키 속성(Task 024에서 확인), 수동 재요약 중·실패 시 읽기 API의 기존 요약·태그 유지 규칙(Task 067·070에서 확인)

---

## 2026-12-13 · PR #25·#26·#27 Antigravity 작성분 검토(회원 시안, 화면 검토 스킬, 화면 필드표)

- 검토: Claude 메인 세션(Antigravity 구현분을 Claude가 리뷰, `AGENTS.md` 5절 1항). 읽기 검수 보고(`worker_done`)가 아니라 직접 검토다
- 결과 요약
  - #25 회원 시안: 로그인 실패일 때만 입력칸 오류 표시, 보관 안내 문구, 승인 대기·회원 목록 분리, 관리자 줄 제외, 태그 한 줄 표시를 고쳤다. 화면·상태 28개 × 3너비에서 스크립트 오류와 가로 넘침은 0건이었다. 실제 휴대폰 확인은 미확인
  - #26 화면 검토 스킬: 한도 숫자는 API 값을 쓰도록, 정제 본문 예외, PRD 번호 연결 3곳을 보완했다. 새 세션의 스킬 인식은 미확인
  - #27 화면 필드표: 보관 문구와 한도 표기를 고치고, 확인 필요 10건의 확정 값을 반영하고, 태그 30자를 추가했다
- 처리: 모두 반영. 판단이 필요한 건 없음

---

## 2026-12-13 · PR #24 TECH.md 백엔드 버전 표와 프론트엔드 기술 선정(Task 095)

- 리뷰어: Antigravity CLI (Orca 읽기 검수, worker_done). 처리: `review-handler`. 판정: 병합 가능
- 대상: `git diff develop...feature/095-tech-versions` (커밋 `66e4e6c`, `fb47b89`, 파일 1개)
- 결과: 4건 (높음 0 · 중간 0 · 낮음 4). 보고 본문은 `orca orchestration check`로 받았다
- 처리: 4건 모두 타당, 모두 반영(커밋 `2713283`). 타당하지 않음 0건. 판단이 필요한 건 없음. 사용자 결정(2026-12-13 프론트 기술 선정)과 충돌하는 지적은 없음

### A. 보고 양식 점검 (`docs/REVIEW-FORMAT.md` 2절)

| 점검 | 결과 |
|---|---|
| 제목·절 순서·표의 열 | 맞음 |
| 빠진 항목 | 없음 (파일별 변경 1개, 유출 5항목 모두 기재) |
| 판정 기준 | 맞음 (높음 0·중간 0·유출 없음 → 병합 가능) |
| 확인 | 지적 4건의 줄 번호를 `origin/feature/095-tech-versions:docs/TECH.md`와 대조해 모두 맞음 |

### B. 외부 유출 점검 (Gemini 보고와 파일 패턴 검색을 대조, 실제 값은 적지 않음)

| # | 항목 | 결과 | 비고 |
|---|---|---|---|
| 1 | 비밀번호·토큰·API 키·개인키·URL 인증 정보 | 없음 | `tskey`·`eyJ`·`password`·`secret` 0건. `token`은 CSRF 설명 문장뿐 |
| 2 | 실제 IP·외부 접속 주소 | 없음 | 숫자 4마디, `.ts.net`, QuickConnect, DDNS 0건 |
| 3 | 이메일·사람 이름·가족 계정 이름 | 없음 | 이메일 형태 0건 |
| 4 | 실제 공유 폴더·계정 이름, SID | 없음 | SID 형태 0건. 개발 PC JDK 경로(`C:\JDK\jdk-17`)에 사용자 이름 없음 |
| 5 | 조합 시 접근에 도움 되는 정보 | 없음 | 해당 없음 |

### C. 내용 검수

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 낮음 | `docs/TECH.md:21` | `io.spring.dependency-management` 1.1.7의 호환 조건이 `—`, 근거가 "start.spring.io 생성 결과"뿐 | 반영(커밋 `2713283`). 타당(`versions.md` 1절). 확인하지 못한 호환 조건은 "미확인"으로 표기 |
| 2 | 낮음 | `docs/TECH.md:34` | `spring-boot-starter-validation` 행의 BOM 버전 칸만 `—` | 반영(커밋 `2713283`). 타당. "미확인" 대신 Boot 4.2.0 BOM에서 확인한 Hibernate Validator 9.1.6.Final로 적음 |
| 3 | 낮음 | `docs/TECH.md:5` | 작성 표기가 `Task 095(백엔드)`인데 4절 프론트엔드 선정이 추가됨 | 반영(커밋 `2713283`). 타당. 머리말을 `Task 095(백엔드·프론트엔드)`로 고침 |
| 4 | 낮음 | `docs/TECH.md:97` | 새로고침 fallback에서 `/api`만 빼면 없는 정적 파일 요청에도 `index.html`이 돌아가 원인이 가려짐 | 반영(커밋 `2713283`). 일부 타당(개선 제안). 새로고침 fallback에서 정적 파일 요청은 `index.html`로 돌리지 않는 문장 추가 |

### D. 판단이 필요한 건

없음.

### E. 남은 일

- 병합은 사용자 허락 필요
- 미확인(리뷰어 보고): Boot BOM 내부 개별 버전 일부, Gradle 9.9.4 JVM 상한, OkHttp 5.5.1 동작, `postgres:18.7`과 Flyway 12.11.0 호환성. 모두 Task 020 빌드 때 확인(TECH.md에 명시됨)

---

## 2026-12-13 · PR #23 회원가입·관리자 승인, 프론트엔드 기술 결정, API 계약 담당 반영

- 리뷰어: Antigravity CLI (Orca 읽기 검수, worker_done). 처리: `review-handler`. 판정: 수정 후 병합
- 대상: `git diff develop...feature/074-member-approval` (커밋 `47ada67`, `3544973`, `cda39a9`, `3c31754`, `4b6a7a6`, 파일 11개)
- 결과: 5건 (높음 0 · 중간 2 · 낮음 3). 보고 본문은 `orca orchestration check`로 받았다. 허락 대기 알림이 먼저 왔고 허락 뒤 `worker_done`이 왔다
- 처리: 5건 모두 타당, 모두 반영(커밋 `4296f18`). 2번·4번·5번은 `review-handler`가, 1번·3번은 `roadmap-writer`가 반영했다. 타당하지 않음 0건. 판단이 필요한 건 없음. 사용자 결정과 충돌하는 지적 없음

### A. 보고 양식 점검 (`docs/REVIEW-FORMAT.md` 2절)

| 점검 | 결과 |
|---|---|
| 제목·절 순서·표의 열 | 맞음 |
| 빠진 항목 | 없음 (파일별 변경 11개, 유출 5항목 모두 기재) |
| 판정 기준 | 맞음 (중간 2건, 유출 없음 → 수정 후 병합) |
| 확인 | 지적의 줄 번호를 실제 파일과 대조: 2·3·4·5번 맞음. 1번은 줄 번호만 대조하지 못했고 내용은 ROADMAP Task 023·027·101·102 항목과 PRD 절로 확인 |

### B. 외부 유출 점검 (보고와 변경 파일 패턴 검색 대조, 실제 값은 적지 않음)

| # | 항목 | 결과 | 비고 |
|---|---|---|---|
| 1 | 비밀번호·토큰·API 키·개인키·URL 인증 정보 | 없음 | 보고 기준 없음. 이번 처리에서 고친 줄에도 없음 |
| 2 | 실제 IP·외부 접속 주소 | 없음 | 위와 같음 |
| 3 | 이메일·사람 이름·가족 계정 이름 | 없음 | 위와 같음 |
| 4 | 실제 공유 폴더·계정 이름, SID | 없음 | 위와 같음 |
| 5 | 조합 시 접근에 도움 되는 정보 | 없음 | 해당 없음 |

### C. 내용 검수

| # | 심각도 | 위치 | 문제 | 처리 |
|---|---|---|---|---|
| 1 | 중간 | `docs/ROADMAP.md:467,505,538,548-550` | Task 023·027·101·102 통합 테스트 항목에 핵심 보안 검증 4묶음이 빠짐(대기 상태 계정에 틀린 비밀번호 시 일반 실패 응답, 관리 포트 로그인 거부·CSRF·실패 제한, 입력 오류 신청의 횟수 합산·Origin 거부·동시 중복 가입, 미로그인 401·CSRF·Origin·불허 상태 전이) | 반영(커밋 `4296f18`, `roadmap-writer`). 타당(PRD SEC-04·06·09·10 근거). Task 023·027·101·102 통합 테스트 항목에 추가 |
| 2 | 중간 | `docs/ROADMAP.md:55,1500` | 같은 파일 안에서 `api-contract` 대조 완료 여부가 모순(33·386·407줄은 완료, 55·1500줄은 대조 전) | 반영. 타당. 55줄 `병합과 api-contract 대조 전` → `api-contract 전체 대조 완료·병합 전`, 1500줄 `병합과 api-contract 대조가 남아` → `api-contract 전체 대조는 끝났고 병합이 남아` |
| 3 | 낮음 | `docs/ROADMAP.md:38,121,126-128` | 1절 현재 상태 표와 3.5 역할 분담에 `api-contract`가 빠지고 "나머지 5개 sonnet"으로 남음 | 반영(커밋 `4296f18`, `roadmap-writer`). 타당. 1절 표와 3.5 역할 분담에 `api-contract` 반영 |
| 4 | 낮음 | `docs/DEVLOG.md:372-373` | 남은 문제의 진행 숫자가 `1/19, 17/96`로 오래됨, Task 099·097 상태 표기도 오래됨 | 반영. 타당. `1/21, 17/102`로, `초안 검수·확정`을 `병합`으로 고침 |
| 5 | 낮음 | `docs/ROADMAP.md:1339` | R-51이 해소됐는데 `roadmap-view.ps1:120`의 닫힘 키워드가 없어 열린 리스크로 표시됨 | 반영. 타당. `2026-12-13에 회원 시안도…`를 `해결(2026-12-13): 회원 시안도…`로 고침 |

### D. 판단이 필요한 건

없음.

### E. 남은 일

- 반영분은 커밋 `4296f18`에 있다. 병합은 사용자 허락 필요
- 미확인(리뷰어 보고): 시안·SCREENS.md 전문 대조, 에이전트 정의의 실제 로드, 수동 재요약 실패 시 기존 요약·태그 유지 규칙(Task 067·070에서 확인)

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
