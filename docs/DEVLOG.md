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
| 006 | 노트북 서버 전원·Wi-Fi | PASS | 아래 Task 006 |
| 007 | Docker Desktop·WSL2 실행 환경 | PASS | 아래 Task 007 |
| 011 | 요약 모델 후보 선정과 라이선스 확인 | PASS | 아래 Task 011 |
| 013 | Antigravity CLI 지침 파일·기능 확인 | PASS | 아래 Task 013 |
| 014 | Aside 구독 제약 확인 | PASS | 아래 Task 014 |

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

### Task 006 노트북 서버 전원·Wi-Fi — PASS

- 실행: 개발자가 노트북에서 확인(2026-12-11).
- Wi-Fi: 5GHz, Intel Wi-Fi 6E AX211. 장치 관리자에 전원 관리 탭이 없고, `Get-NetAdapterPowerManagement`에 Windows가 어댑터를 끄는 항목이 없으며, 전원 옵션에 "무선 어댑터 설정"이 없다. 무선 절전은 바꿀 것이 없다.
- 전원 옵션: 기본 옵션(SAMSUNG MODE)은 바꾸지 않았다. 복사본으로 프로젝트 전용 옵션 "laterbox 서버"를 만들어 전원 연결 시에만 절전·최대 절전 안 함, 덮개 동작 없음, 화면 10분 뒤 끔을 넣었다. 시험 뒤 원래 옵션으로 되돌렸다.
- 확인: 덮개를 닫은 상태에서 개발 PC에서 노트북으로 핑 3/3 응답(2~4ms, 손실 0). 30분 시험은 개발자 판단으로 생략했다.
- 자동 로그인 미사용 확인(IC-04, 2026-12-11): 노트북을 켤 때 지문 또는 PIN 입력이 필요하다. 자동 로그인은 쓰지 않는다. netplwiz에는 "사용자 이름과 암호를 입력해야…" 체크 상자가 보이지 않았다(Windows 11의 "Windows Hello 로그인만 허용" 설정이 켜져 있으면 숨겨진다). 이 설정은 바꾸지 않았다.
- 배터리 보호(선택): Samsung Settings에서 80%로 켰다.

**측정값**: 핑 응답 시간 2~4ms, 3회 중 손실 0(덮개 닫은 상태).

**실패 사례**
- 증상: 처음 핑이 모두 시간 초과.
- 원인: Windows 방화벽이 외부 핑(ICMP)에 기본으로 응답하지 않는다. 개발 PC의 ARP 표에는 노트북이 잡혀 있어 연결 자체는 되어 있었다.
- 해결: 시험할 때만 ICMPv4 에코 허용 규칙을 넣고 시험 뒤 삭제했다.
- 추가 메모: 처음에는 가이드의 예시 IP를 그대로 넣어 실패한 일도 있었다. 가이드에 "실제 값을 쓴다"를 보완했다.
- 증상: 가이드의 netplwiz 안내대로 체크 상자를 찾지 못했다.
- 원인: Windows Hello 전용 로그인 설정이 켜져 있으면 netplwiz의 해당 체크 상자가 숨겨진다.
- 해결: 켤 때 로그인 입력(지문 또는 PIN)이 필요한지로 자동 로그인 미사용을 확인했다. 가이드 4절을 보완했다.

**남은 문제**
- 30분 연속 핑 시험은 하지 않았다(개발자 판단). 장시간 덮개 닫힘 상태의 안정성은 미확인.

### Task 007 Docker Desktop·WSL2 실행 환경 — PASS

- 실행: 개발자가 노트북에서 확인(2026-12-11).
- 노트북에 Docker Desktop과 WSL2가 이미 설치되어 있었다. 설정은 바꾸지 않았다.
- `.wslconfig` 없음 → WSL2 기본 상한(전체 메모리의 50%)이 적용된다.
- `docker run --rm alpine free -m` 결과는 아래 측정값.
- 노트북 WSL·Docker 버전(2026-12-11, 개발자 실행 결과)
  - WSL 3.0.5.0, 커널 6.18.58.1-1, WSLg 1.0.79, Windows 10.0.26200.9457.
  - Docker Desktop 4.99.0 (245822), Docker Engine 29.9.3(API 1.56), Docker Client 29.9.3, containerd v2.4.2, runc 1.5.2, docker context `desktop-linux`.
  - Docker Compose v5.7.0(`docker compose version`: `Docker Compose version v5.7.0`).

**측정값**: total 15,774MB, used 828MB, available 14,737MB, Swap 4,096MB.

**실패 사례**
- 증상: 처음 docker 명령이 `open //./pipe/docker_engine: The system cannot find the file specified`로 실패.
- 원인: Docker Desktop이 꺼져 있었다.
- 해결: Docker Desktop을 실행한 뒤 성공.
- 추가 메모: `Test-Path "$env:USERPROFILE.wslconfig"`처럼 경로의 `\`가 빠진 명령으로 확인했다가 다시 확인했다.
- 증상: 처음 `docker version`이 Client 24.0.7(2023-10 빌드), context `default`(`docker_engine` 파이프)로 나오고 Server는 `Internal Server Error`였다.
- 원인: 이때 Docker Desktop이 업데이트 중이었다.
- 해결: 개발자가 Docker Desktop을 업데이트했고(2026-12-11), 업데이트가 끝난 뒤 다시 실행하니 위 버전 값이 나왔다.

**남은 문제**
- 없음.

### Task 011 요약 모델 후보 선정과 라이선스 확인 — PASS

- 개발자 선정(2026-12-11)
  - `qwen3:8b`: Qwen3 8B, Apache 2.0, Ollama 공식, Q4_K_M 약 5.2GB.
  - `gemma4:e4b`: Gemma 4 E4B, Apache 2.0, Ollama 공식, 약 6.6GB. 실효 약 4.5B로 명세서의 7~8B 기준보다 작다(ROADMAP R-33). 선정 때 적었던 "2026-04 Gemma 4부터 Apache 2.0"이라는 시점 표기는 공식 원문에서 확인하지 못했다(미확인). 라이선스 자체는 아래대로 확인됐다.
- 제외: Llama 3.1 8B(Apache가 아닌 자체 라이선스), EXAONE(라이선스 미확인).
- 참고 후보: Qwen3.5 9B(Apache 2.0, 7~8B 초과), Kanana 1.5 8B(Apache 2.0, 한국어 강점, Ollama 공식 이미지 없음).
- 라이선스 원문 확인(2026-12-11): Antigravity가 Orca 위임으로 공식 원문을 직접 열람했고, Claude가 그 결과를 확인했다. 이전의 Ollama 라이선스 파일·제3자 자료 확인을 공식 원문으로 대체했다.

| 모델 | 라이선스 | 근거 |
|---|---|---|
| `qwen3:8b` | Apache License 2.0 | Hugging Face 모델 카드 `https://huggingface.co/Qwen/Qwen3-8B`(`license: apache-2.0`, `gated: False`), LICENSE 원문 `https://huggingface.co/Qwen/Qwen3-8B/blob/main/LICENSE`, Ollama `https://ollama.com/library/qwen3:8b` 표기 동일 |
| `gemma4:e4b` | Apache License 2.0 | Hugging Face 모델 카드 `https://huggingface.co/google/gemma-4-E4B-it`(`license: apache-2.0`, `license_link: https://ai.google.dev/gemma/docs/gemma_4_license`, `gated: False`), 공식 라이선스 페이지는 Apache 2.0 전문, Ollama `https://ollama.com/library/gemma4:e4b` 표기 동일 |

- `gemma4:e4b`에는 이전 Gemma 세대의 별도 이용 약관·금지 정책이 적용되지 않는다(공식 라이선스 페이지 기준).
- 결론: 모델 가중치를 재배포하지 않고 로컬 Ollama로 내려받아 쓰므로 사용 제약과 필수 표기 의무는 없다. README에 모델명과 라이선스를 사실대로 적는다. 재배포할 때만 Apache 2.0 4조(라이선스 사본·고지)가 적용되고, 6조는 상표 사용을 제한한다.

**측정값**: 없음. 한국어 요약 품질은 미검증이며 Task 012(속도)·072(품질)에서 비교한다.

**남은 문제**
- 속도·품질 비교(Task 012, 072).
- 미확인: "Gemma 4부터(2026-04) Apache 2.0"이라는 시점 표기(원문에 없음).

### Task 013 Antigravity CLI 지침 파일·기능 확인 — PASS

- Antigravity가 세션 시작 시 프로젝트 `AGENTS.md` 전문을 자동으로 읽는다(2026-12-11 실제 세션에서 확인, Orca 검수 작업 보고). 결정: `GEMINI.md`는 두지 않는다.
- `.claude/rules/*.md`, `.claude/agents/*.md`는 자동으로 읽히지 않는다.
- 기능 대응표, Google AI Pro 사용량 확인 방법(`agy usage`, `/usage`, 정확한 한도는 비공개), Orca 안에서의 제약은 `docs/ANTIGRAVITY-NOTES.md`에 정리했다.

**측정값**: 없음.

### Task 014 Aside 구독 제약 확인 — PASS

- 실행: 개발자가 개발 PC에서 Aside 공식 요금제 화면을 확인하고 로그인했다(2026-12-11). 요금제 페이지 주소는 기록하지 않았다(개발자 화면 확인, 주소 미기록).
- 요금제(공식 화면 캡처 기준)
  - 무료 $0: 기존 AI 구독 활용, 매주 125 크레딧, 루틴 최대 3개, 내장 암호 관리자, 개인 맞춤형 메모리.
  - Pro 월 $20: 3배 사용량, Ultrabrowse 심층 연구, 무제한 루틴, Channels 원격 제어.
  - Max 월 $200.
- 로그인 뒤 결제 수단 등록 요구가 뜨지 않았다(개발자 확인: 카드 미등록으로 보임).
- 결정(개발자, 2026-12-11): 무료 요금제로 필요한 곳(참고 사이트 탐색, 기술 자료 조사, Task 074 등)에 써 본다. 근거 PRD DP-08 "구독 같은 제약이 있으면 쓰지 않는다"는 무료로 쓸 수 있어 해당 없음.
- 계정·결제 정보는 적지 않았다.

**측정값**: 없음.

**남은 문제**
- 미확인: 무료 크레딧 125가 실제 작업에 충분한지, 브라우징 데이터 처리 방식(약관), Windows 지원 세부. 써 보면서 확인한다.
- 주의: 개인 계정이 로그인된 브라우저 프로필에서는 쓰지 않는다(가이드 `docs/guides/setup-014-aside.md` 3절).

### 그 밖의 0단계 진행

- 0단계 문서 검수: Antigravity 읽기 검수 19건 + 재검수 3건 반영(`docs/REVIEW.md`, PR #1).
- 도구: 로드맵 진행 현황 HTML 생성 스크립트 `infra/scripts/roadmap-view.ps1`(PR #3).

### 0단계 측정값

- 노트북 WSL2 메모리(Task 007, `docker run --rm alpine free -m`): total 15,774MB, used 828MB, available 14,737MB, Swap 4,096MB. `.wslconfig` 없음(기본 상한).
- 노트북 핑 응답(Task 006, 덮개 닫은 상태): 3/3 응답, 2~4ms, 손실 0.
- 노트북 WSL·Docker 버전(Task 007): WSL 3.0.5.0(커널 6.18.58.1-1), Docker Desktop 4.99.0, Docker Engine 29.9.3, Docker Compose v5.7.0, containerd v2.4.2, runc 1.5.2. 자세한 값은 Task 007 절.
- 모델 속도·품질은 아직 없음(Task 012·072). 개발 PC 쪽 도구 버전은 아직 없음(Task 016).

### 0단계 남은 문제

- 도구 버전 기록(R-27)은 노트북의 WSL·Docker·Compose 버전은 기록했다(Task 007). Claude Code, Antigravity CLI, Orca 버전과 개발 PC 쪽 버전은 아직 기록하지 않았다 → Task 016에서. 값은 미확인.
- Task 016 완료 판정.
- 미완료 0단계 Task 6건(008, 009, 010, 012, 015(진행 중), 016, 완료 10/16).
- Task 014에서 확인하지 못한 것(무료 크레딧 충분 여부, 약관의 브라우징 데이터 처리, Windows 지원 세부)은 Aside를 쓰면서 확인한다.
- R-36(노트북 Wi-Fi 운영)은 결정·반영 완료다(PRD IC-06, ROADMAP Task 006, 가이드 006). 남은 문제 아님.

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
| 2026-12-11 | 노트북 서버는 랜선이 없어 Wi-Fi로 운영(개발자 결정). IC-06의 유선 LAN 기준과 다름. PRD IC-06·ROADMAP Task 006·가이드 006에 반영 완료(R-36) | PRD IC-06 |
| 2026-12-11 | 도메인 `laterbox.store`는 1년 갱신 불가 | 이 문서 Task 005 |
| 2026-12-11 | `GEMINI.md`는 두지 않는다(Antigravity가 `AGENTS.md`를 자동으로 읽음) | 이 문서 Task 013 |
| 2026-12-11 | 노트북은 개인용으로 계속 쓰므로 필요할 때와 포트폴리오 시연 때만 서버로 켠다. 기본 설정은 바꾸지 않고 전용 전원 옵션만 쓴다(개발자 결정) | PRD IC-05, IC-07, 11장 |
| 2026-12-11 | WSL2 메모리는 기본 상한(16GB)을 쓰고 `.wslconfig`는 조정이 필요할 때만 만든다(개발자 결정) | PRD IC-02 |
| 2026-12-11 | cloudflared와 노트북 쪽 Tailscale은 노트북에 설치하지 않고 Docker 컨테이너로 실행한다. 관리 포트는 호스트에 매핑하지 않는다(개발자 결정) | PRD IC-08, IC-09, SEC-06 |
| 2026-12-11 | Task 006은 30분 핑 시험 없이 덮개 닫은 상태의 짧은 핑 응답으로 완료(개발자 결정) | 이 문서 Task 006 |
| 2026-12-11 | 요약 모델 후보 `qwen3:8b`, `gemma4:e4b`는 둘 다 Apache 2.0(공식 원문 확인). 가중치를 재배포하지 않으므로 사용 제약·표기 의무 없음. README에 모델명과 라이선스를 적는다 | 이 문서 Task 011 |
| 2026-12-11 | Aside는 무료 요금제로 필요한 곳(참고 사이트 탐색, 기술 자료 조사, Task 074 등)에 써 본다(개발자 결정). 무료라 DP-08의 구독 제약에 해당하지 않는다 | PRD DP-08, 이 문서 Task 014 |
