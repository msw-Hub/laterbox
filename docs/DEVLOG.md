# DEVLOG

laterbox(나중에 읽기 서비스)의 개발 기록이다. 단계별 테스트 결과, 측정값, 실패 사례, 결정을 남긴다(PRD DP-15). 비밀번호, 토큰, 개인키, 계정·이메일·결제 정보 같은 민감한 값은 적지 않는다. 근거가 없는 항목은 "미확인"으로 둔다.

각 단계는 같은 틀로 쓴다: 날짜 / 단계 / 테스트 결과 표 / 측정값 / 실패 사례(증상, 원인, 해결) / 남은 문제.

---

## 0단계 (진행 중)

- 날짜: 2026-12-11
- 단계: 0단계 (준비). Task별 기록을 아래에 쌓는다.
- 0단계 완료 판정(Task 016)은 나중에 이 절 끝에 추가한다.

### 테스트 결과

| Task | 내용 | 결과 | 근거 |
|---|---|---|---|
| 001~004 | Claude Code, Antigravity CLI·Orca 설치, Orca 작업 위임 확인, Antigravity 상태줄 | PASS (완료) | 완료 기록만 확인. 세부 근거는 미확인 |
| 005 | 도메인 구매와 Cloudflare 등록 | PASS | 아래 Task 005 |
| 011 | 요약 모델 후보 선정 | 진행 중 | 아래 Task 011 |
| 013 | Antigravity CLI 지침 파일·기능 확인 | PASS | 아래 Task 013 |

### Task 005 도메인 구매와 Cloudflare 등록 — PASS

- 도메인 `laterbox.store`, 구매처 카페24, 2026-12-11 구매, 기간 1년, 첫해 550원.
- **갱신 불가 도메인**: 1년만 사용할 수 있고 갱신이 안 된다(개발자 확인). 만료 예정은 약 2027-12. 이후 공개 주소가 사라지므로 README·포트폴리오 링크와 만료 전 대응이 필요하다(남은 문제).
- Cloudflare Free 요금제에 도메인을 추가했다. 카페24에서 네임서버를 `maciej.ns.cloudflare.com`, `poppy.ns.cloudflare.com`으로 바꿨다(기존 카페24 네임서버 4개 삭제).
- 확인(Claude, 개발 PC)
  - `.store` 레지스트리 직접 조회 `nslookup -type=ns laterbox.store ns01.trs-dns.com` → 두 Cloudflare 네임서버.
  - 공용 DNS 1.1.1.1 조회 → 같은 두 개.
  - Cloudflare 대시보드에 "이제 귀하의 도메인은 Cloudflare의 보호를 받습니다" 표시(활성).
- DNS 레코드는 0개(새 도메인). 레코드는 Task 008 Tunnel 생성 때 만든다. A 레코드는 만들지 않는다(집 IP 노출 방지, IC-08).

**측정값**: 해당 없음.

**실패 사례·과정 메모**
- 증상: 구매 직후 공용 DNS에서 "도메인 없음", 이후 레지스트리가 카페24를 가리키는 동안 "DNS 서버 오류".
- 원인: 카페24에서 네임서버 변경을 요청한 뒤에도 `.store` 레지스트리가 한동안 카페24 네임서버 4개를 가리키고 있었고(nslookup으로 레지스트리 직접 조회해 확인), 카페24 쪽에는 이 도메인의 DNS 설정이 없어 공용 DNS가 서버 오류로 응답했다. 레지스트리 반영 후 해결.
- 해결: 네임서버 변경 반영 후 정상.

**남은 문제**
- DNSSEC: 카페24에서 설정 메뉴를 찾지 못했다. 활성 여부는 미확인(새 도메인이라 꺼져 있을 것으로 보지만 DS 레코드 조회로 확인하지 않음).
- Task 008에서 확인할 것: 터널 CNAME 레코드 프록시 켜짐(주황 구름), SSL/TLS "Always Use HTTPS" 켜짐.
- 로그인 기능(1단계) 이후 Cloudflare "유출된 자격 증명 완화" 기능을 검토한다.
- 도메인 1년 만료(약 2027-12) 대응.

### Task 011 요약 모델 후보 선정 — 진행 중

- 개발자 선정(2026-12-11)
  - `qwen3:8b`: Qwen3 8B, Apache 2.0, Ollama 공식, Q4_K_M 약 5.2GB.
  - `gemma4:e4b`: Gemma 4 E4B, Apache 2.0(2026-04 Gemma 4부터), Ollama 공식, 약 6.6GB. 실효 약 4.5B로 명세서의 7~8B 기준보다 작다(ROADMAP R-33).
- 제외: Llama 3.1 8B(Apache가 아닌 자체 라이선스), EXAONE(라이선스 미확인).
- 참고 후보: Qwen3.5 9B(Apache 2.0, 7~8B 초과), Kanana 1.5 8B(Apache 2.0, 한국어 강점, Ollama 공식 이미지 없음).
- 라이선스 근거: Ollama 라이선스 파일과 제3자 자료로 확인했다.

**측정값**: 없음. 한국어 요약 품질은 미검증이며 Task 012(속도)·072(품질)에서 비교한다.

**남은 문제**
- Hugging Face 공식 모델 카드 원문 확인.
- 속도·품질 비교(Task 012, 072).

### Task 013 Antigravity CLI 지침 파일·기능 확인 — PASS

- Antigravity가 세션 시작 시 프로젝트 `AGENTS.md` 전문을 자동으로 읽는다(2026-12-11 실제 세션에서 확인, Orca 검수 작업 보고). 결정: `GEMINI.md`는 두지 않는다.
- `.claude/rules/*.md`, `.claude/agents/*.md`는 자동으로 읽히지 않는다.
- 기능 대응표, Google AI Pro 사용량 확인 방법(`agy usage`, `/usage`, 정확한 한도는 비공개), Orca 안에서의 제약은 `docs/ANTIGRAVITY-NOTES.md`에 정리했다.

**측정값**: 없음.

### 그 밖의 0단계 진행

- 0단계 문서 검수: Antigravity 읽기 검수 19건 + 재검수 3건 반영(`docs/REVIEW.md`, PR #1).
- 도구: 로드맵 진행 현황 HTML 생성 스크립트 `infra/scripts/roadmap-view.ps1`(PR #3).

### 0단계 측정값

- 아직 없음(모델 속도·품질은 Task 012·072, 도구 버전은 Task 016).

### 0단계 남은 문제

- 도구 버전 기록(R-27: Docker·Compose, Claude Code, Antigravity CLI, Orca 버전)은 아직 하지 않았다 → Task 016에서. 버전 값은 미확인.
- Task 011 마무리, Task 016 완료 판정.
- 미완료 0단계 Task 10건(006~012·014~016, ROADMAP 0단계 6/16), R-36(노트북 Wi-Fi 운영, IC-06 반영 대기).

---

## 1단계 (진행 중)

- 날짜: 2026-12-11
- 단계: 1단계. Task별 기록을 아래에 쌓는다.

### 테스트 결과

| Task | 내용 | 결과 | 근거 |
|---|---|---|---|
| 017 | 모노레포 구조와 git 저장소 | PASS | 아래 Task 017 |

### Task 017 모노레포 구조와 git 저장소 — PASS

- 폴더 구조 확정(개발자, 2026-12-11): `backend/`(Spring Boot), `frontend/`, `infra/`(docker-compose·스크립트), `docs/`.
- git: `main` 첫 커밋 `86efec8`, `develop` 브랜치 생성. 원격은 GitHub 비공개 저장소 `msw-Hub/laterbox`(origin). 이후 병합은 PR(develop 대상, Squash). `.gitattributes`로 줄바꿈을 고정했다(LF, `.ps1`은 CRLF).

### 1단계 측정값

- 없음.

### 1단계 실패 사례

- 증상: git에서 `is not a valid attribute name` 경고.
- 원인: `.gitattributes`·`.gitignore`를 PowerShell 5.1 `Out-File -Encoding utf8`로 만들어 UTF-8 BOM이 붙었고, git이 첫 줄 주석을 규칙으로 읽었다.
- 해결: BOM 제거(PR #2). `.claude/rules/environment.md`에 git 설정 파일은 BOM 없이 저장하는 규칙을 추가했다.

### 1단계 남은 문제

- 1단계 나머지 Task 진행 전(ROADMAP 1단계 1/16).

---

## 결정 기록

| 날짜 | 결정 | 근거 문서 |
|---|---|---|
| 2026-12-11 | DB 마이그레이션 도구는 Flyway | PRD 12장 |
| 2026-12-11 | Gradle 의존성 잠금(lockfile)은 쓰지 않는다 | `.claude/rules/versions.md` |
| 2026-12-11 | NAS는 08:00~22:00에만 가동 → 백업 예약 시각을 그 안으로 잡고, 덤프 전 NAS 접속을 확인한다 | PRD IC-10, 7.1 |
| 2026-12-11 | 에이전트 모델: `roadmap-writer`는 opus, 구현·기록 담당은 sonnet(할당량 관리) | `CLAUDE.md` |
| 2026-12-11 | 노트북 서버는 랜선이 없어 Wi-Fi로 운영(개발자 결정). IC-06의 유선 LAN 기준과 다름. PRD·ROADMAP·가이드 반영은 아직 안 함(대기) | PRD IC-06 |
| 2026-12-11 | 도메인 `laterbox.store`는 1년 갱신 불가 | 이 문서 Task 005 |
| 2026-12-11 | `GEMINI.md`는 두지 않는다(Antigravity가 `AGENTS.md`를 자동으로 읽음) | 이 문서 Task 013 |
