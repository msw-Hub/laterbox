# HANDOFF

laterbox(나중에 읽기 서비스)의 인수인계 문서다. Claude Code 할당량이 소진되거나 작업을 다른 에이전트·세션에 넘길 때, 받는 쪽이 이 문서만 읽고 이어갈 수 있게 한다(PRD DP-02, DP-12, `AGENTS.md` 6절). Antigravity CLI가 이어받을 때는 시작 전에 `AGENTS.md`, 이 문서, `docs/ROADMAP.md`의 해당 Task, 관련 `docs/PRD.md` 절을 읽고, `.claude/rules/*.md`도 읽고 따른다.

## 1. 갱신 정보

- 갱신일: 2026-12-12
- 갱신 주체: `doc-writer`(Claude 서브에이전트)
- 근거: `docs/ROADMAP.md` 2절·0단계 Task 010·016·6절(R-38, R-42, R-43, R-44), `docs/DEVLOG.md`, `AGENTS.md`

## 2. 현재 상태

- 0단계(사전 세팅): 14/16 완료(남은 것은 010, 016). 1단계: 1/19 완료(ROADMAP 기준, 합계 15/96). 필수 Task 합계는 ROADMAP 2절 참조.
- 완료한 0단계 Task: 001, 002, 003, 004, 005, 006, 007, 008, 009, 011, 012, 013, 014, 015.
  - 001~004: Claude Code, Antigravity CLI·Orca 설치, Orca 작업 위임 확인, Antigravity 상태줄. DEVLOG에는 완료 기록만 있고 세부 근거는 미확인.
  - 005: 도메인 `laterbox.store`(1년, 갱신 불가, 약 2027-12 만료), Cloudflare Free 등록.
  - 006: 노트북 서버 전원·Wi-Fi(전용 전원 옵션 "laterbox 서버"). Wi-Fi 운영은 결정·반영 완료(R-36).
  - 007: 노트북 Docker Desktop·WSL2 확인.
  - 011: 요약 모델 후보 `qwen3:8b`, `gemma4:e4b` 모두 Apache 2.0(Hugging Face·공식 라이선스 원문 확인). 재배포하지 않으므로 사용 제약 없음. README에 모델명과 라이선스를 적는다. 한국어 요약 품질은 미검증(Task 012 속도, Task 072 품질).
  - 013: Antigravity가 `AGENTS.md`를 자동으로 읽음 확인, `GEMINI.md`는 두지 않음.
  - 008: Cloudflare Tunnel(`laterbox`)을 cloudflared 컨테이너로 실행. `laterbox.store` → `http://test-web:80` 라우트 하나, LTE 접속 성공, 포트 포워딩 없음.
  - 009: Tailscale 컨테이너 관리 통로. Tailscale을 켠 휴대폰에서만 `laterbox-server.<tailnet>.ts.net`이 열리고 LTE·앱 끔·공개 주소에서는 열리지 않음 확인. R-39 방식(`network_mode: service:tailscale`, serve 프록시 `http://127.0.0.1:8080`) 동작 확인.
  - 012: Ollama 속도 측정(노트북, 새 글 기준 `qwen3:8b` 약 124초, `gemma4:e4b` 약 52초). 최종 모델은 Task 072에서 품질까지 보고 정한다. 결과 폴더는 노트북 `C:\laterbox-stage0\ollama\results\20261212-010048`(Task 072용으로 보관).
  - 014: Aside는 무료 요금제로 필요한 곳에 써 본다(DP-08).
  - 015: 리뷰는 현행 규칙(`AGENTS.md` 5절), Orca 병렬은 "Claude 구현 + Antigravity 읽기 작업"까지, worktree는 `AGENTS.md` 4절대로. 읽기 검수 지시에는 "브랜치를 바꾸지 말 것"을 넣는다. 규칙 파일 수정 없음.
- 1단계 완료 Task: 017(모노레포 구조와 git 저장소) ✅.
- 진행 중(🔄): 1단계 Task 018(일부 항목 완료).
- 미완료 0단계 Task: 010(NAS 백업 계정·권한·스냅샷, 개발자, NAS 08:00 이후), 016(0단계 완료 판정).
- 개발 순서 결정(2026-12-12, 개발자 확정, PRD 10장·12장): D-경량. 1단계에 Aside 참고 사이트 조사와 스택 확정(Task 074 이동), Antigravity가 화면 필드표 1장과 `docs/API.md` 초안, Claude 백엔드 관점 검수, 개발자 확정. 1~3단계는 백엔드 집중, 프론트 구현은 4단계 이후(할당량이 남으면 앞당김), 없는 API만 가짜 API, 6단계에서 실제로 교체. 상세는 `docs/DEVLOG.md` 결정 기록.

## 3. 작업 중 브랜치와 worktree

- worktree: 메인 `laterbox`(`C:\Users\swmoo\workspace\orca\laterbox`) 하나뿐이다(2026-12-11 `git worktree list` 확인).
- 작업 중 브랜치: `feature/docs-api-contract-first`(2026-12-12 현재 체크아웃). 개발 순서 결정(D-경량)과 0단계 Task 008·009·012·015 결과를 반영하는 문서 변경 묶음이다. 바뀐 파일은 `docs/PRD.md`, `docs/ROADMAP.md`, `docs/DEVLOG.md`, `docs/HANDOFF.md`, `docs/ANTIGRAVITY-NOTES.md`, 가이드(이 목록은 각 담당이 고친 파일 기준이며 정확한 목록은 `git status`로 확인). PR #13(`develop` 대상)을 만들었고 Gemini 검수 지적을 반영 중이다.
- 이전 PR #9~#12는 모두 `develop`에 병합됐다(2026-12-11, `develop` `ab26b23`). 브랜치는 지우지 않았다.
- PR은 `develop` 대상이며 Antigravity 읽기 검수를 받고 사용자 허락을 받아 병합한다(`AGENTS.md` 5절).

## 4. 다음 할 일 (순서)

개발자가 할 일
1. Task 010: NAS 백업 계정·권한·스냅샷 확인(NAS는 08:00~22:00에만 켜져 있으므로 08:00 이후, 가이드 `docs/guides/setup-010-nas-backup-account.md`).
2. Task 016: 0단계 완료 판정(010 완료 뒤).

Claude가 할 일
1. PR #13(`develop` 대상)의 Gemini 검수 지적 반영분을 묶음안으로 보이고 허락을 받아 커밋한다. 검수 결과는 `docs/REVIEW.md`에 기록하고, 병합은 허락을 받은 뒤 한다.
2. R-42, R-43, R-44 결정을 개발자에게 요청한다(내용은 ROADMAP 리스크 절 참조).
3. 1단계 착수를 준비한다(D-경량 순서 기준).
4. Task 016: 개발 PC 쪽 도구 버전과 Claude Code·Antigravity CLI·Orca 버전을 기록한다(노트북의 WSL·Docker·Compose 버전은 Task 007에서 이미 DEVLOG에 있음).

Antigravity가 이어받을 때: 백엔드 `[B]` Task만 이어받는다. 0단계 Task는 대부분 `[H]`·`[O]`(개발자·운영)이므로 사용자가 직접 지시한 경우에만 한다(`AGENTS.md` 6절 3항).

## 5. 주의할 점

1. 노트북은 개인용이다. 설정을 최소화하고 필요할 때와 포트폴리오 시연 때만 서버로 켠다(PRD IC-05, IC-07).
2. cloudflared와 노트북 쪽 Tailscale은 노트북에 설치하지 않고 Docker 컨테이너로 실행한다(IC-08, IC-09). 이미지 태그는 `latest` 없이 고정한다.
3. 관리 포트는 노트북 호스트에 매핑하지 않는다(SEC-06). `docker ps`의 PORTS 열로 확인한다.
4. NAS는 매일 08:00~22:00에만 켜져 있다(IC-10). 백업 예약과 NAS 확인 작업은 그 시간 안에 한다.
5. 커밋·PR·병합은 실행 직전에 묶음안(브랜치, 파일, 커밋 메시지)을 보이고 사용자 허락을 받는다(`.claude/rules/git.md`). 병합 전 Antigravity 읽기 검수를 받는다(`AGENTS.md` 5절).
6. 승인 후 행동: 파일 변경·상태를 바꾸는 명령·다른 에이전트 시작은 계획을 보이고 승인을 받은 뒤에 한다(`.claude/rules/workflow.md`).
7. PowerShell 5.1 함정(큰따옴표 인자, `;` 연결, 한글 `.ps1`의 BOM, git 설정 파일은 BOM 없이)은 `.claude/rules/environment.md`를 따른다.
8. 비밀 값(터널 토큰, Tailscale 인증 키 등)은 문서·커밋에 쓰지 않고 `.env` 등 커밋하지 않는 곳에만 둔다(`.claude/rules/security.md`).

## 6. 열린 결정

- R-38: 개발 PC에서 Compose로 띄운 관리 포트를 확인하는 방법(통합 테스트로만 / 같은 Docker 네트워크 컨테이너에서 호출 / `docker-compose.dev.yml`로 `127.0.0.1`에만 매핑). Task 027 착수 전에 개발자가 정한다. 오버라이드를 쓰면 `.claude/rules/environment.md` 갱신이 필요하다.
- R-42: 화면 필드표·API 계약 확정을 1단계 통과 기준(PRD 10장 "끝났다는 기준")에 넣을지 개발자 결정이 필요하다. Claude 추천은 넣는 것(2단계 백엔드가 계약을 기준으로 시작하므로).
- R-43: 프론트 구현을 앞당길 수 있는 가장 이른 시점. 현재 ROADMAP은 Task 053 뒤다. 개발자 결정이 필요하다.
- R-44: 화면 필드표 저장 위치. Task 099 착수 전에 개발자가 정한다.
- 검수 처리 전담 에이전트 제안: 보류 중이다(개발자 결정 대기).
- R-39(컨테이너 프록시 방식)는 Task 009 실측으로 동작이 확인됐다. 남은 것은 cloudflared·Tailscale 컨테이너를 본 서비스 Compose에 합치는 시점(Task 021 또는 081)으로, 개발자 판단이다.
- README 시연 방법 형식(Task 090): 미정.
- 그 밖의 알려진 남은 문제: 도메인 약 2027-12 만료 대응, DNSSEC 활성 여부 미확인, 0단계 도구 버전 기록(Task 016). 자세한 내용은 `docs/DEVLOG.md`의 "0단계 남은 문제".

## 7. 건드리면 안 되는 것

1. 가족 NAS, 노트북 서버, 도메인·Cloudflare·Tailscale 계정, Docker Desktop은 사용자 허락 없이 접근·실행·변경하지 않는다(`.claude/rules/security.md`, `environment.md`).
2. `.env`, 개인키, 백업 파일(`*.age`), 덤프 파일은 커밋하지 않는다. 발견하면 커밋 전에 사용자에게 알린다.
3. `docs/PRD.md`는 개발자 승인 없이 고치지 않는다. 이어받는 Antigravity는 `ROADMAP.md`, `DEVLOG.md`, `TECH.md`, `REVIEW.md`도 고치지 않고 반영할 내용을 아래 작업 기록에 적는다.
4. 보안 관련 테스트(SSRF, IDOR, 데모 403)를 건너뛰거나 약하게 바꾸지 않는다.

## 8. Antigravity 작업 기록

Antigravity가 작업을 이어받으면 이 절에만 쓴다(`AGENTS.md` 6절 5항). 항목마다 아래를 적는다.

1. 날짜
2. Task 번호
3. 바꾼 파일
4. 실행한 테스트와 결과(실패 포함)
5. 남은 일
6. 다른 문서(`ROADMAP.md`, `DEVLOG.md` 등)에 반영할 내용

(기록 없음)
