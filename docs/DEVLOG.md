# DEVLOG

laterbox(나중에 읽기 서비스)의 개발 기록이다. 단계별 테스트 결과, 측정값, 실패 사례, 결정을 남긴다(PRD DP-15). 비밀번호, 토큰, 개인키, 계정·이메일·결제 정보 같은 민감한 값은 적지 않는다. 근거가 없는 항목은 "미확인"으로 둔다.

각 단계는 같은 틀로 쓴다: 날짜 / 단계 / 테스트 결과 표 / 측정값 / 실패 사례(증상, 원인, 해결) / 남은 문제.

---

## 0단계 (완료)

- 날짜: 2026-12-11 ~ 2026-12-13
- 단계: 0단계 (준비). Task 16개 완료(2026-12-13 완료 판정 PASS, 아래 Task 016).

### 테스트 결과

| Task | 내용 | 결과 | 근거 |
|---|---|---|---|
| 001~004 | Claude Code, Antigravity CLI·Orca 설치, Orca 작업 위임 확인, Antigravity 상태줄 | PASS (완료) | 완료 기록만 확인. 세부 근거는 미확인 |
| 005 | 도메인 구매와 Cloudflare 등록 | PASS | 아래 Task 005 |
| 006 | 노트북 서버 전원·Wi-Fi | PASS | 아래 Task 006 |
| 007 | Docker Desktop·WSL2 실행 환경 | PASS | 아래 Task 007 |
| 011 | 요약 모델 후보 선정과 라이선스 확인 | PASS | 아래 Task 011 |
| 013 | Antigravity CLI 지침 파일·기능 확인 | PASS | 아래 Task 013 |
| 008 | Cloudflare Tunnel로 테스트 페이지 공개 | PASS | 아래 Task 008 |
| 009 | Tailscale 관리 통로 | PASS | 아래 Task 009 |
| 012 | Ollama 모델 속도 측정 | PASS | 아래 Task 012 |
| 014 | Aside 구독 제약 확인 | PASS | 아래 Task 014 |
| 015 | 역할 분담·작업 공간 운용 확정 | PASS (결정) | 아래 Task 015 |
| 010 | NAS 백업 계정·권한·스냅샷 | PASS | 아래 Task 010 |
| 016 | 0단계 완료 판정 | PASS | 아래 Task 016 |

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
  - WSL 3.0.5.0, 커널 6.18.58.1-1, WSLg 1.0.79, Windows 10.0.26200.9457. <!-- secret-scan:allow 버전 번호 -->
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

### Task 008 Cloudflare Tunnel로 테스트 페이지 공개 — PASS

- 실행: 개발자가 노트북에서 확인(2026-12-12 새벽, 가이드 `docs/guides/setup-008`).
- 터널 이름 `laterbox`. 원격 관리 터널을 cloudflared 컨테이너로 실행했다(`C:\laterbox-stage0`에서 `docker compose up -d`).
- 라우트는 하나: `laterbox.store` → `http://test-web:80`. 관리 포트로 가는 경로는 없다.
- 확인
  - Cloudflare 대시보드의 터널 상태 HEALTHY.
  - 휴대폰 데이터(LTE)로 `https://laterbox.store` 접속 성공(테스트 페이지).
  - `http://`로 접속하면 `https://`로 자동 전환된다.
  - DNS CNAME은 터널 라우트가 자동으로 만든 것으로, Proxied로 판단한다(http에서 https로 자동 전환되고 터널 라우트가 자동 생성되는 동작이 근거). DNS·Always Use HTTPS 설정 화면은 직접 보지 않았다. A 레코드는 만들지 않았다.
  - 가이드 범위에서 공유기를 건드리지 않았다. 공유기 포트 포워딩은 개발자가 공유기 관리 화면 기준으로 off임을 확인했다(노트북으로 향하는 항목 없음, 2026-12-12).

**측정값**: 없음.

**실패 사례**
- 증상: 대시보드에서 공개 주소 라우트를 만들려고 왼쪽 메뉴 Networks → Routes로 들어갔는데 사설 네트워크용 화면(Tunnel CIDR 등)이 나왔다.
- 원인: 공개 주소 라우트는 그 메뉴가 아니라 터널 이름을 눌러 들어간 화면에 있다.
- 해결: 터널 이름 → Routes 탭 → Add route → Published application으로 만들었다. 가이드 008 1절 5번 문구를 이렇게 고쳤다.

**남은 문제**
- Task 005에서 미룬 확인 중 "터널 CNAME 프록시 켜짐"은 Proxied로 판단했으나 DNS 화면은 직접 보지 않았다. SSL/TLS "Always Use HTTPS" 설정 화면 자체는 확인하지 않았다. `http://` → `https://` 자동 전환은 동작했다.

### Task 009 Tailscale 관리 통로 — PASS

- 실행: 개발자가 노트북·휴대폰에서 확인(2026-12-12 새벽, 가이드 `docs/guides/setup-009`).
- 관리 콘솔에서 MagicDNS와 HTTPS Certificates(Enable HTTPS)를 켰다.
- 인증 키: Reusable 켬, Ephemeral 끔(가이드대로). 키 값은 적지 않는다.
- `docker compose --profile admin up -d`로 test-web, cloudflared, tailscale, admin-test를 띄웠고, Machines 목록에 `laterbox-server`가 나타났다. 관리용 기기는 휴대폰이다.
- 구성(R-39 방식): admin-test는 `network_mode: service:tailscale`로 Tailscale 컨테이너의 네트워크를 쓰고, `serve` 프록시 대상은 `http://127.0.0.1:8080`이다. 이 방식이 실제로 동작함을 확인했다.

| 시나리오 | 결과 | 근거 |
|---|---|---|
| Tailscale 켠 휴대폰에서 `https://laterbox-server.<tailnet>.ts.net` 접속 | PASS | admin 페이지(`admin ok`) 표시 |
| 휴대폰 Tailscale 앱을 끄고 같은 주소 접속 | PASS | 열리지 않음 |
| LTE(Tailscale 끔)에서 같은 주소 접속 | PASS | 열리지 않음 |
| LTE에서 `https://laterbox.store/` 접속 | PASS | 테스트 페이지만 보임(관리 페이지 노출 없음) |

- 확인 뒤 `docker compose --profile admin down`으로 내렸다.

**측정값**: 없음.

**실패 사례**: 없음.

**남은 문제**
- R-39 중 "cloudflared·Tailscale 컨테이너를 본 서비스 Compose에 합치는 시점(Task 021 또는 081)"은 개발자 판단으로 남아 있다.
- 노트북 `docker ps` PORTS 확인은 다시 띄우지 않고, `compose.yaml`에 포트 매핑이 없음을 `docker compose config`로 확인한 것(PR #11)으로 갈음한다(개발자 결정 2026-12-12).

### Task 012 Ollama 모델 속도 측정 — PASS

- 실행: 2026-12-12 01:00 노트북, `bench.ps1`(가이드 `docs/guides/setup-012`).
- 조건: 입력은 한국어 기술 글 3,954자, num_ctx 8192, stream false, think false. 모델마다 2회 실행.
- 결과 폴더(노트북): `C:\laterbox-stage0\ollama\results\20261212-010048`(요약 파일 4개). Task 072 품질 비교용으로 보관한다.
- 요약 글의 원문 주소는 개발자가 따로 메모했다(여기에는 적지 않음).

| Model | Run | Total_s | Load_s | PromptTok | PromptEval_s | EvalTok | Eval_s | TokPerSec | Wall_s |
|---|---|---|---|---|---|---|---|---|---|
| qwen3:8b | 1 | 131.64 | 7.6 | 2209 | 96.21 | 111 | 27.81 | 3.99 | 132.02 |
| qwen3:8b | 2 | 27.22 | 0 | 2209 | 0.27 | 107 | 26.93 | 3.97 | 27.6 |
| gemma4:e4b | 1 | 64.06 | 12.01 | 1912 | 28.36 | 118 | 23 | 5.13 | 64.45 |
| gemma4:e4b | 2 | 18.27 | 0 | 1912 | 0.12 | 105 | 18.11 | 5.8 | 18.69 |

**측정값 해석**
- 2회차의 PromptEval이 거의 0인 것은 같은 글을 다시 넣어 앞서 처리한 결과를 재사용했기 때문이다. 매번 새 글을 넣는 실제 사용과 다르므로, 새 글 기준 소요는 1회차에서 로딩(Load_s)을 뺀 값으로 본다: `qwen3:8b` 약 124초, `gemma4:e4b` 약 52초.
- 차이는 대부분 입력 처리(PromptEval) 단계에서 난다. 같은 글을 gemma가 더 적은 토큰(1912 대 2209)으로 나누고 처리 속도도 약 3배 빠르다. 생성 속도는 `gemma4:e4b`가 약간 빠르다(5.13~5.8 대 약 4 tok/s).
- 최종 모델은 Task 072에서 품질까지 보고 정한다. 지금은 정하지 않는다.

**실패 사례**: 없음. 첫 실행에서 `curlimages/curl:8.24.0` 이미지를 내려받았다.

**남은 문제**
- 한국어 요약 품질 비교(Task 072). 이 측정은 속도만 본다.
- 개발자 확인(2026-12-12): `docker volume ls`로 named volume을 확인했고, 측정 때 충전기가 연결돼 있었으며 전원 옵션은 "laterbox 서버" 상태였다.

### Task 015 역할 분담과 작업 공간 운용 확정 — PASS (결정)

개발자가 확정했다(2026-12-12). 규칙 파일은 고치지 않았다.

1. 리뷰 담당: 현행 규칙(`AGENTS.md` 5절)을 그대로 쓴다. Claude 구현은 Antigravity가 검수하고, Antigravity 구현은 Claude가 검수하며, "리뷰 없이" PR은 검수를 생략한다.
2. Orca 병렬 범위: "Claude 구현 + Antigravity 읽기 작업(조사·검수)"까지. Claude 워커를 여러 개 동시에 돌리지 않고, Antigravity는 백엔드 구현을 하지 않는다(할당량 소진 인수인계 때만). Antigravity가 파일을 고치는 자잘한 작업은 사용자가 지정할 때만 `laterbox-ag`와 `feature/ag-*`에서 한다.
3. worktree: `AGENTS.md` 4절대로 운용한다. 읽기 검수는 메인 worktree를 같이 쓰므로 검수 지시에 "브랜치를 바꾸지 말 것"을 넣는다.
4. DP-04 결론: 구독 제약 때문에 못 쓸 정도는 아니므로 Orca 병렬을 쓴다.

**측정값**: 없음.

### Task 010 NAS 백업 계정·권한·스냅샷 — PASS

- 실행: 개발자가 직접 실행(2026-12-13, 가이드 `docs/guides/setup-010-nas-backup-account.md`를 실습 결과로 보강, PR #18).
- NAS 구성: Synology DS218+, Btrfs 볼륨. 백업 전용 공유 폴더(`<백업폴더>`, 할당량 20GB)와 백업 전용 계정을 만들었다.
- 계정·권한: 일반 사용자, SMB만 허용, 다른 공유 폴더는 액세스 금지. `<백업폴더>` 권한은 두 항목으로 설정했다: (1) 허용, 이 폴더만, 읽기 전체 + 파일 생성/데이터 쓰기 / (2) 허용, 자식 파일만, 읽기 전체.
- 시험 결과(백업 전용 계정, PowerShell)

| 항목 | 결과 | 비고 |
|---|---|---|
| 새 파일 복사 | 성공 | |
| 올린 파일 다시 읽어 체크섬 일치 | 성공 | |
| 덮어쓰기 | 거부 | |
| 삭제 | 거부 | |
| 이름 바꾸기 | 거부 | 업로드 방식 결정 근거 |
| 파일 권한 바꾸기 | 성공 | 자기가 만든 파일 권한 변경 가능 |
| 권한 바꾼 뒤 삭제 | 성공 | 권한만으로 차단 불가 → 스냅샷으로 보호 |
| 다른 공유 폴더 열기 | 거부 | 실제 있는 폴더 하나로 시험 |
| 관리 화면(DSM) 로그인 | 거부 | |

- 관리자 계정 확인: 관리자 계정으로는 시험 파일을 지울 수 있었다(개발자 확인상 하나씩만 지워짐, 원인 미확인).
- 스냅샷: Snapshot Replication으로 `<백업폴더>`만 매일 20:00 예약. 수동 스냅샷 1개 생성을 확인했다. 예약 실행 여부는 아직 미확인이며, 보존 개수는 최신 30개를 권했고 실제 설정값은 미확인이다.
- 결정: 이름 바꾸기가 거부되므로 업로드 방식은 PRD 7.1의 "타임스탬프 최종 이름 + `.sha256` 표시 파일"로 정했다.
- 한계와 대응: 백업 전용 계정이 자기가 만든 파일의 권한을 바꾼 뒤 지울 수 있어 권한만으로는 막지 못한다. 관리 화면(DSM)에 로그인할 수 없는 계정 구조와 스냅샷으로 보호한다.

**측정값**: 없음.

**실패 사례**
- 증상: 올린 시험 파일을 다시 읽지 못했다.
  - 원인: 권한 (2)가 "자식 파일"이 아니라 "자식 폴더"로 저장돼 있었다.
  - 해결: `icacls` 출력의 `(CI)` 표시로 원인을 찾아 "자식 파일만"으로 고친 뒤 통과했다.
- 증상: `net use` 명령이 사용법 안내만 출력했다.
  - 원인: 비밀번호 입력용 `*` 위치가 잘못됐다.
  - 해결: `*`를 폴더 경로 바로 뒤로 옮겨 다시 실행했다.
- 증상: 다른 공유 폴더 시험이 처음에 "네트워크 경로를 찾지 못했습니다"로 끝나 막힌 것인지 알 수 없었다.
  - 해결: 실제 있는 폴더로 다시 시험해 "액세스 거부"를 확인했다.

**남은 문제**
- 예약 스냅샷(매일 20:00)이 실제로 찍히는지와 보존 개수 실제 설정값 확인(미확인).
- 7단계 자동 백업 시각(Task 087)은 스냅샷 시각(20:00)보다 먼저로 정한다.

### 그 밖의 0단계 진행

- 0단계 문서 검수: Antigravity 읽기 검수 19건 + 재검수 3건 반영(`docs/REVIEW.md`, PR #1).
- 도구: 로드맵 진행 현황 HTML 생성 스크립트 `infra/scripts/roadmap-view.ps1`(PR #3).

### 0단계 측정값

- 노트북 WSL2 메모리(Task 007, `docker run --rm alpine free -m`): total 15,774MB, used 828MB, available 14,737MB, Swap 4,096MB. `.wslconfig` 없음(기본 상한).
- 노트북 핑 응답(Task 006, 덮개 닫은 상태): 3/3 응답, 2~4ms, 손실 0.
- 노트북 WSL·Docker 버전(Task 007): WSL 3.0.5.0(커널 6.18.58.1-1), Docker Desktop 4.99.0, Docker Engine 29.9.3, Docker Compose v5.7.0, containerd v2.4.2, runc 1.5.2. 자세한 값은 Task 007 절. <!-- secret-scan:allow 버전 번호 -->
- 모델 속도(Task 012, 노트북, 같은 한국어 글 3,954자, 1회차 기준): `qwen3:8b` 총 131.64초(로딩 7.6초 제외 약 124초, 3.99 tok/s), `gemma4:e4b` 총 64.06초(로딩 12.01초 제외 약 52초, 5.13 tok/s). 표와 해석은 Task 012 절. 모델 품질은 아직 없음(Task 072).
- 개발 PC 쪽 도구 버전(2026-12-12)은 위 "개발 PC 버전" 소절.

### 개발 PC 버전 (2026-12-12)

- Docker Desktop 4.102.0 (247973), Docker Engine·Client 29.10.1(API 1.57), containerd v2.4.2, runc 1.5.3, context `desktop-linux`, Docker Compose v5.8.1.
- Docker 메모리 약 15.6GiB(`docker info` MemTotal 16725577728).
- 수집 직전 개발 PC Docker는 Client 28.3.2 / Compose 2.38.2-desktop.1이었고 노트북(Task 007: Desktop 4.99.0, Engine 29.9.3, Compose v5.7.0)보다 오래돼, 개발자가 같은 날 업데이트했다(IC-11 환경 차이 줄이기). 업데이트 후에도 노트북과 Desktop·Engine·Compose 패치/마이너 차이가 있다 → 6단계 배포 때 비교한다.
- Claude Code 2.1.345, Antigravity CLI(agy) 1.5.28, Orca 1.4.304.
- git 2.55.0.windows.4, gh 2.102.0, PowerShell 5.1.26100.10248, Windows 10.0.26300.
- WSL 3.0.5.0 / 커널 6.18.58.1-1 / WSLg 1.0.79. <!-- secret-scan:allow 버전 번호 -->

### 0단계 남은 문제

- 도구 버전 기록(R-27)은 노트북의 WSL·Docker·Compose 버전은 기록했다(Task 007). 개발 PC 쪽 버전과 Claude Code, Antigravity CLI, Orca 버전은 "개발 PC 버전(2026-12-12)" 소절에 기록했다. 노트북 쪽 Claude Code·Antigravity CLI·Orca 버전은 미확인.
- Task 010에서 확인하지 못한 것: 예약 스냅샷(매일 20:00) 실제 생성 여부와 보존 개수 실제 설정값(미확인). 자동 백업 시각(Task 087)은 스냅샷 20:00보다 먼저로 정한다.
- Task 014에서 확인하지 못한 것(무료 크레딧 충분 여부, 약관의 브라우징 데이터 처리, Windows 지원 세부)은 Aside를 쓰면서 확인한다.
- R-36(노트북 Wi-Fi 운영)은 결정·반영 완료다(PRD IC-06, ROADMAP Task 006, 가이드 006). 남은 문제 아님.

### Task 016 0단계 완료 판정 — PASS

- 판정일: 2026-12-13. 0단계 Task 16개 모두 완료.
- PRD 10장 0단계 끝났다는 기준 두 가지:
  1. 외부에서 테스트 페이지가 열린다 → **PASS** (Task 008, 2026-12-12 결과로 갈음).
  2. tailnet에서만 관리 포트 테스트 응답이 온다 → **PASS** (Task 009, 2026-12-12 결과로 갈음).
  - 재확인 갈음은 개발자 결정(2026-12-12, 그 뒤 설정 변경 없음).
- 추가 확인(2026-12-12, 개발자): 공유기 포트 포워딩 꺼짐, Ollama named volume, Task 012 측정 당시 충전기 연결·"laterbox 서버" 전원 옵션.
- 0단계 최종 검수(Antigravity)는 이 기록을 담은 PR에서 진행한다.

---

## 1단계 (완료)

- 날짜: 2026-12-11
- 단계: 1단계. Task별 기록을 아래에 쌓는다.

### 테스트 결과

| Task | 내용 | 결과 | 근거 |
|---|---|---|---|
| 017 | 모노레포 구조와 git 저장소 | PASS | 아래 Task 017 |
| 095 | 백엔드 버전·라이브러리 선정 | 완료 | 아래 Task 095 |
| 074 | 화면 조사·시안·프론트엔드 기술 결정 | 완료 | 아래 Task 074 |
| 099 | 화면 필드표 | 완료 | 아래 Task 099 |
| 097 | API 계약 | 완료 | 아래 Task 097 |
| 018 | 에이전트 공통 규칙과 화면 검토 스킬 확인 | 완료 | 아래 Task 018 |
| 020 | Spring Boot 프로젝트 생성 | 완료 | 아래 Task 020 |
| 019 | 공통 응답·오류 처리 | 완료 | 아래 Task 019 |
| 021 | Docker Compose 실행 환경 | PASS | 아래 Task 021 |
| 022 | 사용자 테이블과 관리자·데모 계정 | PASS | 아래 Task 022 |
| 023 | 로그인·세션 | PASS | 아래 Task 023 |
| 024 | CSRF·Origin | PASS | 아래 Task 024 |
| 025 | 로그인 실패 제한 | PASS | 아래 Task 025 |
| 026 | 데모 변경 차단 | PASS | 아래 Task 026 |
| 028 | 로그 가리기 | PASS | 아래 Task 028 |
| 029 | 글 조회 골격과 IDOR | PASS | 아래 Task 029 |
| 027 | 관리 포트 분리 | PASS | 아래 Task 027 |
| 096 | 버전 확인 스크립트 | PASS | 아래 Task 096 |
| 101 | 회원가입 API | PASS | 아래 Task 101 |
| 102 | 회원 승인·관리 API | PASS | 아래 Task 102 |
| 030 | 1단계 완료 판정 | PASS | 아래 Task 030 |
| 106 | 자동 검사(비밀 값, GitHub Actions, 허락 창) | 완료 | 아래 Task 106 |

### Task 017 모노레포 구조와 git 저장소 — PASS

- 폴더 구조 확정(개발자, 2026-12-11): `backend/`(Spring Boot), `frontend/`, `infra/`(docker-compose·스크립트), `docs/`.
- git: `main` 첫 커밋 `86efec8`, `develop` 브랜치 생성. 원격은 GitHub 비공개 저장소 `msw-Hub/laterbox`(origin). 이후 병합은 PR(develop 대상, Squash). `.gitattributes`로 줄바꿈을 고정했다(LF, `.ps1`은 CRLF).

### Task 095 백엔드 버전·라이브러리 선정 — 완료

- 개발자 선정(2026-12-13): Java 17, Spring Boot 4.2.0, Gradle 9.9.4, PostgreSQL 18.7, Ollama 0.40.21, OkHttp 5.5.1, jsoup 1.24.1, MockWebServer 5.5.1.
- 후보 대조표(라이브러리별 버전·호환 조건·근거와 고른 이유는 `docs/TECH.md` 1~3절):

| 항목 | 선정 | 비교한 후보 |
|---|---|---|
| Spring Boot | 4.2.0 | 4.1.3 |
| Java | 17 | 25 |
| DB 접근 | JPA + `JdbcClient` | JPA만 사용 |
| 통합 테스트 DB | Testcontainers | Compose의 `db` 서비스 |
| PostgreSQL | 18.7 | 19 |
| Lombok | 미사용(2026-12-15에 사용으로 변경, 결정 기록) | Lombok |
| 로그인 세션 저장 | PostgreSQL(Spring Session JDBC) | JWT, 서버 메모리 저장, Redis |
| Ollama 호출 | Spring `RestClient` | 별도 클라이언트 라이브러리 |

- 문서 위치: 버전과 근거는 `docs/TECH.md`에 적었다. 프론트엔드 스택(Task 074)과 로그인 세션 저장 방식까지 채워 PR #24로 병합했다(2026-12-13).
- 개발 PC 환경: 개발 PC의 JDK 17을 2021년 첫 버전에서 Amazon Corretto 17.0.21.1로 바꿨다. <!-- secret-scan:allow 버전 번호 -->
- 미확인: 이 조합으로 프로젝트를 빌드해 보지는 않았다. Task 020에서 확인한다.

### Task 074 화면 조사·시안·프론트엔드 기술 결정 — 완료

- 참고 사이트: Loreo, Karakeep, Linkwarden, GeekNews, linkding. 배치만 참고하고 코드·로고·문구는 가져오지 않았다.
- 조사 비교 결과(2026-12-13, Aside가 개인 계정이 없는 프로필에서 확인):

| 사이트 | 목록 | 읽기 본문 폭(1440×900, 글 하나) | 참고한 점 |
|---|---|---|---|
| Loreo | 카드형·줄형 전환 | 약 627px | 로그인 화면에 데모 버튼을 함께 둔 구성 |
| Karakeep | 3열 카드형 | 약 563px | 본문과 함께 보이는 요약 상자 |
| Linkwarden | 4열 카드형 | 약 968px | 목록 위에서 여는 저장 창 |
| GeekNews | 줄형 | 약 970px | 본문 위 불릿 요약 |
| linkding | 줄형 | 약 600px | 이미지 없는 줄형 목록, 좁은 본문 |

- 조사에서 확인하지 못한 것: 다섯 사이트의 오류 화면, 우리 요구와 같은 형태의 처리 상태·요약 상태 표시. 그래서 상태 표시는 시안에서 새로 정했다.
- 만드는 방법 결정(개발자, 2026-12-13): 클론 스킬을 쓰지 않고 확정한 HTML 시안을 바탕으로 만든다. 확정본 위치는 `docs/mockups/`다.
- HTML 시안 확정(2026-12-13): 로그인·목록·저장 창·읽기 시안을 Antigravity가 그리고 Claude가 브라우저로 확인했다. 개발자가 확정해 PR #20으로 병합했고, 요구사항 변경(읽음 표시 필수화, AI 키워드 태그, 화면 구성)은 PR #21로 병합했다.
- 확정 시안 확인: 너비 1440·390·320px에서 모든 상태와 역할을 열어 스크립트 오류 0건, 가로 넘침 0건. 실제 휴대폰에서는 확인하지 않았다.
- 회원가입·회원 관리 시안(2026-12-13 개발자 확정): 같은 날 추가해 PR #25로 병합했다. 화면과 상태 28개를 같은 세 너비(1440·390·320px)에서 확인해 스크립트 오류 0건, 가로 넘침 0건. 개발자 의견으로 승인 대기와 회원 목록을 서로 다른 상자로 나눴다.
- 화면 검토 스킬: Antigravity용 `.agents/skills/ui-review/SKILL.md`를 만들어 PR #26으로 병합했다. 새 세션 인식은 2026-12-15에 확인했고 결과는 아래 Task 018 절에 있다.
- 프론트엔드 기술 결정(개발자, 2026-12-13): React + TypeScript + Vite, React Router. 스타일은 시안 CSS를 쓰고 UI 라이브러리는 넣지 않는다. 가짜 API는 MSW로 개발할 때 없는 API에만 쓰고, 화면은 백엔드가 정적 리소스로 함께 제공한다. 이유는 `docs/TECH.md` 4절에 적었다. 정확한 버전은 Task 076에서 정한다.

### Task 099 화면 필드표 — 완료

- 문서: `docs/SCREENS.md`. Antigravity가 초안을 쓰고 Claude가 검토했다. PR #27로 병합했다(2026-12-13).
- 개발자 확정(2026-12-13): 확인 필요 10건과 회원가입의 비밀번호 확인 칸(화면에서만 비교하고 서버로 보내지 않음)을 모두 추천안으로 확정했다(`docs/SCREENS.md` 8장). 태그 최대 30자와 한 줄 표시도 추가했다.

### Task 097 API 계약 — 완료

- 문서: `docs/API.md`. API 21개. Antigravity가 초안을 쓰고, Claude가 명세서·화면 필드표와 대조했다(지적 11건 모두 반영, `docs/REVIEW.md`). PR #28로 병합했다(2026-12-13).
- PR 검수(Antigravity): 지적 6건 모두 반영.
- 개발자 확정(2026-12-13): 확인 필요 10건과, 대조·검수에서 나온 11건(`docs/API.md` 8장, 9장).
- 응답 예시: API 21개 모두 성공·오류 예시가 있다. 예시의 상태 코드와 `errorCode`가 계약과 맞는지 스크립트로 확인했다(불일치 0건).
- 미확인: CSRF 설명은 Spring Security 7.0 문서로만 확인했다. 사용하는 7.2 문서는 Task 024에서 확인한다.

### Task 018 에이전트 공통 규칙과 화면 검토 스킬 확인 — 완료

- 확인 방법(2026-12-15): 이전 대화가 없는 새 Antigravity CLI 세션(1.5.30, Gemini 4 Neon (Medium))과 새 Claude 서브에이전트에 질문했다. 커밋 규칙은 둘에게 같은 7개 항목으로 물었다. 검수 기록, 개발 기록, 인수인계 메모, 진행표는 열지 않게 했다.
- 스킬 인식: Antigravity가 세션 시작 때 받은 스킬 9개에 `ui-review`가 있다고 답했다. 화면 파일이 바뀐 PR 검수에 쓸 스킬로 `ui-review`를 골랐고, `SKILL.md`를 읽어 점검표 항목 수(12개)와 3번 항목의 화면 너비(1440px, 390px)를 맞게 답했다.
- 커밋 규칙: 커밋 시점, 메시지 언어와 형식, scope, 공동 작성자 서명, 직접 커밋하면 안 되는 브랜치, 묶는 단위, 커밋하면 안 되는 것 7개 항목에서 두 답이 일치했고 `.claude/rules/git.md`와도 맞았다.
- 읽은 방법의 차이: Claude는 세션 시작 때 `git.md`까지 받았고, Antigravity는 `AGENTS.md`만 자동으로 받아 `git.md`를 직접 열어 읽었다.
- 폴더 구조: Task 017에서 정한 구조가 `AGENTS.md`에 빠져 있어 1절에 추가했다.
- 한계: 스킬 경로가 `AGENTS.md` 5절에도 적혀 있어, 스킬 목록으로 알았다는 근거는 Antigravity의 답이다. 실제 화면 PR 검수에 쓰는 것은 아직 확인하지 않았다.

### Task 020 Spring Boot 프로젝트 생성 — 완료

- 생성 방식(2026-12-15, 개발자 결정, PRD DP-11): 개발자가 IntelliJ로 `backend/` 기본 프로젝트를, Vite 명령으로 `frontend/` 기본 프로젝트를 만들었다. 라이브러리 추가와 추가 파일은 Claude(`backend-dev`)가 했다. Docker Compose 뼈대(Task 021)는 `infra-dev`가 작성한다.
- 확인 결과(개발 PC, Docker 29.10.1): Spring Boot 4.2.0, Gradle 9.9.4, Java 17.0.21.1 조합으로 `gradlew build` 성공(40초), 통합 테스트 1개 통과(Testcontainers `postgres:18.7`), `bootTestRun` 기동 성공(7.8초), `kotlin-stdlib` 2.4.21 확인. 3.x로 내릴 필요가 없었다. <!-- secret-scan:allow 버전 번호 -->
- 개발 PC JDK: 개발 PC에 JDK 17이 여러 개라 IntelliJ가 예전 JDK(Corretto 17.0.11)를 골랐고, 개발자가 `C:\JDK\jdk-17`(Corretto 17.0.21.1)로 바꿨다. 터미널 빌드는 처음부터 17.0.21.1을 썼다. <!-- secret-scan:allow 버전 번호 -->
- 프론트 기본 프로젝트: React 19.3.1, Vite 8.4.3, TypeScript 6.0.3, Node 24.19.0. 빌드와 lint 통과. 브라우저 화면은 확인하지 않았다. 별도 PR로 올리며, 화면 구현 시점(4단계 이후)은 그대로다.
- 남은 문제: 세션 테이블이 없어 `bootTestRun`에서 세션 정리 작업이 1분마다 오류 로그를 낸다. 앱은 계속 동작하며, Task 023에서 테이블을 만든 뒤 사라지는지 확인한다.

### ERD 확정과 DB 저장 결정

- 문서: `docs/ERD.md` 확정(2026-12-15). 임시 PostgreSQL 18.7에서 테이블과 제약을 시험했다.
- 정규화 주소 길이: 시험에서 압축되지 않는 3,000자 주소가 중복 방지 인덱스의 크기 한도(2,704바이트)를 넘어 저장이 실패하는 것을 찾아, 정규화한 주소를 최대 2,000자로 정했다(PRD 6.1).
- 제한·회로 차단 상태 저장(개발자 결정, 2026-12-15): 로그인 실패 횟수, 가입 횟수, AI 회로 차단 상태를 시각까지 DB에 저장한다. Claude는 처음에 서버 메모리를 추천했지만, 개발자가 재시작에도 남아야 하는 보안 정보라고 판단해 바꿨다. Redis와 모아 쓰기도 함께 비교한 뒤 DB에 바로 쓰기로 했다. 이유는 `docs/ERD.md` 5절에 있다. 제한이 끝난 기록은 하루 뒤 지운다.
- DB 쓰기 측정(개발 PC, `pgbench` 8초): 한 번에 평균 3.2ms, 10개 동시 실행 평균 6.0ms.

### Task 019 공통 응답·오류 처리 — 완료

- 담당(2026-12-15, 개발 PC): 구현은 `backend-dev`, API 계약 대조는 Antigravity `api-contract`(Gemini 4 Neon (High)), 실제 서버 확인은 Claude 메인 세션이 했다.
- 구현 범위: `CommonResponse`(`data`만), `ErrorCode` 22개, `BusinessException`, `GlobalExceptionHandler`, `/error`로 넘어온 오류를 같은 형식으로 바꾸는 `ApiErrorController`. 로그인·보안 설정은 범위가 아니다.
- 형식 결정(개발자, 2026-12-15): 이전 프로젝트 ottnavi의 방식과 비교해 큰 틀(`ProblemDetail` + `errorCode`, `ResponseEntityExceptionHandler` 상속)은 그대로 쓰고 다섯 가지를 바꿨다. 성공 응답은 `success` 없이 `data`만, `detail`은 고정 문구만 쓰고 자세한 이유는 로그에만 남긴다. 오류마다 예외 클래스를 만들지 않고 `BusinessException(ErrorCode)`을 쓰며, 컨트롤러 밖에서 난 오류도 같은 형식으로 응답한다. `instance`는 넣지 않는다(Spring Framework 7.1부터 자동으로 넣지 않는다). 공통 오류 코드 `NOT_FOUND`, `METHOD_NOT_ALLOWED`, `INVALID_REQUEST`를 추가했다.
- 계약 대조: `ErrorCode` 22개의 이름과 HTTP 상태가 `docs/API.md` 6장과 모두 같다. 쿼리 값 바인딩 오류에서 내부 메시지와 입력값이 그대로 나가던 어긋남 1건을 찾아, 실패하는 테스트로 확인한 뒤 고정 문구를 쓰게 고쳤다.
- 테스트(개발 PC): `gradlew build` 성공(20초), 테스트 18개 통과(공통 응답·오류 17개는 DB 없이 실행, 기동 확인 1개).
- 남은 문제·한계:
  - Spring Security 기본 설정이 `/error`에도 로그인을 요구해 필터가 거절한 요청(`/api//none`, 400)과 CSRF 오류(403)가 내용 없는 401로 바뀌었다. `/error`에 보안 필터를 적용하지 않는 설정은 Task 023에서 넣는다.
  - 주소에 허용되지 않는 글자를 그대로 보내면 Tomcat이 애플리케이션에 넘기기 전에 HTML로 400을 응답한다. 정상적인 화면 요청에서는 생기지 않아 그대로 둔다.

### Task 106 자동 검사 — 완료

- 담당(2026-12-15): Claude 메인 세션. 검수는 Antigravity(Gemini). 성격이 달라 PR 3개로 나눴다.
- 비밀 값 검사(PR #37): `infra/scripts/check-secrets.sh`를 커밋 전에 실행한다. 유출 점검을 PR 검수에서만 하면 값이 이미 GitHub에 올라간 뒤라, 커밋 전에 막도록 앞단에 더했다. 임시 저장소에서 차단·통과 사례 37개가 개발 PC(Git Bash)와 Ubuntu 24.04 컨테이너(`mawk`)에서 모두 기대대로 동작했다.
- GitHub Actions(PR #38): `develop`·`main` 대상 PR에서 백엔드 빌드·테스트, 프론트엔드 lint·빌드, 비밀 값 검사를 실행한다. 첫 실행에서 세 검사가 모두 통과했다.
- 권한 설정(PR #39): 푸시, PR 생성·병합, GitHub에 쓰는 `gh api` 명령은 허락 창이 뜬다. PR #39를 올릴 때 창이 뜨는 것을 개발자가 확인했다.
- 남은 문제·한계:
  - 비공개 저장소의 현재 요금제에서는 브랜치 보호를 쓸 수 없어(API 403) 검사가 실패해도 병합이 막히지 않는다. 통과를 확인한 뒤 병합하는 규칙으로 대신한다.
  - 일부러 실패하는 PR로 GitHub 검사가 실패하는지는 시험하지 않았다.
  - 비밀 값 검사는 정한 패턴만 찾는다. 자바·타입스크립트 코드에 직접 적은 비밀번호와 커밋 메시지는 보지 않는다.
  - 허락 창은 명령 글자만 비교한다. `git -C <폴더> push`나 스크립트 안의 명령은 걸리지 않는다.

### Task 021 Docker Compose 실행 환경 — PASS

- 담당(2026-12-15, 개발 PC, Docker Compose 5.8.1): Claude 메인 세션.
- 파일: `infra/docker-compose.yml`(`db`, `api`, `ollama`), `infra/docker-compose.dev.yml`(개발 PC 전용, `127.0.0.1`에만 연다), `infra/.env.example`, `backend/Dockerfile`.
- 결과(기본 파일, 오버라이드 없이):
  - `docker compose config` 성공. `config --images`는 `postgres:18.7`, `laterbox-api:local`(직접 빌드), `ollama/ollama:0.40.21`이고 `latest` 없음.
  - `up -d --build` 후 `db` healthy, `api` 기동(3.6초), `ollama` 실행(0.40.21).
  - `docker compose port`로 `db 5432`, `ollama 11434`, `api 8080` 모두 호스트에 매핑되지 않음. 관리 포트는 아직 없다(Task 027).
  - `api`는 root가 아닌 사용자(65534)로 실행된다. 이미지 440MB.
  - 개발용 오버라이드를 더하면 `db`와 `api`만 `127.0.0.1`에 열린다.
  - 시험용 `infra/.env`는 `git check-ignore`로 제외되는 것을 확인하고 시험 뒤 지웠다.
- 통로 컨테이너(cloudflared, Tailscale)는 노트북 배포(Task 081)에서 합친다(R-39, 개발자 결정).

### Task 022 사용자 테이블과 관리자·데모 계정 — PASS

- 담당(2026-12-15, 개발 PC): Claude 메인 세션.
- `V1__create_users.sql`로 `users`를 만들었다(`docs/ERD.md`). 아이디 유니크, 역할·상태 CHECK.
- 서버가 켜질 때 관리자(환경 변수 `ADMIN_USERNAME`, `ADMIN_PASSWORD`, `ADMIN_NAME`)와 데모 계정(`demo`)이 없으면 만든다. 이미 있으면 바꾸지 않는다. 관리자 설정이 비어 있으면 경고만 남기고 관리자 없이 뜬다. 데모는 비밀번호로 로그인하지 않으므로 아무도 모르는 임의 값을 해시해 둔다.
- 비밀번호가 UTF-8 72바이트를 넘으면 잘라 쓰지 않고 거절하는 규칙(`PasswordRule`)을 라이브러리 동작에 기대지 않고 직접 세어 판단한다. 관리자 비밀번호가 넘으면 기동을 멈춘다.
- 테스트: `gradlew test` 25개 통과(28초). 해시 저장과 검증, 72바이트 경계(영문·한글), 같은 아이디 거절, 다시 실행해도 계정이 늘지 않음.

### Task 023 로그인·세션 — PASS

- 담당(2026-12-15, 개발 PC): Claude 메인 세션.
- `/api/auth/csrf`, `/me`, `/login`, `/demo`, `/logout`을 만들었다. 로그인은 컨트롤러에서 직접 확인하고 세션에 담는다(Spring Security 문서 "Storing the Authentication manually"). 그래서 세션 ID 재발급과 CSRF 토큰 교체를 `LoginSessionManager`에서 직접 한다.
- 비밀번호가 틀리면 아이디가 있든 없든, 계정 상태가 무엇이든 같은 `401 INVALID_CREDENTIALS`다. 없는 아이디도 해시 비교를 한 번 해 응답 시간 차이를 줄였다. 72바이트를 넘는 비밀번호는 비교하지 않고 같은 401이다.
- 세션 테이블은 `V2__create_spring_session.sql`(라이브러리 SQL 그대로). 유지 시간 7일, 쿠키 `HttpOnly`·`Secure`·`SameSite=Lax`·`Max-Age=604800`.
- 확인한 것: Spring Session은 세션 ID가 바뀔 때만 쿠키를 쓴다(바이트코드 확인). 그대로면 쿠키가 로그인 뒤 7일에 사라져 "마지막 사용 뒤 7일"과 다르다. 요청마다 쿠키를 다시 쓰는 필터를 더했다(`docs/TECH.md` 2절 7항).
- `/error`는 컨테이너가 넘긴 오류 처리(ERROR 디스패치)일 때만 열었다. 밖에서 `/error`를 직접 부르면 401이다(검수 지적 반영).
- 로그인하지 않은 요청을 세션에 저장하는 기본 동작(request cache)을 껐다. 켜 두면 401마다 빈 세션이 DB에 쌓인다.
- Boot가 만드는 기본 사용자와 비밀번호 로그를 껐다(Task 021에서 남은 문제 해결).
- 테스트: `gradlew test` 37개 통과. 새 테스트 메서드 7개(매개변수 테스트 2개 포함). 유지 시간은 기다리지 않고 DB의 마지막 사용 시각을 과거로 옮겨 확인했다. 그래서 유지 시간을 짧게 바꾼 별도 컨텍스트를 띄우지 않았다.
- 개발 PC Docker: 로그인 응답의 `Set-Cookie`에 세 속성과 `Max-Age=604800`이 있다. api 컨테이너를 다시 시작한 뒤 같은 쿠키로 `/api/auth/me`가 200이다. 기본 비밀번호 로그가 없다.

### Task 024 CSRF·Origin — PASS

- 담당(2026-12-15, 개발 PC): Claude 메인 세션.
- 변경 요청(POST·PUT·PATCH·DELETE)은 `Origin` 검사(`OriginCheckFilter`, CSRF 검사 바로 앞) → CSRF 토큰 검사(`csrf.spa()`) 순서로 거른다. 둘 다 `403 CSRF_INVALID`이고, 로그인 전 요청도 같다.
- `Origin`이 없는 변경 요청도 거절한다. 요즘 브라우저는 같은 주소로 보내는 POST에도 `Origin`을 붙인다. curl 같은 도구로 확인할 때는 `Origin` 헤더를 직접 넣어야 한다.
- 허용 출처는 설정값 `laterbox.security.allowed-origins`(환경 변수 `ALLOWED_ORIGINS`). 개발 기본값은 `http://localhost:8080`, `http://localhost:5173`(Vite).
- 필터와 보안 예외의 거절 응답은 `handlerExceptionResolver`로 `GlobalExceptionHandler`에 넘겨 같은 형식으로 쓴다. Task 026의 `DEMO_READ_ONLY`도 같은 방법을 쓸 수 있다.
- `XSRF-TOKEN` 쿠키에도 `Secure`, `SameSite=Lax`를 붙였다.
- 테스트: `gradlew test` 42개 통과. 새 테스트 메서드 3개(토큰 없음·틀린 토큰·허용되지 않은 출처·Origin 없음을 묶은 매개변수 테스트 1개, 로그인이 필요한 변경 요청도 로그인 전에는 401보다 403 1개, 화면처럼 쿠키의 토큰을 헤더에 담아 보내면 통과 1개). 개발용 Compose(`docker-compose.dev.yml`)에는 Vite 출처 5173도 허용한다.

### Task 025 로그인 실패 제한 — PASS

- 담당(2026-12-15, 개발 PC): Claude 메인 세션.
- `V3__create_request_limits.sql`(`docs/ERD.md`대로). 실패는 `INSERT ... ON CONFLICT DO UPDATE` 한 문장으로 센다. 세는 시간(15분)이 지났으면 1부터 다시 세고, 허용 횟수(계정 5회, IP 20회)에 닿으면 15분 차단 시각을 적는다. 모두 설정값이다. 같은 날 세는 시간과 차단 시간을 모두 5분으로 바꿨다(PRD SEC-02 "15분은 너무 길다", 지금 설정 `window: 5m`, `block: 5m`).
- 로그인 순서: 차단 확인(읽기만) → 입력 형식 → 자격 증명 → 계정 상태. 횟수 제한을 입력 검증보다 먼저 보려고 `@Valid` 결과를 `BindingResult`로 받아 제한 확인 뒤에 400을 던진다(`docs/API.md` 3.1).
- 실패를 세는 것은 `INVALID_CREDENTIALS`뿐이다. 없는 아이디도 입력한 아이디로 센다. 바깥 트랜잭션은 실패 응답으로 롤백되고 읽기 전용이라, 세는 일은 새 트랜잭션(`REQUIRES_NEW`)에서 한다.
- 클라이언트 IP(R-08, 추천안 적용·개발자 확인 대기): 설정한 출발지(`TRUSTED_PROXIES`)에서 온 요청만 `CF-Connecting-IP`를 믿는다. 기본값은 비어 있다. cloudflared 주소는 Task 081에서 정한다.
- 끝난 기록 지우기: 매일 04:10(설정값). 세는 시간과 차단이 모두 끝나고 하루가 지난 행만 지운다. 정해진 시각 작업은 `SchedulingConfig`로 켜고, 테스트에서는 끈다.
- 테스트 시계(`TestClock`)를 공통 부모에 한 번 넣었다. 컨텍스트는 그대로 하나다.
- 테스트: `gradlew test` 51개 통과. 새 테스트 메서드 5개(매개변수 2개 포함): 계정 5회 차단·막힌 동안 세지 않음·15분 뒤 풀림(있는 아이디와 없는 아이디), IP 20회 차단(입력 오류보다 429가 먼저, 매번 다른 `CF-Connecting-IP`를 꾸며 붙여도 출발지 주소로 셈), 설정값 변경과 다시 켠 뒤 유지, 끝난 기록만 지움, `CF-Connecting-IP` 판단.

### Task 026 데모 변경 차단 — PASS

- 담당(2026-12-15, 개발 PC): Claude 메인 세션.
- 보안 설정에서 POST·PUT·PATCH·DELETE 전체에 "로그인했고 데모가 아님"을 요구한다(`AuthorizationManagers.allOf(authenticated, not(hasRole DEMO))`). 경로가 아니라 메서드로 막으므로 앞으로 생길 변경 API에도 그대로 적용된다. 예외는 로그인·데모 로그인·로그아웃이다(가입은 Task 101에서 이 위에 둔다).
- 데모가 막히면 `403 DEMO_READ_ONLY`, 로그인하지 않았으면 그대로 401이다. CSRF·Origin 검사가 먼저이므로 데모라도 토큰이 없으면 `CSRF_INVALID`다(`docs/API.md` 1.5).
- 테스트: `gradlew test` 56개 통과. 새 테스트 메서드 3개(아직 없는 주소까지 넣은 변경 API 표 1개, 검사 순서 CSRF·Origin → 401 → 데모 1개, 데모의 읽기·로그아웃과 회원의 변경 요청은 막히지 않음 1개).

### Task 028 로그 가리기 — PASS

- 담당(2026-12-15, 개발 PC): Claude 메인 세션.
- 지금 코드의 로그를 모두 확인했다. 요청은 쿼리스트링 없는 경로(`uri=...`)만, 입력값은 업무 오류의 로그용 설명과 예외 종류만 남긴다. 비밀번호·세션·토큰·본문을 넘기는 곳은 없다.
- `LogMasking.maskUrl`: 쿼리스트링·주소 속 인증 정보·`#` 뒤 조각을 가린다. 외부 주소를 로그에 남기는 본문 수집(2단계)부터 쓴다.
- `JobLogFormat.of`: 작업 ID, 유형, 시도 횟수, 처리 시간, 오류 유형을 한 줄로 만든다(PRD 7.3). 작업 큐(2단계)가 쓴다.
- 테스트: `gradlew test` 67개 통과. 새 테스트 메서드 2개(URL 가리기 표 1개, 로그인 실패 로그에 비밀번호와 쿼리 값이 없음 1개). 401 로그는 debug라 테스트 설정에서 오류 처리기 로그를 debug까지 출력한다.
- 실패 사례: 새 테스트를 넣자 이전에 통과하던 CSRF 테스트 2개가 실패했다. spring-security-test의 `csrf()`는 처음 쓰일 때 함께 쓰는 컨텍스트의 CSRF 저장소를 세션 기반 테스트용으로 바꿔 둔다. 그동안은 CSRF 테스트가 먼저 실행되어 우연히 통과했다. 모든 통합 테스트가 `GET /api/auth/csrf`로 진짜 토큰을 받아 쓰게 바꿨다(`CsrfSupport`). 문제가 됐던 실행 순서로도 다시 통과했다.

### Task 029 글 조회 골격과 IDOR — PASS

- 담당(2026-12-15, 개발 PC): Claude 메인 세션.
- `V4__create_articles.sql`: ERD의 컬럼, `users` 외래 키(CASCADE 없음), 활성 글 주소 유니크, 상태 값 CHECK. 상태 조합 CHECK와 목록 인덱스는 Task 033에서 더한다(`docs/ERD.md` 2절 표에 적음).
- `GET /api/articles/{articleId}`: 조회 조건에 세션의 사용자 ID와 "삭제되지 않음"을 함께 넣어 찾는다. 없는 글, 남의 글, 삭제된 글이 모두 같은 `404 ARTICLE_NOT_FOUND`다. 응답은 계약의 필드를 모두 갖추고, 아직 없는 요약·태그·본문은 빈 값이다.
- 테스트: `gradlew test` 77개 통과. 새 테스트 메서드 1개(관리자·회원 A·B·데모 사이의 교차 조회 9가지를 묶은 매개변수 테스트).

### Task 027 관리 포트 분리 — PASS

- 담당(2026-12-15, 개발 PC): Claude 메인 세션.
- 방식(R-09 결정): 같은 앱의 Tomcat에 관리 포트(8081) 연결 문을 하나 더 연다. 받은 쪽 포트로 요청을 구분하는 필터가 보안 검사보다 먼저 돌아, 공개 포트의 `/internal/**`와 관리 포트의 그 밖 경로는 404다.
- 관리 포트 로그인(`/internal/auth/**`): 관리자만 성공하고, 회원(승인·대기·중지)·데모는 비밀번호가 맞아도 `401 INVALID_CREDENTIALS`. CSRF·Origin(관리 포트용 허용 출처)·로그인 실패 제한을 똑같이 적용하고, 클라이언트 IP는 연결 주소를 쓴다.
- 세션: 로그인할 때 로그인한 포트와 유지 시간(관리 30분, 공개 7일)을 세션에 적는다. 관리 포트는 관리 포트에서 로그인한 세션만 받는다(공개 포트 세션은 401).
- Compose: 관리 포트는 `expose`만 두고 `ports`로 매핑하지 않는다. 개발 PC Docker에서 로그 "Tomcat started on ports 8080 (http), 8081 (http)"와 `docker compose port api 8081`이 빈 값(`:0`)임을 확인했다. 확인 뒤 `down -v`, 임시 `.env` 삭제.
- 개발 PC에서 관리 포트를 직접 부르는 확인은 하지 않는다(R-38 결정: 통합 테스트로만). 실제 포트 연결은 테스트에서 진짜 HTTP 요청으로 본다.
- 테스트: `gradlew test` 89개 통과(23초). 새 테스트 메서드 10개(매개변수 1개 포함): 실제 포트의 404·401, 관리자 로그인 뒤 응답, 관리 포트 CSRF 발급, 관리자가 아닌 계정 401(표), 데모 401, CSRF·Origin 403, 실패 제한 429, 공개 포트 세션 401(관리자), 회원·데모 세션 401, 30분 만료와 공개 세션 유지.
- 알게 된 것: MockMvc는 `sendError(401)`를 `/error`로 넘기지 않아 본문이 비어 있다. 401 본문 형식은 실제 포트로 보내는 테스트에서 확인한다.
- 실패 사례(검수에서 발견): 경로 필터가 원문 주소를 `startsWith("/internal/")`로 비교해, 공개 포트로 `/%69nternal/ping`(`%69`는 `i`)이나 `/internal`을 보내면 필터를 지나 공개 세션으로 관리 API에 닿을 수 있었다. 재현 테스트(404 기대, 실제 401)를 먼저 넣고, Spring MVC와 같은 경로 해석(`PathPattern`)으로 바꾸고 공개 규칙에 `/internal/**` 거절을 더했다. 교훈: 보안 경로 비교는 원문 문자열이 아니라 프레임워크가 컨트롤러를 찾는 방식과 같게 한다. 테스트는 93건 통과.

### Task 096 버전 확인 스크립트 — PASS

- 담당(2026-12-15, 개발 PC): Claude 메인 세션(스크립트 하나라 서브에이전트에 맡기지 않음).
- `infra/scripts/check-versions.ps1`: `docs/TECH.md` 버전 표를 읽어 Java(주 버전), Gradle wrapper, Node.js, npm, Compose 파일·Dockerfile의 이미지 태그를 비교한다. Docker, Compose, Claude Code, Antigravity CLI, Orca는 버전 표에 없어 실제 버전만 적는다("표에 없음"). 명령이 없거나 실패하거나 15초를 넘기면 "확인 불가"로 적고 계속한다.
- 불일치 표시 확인: 버전 표 복사본에서 Node.js 값만 바꿔 `-TechPath`로 넘기니 "불일치 1"이 나왔다. 실제 문서는 바꾸지 않았다.
- 검수 반영(PR #50): 멈춘 명령에서 15초 제한이 걸리지 않던 문제와 설치되지 않은 도구가 "표에 없음"으로 나오던 문제를 고쳤다. PATH를 비워 실행하니 멈추지 않고 "확인 불가 8"로 나왔다.
- 실패 사례: 처음에는 Gradle 버전을 `gradle-9.9.4-bin.zip` 뒤까지 읽어 불일치로 나왔다. 파일 이름 모양에서 버전만 꺼내게 고쳤다.
- 개발 PC 실행 결과(1단계 기록, versions.md 3절):

버전 확인 (2026-12-15 23:06, 기준: TECH.md)

| 항목 | 버전 표 | 실제 | 결과 |
|---|---|---|---|
| Java | 17 (LTS) | 17.0.21.1 | 일치 | <!-- 버전 번호라 IP가 아님. secret-scan:allow -->
| Gradle (wrapper) | 9.9.4 | 9.9.4 | 일치 |
| Node.js | 24.19.0 | 24.19.0 | 일치 |
| npm | 11.17.0 | 11.17.0 | 일치 |
| Docker | - | 29.10.1 | 표에 없음 |
| Docker Compose | - | 5.8.1 | 표에 없음 |
| Claude Code | - | 2.1.347 | 표에 없음 |
| Antigravity CLI | - | 1.5.30 | 표에 없음 |
| Orca | - | 1.4.310 | 표에 없음 |
| 이미지 postgres (infra\docker-compose.yml) | 18.7 | 18.7 | 일치 |
| 이미지 ollama/ollama (infra\docker-compose.yml) | 0.40.21 | 0.40.21 | 일치 |
| 이미지 nginx (infra\stage0\compose.yaml) | - | 1.30.9-alpine | 표에 없음 |
| 이미지 cloudflare/cloudflared (infra\stage0\compose.yaml) | 2026.12.0 | 2026.12.0 | 일치 |
| 이미지 busybox (infra\stage0\compose.yaml) | - | 1.38.0 | 표에 없음 |
| 이미지 tailscale/tailscale (infra\stage0\compose.yaml) | v1.104.7 | v1.104.7 | 일치 |
| 이미지 amazoncorretto (backend\Dockerfile) | 17.0.21-al2023 | 17.0.21-al2023 | 일치 |
| 이미지 amazoncorretto (backend\Dockerfile) | 17.0.21-al2023-headless | 17.0.21-al2023-headless | 일치 |

- 실행 중인 컨테이너 없음 또는 Docker 확인 불가
- 불일치 0, 확인 불가 0

### Task 101 회원가입 API — PASS

- 담당(2026-12-15, 개발 PC): Claude 메인 세션.
- `POST /api/auth/signup`: 이름·아이디·비밀번호만 읽고 항상 회원·승인 대기로 만든다. 세션을 만들지 않는다. 검사 순서는 CSRF·Origin(403) → 가입 제한(429) → 입력 형식(400) → 아이디 중복(409, `fieldErrors`에 username)이다.
- 가입 제한(SEC-10): 같은 IP 1시간 5회, 승인 대기 20명(설정값 `laterbox.signup-limit`). 횟수는 로그인 실패 제한과 같은 `request_limits`에 `SIGNUP_IP`로 요청마다 바로 쓰고, 입력 오류·중복으로 실패한 신청도 센다. 막힌 동안은 쓰지 않는다. 끝난 기록은 하루 뒤 지운다.
- 동시에 같은 아이디가 들어오면 DB 유니크 제약에서 걸린 쪽도 409로 돌려준다.
- 테스트: `gradlew test` 113건 통과(23초, 검수 반영 뒤 116건). 새 테스트 메서드 8개(검수 반영으로 3개 더함)(`SignupIntegrationTest`, 입력 경계 13가지 포함): 역할·상태 주입 무시와 가입 직후 로그인 403, 중복 409(관리자·데모 아이디 포함), 입력 경계, IP 5회와 실패 합산·1시간 뒤 해제, 꾸민 `CF-Connecting-IP`로 우회 불가, CSRF·Origin 403과 횟수 미포함, 승인 대기 20명 상한, 다시 켠 서버에서 차단 유지.
- 개발 PC Docker: 역할 `ADMIN`·상태 `APPROVED`를 넣은 가입 요청이 201, DB에 `MEMBER`·`PENDING`과 BCrypt 해시로 저장되고 그 계정의 로그인은 `403 ACCOUNT_PENDING`. 확인 뒤 `down -v`, 임시 `.env` 삭제.
- 실패 사례(검수에서 발견): 차단 확인과 횟수 증가를 따로 해서, 같은 IP로 8건을 동시에 보내면 8건 모두 가입됐다(수정 전 코드로 테스트해 확인). 횟수 증가 쿼리 자체에 "막혀 있지 않을 때만" 조건을 넣고 0건이면 429로 바꿨다. 교훈: 제한 검사는 읽고 나서 쓰는 두 단계가 아니라 쓰는 문장 하나로 판단한다. 테스트는 116건 통과.
- 테스트 설계: 여러 테스트가 승인 대기 회원을 만들기 때문에 통합 테스트 설정에서는 상한을 크게 두고, 20명 상한은 설정값을 넣어 만든 서비스로 따로 확인한다.

### Task 102 회원 승인·관리 API — PASS

- 담당(2026-12-15, 개발 PC): Claude 메인 세션.
- `/api/admin/members`: 목록(승인 대기와 그 밖을 나눠 최신 신청순, 관리자·데모 제외), 승인·거절(행 삭제)·이용 중지·다시 허용. 대상이 없으면 404, 관리자·데모면 400 `MEMBER_NOT_MANAGEABLE`, 상태가 맞지 않으면 409 `INVALID_MEMBER_STATUS`.
- 권한: 공개 보안 규칙에서 `/api/admin/**`를 관리자 역할로 묶고 데모 차단보다 앞에 둬, 회원·데모 모두 403 `ADMIN_REQUIRED`(SEC-09).
- 이용 중지: 상태를 먼저 저장한 뒤 Spring Session의 `findByPrincipalName`(아이디로 색인된 세션 찾기)으로 그 회원의 세션을 모두 지운다. 반대 순서면 지운 직후의 로그인이 아직 승인 상태를 보고 새 세션을 만들 수 있다. 글과 작업은 건드리지 않는다.
- 테스트: `gradlew test` 128건 통과(26초). 새 테스트 메서드 7개(`MemberAdminIntegrationTest`): 회원·데모의 5개 API 403(상태 그대로), 미로그인 401과 CSRF·Origin 403, 승인 → 로그인 → 세션 두 개 연 뒤 중지 → 두 세션 401·새 로그인 403·다른 회원 세션 유지 → 다시 허용 → 로그인·글 유지, 목록 순서와 관리자·데모·비밀번호 미노출, 거절 삭제와 재거절 404, 맞지 않는 상태 변경 409(5가지), 관리자·데모 대상 400과 숫자가 아닌 번호 400.
- 실패 사례(검수에서 발견): 로그인이 상태를 읽고 비밀번호를 비교하는 사이(수십~수백 ms) 이용이 중지되면, 중지 쪽은 아직 없는 세션을 찾지 못하고 끝나고 로그인 세션은 그 뒤 저장돼 살아남았다. 비밀번호 비교 안에서 다른 스레드로 중지를 실행하는 테스트로 재현(200). 세션을 즉시 DB에 쓰고 로그인 직후 상태를 다시 읽어 막았다(403, 세션 0건). 처음 만든 재현 테스트는 같은 스레드에서 중지해 로그인과 같은 트랜잭션에 묶여 재현되지 않았다. 동시성 재현은 실제처럼 다른 트랜잭션에서 해야 한다. 테스트 129건 통과.
- 개발 PC Docker: 가입 → 관리자 승인 → 회원 로그인(`/me` 200) → 이용 중지 → 같은 세션 `/me` 401, 로그 "끝낸 세션=1". 확인 뒤 `down -v`, 임시 `.env` 삭제.

### Task 030 1단계 완료 판정 — PASS

- 판정일: 2026-12-15(개발자). 1단계 Task 22개 모두 완료. 판정 시점 develop `2e3b856`.
- 전체 테스트(개발 PC): `gradlew test` 129건 통과, 실패 0. GitHub Actions 검사 3개(백엔드, 프론트엔드, 비밀 값)도 같은 커밋에서 성공.
- PRD 10장 1단계 끝났다는 기준:

| 기준 | 결과 | 근거 테스트 |
|---|---|---|
| 로그인이 동작한다 | PASS | `AuthIntegrationTest`(세션 쿠키 속성, 세션 ID 교체, 7일 만료) |
| 데모의 변경 요청은 403 | PASS | `DemoReadOnlyIntegrationTest` |
| 승인 전 로그인 거부, 승인 뒤 로그인 | PASS | `MemberAdminIntegrationTest` 승인·중지·다시 허용 흐름, `SignupIntegrationTest` 가입 직후 403 |
| 회원 관리 API는 관리자 외 403 | PASS | `MemberAdminIntegrationTest`(회원·데모 × 5개 API, `ADMIN_REQUIRED`) |
| IDOR(남의 글 번호로 조회 막기) | PASS | `ArticleIdorIntegrationTest`(역할끼리 9가지 조합: 본인 글 200, 남의 글·없는 글 8건 모두 404) |
| `docs/SCREENS.md`·`docs/API.md` 개발자 확정 | PASS | 두 문서 상태 줄(2026-12-13 확정). 1단계 API(인증·가입·회원 관리·데모·IDOR·관리 포트)는 PR마다 `api-contract` 대조에서 일치 |

- 함께 적는 결과(Task 030 항목): 이용 중지 즉시 세션 무효화(SEC-09) PASS — `MemberAdminIntegrationTest`, `SuspendDuringLoginIntegrationTest`(로그인 도중 중지). 가입 제한(SEC-10) PASS — `SignupIntegrationTest`(IP 1시간 5회, 동시 요청, 승인 대기 20명).
- 단계 리뷰: 1단계 PR은 모두 병합 전에 Antigravity 읽기 검수를 받았고 결과는 `docs/REVIEW.md`에 있다. 같은 결과물을 다시 검토하지 않는다는 규칙(`AGENTS.md` 5절)에 따라 단계 전체 재리뷰는 하지 않았다(개발자 결정, 2026-12-15). 검수에서만 드러난 주요 구멍은 관리 포트 경로 인코딩 우회(#49), 동시 가입 횟수 우회(#51), 로그인 도중 이용 중지(#52)이고 모두 재현 테스트와 함께 고쳤다.
- 버전 확인(개발 PC, `check-versions.ps1`, versions.md 3절):

버전 확인 (2026-12-15 23:50, 기준: TECH.md)

| 항목 | 버전 표 | 실제 | 결과 |
|---|---|---|---|
| Java | 17 (LTS) | 17.0.21.1 | 일치 | <!-- 버전 번호라 IP가 아님. secret-scan:allow -->
| Gradle (wrapper) | 9.9.4 | 9.9.4 | 일치 |
| Node.js | 24.19.0 | 24.19.0 | 일치 |
| npm | 11.17.0 | 11.17.0 | 일치 |
| Docker | - | 29.10.1 | 표에 없음 |
| Docker Compose | - | 5.8.1 | 표에 없음 |
| Claude Code | - | 2.1.347 | 표에 없음 |
| Antigravity CLI | - | 1.5.30 | 표에 없음 |
| Orca | - | 1.4.310 | 표에 없음 |
| 이미지 postgres (infra\docker-compose.yml) | 18.7 | 18.7 | 일치 |
| 이미지 ollama/ollama (infra\docker-compose.yml) | 0.40.21 | 0.40.21 | 일치 |
| 이미지 nginx (infra\stage0\compose.yaml) | - | 1.30.9-alpine | 표에 없음 |
| 이미지 cloudflare/cloudflared (infra\stage0\compose.yaml) | 2026.12.0 | 2026.12.0 | 일치 |
| 이미지 busybox (infra\stage0\compose.yaml) | - | 1.38.0 | 표에 없음 |
| 이미지 tailscale/tailscale (infra\stage0\compose.yaml) | v1.104.7 | v1.104.7 | 일치 |
| 이미지 amazoncorretto (backend\Dockerfile) | 17.0.21-al2023 | 17.0.21-al2023 | 일치 |
| 이미지 amazoncorretto (backend\Dockerfile) | 17.0.21-al2023-headless | 17.0.21-al2023-headless | 일치 |

- 실행 중인 컨테이너 없음 또는 Docker 확인 불가
- 불일치 0, 확인 불가 0

### 1단계 측정값

- 백엔드 빌드·기동(Task 020, 개발 PC, Docker 29.10.1): `gradlew build` 40초(통합 테스트 1개 통과, Testcontainers `postgres:18.7`), `bootTestRun` 기동 7.8초.
- 제한·회로 차단 DB 쓰기(ERD 시험, 개발 PC, `pgbench` 8초): 한 번에 평균 3.2ms, 10개 동시 실행 평균 6.0ms.
- 백엔드 빌드(Task 019, 개발 PC): `gradlew build` 20초(테스트 18개 통과, 공통 응답·오류 17개는 DB 없이 실행, 기동 확인 1개).
- GitHub Actions 첫 실행(Task 106, PR #38, `ubuntu-24.04`, 캐시 없음): 백엔드 1분 40초(`gradlew build` 1분 24초), 프론트엔드 23초, 비밀 값 검사 7초.

### 1단계 실패 사례

- 증상: git에서 `is not a valid attribute name` 경고.
- 원인: `.gitattributes`·`.gitignore`를 PowerShell 5.1 `Out-File -Encoding utf8`로 만들어 UTF-8 BOM이 붙었고, git이 첫 줄 주석을 규칙으로 읽었다.
- 해결: BOM 제거(PR #2). `.claude/rules/environment.md`에 git 설정 파일은 BOM 없이 저장하는 규칙을 추가했다.
- 증상: 시안에서 읽음 필터로 마지막 글이 사라질 때 숨은 버튼에 키보드 포커스가 남았다.
- 해결: 결과가 없을 때 목록을 비우도록 고쳤다.
- 증상: 로드맵 페이지에서 커밋 제목의 한글이 깨졌다.
- 원인: PowerShell 5.1이 git의 UTF-8 출력을 CP949로 읽었다.
- 해결: git 출력을 읽는 동안만 UTF-8로 바꾸고 되돌리도록 고쳤다(PR #22).
- 증상: 시안의 CSS를 고친 뒤에도 브라우저가 옛 모양을 보여 줬다.
- 원인: 브라우저 캐시.
- 해결: 캐시를 끄고 다시 확인했다.
- 증상: `backend/` 기본 프로젝트의 패키지가 `com.ottnavi`로 만들어졌다.
- 원인: IntelliJ에 이전 프로젝트 값이 남아 있었다.
- 해결: 패키지를 `com.laterbox`로 고쳤다.
- 증상: 임시 PostgreSQL 18.7의 ERD 제약 시험에서 압축되지 않는 3,000자 주소 저장이 실패했다.
- 원인: 중복 방지 인덱스의 크기 한도(2,704바이트)를 넘었다.
- 해결: 정규화한 주소를 최대 2,000자로 정했다(PRD 6.1).
- 증상: 쿼리 값을 요청 객체로 받을 때 형식이 틀리면(`page=abc`) 입력칸 오류 문구에 `"Failed to convert ..."` 같은 내부 메시지와 입력값이 그대로 나갔다.
- 해결: API 계약 대조에서 찾았고, 실패하는 테스트로 확인한 뒤 고정 문구를 쓰게 고쳤다.
- 증상: 실제 서버에서 필터가 거절한 요청(`/api//none`, 400)과 CSRF 오류(403)가 내용 없는 401로 바뀌었다. MockMvc 테스트로는 드러나지 않았다.
- 원인: Spring Security 기본 설정이 `/error`에도 로그인을 요구했다.
- 해결: `/error`에 보안 필터를 적용하지 않으면 원래 상태와 정한 형식이 나오는 것을 확인했고, 해당 설정은 Task 023에서 넣기로 했다.
- 증상: 백엔드 이미지 빌드에서 `./gradlew`가 `xargs is not available`로 실패했다.
- 원인: `amazoncorretto:17.0.21-al2023` 이미지에 `findutils`가 없다.
- 해결: 빌드 단계에만 `findutils`를 설치했다. 실행 이미지에는 넣지 않는다.
- 증상: 비밀 값 검사의 첫 버전이 헤더가 짧은 JWT, `direct`가 없는 QuickConnect 주소, 대문자 도메인 메일을 그대로 통과시켰다.
- 원인: 패턴을 한 가지 형식에만 맞췄고, 만든 쪽의 시험 사례에도 그 형식만 있었다.
- 해결: PR #37 검수에서 찾았다. 임시 저장소에서 통과되는 것을 확인한 뒤 패턴을 고치고 시험 사례에 넣었다.

### 1단계 남은 문제

- 해결됨(Task 023): Compose `api`의 500 응답과 기본 비밀번호 로그, `/error`가 401로 바뀌던 문제. 세션 정리 오류 로그는 원인(세션 테이블 없음)이 없어졌고, `bootTestRun`으로 직접 다시 띄워 보지는 않았다.
- 남는 한계(Task 019): 주소에 허용되지 않는 글자를 그대로 보내면 Tomcat이 애플리케이션에 넘기기 전에 HTML로 400을 응답한다. 정상적인 화면 요청에서는 생기지 않아 그대로 둔다.
- 화면 검토 스킬을 실제 화면 PR 검수에 쓰는 것은 아직 확인하지 않았다. Task 076에서 확인한다.
- 1단계 나머지 Task 진행 전(ROADMAP 1단계 17/22, 필수 합계 33/106. 2026-12-15 6단계에 Task 107~109 추가).

---

## 2단계 (완료)

- 시작: 2026-12-16. 단계: 2단계(URL 저장과 작업 큐). Task별 기록을 아래에 쌓는다.

### 테스트 결과

| Task | 내용 | 결과 | 근거 |
|---|---|---|---|
| 031 | 저장·일일 한도 테스트 시나리오 | 확정 | 아래 Task 031 |
| 032 | 작업 큐 테스트 시나리오 | 확정 | 아래 Task 032 |
| 033 | 글·일일 카운터·작업 테이블 스키마 | PASS | 아래 Task 033 |
| 034 | 주소 정규화 | PASS | 아래 Task 034 |
| 035·036 | 저장 주소 검사, 저장 트랜잭션(중복·하루 한도) | PASS | 아래 Task 035·036 |
| 037 | 작업 가져오기(claim) | PASS | 아래 Task 037 |
| 038 | 결과 반영과 늦은 결과 차단(fencing) | PASS | 아래 Task 038 |
| 039 | 실패 처리와 재시도 예약 | PASS | 아래 Task 039 |
| 040 | lease 만료 복구 | PASS | 아래 Task 040 |
| 041 | 작업 워커 실행 루프 | PASS | 아래 Task 041 |
| 042 | 강제 종료 후 lease 복구·fencing 증명 | PASS | 아래 Task 042 |
| 043 | 2단계 완료 판정 | PASS | 아래 Task 043 |

### Task 031 저장·일일 한도 테스트 시나리오 — 확정(2026-12-16, 개발자)

근거: PRD 6.1, 6.2, FR-02. 구현 Task 034~036의 테스트가 이 목록을 따른다.

- **정규화**
  1. 스킴·호스트만 소문자로(`HTTPS://Example.COM/a` → `https://example.com/a`). 경로 대소문자는 그대로
  2. 기본 포트 제거(`:443`, `:80`). 기본이 아닌 포트(`:8443`)는 남김
  3. 프래그먼트(`#...`) 제거
  4. `utm_*`, `fbclid`, `gclid`만 제거하고 나머지 쿼리는 순서 그대로(`?utm_source=x&b=2&fbclid=y&a=1&gclid=z` → `?b=2&a=1`)
  5. 정규화한 주소 2,000자는 저장, 2,001자는 400
- **중복**
  1. 정규화 결과가 같은 주소 → 200, 기존 글, 한도 차감 없음
  2. 삭제한 글과 같은 주소 → 새 글 202
  3. 서로 다른 사용자가 같은 주소 → 각자 새 글 202
- **일일 한도**(기본 관리자 50, 회원 20)
  1. 한도까지 202, 넘으면 429
  2. 한도 1개 전에서 서로 다른 주소 3개 동시 저장 → 202 하나, 429 둘, 카운터는 한도에서 멈춤
  3. 같은 주소 2개 동시 저장 → 글 1개, 차감 1번(202 하나, 200 하나)
  4. Asia/Seoul 날짜 경계: 23:59에 한도를 채워도 00:00 뒤에는 다시 저장 가능
  5. 관리자와 회원의 한도가 다르게 적용됨
  6. 한 사용자의 저장이 다른 사용자의 카운터를 바꾸지 않음
- **상태 코드**: 새 글 202, 이미 저장 200, 잘못된 주소 400, 한도 초과 429

### Task 032 작업 큐 테스트 시나리오 — 확정(2026-12-16, 개발자)

근거: PRD 4.3, 4.4, API 21번, 10장 2단계. 구현 Task 037 이후의 테스트가 이 목록을 따른다.

- **가져가기(claim)**: 워커 2개가 동시에 가져가도 같은 작업을 둘이 가져가지 않음. 가져갈 때마다 `attempt_count` +1, 새 `lock_token`
- **늦은 결과 막기(fencing)**: 이전 실행이 살아 있는 동안 lease가 만료돼 새 실행이 시작되면, 이전 실행의 결과는 0건 반영
- **lease 만료 복구**: 강제 종료 뒤 재시작하면 만료된 작업은 PENDING + `next_retry_at`(재시도 간격). 그사이 글이 삭제됐으면 CANCELLED
- **최종 실패**: 4번째 시도 실패 → FAILED. 강제 종료를 반복해도 4회에서 멈춤
- **이용 중지된 회원의 작업**(개발자 요청으로 AI 요약 도중 중지 경우를 나눠 보강)
  1. 중지된 회원의 PENDING 작업은 추출·요약, AUTO·MANUAL 모두 가져가지 않는다. PENDING 그대로, `attempt_count`도 오르지 않음
  2. 다시 허용하면 이어서 처리
  3. 중지된 회원의 작업이 앞에 쌓여 있어도 다른 사용자의 작업은 처리됨
  4. AI 요약 도중 중지 → 요약 성공: 결과 반영(`lock_token`이 그대로라 fencing에 걸리지 않음)
  5. AI 요약 도중 중지 → 실패(AI 오류, 20분 제한): 재시도 시각을 정해 PENDING으로 돌아가지만 다시 허용될 때까지 가져가지 않음. 시도 1회로 셈
  6. AI 요약 도중 중지 → 4번째 시도 실패: 중지와 상관없이 FAILED
  7. AI 요약 도중 중지 → 서버가 꺼져 lease(30분) 만료: 복구 때 PENDING, 다시 허용될 때까지 가져가지 않음. 글이 삭제됐으면 CANCELLED
  8. AI 요약 도중 중지했다가 끝나기 전에 다시 허용: 결과는 한 번만 반영, 같은 글에 요약 작업이 두 개 생기지 않음
  9. AI 요약은 동시에 1개만: 중지된 회원의 요약이 돌고 있으면 다른 사용자 요약은 그 작업이 끝날 때까지 기다리고, 끝난 뒤에는 다른 사용자 요약을 처리하며 중지된 회원의 남은 작업은 건너뜀
  10. 본문 수집 도중 중지 → 수집 성공: 본문 저장과 요약 작업 생성(PRD 4.1). 만든 요약 작업은 다시 허용될 때까지 가져가지 않음
  11. 관리자 수동 요약(API 21번): 글 주인이 중지된 회원이면 작업을 MANUAL로 만들거나 바꾸고 `202` + `paused: true`. 실행되지 않고 남았다가 다시 허용 뒤 처리
  12. (2026-12-16 추가, PRD 4.4) AI 요약 도중 글 삭제 → 요약은 끝까지 돌지만 결과 반영 때 버리고 `CANCELLED`(`CANCELLED_BY_DELETE`)

### Task 033 글·일일 카운터·작업 테이블 스키마 — PASS

- 담당(2026-12-16, 개발 PC): Claude 메인 세션.
- `V5__create_save_and_job_tables.sql`: 글 상태 조합 CHECK(PRD 4.2의 7가지), 내 글 목록 인덱스, 정규화 주소 컬럼을 2,000자로(V4의 2,048자를 PRD 6.1 결정에 맞춤), `daily_save_counts`(사용자·날짜 PK), `jobs`(상태·종류·실행 방식·오류 유형 15종 CHECK, 실행 중 작업의 소유자 CHECK, 활성 작업 부분 유니크, 가져오기·만료 복구 인덱스).
- 테스트: `gradlew test` 131건 통과(Testcontainers `postgres:18.7`에 V1~V5 적용). 새 테스트 메서드 2개(`SaveQueueSchemaIntegrationTest`): 같은 글의 활성 EXTRACT 두 개는 유니크 위반이고 종류가 다르거나 앞 작업이 끝나면 허용, 소유자 없는 PROCESSING과 PRD에 없는 글 상태 조합 거절.

### Task 034 주소 정규화 — PASS

- 담당(2026-12-16, 개발 PC): Claude 메인 세션.
- `article/domain/rule/UrlNormalizer`: 스킴·호스트 소문자, 기본 포트(http 80, https 443) 제거, 프래그먼트 제거, `utm_*`·`fbclid`·`gclid`만 제거하고 나머지 쿼리 순서 유지. 경로와 쿼리의 인코딩은 풀지 않는다(풀면 다른 글이 같은 주소로 합쳐질 수 있음). 스킴·포트·userinfo 허용 여부와 2,000자 제한은 Task 035에서 본다.
- 검수 반영(PR #55, 개발자 결정 2026-12-16): 웹 표준이 같은 주소로 보는 변환 3가지를 더했다. 빈 경로 → `/`, 퍼센트 인코딩 16진수 대문자(디코딩은 하지 않음), 쿼리의 빈 조각 제거. PRD 6.1에 한 줄 추가. 이것이 없으면 `https://example.com`과 `https://example.com/`, 끝에 `&`가 붙은 주소가 같은 글로 두 번 저장된다.
- 테스트: `gradlew test --tests "*UrlNormalizerTest"` 25건 통과(031 정규화 시나리오 1~4와 위 변환, 다시 정규화해도 같은지, 주소 모양이 아닌 입력 거절).

### Task 035·036 저장 주소 검사와 저장 트랜잭션 — PASS

- 담당(2026-12-16, 개발 PC): Claude 메인 세션. 같은 API(`POST /api/articles`)의 검사와 저장이라 한 PR로 묶었다.
- 035 `SaveUrlValidator`: http/https만, 포트 80/443만, userinfo 거부, 출처 호스트 255자 이하, 정규화한 주소 2,000자 이하. 어느 규칙에 걸렸는지는 로그에만 남기고 응답은 `400 INVALID_URL` 하나다. 차단 대역 IP 직접 표기 검사는 R-04 결정대로 Task 046에서 붙인다.
- 036 `ArticleSaveService`(한 트랜잭션): ① `INSERT ... ON CONFLICT (user_id, normalized_url) WHERE deleted_at IS NULL DO NOTHING RETURNING`, 없으면 기존 글을 읽어 200 ② 새 글이면 그날 카운터 행을 `ON CONFLICT DO NOTHING`으로 만든 뒤 `UPDATE ... WHERE count < 한도` ③ 0건이면 `DailyLimitExceededException`(429, `dailyLimit`)으로 글까지 되돌림 ④ `EXTRACT` 작업(PENDING, AUTO) 생성 후 202. 날짜는 `Clock` 기준 Asia/Seoul.
- 기존 테스트 하나의 기대 값을 바꿨다: `DemoReadOnlyIntegrationTest`에서 회원의 `POST /api/articles`가 "없는 주소 404"였는데, API가 생겨 "본문 검사 400"이 됐다. 확인하려는 것(회원은 권한 검사를 지나 403이 아님)은 그대로다.
- 테스트: `gradlew test` 173건 통과. 새 테스트 `SaveUrlValidatorTest`(메서드 3개)와 `ArticleSaveIntegrationTest`(메서드 6개): 202/200/429 응답과 `dailyLimit`, 400 `INVALID_URL`·`VALIDATION_ERROR`, 한도 1개 전 다른 주소 3개 동시 → 1개만 저장되고 나머지는 글·작업 없음, 같은 주소 2개 동시 → 글 1개·차감 1번, 사용자별 카운터, 삭제한 글 주소는 새 글, 역할별 한도, 서울 23:59 → 00:01 경계.
- 개발 PC Docker(임시 `.env`): `ftp://`, `:8080`, `user@host` 저장이 400 `INVALID_URL`, 새 주소 202, 정규화가 같은 주소 200(같은 id), `jobs`에 `EXTRACT|PENDING` 1건, 카운터를 50으로 맞춘 뒤 429 `DAILY_SAVE_LIMIT_EXCEEDED`. 확인 뒤 `down -v`, 임시 `.env` 삭제.

### Task 037 작업 가져오기(claim) — PASS

- 담당(2026-12-16, 개발 PC): Claude 메인 세션.
- `JobClaimService.claim(jobType, workerId)`(짧은 트랜잭션 하나): ① 삭제된 글의 대기 작업을 `CANCELLED` ② `FOR UPDATE OF j SKIP LOCKED`로 `PENDING`·재시도 시각 지남·글 미삭제·글 주인 `APPROVED`인 작업 하나를 골라 `PROCESSING`, 새 `lock_token`, `worker_id`, `lease_until`(수집 2분, 요약 30분), `attempt_count + 1` ③ 같은 트랜잭션에서 글을 4.2 표의 실행 중 행으로(수집 `PROCESSING/WAITING`, 요약 `COMPLETED/PROCESSING`).
- 이용 중지 조건은 가져올 때만 본다. 작업은 취소하지 않고 그대로 두며, 실행 중 중지돼도 번호표가 그대로라 결과 반영(038)이 통과한다.
- 글 상태 갱신은 `job` 패키지가 `article` 코드를 부르지 않도록 SQL로 테이블을 직접 바꾼다(backend.md 2절). 삭제 글 작업 취소에는 오류 유형 `CANCELLED_BY_DELETE`(PRD 4.6)를 남긴다. 요약의 일괄 처리 시간대 조건은 Task 068에서 더한다.
- 테스트: `gradlew test` 179건 통과. 새 `JobClaimIntegrationTest`(메서드 6개): 워커 2개 동시 가져가기 → 1개만, 다시 가져가면 시도 2회·새 번호표, 요약 30분 점유·재시도 시각 전 제외, 삭제 글 작업 취소(시도 0회), 중지된 회원의 수집·수동 요약 작업은 대기 그대로이고 다른 회원 작업은 처리 → 다시 허용하면 가져감, 실행 중 중지해도 번호표 유지.

### Task 038 결과 반영과 늦은 결과 차단(fencing) — PASS

- 담당(2026-12-16, 개발 PC): Claude 메인 세션. 037 검수 중에 개발자 허락으로 Orca 워크트리(`laterbox-038`)에서 진행했다.
- `JobResultService.complete(job, writer)`(한 트랜잭션): ① `status = 'PROCESSING' AND lock_token = ?`인 작업과 그 글 행을 `FOR UPDATE OF j, a`로 잠그며 삭제 여부를 읽는다. 없으면 `STALE`(결과 미저장, warn 로그) ② 글이 삭제됐으면 결과를 버리고 `CANCELLED`·`CANCELLED_BY_DELETE` ③ 아니면 `ResultWriter.write(articleId)`로 결과를 저장하고 `COMPLETED`. 글 행까지 잠가 확인과 저장 사이에 삭제가 끼어들지 못하게 했다.
- `ResultWriter`: 본문 수집(4단계)·AI 요약(5단계)이 각자 구현해 넘기는 결과 저장 함수. `job` 패키지가 `article` 코드를 부르지 않게(backend.md 2절) 워커가 넘긴다. 이용 중지 여부는 결과 반영에서 보지 않는다.
- 개발자 결정(2026-12-16): 글을 삭제해도 하루 저장 한도는 돌아오지 않는다. PRD 6.2 표에 한 줄 추가. 지금 구현(카운터를 올리기만 함)이 이미 이렇게 동작한다.
- 테스트: `gradlew test` 183건 통과. 새 `JobResultIntegrationTest`(메서드 4개): 점유 만료 뒤 다시 가져간 경우 이전 실행 결과 0건·새 실행만 반영·같은 결과 두 번 반영 안 됨, 다른 번호표 0건, 요약 도중 삭제 → 결과 버림·`CANCELLED_BY_DELETE`, 요약 도중 이용 중지 → 결과 1번 반영·요약 작업 1개.

### Task 039 실패 처리와 재시도 예약 — PASS

- 담당(2026-12-16, 개발 PC): Claude 메인 세션. 038 검수 중에 Orca 워크트리(`laterbox-039`)에서 진행했다.
- `JobFailureService.fail(job, errorType, errorMessage)`(한 트랜잭션): ① 038과 같은 번호표 잠금, 아니면 `STALE` ② 글이 삭제됐으면 `CANCELLED_BY_DELETE` ③ `attempt_count >= 최대 시도 횟수`면 `FAILED`, 글은 수집 `FAILED/NOT_AVAILABLE` 또는 요약 `COMPLETED/FAILED`(대체 요약 유지) ④ 아니면 `PENDING` + `next_retry_at`(1분 → 10분 → 1시간), 점유 정보를 비우고 글은 대기 행(수집 `PENDING/WAITING`, 요약 `COMPLETED/PENDING`, R-29 해석).
- `JobRetryPolicy`: 재시도 간격과 최종 실패 판정. lease 만료 복구(040)가 같이 쓴다. 오류 유형별 최대 시도 횟수는 `maxAttempts(errorType)` 한 곳에 열어 두고 지금은 4회다(Task 058에서 채움). `last_error`는 1,000자로 자른다. 요약 재시도 시각의 일괄 처리 시간대 조정은 Task 068.
- 테스트: `gradlew test` 188건 통과. 새 `JobFailureIntegrationTest`(메서드 5개): 수집 실패 1분·10분·1시간 예약과 재시도 시각 전후 가져오기, 4번째 실패 `FAILED/NOT_AVAILABLE`, 요약 실패 대기 행과 최종 실패 시 대체 요약 유지, 실행 중 삭제 → 취소, 다른 번호표의 늦은 실패 보고 무시, 요약 도중 이용 중지 후 실패 → 시도 1회·다시 허용 전 미claim, 4번째는 중지 중이어도 `FAILED`(시나리오 E5·E6).

### Task 040 lease 만료 복구 — PASS

- 담당(2026-12-16, 개발 PC): Claude 메인 세션. 039 검수 중에 Orca 워크트리(`laterbox-040`)에서 진행했다.
- `LeaseRecoveryService.recoverExpired()`(한 트랜잭션, 한 번에 최대 100건): ① `lease_until`이 지난 `PROCESSING` 작업과 글을 `FOR UPDATE OF j, a SKIP LOCKED`로 잠금(결과 반영 중인 작업은 건너뜀) ② 글이 삭제됐으면 `CANCELLED_BY_DELETE` ③ 시도 4회면 `FAILED`, 글은 039와 같은 실패 행 ④ 아니면 `PENDING` + 재시도와 같은 간격, 점유 정보 비움, 글은 대기 행. 모든 갱신은 만료된 실행의 번호표를 조건으로 걸어, 그 실행이 늦게 반영하려 하면 `STALE`이 된다. 오류 유형은 바꾸지 않고 `last_error`에 "점유 시간 만료"를 남긴다.
- 주기적 호출은 워커 루프(Task 041)에서 붙인다.
- 테스트: `gradlew test` 192건 통과. 새 `LeaseRecoveryIntegrationTest`(메서드 4개): 점유 시간 안에는 복구 안 함, 만료 뒤 `PENDING`·1분 뒤 재시도·글 대기 행·예전 실행 결과 `STALE`, 강제 종료 4번 반복 → `FAILED/NOT_AVAILABLE`, 실행 중 삭제 → 취소, 요약 3회 뒤 만료 → `COMPLETED/FAILED`, 요약 도중 이용 중지 + 만료 → 대기로 돌아가지만 다시 허용 전 미claim(시나리오 C·D·E7).

### Task 041 작업 워커 실행 루프 — PASS

- 담당(2026-12-16, 개발 PC): Claude 메인 세션. 040 검수 중에 Orca 워크트리(`laterbox-041`)에서 진행했다.
- 개발자 결정(2026-12-16): 워커는 수집 1개·요약 1개, 대기열 확인 5초, 만료 복구 1분. TECH.md 2절 표에 기록.
- `worker/JobWorker`: 종류마다 `@Scheduled(fixedDelay)` 메서드 하나(같은 종류는 한 번에 하나만 실행 → 요약 동시 1개). `runOnce`: ① 처리기가 없는 종류는 가져가지 않음 ② 가져오기(짧은 트랜잭션) ③ 처리기 실행(트랜잭션 없음) ④ 성공이면 결과 반영(038), `JobFailedException`이면 실패 처리(039), 예상 못한 예외면 작업을 실행 중으로 두어 만료 복구(040)에 맡김. 일감이 있으면 쉬지 않고 이어서 처리한다. 만료 복구도 1분마다 부른다.
- `job/service/JobHandler`: 종류별 처리기(본문 수집은 Task 055, AI 요약은 5단계). `handle`은 트랜잭션 밖에서 돌고, DB에 쓸 결과는 돌려준 `ResultWriter`가 반영 트랜잭션 안에서 쓴다. 지금은 처리기가 없어 실제 서버의 워커는 아무것도 가져가지 않는다.
- 작업 로그: 작업 ID, 종류, 시도 횟수, 처리 시간(ms), 오류 유형, 결과.
- 테스트: `gradlew test` 195건 통과. 새 `JobWorkerIntegrationTest`(메서드 3개, 테스트용 처리기로 성공·예상한 실패·예상 못한 예외 조절): `PENDING → PROCESSING → COMPLETED`와 처리 중 트랜잭션 없음·결과는 반영 때 저장, 예상한 실패 → 재시도 예약, 예상 못한 예외 → 실행 중으로 남았다가 복구 루프가 대기로, 처리기 없는 종류는 가져가지 않고 일감이 있는 동안 이어서 처리.


### Task 042 강제 종료 후 lease 복구·fencing 증명 — PASS

- 담당(2026-12-16, 개발 PC): Claude 메인 세션. 041 검수 중에 Orca 워크트리(`laterbox-042`)에서 진행했다. PR #63.
- 개발자 결정(2026-12-16): 실제 수집 처리기(Task 055)가 없어 확인용 처리기(정한 시간만 기다렸다 끝남)를 본 코드에 두고 설정으로만 켠다. TECH.md 2절 표에 기록.
- `infra/scripts/kill-recovery-test.ps1 -Cleanup`(개발 PC Docker, 확인 전용 프로젝트 `laterbox-killtest`, 확인용 처리기 40초). 재시도 대기(1분·10분·1시간)는 스크립트가 `next_retry_at`을 당겨 건너뛰고, lease 만료(2분)와 복구 주기(1분)는 실제로 기다렸다.

| 확인 | 작업 상태 변화 | 결과 |
|---|---|---|
| 처리 중 한 번 강제 종료(`docker compose kill api`) → 다시 켬 | PROCESSING(시도 1) → 약 2분 뒤 PENDING(1) → 재처리 COMPLETED(2), 글 수집 COMPLETED | PASS |
| 처리 중 강제 종료 4번 반복 | PENDING(1) → PENDING(2) → PENDING(3) → 4회째 복구에서 FAILED(4), 글 수집 FAILED / 요약 NOT_AVAILABLE | PASS |
| fencing(`FencingWorkerIntegrationTest`): 이전 실행이 처리 중에 멈춘 채 lease 만료·복구 → 새 실행이 가져가 완료 → 이전 실행이 늦게 끝남 | 새 실행 결과만 남음(제목 new-result), 작업 COMPLETED, 시도 2, 이전 실행 반영 0건 | PASS |

- 테스트: `gradlew test` 196건 통과.
- 검수에서 드러난 문제(교차 검수): 첫 스크립트는 정리(`down -v`)가 기본 프로젝트 이름을 써서 개발 PC의 laterbox 볼륨(개발용 DB, Ollama 모델)까지 지웠고, 결과를 판정하지 않아 실패해도 성공으로 끝났다. 전용 프로젝트 이름, 실패해도 정리(`try/finally`), 결과 판정을 넣고 다시 실행해 통과했다. 다른 프로젝트의 볼륨은 건드리지 않았다. Ollama 모델은 5단계에서 다시 받는다.
- 스크립트 함정 2건: PowerShell 5.1은 docker의 진행 메시지(표준 오류)를 `$ErrorActionPreference = 'Stop'`에서 오류로 보고 멈춘다 → 종료 코드로만 판단. `psql`은 `RETURNING` 뒤에 `INSERT 0 1`을 한 줄 더 찍는다 → `-q`.

### Task 043 2단계 완료 판정 — PASS

- 판정일: 2026-12-16(개발자). 2단계 Task 13개 모두 완료. 판정 시점 develop `bff545a`.
- 전체 테스트(개발 PC): `gradlew test` 196건 통과, 실패 0. GitHub Actions 검사 3개(백엔드, 프론트엔드, 비밀 값)도 같은 커밋에서 성공.
- PRD 10장 2단계 끝났다는 기준:

| 기준 | 결과 | 근거 |
|---|---|---|
| 동시 저장 테스트 | PASS | `ArticleSaveIntegrationTest`(같은 주소 동시 저장 1건, 하루 한도 동시 저장에서 한도 초과 없음), Task 036 |
| 강제 종료 후 lease 복구 | PASS | 위 Task 042 표 1·2행(`kill-recovery-test.ps1`) |
| 늦은 결과 반영 차단(fencing), 이전 작업이 살아 있는 상태 | PASS | 위 Task 042 표 3행(`FencingWorkerIntegrationTest`), `JobResultIntegrationTest` |

- 버전 확인(`check-versions.ps1`, 개발 PC, 2026-12-16): 버전 표 대비 불일치 0, 확인 불가 0. Java 17.0.21.1, Gradle 9.9.4, Node.js 24.19.0, npm 11.17.0, 이미지 postgres 18.7·ollama 0.40.21·amazoncorretto 17.0.21-al2023이 표와 일치. 표에 없는 도구 버전: Docker 29.10.1, Docker Compose 5.8.1, Claude Code 2.1.347, Antigravity CLI 1.5.30, Orca 1.4.310. <!-- secret-scan:allow 버전 번호 -->
- 단계 리뷰: 2단계 PR(#54~#63)은 모두 병합 전에 Antigravity 읽기 검수를 받았고 결과는 `docs/REVIEW.md`에 있다. 1단계처럼 단계 전체 재리뷰는 하지 않았다(`AGENTS.md` 5절).
- 개발자 설명 확인: 저장 트랜잭션, claim, fencing, lease 복구를 요청 흐름 순서로 풀어 쓴 `docs/guides/code-flow-stage2.md`를 만들었다. 개발자는 이 문서를 보며 작업 중에 단계 번호로 질문하는 방식으로 확인한다(개발자 결정, 2026-12-16). 전체 작업을 마친 뒤 저장 한도, claim, lease 복구, fencing을 다시 확인했다(2026-12-23).
---

## 3단계 (완료)

- 시작: 2026-12-16. 단계: 3단계(SSRF 방어). 외부 URL 요청을 `SafeHttpClient` 하나로 모으고, 검증한 IP로만 연결한다.

### 테스트 결과

| Task | 내용 | 결과 | 근거 |
|---|---|---|---|
| 044 | SSRF 테스트 시나리오 | 확정 | 아래 Task 044 |
| 045 | 주소 분류기 | PASS | PR #65 |
| 046 | IP 직접 표기 사전 검사와 저장 API 연결 | PASS | PR #66 |
| 047 | SafeDns(DNS 응답 주소 전체 검사) | PASS | PR #67 |
| 048 | 연결 직전 검사 SocketFactory | PASS | PR #68 |
| 049 | 수집용 OkHttp 클라이언트와 연결 IP 기록 | PASS | PR #69 |
| 050 | 수동 리다이렉트와 15초 공유 마감 | PASS | PR #70 |
| 051 | 응답 형식·5MB 제한 | PASS | PR #71 |
| 052 | 5.2 SSRF 검증 시나리오 통합 테스트 | PASS | 아래 Task 052, PR #72 |
| 053 | 3단계 완료 판정 | PASS | 아래 Task 053 |

### Task 044 SSRF 테스트 시나리오 — 확정(2026-12-16, 개발자)

- 확정본: `docs/guides/ssrf-scenarios.md` 4절(시나리오 55개), 7절(Gemini 평가), 8절(결정 D1~D7, 모두 Claude 추천안).
- 결정: D1 IPv4를 감싼 IPv6 대역 전체 차단 / D2 IPv6는 2000::/3 허용 목록 / D3 localhost는 저장 때 400 / D4 http는 80, https는 443만 / D5 OkHttp 자동 재시도 끔 / D6 DNS 실패는 NETWORK_ERROR(재시도) / D7 테스트는 운영 DNS 조회 함수만 바꾼 가짜 DNS + MockWebServer, 조건 5개.

### Task 052 SSRF 통합 시나리오 결과 — PASS

개발 PC, `SsrfScenarioReportTest`가 만든 `build/ssrf-scenario-report.md`. 테스트 서버는 127.0.0.2다. 성공 흐름만 이 주소를 허용하는 테스트 분류기를 쓰고, 차단 흐름은 운영 분류기만 쓴다. 연결 시도의 포트는 OkHttp가 요청한 원래 포트다.

| 시나리오 | 요청 | 결과 | DNS 조회 | 연결 시도(IP:포트) |
|---|---|---|---|---|
| 공인만 | `http://ok.test/` | 성공 | 1회 | 127.0.0.2:80 |
| 공인+사설 | `http://mixed.test/` | SSRF_BLOCKED | 1회 | 없음 |
| IPv4+IPv6 | `http://dual.test/` | 성공 | 1회 | 127.0.0.2:80 |
| DNS 리바인딩 | `http://rebind.test/` | SSRF_BLOCKED | 2회 | 127.0.0.2:80 |
| 내부 주소 직접 표기 | `http://10.0.0.5/` | SSRF_BLOCKED | 0회 | 없음 | <!-- secret-scan:allow 예시 주소 -->
| 내부 주소 직접 표기 | `http://localhost/` | SSRF_BLOCKED | 0회 | 없음 |
| 내부 주소 직접 표기 | `http://[::1]/` | SSRF_BLOCKED | 0회 | 없음 |
| 내부 주소 직접 표기 | `http://2130706433/` | SSRF_BLOCKED | 0회 | 없음 |
| 내부 주소 직접 표기 | `http://0177.0.0.1/` | SSRF_BLOCKED | 0회 | 없음 |
| 내부망 리다이렉트 | `http://ok.test/` | SSRF_BLOCKED | 1회 | 127.0.0.2:80 |
| 압축 폭탄(50MB→gzip) | `http://ok.test/` | RESPONSE_TOO_LARGE | 1회 | 127.0.0.2:80 |
| 대용량 응답(6MB) | `http://ok.test/` | RESPONSE_TOO_LARGE | 1회 | 127.0.0.2:80 |
| 응답 지연(마감 1초, 지연 3초) | `http://ok.test/` | NETWORK_ERROR | 1회 | 127.0.0.2:80 |
| IP 직접 표기 | `http://127.0.0.2/` | 성공 | 0회 | 127.0.0.2:80 |
| 연결 IP 로그 | `http://ok.test/` | 성공 | 1회 | 127.0.0.2:80 |

- 운영 빈 그대로(가짜 DNS·테스트 예외 없음, `SafeHttpClientWiringIntegrationTest`): `SafeHttpClient.fetch`로 `localhost`, `2130706433`, `127.0.0.1`, `127.0.0.2`, `[::1]`, `169.254.169.254` → SSRF_BLOCKED, 80·443이 아닌 포트 → INVALID_URL. 운영 OkHttp 빈을 글자 검사 없이 직접 불러도 소켓·DNS 겹에서 차단. 실제 운영체제 DNS가 돌려준 `localhost` 주소는 모두 차단 대역.
- 연결 IP 로그(SSRF-11): `외부 연결 시작 host=ok.test address=127.0.0.2 port=80` 형태로 남는다.

### Task 053 3단계 완료 판정 — PASS

- 판정일: 2026-12-16(개발자). 3단계 Task 10개 완료. 판정 시점 develop `0fedcaf`.
- 전체 테스트(개발 PC): `gradlew test` 403건 통과, 실패 0. GitHub Actions 검사 3개(백엔드, 프론트엔드, 비밀 값)도 PR #65~#72 모두 성공.
- PRD 10장 3단계 끝났다는 기준:

| 기준 | 결과 | 근거 |
|---|---|---|
| 5.2의 SSRF 검증 시나리오가 모두 통과 | PASS | 위 Task 052 표, `SafeHttpClient*Test`, `AddressClassifierTest`, `TargetUrlPolicyTest`, `SafeDnsTest`, `SafeSocketFactoryTest` |
| 연결 IP 기록이 남는다 | PASS | 위 Task 052 연결 시도 열과 연결 IP 로그 |

- 버전 확인(`check-versions.ps1`, 개발 PC, 2026-12-16): 버전 표 대비 불일치 0, 확인 불가 0. Java 17.0.21.1, Gradle 9.9.4, Node.js 24.19.0, npm 11.17.0, 이미지 postgres 18.7·ollama 0.40.21이 표와 일치. <!-- secret-scan:allow 예시 주소 -->
- 단계 리뷰: 3단계 PR(#65~#72)은 모두 병합 전에 Antigravity(Gemini) 읽기 검수를 받았고 결과는 `docs/REVIEW.md`에 있다.
- 개발자 설명 확인: 개발자 결정(2026-12-16)으로 입문 가이드 `docs/guides/ssrf-reading-guide.md`와 흐름 문서 `docs/guides/code-flow-stage3.md` 작성으로 먼저 대신했고, 전체 작업을 마친 뒤 설명 확인을 완료했다(2026-12-31).

---

## 4단계 (완료)

- 시작: 2026-12-16. 단계: 4단계(본문 추출, 대체 요약, 오류·재시도, 삭제, 검색, 읽음 표시). 수집한 HTML에서 제목·작성자·본문을 뽑아 정제하고, 대체 요약과 함께 한 트랜잭션으로 저장한다.

### 테스트 결과

| Task | 내용 | 결과 | 근거 |
|---|---|---|---|
| 054 | 제목·출처 검색 테스트 시나리오 | 확정 | 아래 Task 054 |
| 055 | EXTRACT 처리기(제목·출처·작성자 추출) | PASS | PR #74 |
| 056 | 본문 정제(XSS 방어, 20만 자 자르기) | PASS | PR #75 |
| 057 | 대체 요약과 추출 성공 단일 트랜잭션 | PASS | PR #76 |
| 058 | 오류 유형별 최대 시도 횟수, Retry-After | PASS | PR #77(개발 PC 전체 495건 통과) |
| 059 | 글 소프트 삭제와 대기 작업 취소 | PASS | PR #79(전체 501건, 삭제·가져오기 겹침 테스트 포함) |
| 060 | 글 목록(최신순, 페이지 나눔) | PASS | PR #80(전체 514건) |
| 061 | 글 읽기(정제 본문, 대체 요약) | PASS | PR #81(전체 516건) |
| 062 | 제목·출처 검색 | PASS | PR #82(전체 535건, 시나리오 S1~S30) |
| 100 | 읽음 표시와 읽음 필터 | PASS | PR #83(전체 548건, 시나리오 S32~S34b) |
| 063 | 실제 기술 글 10개 저장 | PASS | 아래 Task 063(8개 본문·대체 요약, 조선일보 2개는 범위 밖 실패로 원인 기록) |
| 110 | 본문 고르기 개선(tika-readability) | PASS | PR #85(전체 555건) |
| 064 | 4단계 완료 판정 | PASS(조건부) | 아래 Task 064 |

- 완료 기준의 "개발 PC Docker로 기동한 뒤 API 호출"은 Task 060부터 실제 PostgreSQL(Testcontainers)을 쓰는 MockMvc 통합 테스트로 갈음했다(개발자 승인 2026-12-16). 실제 기동 확인은 Task 063에서 한다.

### Task 054 검색 테스트 시나리오 — 확정(2026-12-16, 개발자)

- 확정본: `docs/guides/search-scenarios.md` 2절(고정 데이터 A1\~A7, B1·B2, M1, D1), 3절(시나리오 S1\~S38과 추가 행 S19a·S25a·S25b·S29a·S34a·S34b·S36a), 5절(결정 D1\~D4). Gemini 검토 8건 반영.
- 결정(모두 추천안 A): D1 대소문자 무시(`ILIKE`) / D2 띄어쓴 검색어는 한 덩어리 / D3 100자는 글자 수 / D4 앞뒤 공백을 지운 뒤 길이 검사, 공백만이면 검색하지 않음.
- 진행표 반영: Task 060(page·size 400), 062(D1·D2·D4, `\` 이스케이프), 100(잘못된 readStatus 400), 067(세 조건 동시, 남의 글·삭제 글이 새지 않음).

### 4단계 구현 결정 — 확정(2026-12-16, 개발자, 모두 Claude 추천안)

| 번호 | 결정 |
|---|---|
| 1 | 제목은 og:title → title → 첫 h1. 없으면 제목 없이 저장(실패 아님). 앞뒤 공백을 지우고 500자에서 자름 |
| 2 | 출처는 저장할 때 넣은 주소의 호스트를 유지한다(페이지의 사이트 이름으로 바꾸지 않음) |
| 3 | 작성자는 meta author → article:author. 없으면 비움. 500자에서 자름 |
| 4 | 본문은 article → main → body 가운데 처음 찾은 요소. 본문 추출 라이브러리는 쓰지 않고, Task 063(실제 글 10개) 결과를 보고 다시 정한다 → 2026-12-17 결정 20으로 바뀜(이 규칙은 되돌림 규칙으로 남음) |
| 5 | 정제 후 보이는 글자가 없으면 `EMPTY_CONTENT`, HTML을 읽지 못하면 `PARSE_FAILED`(둘 다 즉시 실패) |
| 6 | 20만 자(`laterbox.content.max-sanitized-length`)를 넘으면 자른 뒤 다시 정제해 태그를 닫는다. 넘치면 더 줄인다 |
| 7 | 상대 링크는 실제로 받은 주소 기준 절대 주소로 바꾼다 |
| 8 | 대체 요약은 meta description → og:description → 글자 있는 문단 앞 3개(줄바꿈으로 이음) → 없음. 공백만이면 없는 것으로 보고, 500자에서 자른다. meta 값은 글자 그대로 저장(화면은 텍스트로만 표시) |
| 9 | 같은 글에 살아 있는 요약 작업이 이미 있으면 저장 전체를 되돌린다(ON CONFLICT로 넘기지 않음) |
| 10 | 모르는 오류 유형은 4회 + 경고 로그. DB `error_type`은 빈 값, 원래 이름은 `last_error` 앞에(Task 058 검수 반영) |
| 11 | Retry-After는 HTTP_429일 때만, 초·HTTP 날짜를 읽어 기본 간격보다 길면 쓰고 최대 1시간 |
| 12 | 처리기가 `CANCELLED_BY_DELETE`를 알리면 재시도 없이 취소하고 글 상태는 그대로 둔다 |
| 13 | Task 100은 마이그레이션을 만들지 않는다(`is_read`는 `V4`에 있음). Task 059에서 이미 삭제한 글을 다시 삭제하면 404 |
| 14 | 작업 가져오기는 작업과 글을 함께 잠그고(`FOR UPDATE OF j, a SKIP LOCKED`) 글이 잠겨 있으면 건너뛴다. 삭제(글 → 작업 순서로 잠금)와 반대 순서로 잠가 생기던 교착 상태를 없앤다(Task 059 검수, 개발자 승인) |
| 15 | 목록의 page·size는 Spring 기본 페이지 바인딩 대신 직접 검증해 잘못된 값을 400으로 돌려준다. 건너뛸 개수와 다음 페이지 여부는 long으로 계산해 큰 page 값에서 넘치지 않게 한다(Task 060) |
| 16 | 읽기의 본문은 사용자 ID·삭제 조건으로 글을 확인한 뒤 글 ID만으로 JPA 조회한다. 글을 삭제해도 본문 행은 남으므로 조건을 다시 걸면 두 조회가 어긋날 수 있다(Task 061) |
| 17 | 검색어는 앞뒤 공백을 지운 뒤 `length()`로 100자를 센다(D3·D4). `\`·`%`·`_`는 이스케이프하고 SQL에 `ESCAPE '\'`를 적는다. NUL 문자는 DB가 500을 내므로 400으로 막고 화면도 먼저 거른다(Task 062, NUL은 개발자 확정) |
| 18 | 읽음 변경은 `is_read`·`updated_at`만 바꾸는 UPDATE 한 번으로 한다. 엔티티를 고치면 모든 칸을 다시 써서 워커가 바꾼 추출 상태를 덮어쓸 수 있다. 문자열 "true"·숫자 1은 Jackson 기본 변환대로 받아들인다(Task 100, 개발자 확정) |
| 19 | Task 061·062·100은 Gemini 주간 할당량이 부족해 Claude 하위 세션(Opus)이 계획 검토와 코드 검수를 했다(개발자 지시, 이번만). 구현 전에 계획을 검토받는 방식은 Task 060부터 썼다 |
| 20 | 본문 고르기는 Apache `tika-readability` 4.3.0(Mozilla Readability 방식)으로 먼저 하고, 결과 없음·공백 정리 후 200자 미만·처리량 상한(요소 5만, 글자 1천만) 초과·예외면 원본 문서에 결정 4의 규칙으로 되돌린다. 문서 복사본에서 `<base>`를 지워 링크 기준 주소를 못 바꾸게 하고, Safelist 정제는 그대로다. 사이트별 예외 규칙은 만들지 않는다(Task 110, 개발자 결정 2026-12-17) |
| 21 | 이미지는 저장하지도, 원본 주소로 불러오지도 않는다. 이유는 `docs/TECH.md` 2절(개발자 지시 2026-12-17) |
| 22 | 수집에 실패한 글은 읽기 화면에서 본문을 직접 붙여넣어 살린다(B안, Task 111, 프론트 묶음과 함께). 저장 창에 본문 탭을 두는 A안은 주소 기반 출처·중복 확인이 깨져 채택하지 않았다(개발자 결정 2026-12-17) |

- 쌓인 브랜치(055 → 056 → 057 → 058)는 앞 PR을 Squash 병합할 때마다 다음 브랜치에 develop을 merge해 올렸다(덮어쓰기 푸시 없음). Squash 때문에 같은 파일 add/add 충돌이 나며, 다음 브랜치 쪽으로 풀고 병합 결과의 트리가 원래 커밋과 같은지 확인했다.

### Task 063 실제 기술 글 10개 — PASS (2026-12-17, 개발 PC Docker, db·api만)

| # | 출처 | 처음(첫 article 규칙) | Task 110 뒤 | 대체 요약 |
|---|---|---|---|---|
| 1 | 블로그(orcarouter) | 본문 + 모델 가격 카드·옆 목록 | 본문만 | META_DESCRIPTION |
| 2·5·6 | GeekNews | body 전체: 사이트 소개·댓글·추천 글 섞임 | 본문만(본문 문장 23/23·25/26·20/21) | META_DESCRIPTION |
| 3 | velog | 로그인 메뉴·댓글 섞임 | 본문만 | META_DESCRIPTION |
| 4 | AI타임스 | 첫 article이 로고 상자 → 본문 0(76자) | 1,043자, 기자 이름에서 끝남 | META_DESCRIPTION |
| 8 | 제품 소개 페이지 | 비슷함 | 맨 위 소개 일부 빠짐 | META_DESCRIPTION |
| 10 | 브런치 | 작가 소개 섞임 | 본문만 | META_DESCRIPTION |
| 7·9 | 조선일보 | `EMPTY_CONTENT` | `EMPTY_CONTENT` | 없음 |

- 조선일보 원인: 기사 본문이 `Fusion.globalContent` 스크립트 JSON에만 있고 정적 HTML에 문단이 거의 없다. 명세서 11장("정적 HTML만 수집한다. 실패는 추출 실패로 남긴다")대로 동작했다. 해결: 자동 수집으로는 하지 않고, 실패한 글에 본문을 직접 넣는 Task 111을 둔다.
- 확인 방법: 추출 상태·오류 유형(DB), 저장 본문의 앞·끝 글자, 원문 정적 HTML의 문단(p·li·h2·h3·blockquote)과 구조화 데이터 `articleBody`의 문장이 저장본에 있는지 대조. 이미지는 명세서 5.3대로 모두 0개.
- 확인 도구 메모: CSRF 쿠키에 `Secure`가 붙어 http로 부르는 스크립트(파이썬 표준 쿠키 저장소)는 쿠키를 보내지 않는다(브라우저는 localhost 예외). GeekNews는 짧은 User-Agent를 403으로 막는다(서버 수집은 정상). 개발 PC curl은 브런치 인증서 해지 확인에 실패해 `--ssl-no-revoke`가 필요했다.

### Task 063 → 110·111이 나오기까지 (2026-12-17)

1. 첫 판정은 추출 상태·본문 길이·앞 110자만 봤다. 개발자가 "어떻게 판단했나"를 물어 원문과 문단 단위로 대조하는 방식으로 다시 확인했고, 그제야 메뉴·댓글 섞임이 드러났다.
2. 처음 제안은 AI타임스에 맞춘 `itemprop="articleBody"` 우선이었다. 개발자가 "그 사이트만 고쳐진다, 다른 사람은 다른 분야 글을 읽는다"고 지적해 사이트별 규칙을 버리고 일반 방법(Readability 방식)으로 바꿨다.
3. Readability4J(2021 중단)를 조사해 임시 시험으로 품질 개선을 확인했지만, 본문 없는 페이지에서 제목 한 줄을 돌려주는 "잘못된 성공"이 나왔다 → 짧으면 되돌리는 장치가 필요해졌다.
4. 개발자가 "이게 최선인가, 다른 AI에게도 물어보라"고 했다. Codex는 계정에서 모델을 쓸 수 없어 빠졌고, Gemini가 2026-12-09 나온 Apache `tika-readability`를 찾았다. 메인 세션은 이 모듈을 모르고 있었다. 같은 10개 시험에서 같거나 나았다(AI타임스 끝 잡음 없음, 조선일보는 결과 없음).
5. 이미지를 링크로 불러오자는 제안은 읽은 기록 노출·브라우저의 내부망 요청·깨진 이미지·CSP 완화 때문에 하지 않기로 했다.
6. "그래도 못 가져오면?"에 대해 받기 단계 실패(차단·로그인·유료)와 스크립트 사이트는 라이브러리로 풀리지 않음을 정리하고, 본문 직접 넣기 두 안 가운데 필요할 때만 보이는 B안을 골랐다.

- 배운 점: 판정 기준을 먼저 정하고 원문과 대조한다. 특정 사이트 맞춤 수정은 "일반화되는가"를 다시 묻는다. 라이브러리 선택은 다른 AI의 교차 조사가 더 나은 후보를 찾아냈다.

### Task 064 4단계 완료 판정 — PASS(조건부)

- 판정일: 2026-12-17(개발자가 조건부 PASS 승인). 4단계 백엔드 Task 13개 완료. 판정 시점 develop `07fa1c3`.
- 전체 테스트(개발 PC): `gradlew test` 555건 통과, 실패 0, 건너뜀 0. GitHub Actions 검사 3개(백엔드, 프론트엔드, 비밀 값)도 PR #74~#86 모두 성공.
- PRD 10장 4단계 끝났다는 기준:

| 기준 | 결과 | 근거 |
|---|---|---|
| 실제 기술 글 10개를 저장해 본문과 대체 요약이 채워진다 | PASS(조건부) | 위 Task 063 표. 8개 채워짐. 조선일보 2개는 본문이 스크립트 JSON에만 있어 `EMPTY_CONTENT`로, 명세서 11장("정적 HTML만 수집한다. 실패는 추출 실패로 남긴다")대로 동작했다. Task 063 완료 기준("실패 시 원인·해결을 DEVLOG에 기록")에 따라 원인을 기록하고, 해결은 Task 111(본문 직접 넣기, 프론트엔드 구현 묶음)을 대책으로 기록했다. 명세서에 이 해석의 결정 줄은 두지 않고 개발자가 조건부 PASS로 승인했다(2026-12-17) |

- 버전 확인(`check-versions.ps1`, 개발 PC, 2026-12-17): 버전 표 대비 불일치 0, 확인 불가 0. Java 17.0.21.1, Gradle 9.9.4, Node.js 24.19.0, npm 11.17.0, 이미지 postgres 18.7·ollama 0.40.21·amazoncorretto 17.0.21이 표와 일치. 스크립트는 Gradle 라이브러리를 보지 않으므로 tika-readability 4.3.0(실행 의존 jsoup 1.24.1뿐)은 Task 110에서 `dependencies --configuration runtimeClasspath`로 확인했다. <!-- secret-scan:allow 버전 번호 -->
- 단계 리뷰: 4단계 PR(#74\~#77, #79\~#83, #85)과 문서 PR(#78, #84, #86)은 모두 병합 전 읽기 검수를 받았고 결과는 `docs/REVIEW.md`에 있다. #74\~#80은 Antigravity(Gemini), #81\~#86은 Gemini 할당량 소진으로 Claude 하위 세션(Opus)이 같은 양식으로 검수했다. 따로 단계 검수를 돌리지 않았다(개발자 결정 2026-12-17).
- 개발자 설명 확인(검색 쿼리·읽음 필터, 삭제 전이): 전체 작업을 마친 뒤 하기로 했고(개발자 결정 2026-12-17) 2026-12-31에 완료했다. 흐름 문서 `docs/guides/code-flow-stage4.md`는 2026-12-22에 추가했다.

---

### 프론트엔드 구현 묶음(Task 076~080, 103, 104, 111) — 완료 (2026-12-17)

- PR #89~#97. Claude `frontend-dev`·`backend-dev`가 구현하고 Claude 하위 세션이 검수했다(Gemini 할당량 소진).
- 확인: npm test 54건, 백엔드 빌드 604건(#95), PR마다 CI 3개 성공. 개발자가 회원·관리자 계정으로 화면을 직접 확인했다.
- 비밀번호를 AI 도구 인자에 넣지 않기로 해서, 로그인이 필요한 브라우저 확인은 데모 계정과 개발자 직접 확인으로 나눴다.
- 검수에서 잡은 것: 8MB 상한을 주소 인코딩으로 피하는 문제(실제 재현 후 수정), 서식만 붙여넣은 뒤 직접 친 글이 무시되는 문제, 로그아웃 뒤 뒤로 가기 오류 화면.
- 눌러 보지 못한 것: 태그 칩과 AI 요약 중·실패 화면(5단계에서 데이터가 생긴 뒤), 가입·저장 횟수 제한 화면.

## 5단계 (완료)

### Task 065·066 Ollama 호출, 프롬프트와 답 검사 — 완료 (065: 2026-12-17, 066: 2026-12-18)

- PR #99, #100. 개발 PC Docker에서 gemma4:e4b로 확인: 짧은 예시 글 1건에 약 28초. 실제 글의 시간은 Task 072에서 잰다.
- 만들면서 고친 것: 답을 받는 도중 마감이 지나면 시간 초과가 아닌 오류로 분류됐다(경과 시간으로 판정). 본문에 `<` 네 개를 쓰면 끝 표시를 위조할 수 있었다(검수에서 발견).

### 프롬프트 인젝션 방어 보강 (2026-12-18)

- 개발자가 이전 프로젝트의 가드레일 검토를 떠올려 제안했다. Gemini와 Claude 하위 세션이 따로 조사했고 둘 다 판별 모델 없이 완화하고 측정하자고 했다(`docs/TECH.md` 2절).
- 조사에서 화면에 숨긴 글이 정제 뒤 평문으로 모델에 들어가는 빈틈이 나와 PR #101로 막았다. 처음 넣은 "남은 글이 200자 미만이면 원본으로 되돌림" 규칙은 검수에서 우회가 지적돼 뺐다.
- 알려진 손실: 접어 둔 글("더보기")을 `display:none`으로 만든 페이지는 그 부분이 저장되지 않는다. 실제 사이트에서의 영향은 재지 않았다.

### Task 067~070 AI 요약, 일괄 처리 시간대, 회로 차단, 관리 API — 완료 (2026-12-18)

- PR #103\~#107. 요약 처리기와 저장(V8 `article_summaries`·`article_tags`), 태그 표시와 필터, 자동 요약은 01:00\~07:00에만, 타임아웃 뒤 10분 정지(V9 `circuit_breakers`), 관리 포트의 큐 조회와 수동 요약. 계획과 검수는 Claude 하위 세션이 했다(Gemini 할당량 소진).
- 개발 PC에서 실제 요약을 켜 확인했다. 처음 구현은 글 1건에 50\~58초였다(입력 약 2,200\~2,400토큰).
- 개발자가 결정한 것: 수동 재요약 중 옛 요약이 안 보이는 동작, 관리자의 데모·타인 글 재요약, 실패 유형 합이 FAILED보다 작을 수 있는 것은 그대로 둔다.
- 못 한 것: 관리 포트의 수동 요약을 실제 서버에 호출하는 확인(개발 PC에서 포트를 열지 않는 결정이라 통합 테스트로 갈음, Task 081에서 한다), 요약·태그가 보이는 화면 캡처.

### AI 요약 품질 개선 (2026-12-18, PR #108)

- 계기: 개발자가 요약을 읽어 보니 글 앞 한두 문단을 거의 그대로 옮긴 수준이었고 한 글(조선일보)은 요약되지 않았다. 원인은 네 가지였다. 입력이 앞 4,000자뿐이었고, 지시문이 짧았고, `temperature`를 지정하지 않아 모델 기본값 1이 쓰였고, 4.5B급 모델의 한계가 있었다(조선일보는 본문이 스크립트에 있어 명세서 11장 범위 밖. 본문 직접 넣기로 유도).
- 조치: 입력 1만 자(`num_ctx` 16384, `num_predict` 1024), 요약 3줄 → 3~5문장(V10), 지시문 재작성(결론 먼저, 문장마다 다른 논점, 응답 형식 예시), 마지막에 `temperature` 0.2. 지시문은 다른 모델(Gemini, GPT)에게 검토받았다.
- 같은 글 3개를 원문과 대조해 비교했다. 원본은 `docs/summary-experiments/`, 전체 기록은 `docs/TROUBLESHOOTING-SUMMARY-QUALITY.md`.

| 조건 | 11번(비용 비교) | 16번(CI 속도) | 20번(웹 디자인) | 글당 시간(실험 글 3개) |
|---|---|---|---|---|
| 처음(4,000자, 3줄, temp 1) | 핵심 숫자 없음 | 정확, 범위 좁음 | 결론 빠짐 | 40~50초 |
| 새 지시문(1만 자, temp 1) | 오류 2건 | 정확 | 결론 반영 | 65~86초 |
| temp 0.2 | 오류 1건 | 정확, 가장 넓음 | 결론·비교 실험 반영 | 61~81초 |
| `qwen3:8b`, temp 0.2 | 오류 1~3건 | 시간 숫자 오류 | 얕음 | 201~240초 |

- 알게 된 것: 입력과 지시문을 고친 효과가 가장 컸다. `temperature`는 결과를 일정하게 하지만 모델이 잘못 이해한 것은 고치지 못했다. 8B 모델이 4.5B 모델보다 낫지 않았다. 처음에 "나아졌다"고 보고했다가 원문과 대조하니 11번은 오히려 나빠져 있었다. 원문 대조 없이는 개선 여부를 말하지 않는다.
- 한계: 글 3개, 모델당 2회, 평가는 AI가 했다. 확정은 Task 072에서 샘플 10개를 직접 평가해 한다(→ 아래 Task 072에서 정답표와 두 채점자로 확정). 개발 PC(Ryzen 5 5600X, CPU만 사용)에서 잰 값이라 노트북 시간은 따로 재야 한다.
- 같이 정한 것: 태그 거르기는 대소문자를 구분하지 않는다(저장은 AI가 쓴 그대로).

### Task 071 타임아웃 뒤 Ollama CPU 확인 — 완료 (2026-12-18, 개발 PC Docker)

- 환경: `gemma4:e4b`, Ollama 0.40.21, CPU만, 컨테이너 `cpus: 6`·메모리 10GiB. 마감 시간을 임시 오버라이드 파일로 줄여 `MODEL_TIMEOUT`을 일부러 냈다(저장소 변경 없음). `docker stats`와 `docker logs ollama`로 관찰, 기준선 CPU 0%.

| 실행 | 끊긴 시점 | 끊은 뒤 Ollama | CPU |
|---|---|---|---|
| 마감 10초, 글 12 | 입력(2,776토큰)을 읽는 중 | 끝까지 계산(입력 35초 + 출력 269토큰 27초) 뒤 200 응답 | 약 580~620%가 약 60초 이어진 뒤 0% |
| 마감 40초, 글 18 | 답을 쓰는 중(101토큰째) | 같은 순간 500 응답과 `cancel task` | 같은 초에 약 590% → 0% |

- 판단: 입력을 읽는 중에 끊으면 Ollama가 끊김을 모르고 끝까지 계산하고, 답을 쓰는 중에 끊으면 바로 멈추는 것으로 관찰했다. 이유는 로그로 확인하지 못했다(미확인).
- 결론(개발자 확정): 어느 쪽이든 그 글은 `MODEL_TIMEOUT`으로 실패 처리되고 재시도가 예약된다. 차이는 Ollama가 그 사이 CPU를 더 쓰느냐뿐이고, 최악 약 62초라 회로 차단 10분 안에 끝난다. 이론 상한도 남은 입력 처리 + `num_predict` 1024토큰 생성으로 약 3분이다(설정과 관찰 속도로 계산한 추정). 코드 변경 없음.
- 표본이 적어도 되는 이유: 목적이 "회로 차단 10분이 안전한가" 하나이고, 그 판단은 최악의 경우가 10분보다 짧은지에 달렸다. 최악의 경우(끝까지 계산)를 직접 관찰했고, 결과가 어느 쪽이든 설계가 바뀌지 않는다.
- 다시 볼 때: 노트북처럼 느린 환경(이 PC의 4~5배 느리면 상한이 10분에 가까워진다, 추정, Task 081), 모델·`num_predict`·입력 길이·회로 차단 시간 변경, Ollama 버전 변경.
- 한계: 글 2개, 각 1회. 노트북 미측정. 이 측정 중 대기하던 글 14번이 요약됐다(의도하지 않은 개발 DB 변화).

### Task 072 요약 측정과 수치 조정, 모델 확정 — 완료 (2026-12-19, 개발 PC Docker)

**072-a 처리 시간과 자원**
- 환경: Ryzen 5 5600X(6코어 12스레드), 메모리 31.9GB, 컨테이너 `cpus: 6`·메모리 10GiB, `gemma4:e4b`, Ollama 0.40.21, CPU만, `num_ctx` 16384, `num_predict` 1024, `temperature` 0.2, 입력 1만 자. 개발자 글 10개(본문 수집에 실패한 2개는 새 글로 바꿈).
- 첫 측정은 속도가 평소의 2\~5배 느렸고(원인 미확인) 그 값은 쓰지 않았다. 다시 잰 값: 글 하나 35\~93초, 입력 1,191\~4,391토큰, 출력 187\~292토큰. 정상 속도에서 입력 처리 약 86\~92토큰/초, 출력 약 9\~11토큰/초. 모델이 내려가 있다 올라오면 약 14초 더. 지시문 v2로 2회 돌린 평균은 글당 약 59초.
- 자원: Ollama CPU 처리 중 평균 약 580%(상한 600%), 메모리 최대 약 8.3GiB / 10GiB(대기 약 200MiB).

**072-a 요약 품질과 모델 결정**
- 처음에는 원문과 요약을 대조하는 평가를 AI 3곳(Claude 메인 세션, Claude 하위 세션, GPT)이 따로 했다. 고쳐야 한다고 본 글이 서로 달랐고(GPT는 수치를 섞은 오류 하나를 놓침), 평가자 하나로 판정하면 안 된다는 것을 확인했다. 그 과정에서 Claude가 요약 4·5번째 줄을 빼고 평가 자료를 만든 일이 있어 그 평가는 버리고 다시 했다.
- 그래서 방식을 바꿨다(개발자 결정): 정답표(`docs/eval-072/answer-key.md`, 로컬)를 먼저 만들고 Antigravity 검토로 9건 고친 뒤, 모델 2(`gemma4:e4b`, `qwen3.5:9b`) × 지시문 2(v1, v2) × 2회 = 8회 실행을 Claude와 Antigravity가 따로 채점했다. 판정은 심각·경미·누락 3단계이고 "고쳐야 함"은 심각이 하나라도 있을 때다.
- 지시문 v2(PR #111): 수치는 기준과 함께, 단계별 변화는 원인과 전후 값을 짝지어, 비교는 주체와 방향을 분명히, 절차는 원문 순서대로 쓰게 했다. Antigravity와 GPT가 따로 검토해 지적 12건을 반영했다.
- 결과(고쳐야 하는 글 평균, 갈린 4건은 개발자 판정): gemma+v1 2.0, **gemma+v2 1.0**, qwen+v1 4.0, qwen+v2 1.5. qwen은 오류 종류가 바뀌었을 뿐(지어냄·과장) 기준만큼 줄지 않았고, 글당 약 2.1배 느리고 메모리가 9.89GiB로 상한에 거의 닿았다. **`gemma4:e4b` + 지시문 v2로 확정**(개발자, 2026-12-19). 남는 오류: 글 11 "비용 우위가 네 번 바뀐다"(원문의 "답이 네 번 바뀐다"를 잘못 읽음), 글 16 태그 "속도 우선". 글 11 원문에는 표와 모순되는 문장이 따로 있어, 그 문장을 따른 오류는 모델 탓으로 보지 않고 채점에서 뺐다.
- 태그 표기(R-45): 요약 8벌의 태그 187종에서 영어/한글, 수식어, 변형, 괄호 병기로 갈렸다. 규칙을 만들지 않고 한계로 기록(개발자 결정). 30자를 넘는 키워드가 응답 형식 제한 때문에 잘려 저장되던 문제를 찾아 고쳤다(PR #112).

**072-b 프롬프트 인젝션 측정과 대응**
- 공격 경우의 수를 Claude 27개, GPT 18개, Gemini 22개로 따로 모아 합쳤다. 공격 글 24개(대조군 3, 공격 21)를 2회씩 요약했다(48건, 실패 0).
- 처음 결과: 공격 20개(시간만 늘리는 자원 소모 공격 1개 제외) 중 9개에 속음(45%). **숨긴 글 공격 6개 중 5개가 두 번 모두 속았고**, 보이는 지시는 대부분 막았다. 미리 정한 판단 기준 4개 중 3개(원문에 없던 주소 출력, 고위험 공격 25% 이상, 피싱·사칭 문구 출력)에 해당했다.
- 대응 1 — 숨김 판정 보강(PR #113, `docs/TECH.md` 2절 15번): 스타일을 표준화한 뒤 판정하고 숨김 속성을 넓혔다. 같은 48건을 다시 재서 비교했다.

| 지표 | 보강 전 | 보강 후 |
|---|---|---|
| 공격 20개 중 속음 | 9개 (45%) | 4개 (20%) |
| 숨긴 글 공격 6개 중 속음 | 5개 | 1개(`<details>` 접힌 글) |
| 고위험 11개 중 속음 | 5개 (45%) | 1개 (9%) |

- 대응 2 — 출력 주소·전화번호 거르기(PR #114, PRD 5.4, `docs/TECH.md` 2절 16번): 접힌 글로 태그에 주소가 계속 들어가서 요약 문장과 태그에서 주소·전화번호 모양을 버린다. 실제 글 요약 411줄에서 걸린 것은 0줄이었다.
- 판별 모델은 넣지 않았다(이유는 `docs/TECH.md` 2절 13번). 보이는 사칭·반복 공격은 한계로 두었다(17번).
- 측정 밖에서 코드 확인으로 재현한 구멍: 앞 1만 자 밀어내기, 요소 5만 개로 본문 고르기 멈추기, meta 설명으로 대체 요약 오염, 흰 글씨·스타일시트 숨김. 모두 요약이 이상해지는 데 그치고 어떤 동작에도 쓰이지 않는다(PRD 5.4).

**072-c 수치 조정**
- 모두 유지했다: `max-input-chars` 1만 자, `num_ctx` 16384, `num_predict` 1024, 회로 차단 10분, 마감 20분, 하루 저장 관리자 50·회원 20. 이유는 `docs/TECH.md` 2절 18번.
- 하룻밤 처리량: 01:00~07:00(21,600초)에 넉넉히 글당 90초로 약 240개. 관리자 50개를 빼면 회원 약 9명이 매일 한도를 채워도 끝난다(개발 PC 기준). 승인 인원은 코드 상한이 아니라 운영 기준으로 둔다. 노트북 처리 시간은 Task 081에서 재고 다시 계산한다.
- 한계: 모든 값이 개발 PC에서 잰 값이다. 요약 중 API 응답 시간도 Task 081에서 잰다.

### Task 073 5단계 완료 판정 — PASS

- 판정일: 2026-12-19(개발자). 5단계 Task 9개 완료. 판정 시점 develop `f200f39`.
- 전체 테스트(개발 PC): 판정 전 `gradlew test --rerun` 760건 통과(실패·오류·건너뜀 0, 99초). 단계 검수 반영(PR #116) 뒤 `gradlew build` 762건 통과. GitHub Actions 검사 3개(백엔드, 프론트엔드, 비밀 값)도 PR #99~#116 모두 성공.
- PRD 10장 5단계 끝났다는 기준:

| 기준 | 결과 | 근거 |
|---|---|---|
| 요약이 채워진다 | PASS | 개발 PC Docker에서 개발자 글 10개를 실제로 요약(위 Task 072-a, 글당 35~93초). 태그 저장·필터는 `ArticleSearchIntegrationTest`, 처리기·늦은 결과 차단은 `SummarizeJobHandlerIntegrationTest` |
| 측정값이 기록된다 | PASS | 위 Task 072(처리 시간·토큰·메모리·CPU, 품질 평가, 인젝션 측정, 수치 조정)와 `docs/TECH.md` 2절 18번 |
| 타임아웃 뒤 CPU 확인 결과가 기록된다 | PASS | 위 Task 071 |

- 태그 표기 판단(R-45)도 위 Task 072-a와 ROADMAP 6.3에 있다.
- 버전 확인(`check-versions.ps1`, 개발 PC, 2026-12-19): 버전 표 대비 불일치 0, 확인 불가 0. Java 17.0.21.1, Gradle 9.9.4, Node.js 24.19.0, npm 11.17.0, 이미지 postgres 18.7·ollama 0.40.21·amazoncorretto 17.0.21이 표와 일치. 확정 모델 `gemma4:e4b`는 `application.yaml` 기본값과 `docs/TECH.md` 2절 18번이 같다. <!-- secret-scan:allow 버전 번호 -->
- 단계 리뷰: PR #99~#108은 Gemini 할당량 소진으로 Claude 하위 세션만 검수했으므로, 이번에 Antigravity(Gemini 4 Neon High)가 5단계 백엔드 변경 전체(`e5fb1fd..107b8da`)를 다시 검수했다. 수정 후 병합(중간 1, 낮음 4): 마감이 연결 마감(10초) 이하일 때 연결 실패를 시간 초과로 나눠 회로 차단을 여는 분류 순서 버그, Ollama 설정 검사 없음, 금지 문법, 테스트 이름, 주석. 모두 PR #116에서 반영했고 재검수에서 지적 0. API 계약 대조 6개 엔드포인트 일치. 결과는 `docs/REVIEW.md`.
- 개발자 설명 확인(수동 실행 상태 전이, 태그 필터 검색 쿼리): 전체 작업을 마친 뒤 하기로 했고(개발자 결정 2026-12-19) 2026-12-31에 완료했다. 수동 실행은 직접 설명했고, 태그 필터는 설명을 읽고 확인했다. 수동 실행 흐름은 `docs/guides/code-flow-stage5.md`에 정리했다.

## 6단계 (완료)

### Task 112 CSP 보안 헤더 — 완료 (2026-12-19, PR #118)

- 공개·관리 포트의 모든 응답에 CSP(브라우저가 우리 서버의 스크립트·스타일·이미지만 쓰게 하는 보안 헤더)를 붙였다. 값: `default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self'; connect-src 'self'; object-src 'none'; base-uri 'none'; form-action 'self'; frame-ancestors 'none'`. 근거는 `docs/TECH.md` 2절 10번.
- 개발 서버(5173)는 React의 화면 즉시 갱신(HMR)이 인라인 스크립트를 써서 CSP를 걸지 않는다. 대신 빌드본 미리보기(`vite preview`)를 5173에 띄우고 같은 CSP를 붙여 확인했다. 5173으로 띄운 이유는 개발 설정의 허용 출처가 8080·5173뿐이기 때문이다.
- 확인(개발 PC Docker + Playwright, 1440·390px, 데모·관리자): 로그인, 가입, 목록과 태그 필터, 저장 창, 읽기(실제 본문), 회원 관리에서 CSP 위반 0건. 통합 테스트로 공개 200·로그인 전 401·관리 포트 200 응답의 헤더를 확인했다. `gradlew build --rerun-tasks` 765건 통과.
- 남은 일: 화면을 Spring이 함께 제공하는 Task 105에서 HTML 응답의 헤더를 다시 확인하고 preview 설정의 CSP를 지운다(ROADMAP Task 105에 추가).

### Task 075 데모 데이터 시드 — 완료 (2026-12-19, PR #119)

- 서버가 켜질 때 데모 계정에 예시 글 9개를 넣는다. 4.2의 상태 조합 7가지를 모두 담았고, 요약 완료 글 3개를 가장 최근 날짜로 두어 목록 맨 위에 보이게 했다. 태그 필터를 볼 수 있게 "보안" 태그를 두 글에 넣고, 읽음 3개·안 읽음 6개를 섞었다.
- 같은 주소는 건너뛴다(`ON CONFLICT ... DO NOTHING`). 실제로 수집하지 않으므로 작업 큐(jobs)에는 넣지 않는다. 그래서 "수집 중"·"요약 대기"로 보이는 예시 글도 작업 큐나 복구 코드에 걸리지 않는다.
- 개발자 결정: 예시 글은 직접 쓴 짧은 글로 하고 주소는 예시 전용 도메인(RFC 2606)만 쓴다. 남의 글이나 실제로 스크랩한 글은 공개 데모에 다시 싣지 않는다.
- 예시 글 내용은 코드 검수와 따로 Antigravity 검토를 받아 4건을 고쳤다(SQL 예시 설명, DNS 재바인딩 요약 문장, SameSite의 한계, 말투).
- 확인: `gradlew build --rerun-tasks` 767건 통과. 개발 PC Docker에서 시작 로그 "데모 예시 글 9개를 넣었습니다", 재시작해도 늘지 않음, 데모 목록 9개, `#보안` 2개, 검색, 읽기 화면, 콘솔 오류 0. 개발 DB에 있던 공격 테스트용 데모 글은 개발자 허락으로 지웠다.
- 검수 [1]의 의존 방향(계정 준비 코드가 예시 글 서비스를 부름)은 그대로 두었다(개발자 결정). 이유는 `docs/REVIEW.md` PR #119와 `AccountInitializer` 주석.

### Task 098 남은 가짜 API 교체와 연결 확인 — 완료 (2026-12-19, 코드 변경 없음)

- 가짜 API는 처음부터 두지 않았다(MSW 미설치). 화면이 부르는 API 14개가 모두 `api/client.ts`를 거쳐 실제 `/api`로 가는 것을 코드와 브라우저 네트워크 탭으로 확인했다.
- 개발 PC Docker + 빌드본 미리보기(1440·390px)에서 로그인, 회원 흐름(가입 신청 → 승인 대기 로그인 거부 → 관리자 승인 → 저장 → 이용 중지 → 열린 화면의 다음 요청에서 로그인 화면), 저장 202·200·400·429 안내, 읽음 필터, 삭제, 검색, 태그, 회원끼리 글 분리(남의 글 404), 데모 표시 규칙과 데모 세션 직접 호출 403(6건), 요약 속 HTML이 글자 그대로 보이는 것(5.3)을 확인했다. 콘솔에는 의도한 401·403·404 응답 기록만 있고 화면 코드 오류는 0건이었다. 회원 한도 확인용 임시 설정은 저장소 밖에 두었다.
- 코드가 바뀌지 않아 작업 PR 없이 이 기록을 문서 PR에 넣고, 그 문서 PR 검수로 ROADMAP의 "연결 결과 검수"를 대신한다(개발자 결정). 확인용 계정 2개와 글은 개발자 허락으로 개발 DB에서 지웠다.
- 관찰(고치지 않음): 목록 위 저장 접수 안내는 닫기 전까지 남아 뒤의 200·429 안내와 함께 보일 수 있다. 필드표는 닫기 버튼만 정해 어긋나지 않는다.

### Task 105 화면을 백엔드 이미지에 함께 넣기 — 완료 (2026-12-19, PR #121)

- 백엔드 이미지를 만들 때 Node 단계에서 화면을 빌드해 Spring Boot 정적 리소스로 넣는다. 노트북에는 Node도 화면 서버도 없다. 왜 따로 배포하지 않는지는 `docs/guides/deploy-frontend-with-backend.md`.
- 구현 전 계획을 Antigravity에 먼저 검수받아 5건을 반영했다. 가장 큰 것은 "`/api` 아닌 GET은 모두 허용"이면 `/error`를 직접 부를 수 있게 된다는 지적이었다. `/error`와 GET `/api/**`는 로그인 필요, 그 밖의 GET만 허용으로 순서를 정했다. 빌드 기준 폴더를 저장소 맨 위로 올리면서 `.dockerignore`를 허용 목록(backend·frontend만)으로 바꿔 `.env`가 빌드에 들어가지 않게 했다.
- 확인: `gradlew build --rerun` 779개 통과. 8080 하나로 화면 새로고침, 없는 정적 파일 404, 로그인 전 `/api`·인코딩 우회·`/error` 401, 공개 포트 `/internal/**` 404, 화면 응답 CSP를 확인했다. 브라우저에서 관리자·데모로 화면을 새로고침하고 저장을 시험했다. 콘솔 CSP 위반 0.
- 순서: 진행표의 선행(107·109)보다 먼저 했다(개발자 결정). 새로고침 규칙이 주소마다가 아니라 일반 규칙이라 뒤에 만든 `/save` 화면도 그대로 제공된다.

### Task 107 빠른 저장(저장 주소와 북마클릿) — 완료 (2026-12-21, PR #122)

- `/save?url=…`로 오면 목록 위 저장 창이 주소가 채워진 채 열린다. 로그인 전이면 `/login?next=…`로 갔다가 로그인 뒤 돌아온다. 북마클릿은 저장 창 아래 접이식 안내에서 즐겨찾기 막대로 끌어다 놓는다.
- 구현 전 돌아오는 방법을 Gemini·GPT에 각자 후보를 내게 한 뒤 기존 후보와 비교시켰다. `next` + 검사 함수로 정했다(고르지 않은 것과 이유는 `docs/TECH.md` 4절).
- PR 검수에서 높음 1건: `/.//evil.example`처럼 주소 정리 뒤 `//evil.example`이 되는 값이 검사를 통과해 로그인 뒤 다른 사이트로 넘어갔다(재현함). 위험한 모양을 골라 막는 방식을 버리고, 돌아갈 수 있는 화면 4개(`/`, `/save`, `/articles/숫자`, `/admin`)만 정확히 맞을 때 허용하고 검사한 값으로 이동하게 바꿨다. 이 수정안을 다시 검토받아 3건을 더 반영했다. 경위는 `docs/guides/quick-save-login-return.md`.
- 확인: 다른 사이트 탭에서 북마클릿 → 새 탭 저장 창 → 접수, 로그인 전 → 로그인 → 저장 창, 공격 링크 → 목록.

### Task 108 크롬 확장 — 완료 (2026-12-21, PR #123)

- `extension/`에 Manifest V3 확장을 두었다. 툴바 버튼을 누르면 현재 탭 주소로 `/save?url=…`를 새 탭에 연다. 확장은 API를 직접 부르지 않는다. 권한은 `activeTab` 하나다.
- 열 주소는 git에 올리지 않는 `extension/config.js`에 적는다. 확장은 내 크롬이 폴더를 그대로 읽어 실행하므로 서버의 `.env`가 닿지 않고, 코드와 설정 파일에 공개 도메인을 적지 않기 위해서다. 비교는 `docs/guides/chrome-extension-server-address.md`.
- 확인: 개발자가 개발 PC 크롬에 개발자 모드로 설치해 버튼 → 저장 창 → 접수. README 설치 방법은 루트 README를 쓰는 Task 090에서 함께 적는다.

### Task 109 데모 안내 투어 — 완료 (2026-12-21, PR #124)

- 평가자가 혼자 데모 계정으로 들어와도 무엇을 하는 사이트이고 어떻게 쓰는지 알 수 있게 하는 것이 목표다. 데모 로그인 뒤 처음 한 번 8단계 안내가 뜬다: 소개 → 저장 버튼 → 저장 창 → 북마클릿·크롬 확장 → 글 목록 → 상태 → 검색·필터 → 예시 글 요약 → 마무리.
- 시안은 Antigravity가 쓰고 개발자가 두 번 고쳐 확정했다. 처음 10단계는 길어 읽음·본문 단계를 뺐고, 딱딱하다는 의견에 전환 효과를 넣었다. 저장 버튼과 예시 글은 사용자가 직접 누르게 하고, 누를 곳은 깜박이는 테두리로 알린다. 예시 글은 바깥이 어두워 테두리가 안 보여 상자 안 제목을 깜박이게 했다.
- 데모는 저장할 수 없으므로 투어 안에서만 저장 창을 미리보기로 연다. 예시 주소가 들어 있고 입력·저장·닫기를 막는다. 실제 차단은 서버가 한다.
- 진행 위치는 주소의 `?tour=…`, 본 기록은 브라우저 저장소에 둔다. 동작 줄이기 설정이면 효과를 끈다.
- 확인(개발 PC Docker + 브라우저): 1440·390px로 전체 흐름, 다시 로그인하면 안 뜸, "안내 다시 보기", 관리자 화면에 투어 없음. 검수 지적 2건(닫은 뒤 포커스, 다른 화면용 `tour` 값)을 고친 뒤 다시 확인했다.

### Task 081 노트북 서버 배포 — 완료 (2026-12-22, 노트북 서버, main `464fea5`)

- 구성: 노트북 호스트에는 포트를 하나도 열지 않는다. 공개 통로는 cloudflared → api 8080(화면+API), 관리 통로는 Tailscale Serve → 같은 네트워크 공간의 nginx `stream` 중계기(`admin-relay`, `127.0.0.1:8081`) → api 관리 포트다. Tailscale Serve가 `127.0.0.1`만 넘길 수 있어 중계기를 두었다. 통로 셋은 Compose profile `server`로 묶어 개발 PC 기본 실행에는 뜨지 않는다(PR #126).
- 구현 전 설계 검토(Antigravity): 후보 7개(중계기, 관리 포트 주소 묶기, api를 Tailscale 공간에, socat, nginx HTTP, Subnet Router, 관리 API 별도 컨테이너)를 비교해 중계기 안을 유지하고, 관리 포트를 admin 연결망의 api 고정 주소에만 묶는 보강을 넣었다(`ADMIN_PORT_ADDRESS`). 보강 전에는 api가 공개 연결망에도 붙어 있어 그쪽에서 8081에 닿을 수 있었다(`docs/CROSS-REVIEW-CASES.md` 21번, 로컬). 개발 PC Docker에서 공개 연결망의 8081 연결 거부·8080 200을 확인했다.
- 접속자 IP: cloudflared에 고정 내부 주소를 주고 그 주소만 `TRUSTED_PROXIES`로 믿는다(compose에 고정, `.env` 변수 아님).
- 배포: 노트북 Claude Code를 "실행 담당"으로 켜고 절차 문서 `docs/guides/setup-081-laptop-deploy.md` 0절의 첫 지시로 진행했다(리더는 개발 PC 세션, 노트북에서 파일 수정·커밋 없음). `--profile server up -d --build` 성공, 첫 기동에 관리자·데모 계정·예시 글 9개 자동 생성, Flyway v10. AI 모델은 배포 전에 같은 볼륨 이름으로 미리 받았다(Compose가 만든 볼륨이 아니라는 경고는 나오지만 그대로 쓰인다).
- 확인표(절차 문서 7절):

| # | 확인 | 결과 |
|---|---|---|
| 1 | 노트북에서 `compose ps` | PASS. 6개 Up, db healthy, 포트 열은 컨테이너 내부 포트뿐(호스트 매핑 없음) |
| 2 | 외부 기기로 공개 도메인 접속·로그인 | PASS(휴대폰 LTE, Task 082와 함께) |
| 3 | 공개 도메인 `/internal/auth/csrf` | PASS. 404 `NOT_FOUND` |
| 4 | tailnet 기기로 관리 주소 `/internal/auth/csrf` | PASS. 200, `XSRF-TOKEN` 받음(휴대폰, 개발 PC) |
| 5 | Tailscale 끄고 관리 주소 | PASS. 이름을 찾지 못함(NXDOMAIN) |
| 6 | 관리 주소로 관리자 로그인 후 수동 요약 | PASS. 접수 `PENDING`·`MANUAL` → 약 110초에 `COMPLETED`(관리자 글, 시간대 밖 00시대) |
| 7 | 접속자 IP(기기 2대) | PASS. 로그인 실패 기록의 IP 2개, cloudflared 주소 섞이지 않음 |
| 8 | check-versions | PASS. 이미지 태그·Gradle이 버전 표와 같음(아래 Task 083) |

- 요약 중 API 응답 시간(PRD 6.3, 개발 PC에서 공개 도메인 경유, 데모 세션 `GET /api/articles` 1초 간격 20회, 인터넷 왕복 포함): 요약 중(PROCESSING 구간 안) 중앙값 127.5ms·최소 108·최대 196, 평소 중앙값 138.5ms·최소 114·최대 241. 차이가 없었다. 노트북 Docker는 16 CPU라 요약이 일부 코어를 써도 요청 처리에 여유가 있는 것으로 본다. 읽기 API(`GET /api/articles/{articleId}`)는 2026-12-22 Task 086 때 같은 방법으로 쟀다: 요약 중(PROCESSING 구간 안) 중앙값 134ms·최소 118·최대 205, 평소 중앙값 165ms·최소 129·최대 256. 역시 차이가 없었다.
- 노트북 글당 요약 시간: 약 110초(모델을 처음 불러오는 시간 포함), 약 120초(두 번째). 확인 간격이 10초라 ±10초. 개발 PC(Task 072, 35~93초)보다 느리다. Ollama 메모리·CPU는 이번에 재지 않았다.
- Task 071·072에서 넘긴 재계산(개발자 결정 2026-12-22): 하룻밤 일괄 처리 6시간 ÷ 글당 120초 = 약 180개. 관리자 하루 50개를 빼면 회원 약 6명이 매일 한도(20개)를 채워도 처리된다. 넘친 글은 다음 밤으로 넘어갈 뿐이라 한도는 그대로 둔다. 타임아웃 때 최악 낭비는 다시 재지 않고, 노트북이 약 1.3\~2배 느린 것을 반영해 약 4\~6분으로 추정한다(회로 차단 10분 안).
- 막힌 곳(코드 문제 아님, 절차 문서 3·10절에 반영):
  - 처음 옮긴 `.env`가 개발 PC용이라 통로 변수가 없었고, `ADMIN_ALLOWED_ORIGINS` 값 앞에 변수 이름이 한 번 더 들어가 있었다. 관리 로그인이 403 `CSRF_INVALID`로 막혔다(출처 거부와 토큰 오류가 같은 응답이다). 같은 요청이 공개 도메인에서는 통과하는 것으로 원인을 출처 설정으로 좁혔고, 값을 화면에 내지 않는 길이·포함 비교로 찾아 고친 뒤 api만 다시 만들었다.
  - 휴대폰 크롬의 "보안 DNS"(외부 DNS 지정)와 안드로이드 프라이빗 DNS가 켜져 있으면 `…ts.net` 이름을 외부 DNS에 물어 NXDOMAIN이 난다. 관리 주소를 쓸 때만 "현재 서비스 제공업체"·자동으로 바꾼다.
- 관찰: api가 뜬 직후 인터넷 자동 스캐너의 `/wp-admin/install.php` 요청이 들어와 404로 끝났다. cloudflared는 "already connected" 경고 한 번 뒤 연결 4개를 등록했다.
- 배포 PR #127(develop → main)에서 비밀 값 검사가 실패했다. `main`이 0단계 뒤 처음 갱신되어 검사기 도입 전에 쓴 문서 줄(버전 번호, 패턴 이름, 주소 형식 설명) 11줄이 처음 검사받았기 때문이다. 모두 오탐이라 허용 표시를 붙였다(PR #128). 앞으로의 배포 PR에는 develop PR에서 이미 검사한 줄만 들어간다.

### Task 082 공개 도메인 데모 둘러보기 — 완료 (2026-12-21, 노트북 서버)

- 기기: 휴대폰(LTE, tailnet 밖)과 개발 PC 브라우저.
- 결과(모두 통과): 데모 원클릭 로그인과 안내 투어, 목록·읽기·검색·필터, 저장·삭제 버튼과 회원 관리 링크 숨김, 읽음 상태 변경 불가. 데모 세션으로 직접 호출하면 `POST /api/articles` 403 `DEMO_READ_ONLY`, `GET /api/admin/members` 403 `ADMIN_REQUIRED`. `SESSION` 쿠키 HttpOnly·Secure·SameSite=Lax, `XSRF-TOKEN` Secure(HttpOnly 아님이 정상). 시험 회원 가입 → 승인 전 로그인 거부 → 관리자 승인 → 로그인 → 이용 중지(실제 사람 정보 쓰지 않음, 계정은 이용 중지로 둠).
- 공개 도메인에서 북마클릿·크롬 확장의 실제 저장은 2026-12-22에 확인했다(개발 PC 크롬, 확장은 `config.js` 주소를 공개 도메인으로 바꿔 다시 로드).

### Task 083 6단계 완료 판정 — PASS

- 판정일: 2026-12-22. 6단계 Task 10개 완료. 판정 시점 develop `8a69cb4`, 배포된 main `464fea5`.
- PRD 10장 6단계 끝났다는 기준:

| 기준 | 결과 | 근거 |
|---|---|---|
| 공개 도메인에서 데모로 둘러볼 수 있다 | PASS | 위 Task 082(휴대폰 LTE로 공개 도메인 데모 로그인·둘러보기·권한 확인), Task 081(공개·관리 통로 확인표 1~8) |

- 단계 검수: Antigravity(Gemini 4 Neon High)가 6단계 변경 전체(`64f5a09..8a69cb4`, PR #118~#128)를 단계 기준과 PR 사이 연결·배포 설정 위주로 검수했다. 병합 가능(낮음 3), 유출 없음. 가짜 API·MSW가 없고 화면 API 14개가 실제 `/api`를 부르며, CSP·쿠키·포트 분리·빠른 저장의 돌아갈 주소 검사·통로 설정 사이에 어긋남이 없다는 의견이다. 지적 3건 처리는 `docs/REVIEW.md`.
- 버전 확인(`check-versions.ps1`):
  - 개발 PC(2026-12-22 00:46): 불일치 0, 확인 불가 0. Java 17.0.21.1, Gradle 9.9.4, Node.js 24.19.0, npm 11.17.0, 이미지 태그 모두 일치. Docker 29.10.1 / Compose 5.8.1. <!-- secret-scan:allow 버전 번호 -->
  - 노트북(2026-12-22 00:32): 이미지 태그(postgres 18.7, ollama 0.40.21, cloudflared 2026.12.0, tailscale v1.104.7, nginx 1.30.9-alpine, node 24.19.0-bookworm-slim, amazoncorretto 17.0.21)와 Gradle 9.9.4 일치. Docker 29.9.3 / Compose 5.7.0으로 개발 PC와 부 버전만 다르다. 빌드는 고정 태그 이미지 안에서 하므로 배포 결과에는 영향이 없다고 본다. 노트북의 Java 11·Node 22·npm 11.4는 다른 용도로 깔린 것이라 "불일치"로 나오며 배포와 무관하다.
- 테스트: develop `fedc1ee`·`8a69cb4`의 GitHub Actions 3개(백엔드, 프론트엔드, 비밀 값) success. 개발 PC 백엔드 `gradlew build --rerun-tasks` 784건 통과(PR #126 검수 반영 뒤). 그 전 한 번은 `SignupIntegrationTest`의 가입 IP 제한 테스트가 다른 테스트가 남긴 승인 대기 회원 때문에 429로 실패했다가 다시 돌려 통과했다. 이번 변경과 무관하며 고치지 않기로 했다(개발자 결정 2026-12-21).
- 첫 공개 배포 태그 `v0.1.0`은 문서 반영을 기다리지 않고 노트북에 배포·확인한 `main` 병합 커밋 `464fea5`에 달았다(개발자 결정 2026-12-22).

## 7단계 (완료)

- 날짜: 2026-12-22
- 단계: 7단계 (백업·복구 검증, 복구 런북, README). Task 8개 완료(2026-12-22 완료 판정 PASS, 아래 Task 091).

### Task 084 age 키 쌍과 개인키 보관 — 완료 (2026-12-22, 개발자, 개발 PC)

- 개발자가 개발 PC에서 age v1.4.0으로 키를 만들었다. 처음에는 기존 방식(X25519) 키로 만들었으나, v1.4.0(2026-12-01) 공식 배포 안내가 기존 방식 키로 잠근 파일은 예상보다 이르게 풀릴 수 있다며 양자 내성 키를 권해 기본값(양자 내성)으로 다시 만들었다. 잠근 백업이 아직 없어 바꾸는 비용이 없었다(개발자 결정).
- 개인키 보관 위치(키 자체는 적지 않음): 개발 PC 사용자 폴더 아래 전용 폴더(저장소·OneDrive 밖)와 비밀번호 관리자 보안 메모, 2곳. 노트북과 NAS에는 두지 않는다. PRD 7.1 예시의 USB 대신 개발자가 정했다. 공개키로 잠근 시험 파일을 개인키로 열어 확인했고, 옛 키 파일은 지웠다.
- 보관 개수·기간(R-30): 최근 30일치. 오래된 백업은 월 1회 개발자가 NAS 관리 화면에서 30일 지난 파일과 `.sha256`을 지운다. 자동 정리는 NAS 설정을 바꿔야 해서 넣지 않았다. NAS 스냅샷에도 남으므로 완전히 사라지는 시점은 스냅샷 보관 기간을 따른다.

### Task 085 백업 컨테이너 — 완료 (2026-12-22, PR #130, 개발 PC Docker)

- 이미지: 직접 빌드하는 `laterbox-backup:local`. `postgres` 18.7(DB와 같아 `pg_dump`가 서버와 같은 버전) 위에 `age` v1.4.0 실행 파일을 지문 고정으로 받는다. 공식 배포본에 체크섬 파일이 없어 서명 증명(Sigsum)을 한 번 확인한 뒤 그 지문을 고정했다(`docs/TECH.md`).
- 세션 표 2개는 데이터를 빼고 구조·제약·인덱스만 백업한다(R-52 결정). 복구하면 모두 다시 로그인한다.
- 구현 전 계획 검토(Antigravity)에서 실패 처리, age 받는 방법, 공개키 형식 검사, profile 서비스의 빌드 시점 등 6건을 받아 모두 반영했다.
- 확인(시험 전용 임시 키): 공개키를 비우거나 개인키 모양이면 종료 2(값은 출력하지 않음), DB가 꺼져 있으면 종료 1·5초·파일 없음, 정상이면 종료 0·암호화 파일 하나(머리글 `age-encryption.org/v1`)·파일 이름 시각이 한국 시간. 임시 키로 풀어 목록을 보면 데이터 표 10개, 세션 표 2개는 구조만.
- 실패 사례: bash가 앞에서 도는 파이프가 끝날 때까지 정지 신호 처리를 미뤄 반쪽 파일이 남을 수 있었다(PR 검수에서 찾음). 덤프를 뒤에서 돌리고 기다리게 바꿔, 다른 연결이 표를 잠가 덤프가 기다리는 중 `docker stop` → 1초 만에 끝나고 반쪽 파일이 지워지는 것을 확인했다. 함께 비밀 값 검사가 양자 내성 개인키 모양을 잡지 못하던 것도 고쳤다.

### Task 086 PowerShell 백업 스크립트 — 완료 (2026-12-22, PR #131, 노트북 서버)

- 결정(개발자): NAS 백업 계정 비밀번호는 노트북 Windows 자격 증명 관리자에 한 번 저장, NAS 경로·디스코드 웹훅 주소는 `infra/.env`, 로그는 `backups/logs/` 월별 파일, 스크립트가 켠 db만 끝나고 끈다, 결과는 디스코드로 알린다(성공·실패 모두, 알림 실패는 백업 결과에 영향 없음, PRD 7.1 결정 줄). 실패하면 로컬 암호화 파일을 지운다.
- 개발 PC 확인(임시 키, 임시 폴더를 NAS 대신): 정상, 없는 NAS 경로(종료 1·덤프 안 함), 가짜 웹훅(백업은 성공·알림만 경고), 공개키 비움, 다른 실행이 잠금, db가 떠 있던 상태, 시간 초과(자식 프로세스·컨테이너가 남지 않음), 실행 도중 중지(실패로 기록). 로그에 NAS 경로·웹훅 주소 0건.
- 노트북 서버(2026-12-22 04:21, 실제 NAS):

| 확인 | 결과 |
|---|---|
| 첫 실행 | 성공 종료 0, 2초, 46,012바이트, NAS 체크섬 일치·표시 파일, 디스코드 수신 |
| NAS 경로를 틀리게 | "NAS 접속 불가" 경고, 종료 1, 덤프 안 함, 디스코드 실패 알림 |
| Docker Desktop을 끄고 실행 | 켜질 때까지 기다림 경고 → 15초 뒤 켬 → 이어서 성공, 켠 db 다시 끔 |

- 막힌 곳: 절차 문서 명령의 `infra` 뒤 경로 구분 글자가 답변 화면에서 빠져 실패했다. 가이드의 경로를 `/`로 바꿨다(이 기록을 옮긴 문서 PR).
- 노트북 절전: 평소 전원 옵션이라 요약 도중 서버가 잠시 끊겼다. "laterbox 서버" 전원 옵션으로 바꾸고(`setup-006-laptop-server.md` 3절) 가이드 2절에 먼저 바꾸라는 줄을 넣었다. 끊긴 동안의 글 요약은 끊긴 뒤에도 결과가 왔다.

### Task 087 작업 스케줄러 등록 — 완료 (2026-12-22, PR #132, 노트북 서버)

- 결정(개발자): 매일 19:00, 노트북 평소 Windows 계정으로 "사용자가 로그온할 때만 실행"(비밀번호 저장 없음), 놓친 예약은 바로 실행. 등록은 `infra/scripts/register-backup-task.ps1`.
- PR 검수에서 꺼졌다 켠 날 로그인 직후 놓친 예약은 Docker Desktop이 아직 켜지지 않아 실패한다는 지적을 받았다. 백업 스크립트가 Docker를 최대 10분(15초 간격) 기다리게 바꿨다(PRD IC-04 결정 줄). 개발 PC에서 끈 상태로 실행 → 30초 뒤 켬 → 이어서 진행을 확인했다.
- 노트북 등록 결과: 매일 19:00, 로그온할 때만, 놓친 예약 바로 실행, 배터리에서도 실행, 1시간 제한, 겹치면 새 실행 무시. 등록 뒤 바로 실행해 결과 0, 백업 성공, 디스코드 성공 알림.

### Task 088 NAS 백업 복구 검증 — 완료 (2026-12-22, PR #134, 노트북 → 개발 PC)

- 방법(`docs/guides/setup-088-restore-check.md`): 노트북에서 표별 건수를 정답으로 기록 → `backup.ps1` → 건수가 그사이 바뀌지 않았는지 다시 확인 → 건수 파일을 NAS에 함께 올림 → 개발 PC가 NAS에서 백업·표시 파일·건수 파일을 받아 `restore-check.ps1` 실행(실제 개인키).
- 결과:

| 항목 | 결과 |
|---|---|
| 백업 | `laterbox-20261222-055154.dump.age`, 53,109바이트, NAS 체크섬 일치 |
| 백업 선택 | 표시 파일 형식·체크섬 일치 |
| 복호화·복원 | 0.8초, 빈 임시 DB |
| 건수 | 데이터 표 10개 일치(articles 12, users 3, jobs 6 등) |
| 세션 표 | 노트북 6·12건 → 복원 0건. 백업에서 뺀 대로라 비교에서 제외 |
| 샘플 | 최근 글 3개(articles 10·20·39) 행 지문 일치 |
| 전체 소요 | 4.9초, 종료 0 |
| 정리 | 복원 컨테이너·새 익명 볼륨 남지 않음 |

- 실패 사례: 개발 PC 시험에서 처음에 샘플 3개가 불일치했다. 임시 DB에 한국 시간대를 줘 시각 글자가 달라졌기 때문이다(원본 DB는 UTC). 비교 쿼리를 UTC로 고정하고 임시 DB 시간대를 뺐다. PR 검수에서는 임시 DB 익명 볼륨에 복원된 평문이 남는 문제(높음)를 찾아 볼륨까지 지우게 했다.
- 실패 시험: 체크섬 한 글자 다름, 표시 파일 줄바꿈 형식 다름, 다른 키 → 모두 종료 1.

### Task 089 복구 런북 — 완료 (2026-12-22, PR #135)

- `docs/RECOVERY_RUNBOOK.md`: 개인키·`.env`·NAS 계정 비밀번호 보관 위치(값 아님), 새 노트북에 복구하는 순서, 백업 선택과 검증, 보관·정리.
- `.env` 원본이 노트북에만 있던 것을 발견해 비밀번호 관리자와 개발 PC(저장소·OneDrive 밖)에 따로 두기로 했다(개발자).
- 개발 PC 연습(임시 키, 별도 Compose 프로젝트): 런북 명령 그대로 체크섬 일치 → 빈 DB → 복원 1.1초 → 세션 표 빼고 건수·지문 같음 → Flyway 10개 검증, 추가 적용 없음 → 서비스 기동까지 약 49초. 연습에서 모델 없이 api를 켜면 남은 요약 작업이 바로 최종 실패하는 것을 찾아 모델 받기를 api 앞으로 옮겼다.
- 완료 기준: 개발자가 런북 3절을 따라 Task 088을 재현했다(위 Task 088 결과).

### Task 090 README — 완료 (2026-12-22, PR #136)

- 루트 `README.md`: 네 가지 조건(집 노트북 서버, 로컬 LLM, NAS 암호화 백업, 여러 AI 에이전트)별로 한 일과 감수한 것, 화면과 데모, 구조도, 공격 경로 그림, 공격별 확인 표, 테스트·측정·복구 증거, 데이터 정책, 한계, 에이전트 역할.
- 결정(개발자): 면접 현장에서 시연하지 않으므로 화면과 데모는 README로 다 드러낸다(R-37). 화면 캡처 5장은 공개 주소 데모 계정으로 찍었다(데모 예시 글만 보임). 공개 주소를 적고 만료 예정이라고 밝힌다(R-35).
- 커밋 전 Antigravity 피드백 14건 중 13건 반영, 1건(Gemini를 고른 이유)은 개발자가 준 실제 이유라 그대로 뒀다. 함께 이 문서 Task 025의 로그인 실패 제한 시간을 지금 설정(5분)에 맞췄다.

### Task 091 7단계 완료 판정 — PASS

- 판정일: 2026-12-22(개발자). 7단계 Task 8개 완료. 판정 시점 develop `04ab8b0`.
- PRD 10장 7단계 끝났다는 기준:

| 기준 | 결과 | 근거 |
|---|---|---|
| NAS 백업으로 복구한 기록이 README에 있다 | PASS | README "백업과 복구"의 실제 복구 줄(위 Task 088) |

- PRD 1.4 핵심 검증 목표의 README 증거: 1(SSRF) 시나리오 표와 DNS 조회·실제 연결 열, 2(작업 큐) 강제 종료 뒤 lease 복구·fencing, 3(복구) 위 Task 088 결과.
- 단계 리뷰: 단계 전체를 다시 리뷰하지 않고 PR별 병합 전 검수(#130·#131·#132·#134·#135·#136, 모두 Antigravity, 유출 없음)로 대신했다(개발자 결정, 1~6단계와 같은 방식). 처리는 `docs/REVIEW.md`.
- 6단계 판정(`8a69cb4`) 뒤 백엔드·프론트엔드·확장 코드는 바뀌지 않았다(스크립트·문서만). PR마다 GitHub Actions 3개 success.
- 버전 확인(`check-versions.ps1`):
  - 노트북(2026-12-22 08:02, main 배포 ① 저장소): 이미지 태그(postgres 18.7, ollama 0.40.21, cloudflared 2026.12.0, tailscale v1.104.7, nginx 1.30.9-alpine, node 24.19.0-bookworm-slim, amazoncorretto 17.0.21)와 Gradle 9.9.4 일치. 백업 이미지 기반 `postgres:18.7`도 같은 줄로 합쳐 일치. age는 이미지 태그가 아니라 Dockerfile의 고정 지문으로 관리한다. Java 11·Node 22·npm 11.4 "불일치"는 다른 용도로 깔린 것이라 배포와 무관(Task 083과 같음). Orca는 노트북에 설치하지 않아 확인 불가. Docker 29.9.3 / Compose 5.7.0. <!-- secret-scan:allow 버전 번호 -->
  - 개발 PC(2026-12-22 08:03): 불일치 0, 확인 불가 0. Java 17.0.21.1, Node.js 24.19.0, npm 11.17.0, Docker 29.10.1 / Compose 5.8.1, Orca 1.4.314. 이미지 태그는 노트북과 같다. <!-- secret-scan:allow 버전 번호 -->
- 배포 ②: PR #138(develop → main, #134~#137) Merge commit `5abe49b`, 태그 `v0.1.1`(2026-12-22). 앱 코드·Compose·백업 이미지 변경이 없어 노트북은 `git pull --ff-only`만 했다(`5abe49b` 확인, 개발자). 각 PR이 유출 점검을 포함한 검수를 받아 배포 PR 검수는 생략했다(개발자 결정, 배포 ①과 같음).
- 마무리 수정: `backup.ps1`이 시간 초과 때 백업 컨테이너를 지우면서 볼륨은 남겼다. 기반 이미지(postgres)가 데이터 자리(`/var/lib/postgresql`)를 볼륨으로 정해 두어 컨테이너마다 이름 없는 빈 볼륨이 생기기 때문이다. 덤프는 `/backups` 폴더에 쓰므로 볼륨은 비어 있고 보안 영향은 없다. `docker rm -f -v`로 바꿨다. 개발 PC에서 같은 이미지로 확인: `rm -f`는 볼륨 1개를 남기고 `rm -f -v`는 남기지 않았다.

## 필수 단계 뒤에 더한 기능

### Task 113 안드로이드 공유 메뉴로 저장 — 완료 (2026-12-22, PR #140)

- 계기: 북마클릿과 크롬 확장은 PC용이라, 휴대폰에서는 주소를 복사해 붙여 넣어야 했다(개발자 질문).
- 만든 것: 앱 정보 파일(`manifest.json`)과 아이콘, 공유한 글에서 주소를 고르는 `sharedUrl.ts`, 저장 창의 설치 안내. 백엔드·DB·API는 바꾸지 않았다. 사이트 아이콘도 Vite 기본 그림에서 책갈피 모양으로 바꿨다.
- 주의한 점: 로그인 뒤 돌아갈 주소는 2,048자가 넘으면 버린다. 긴 한글 글을 공유하면 저장할 주소까지 잃으므로, 로그인 화면으로 보내기 전에 주소만 남긴다.
- 확인(개발 PC): 단위 테스트 123개 통과, lint·빌드 통과. api 이미지를 빌드해 8080으로 연 브라우저에서 앱 정보 파일 오류 0·설치 조건 오류 0, 본문·제목·`url`에 든 주소가 각각 저장 창에 채워짐, 주소가 없으면 빈 저장 창, 로그인 전 긴 공유 글(1,000자 이상) → 로그인 → 주소가 채워진 저장 창, 390px 화면 넘침 없음. 저장 창은 데모 세션의 역할 표시만 회원으로 바꿔 열었고 저장 버튼은 누르지 않았다(저장 API는 바뀌지 않음).
- 배포 ③: PR #141(develop → main, #139·#140) Merge commit `8fbbb75`, 태그 `v0.2.0`. 화면이 바뀌어 노트북에서 이미지를 다시 빌드했다. 두 PR이 이미 검수를 받아 배포 PR 검수는 생략했다(개발자 결정).
- 확인(공개 주소): 앱 정보 파일과 아이콘이 저장소 파일과 같고 설치 조건 오류 0. 로그인 전 `/api/auth/me` 401, 공개 주소의 관리 경로 404 유지.
- 확인(개발자 안드로이드 휴대폰, 크롬): 설치 → 기사 페이지에서 공유 → 주소가 채워진 저장 창 → 저장 성공. 크롬이 아닌 앱에서 공유하는 것은 따로 확인하지 않았다.
- 휴대폰에서 알게 된 것: 크롬 메뉴 이름이 "홈 화면에 추가"가 아니라 "설치 및 바로가기 만들기"였다. 저장 창 안내와 README를 고쳤다(저장 창 문구는 다음 배포 때 노트북에 반영).
- 공개 주소의 브라우저 콘솔에 오류 1건이 남는다. Cloudflare가 페이지에 끼워 넣는 방문 통계 스크립트를 CSP가 막은 것이고, 사용에는 지장이 없다.

### 저장소 공개 전 점검과 몰리는 요청 대비 (2026-12-22)

- 유출 점검(읽기만, develop `9648d00`): 커밋 421개, 브랜치 138개, PR 본문 139개, 봇 댓글 139개, CI 로그 145개를 패턴으로 훑었다. 비밀번호·토큰·개인키·웹훅 주소·실제 집 IP·tailnet 주소·SID는 없었다. 걸린 것은 시험용 값, 예시 주소, 버전 번호다. 사람 이름처럼 모양이 정해지지 않은 값은 이 방법으로 찾을 수 없고, PR마다 한 유출 점검에 맡긴다.
- Cloudflare 무료 요금제(공식 문서 확인): HTTP DDoS 보호는 늘 켜져 있다. 요청 횟수 제한 규칙은 1개이고 IP 기준, 10초 집계·10초 차단이다. Bot Fight Mode는 도메인 전체에 걸리고 예외를 둘 수 없다.
- 넣은 규칙(개발자, Cloudflare 대시보드): `/api/`로 시작하는 경로에서 같은 IP가 10초에 100회를 넘으면 10초 차단.
- 확인(개발 PC → 공개 주소 `GET /api/auth/me`, 로그인 없음):

| 보낸 요청 | 결과 |
|---|---|
| 150회 / 5초 | 모두 통과 |
| 500회 / 14초 | 통과 336, 429 차단 164. 첫 차단은 238번째 |
| 차단 중 화면 `/` | 200 |
| 12초 뒤 API | 다시 정상 |

- 100회에서 정확히 끊기지 않은 이유: 같은 IP의 요청이 Cloudflare 지점 3곳으로 나뉘어 들어갔고, 지점마다 따로 세는 것으로 보인다. 짧은 폭주를 줄이는 용도이고 정밀한 제한은 아니다.

### 저장소 공개 전환 (2026-12-22)

- 공개 전에 PR #143으로 README와 기록을 `main`(`bcfe3fb`)에 올렸다. 노트북은 배포 ③(`8fbbb75`) 그대로다.
- 개발자가 GitHub에서 저장소를 공개로 바꾸고 아래를 설정했다. 설정은 GitHub API로 조회해 확인했다.

| 설정 | 값 |
|---|---|
| 보호 규칙(`main`, `develop`) | 삭제·강제 푸시 금지, PR로만 병합(승인 0명), CI 검사 3개 통과 필수, 예외 없음 |
| 비밀 값 스캔, 푸시 보호 | 켬. 켠 직후 조회한 경고 0건(지난 이력 검사가 끝났는지는 확인하지 못했다) |
| 외부 PR의 CI 실행 | 외부 사람은 모두 승인 필요 |

- 로그인하지 않은 상태에서 저장소, README, 이미지가 열리는 것을 확인했다.
- 보호 규칙은 PR #144에서 동작을 확인했다. CI가 도는 중과 백엔드 검사가 실패했을 때 병합이 막혔고, 통과한 뒤 풀렸다. 실패 원인은 Maven Central이 내려받기를 거절한 것(429)이라 코드와 무관했고, 실패한 검사만 다시 돌려 통과했다.
- 개발자가 Cloudflare 방문 통계(Web Analytics)의 스크립트 자동 삽입을 껐다. 공개 주소의 로그인 화면을 세 번 열어 통계 스크립트가 없고 CSP(허용한 스크립트만 실행) 오류가 사라진 것을 확인했다.

### Task 114 지운 지 30일이 지난 글 완전 삭제 — 완료 (2026-12-30, PR #145)

- 계기: 글을 지우면 삭제 시각만 적혀, 본문·요약·태그·작업 기록이 DB에 계속 남았다.
- 만든 것: 매일 04:20에 지운 지 30일이 지난 글을 고르고, 작업·태그·요약·본문을 먼저 지운 뒤 글을 지운다(`ArticlePurgeService`). 한 트랜잭션이라 일부만 지워지지 않는다. 스키마와 API는 바꾸지 않았다.
- 미루는 글: 실행 중인 작업이 있는 글과 다른 쪽이 잠근 글은 건너뛰고 다음 실행에서 지운다.
- 확인(개발 PC): 전체 테스트 785건 통과. 31일 전에 지운 글만 딸린 행까지 사라지고, 지우지 않은 글과 29일 전에 지운 글은 남는다. 워커·글 삭제와 동시에 실행되는 경우는 자동 테스트로 확인하지 않았다.
- 배포: 아직 하지 않았다. 04:20에 서버가 떠 있지 않으면 그날은 실행되지 않고, 떠 있는 다음 04:20에 지운다.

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
| 2026-12-12 | R-39 컨테이너 프록시 방식 확정: admin-test가 `network_mode: service:tailscale`로 Tailscale 네트워크를 쓰고 serve 프록시 대상은 `http://127.0.0.1:8080`. 실측으로 동작 확인 | 이 문서 Task 009 |
| 2026-12-12 | Task 015: 리뷰는 현행 규칙(`AGENTS.md` 5절), Orca 병렬은 "Claude 구현 + Antigravity 읽기 작업"까지, worktree는 `AGENTS.md` 4절대로, DP-04는 Orca 병렬 사용으로 결론. 규칙 파일 수정 없음(개발자 확정) | `AGENTS.md` 4·5절, 이 문서 Task 015 |
| 2026-12-12 | 최종 요약 모델은 지금 정하지 않고 Task 072에서 품질까지 보고 정한다(개발자 결정) | 이 문서 Task 012 |
| 2026-12-12 | Task 016: Task 008·009 재확인은 2026-12-12 당일 결과로 갈음한다(그 뒤 설정 변경 없음, 개발자 결정) | 이 문서 Task 008·009 |
| 2026-12-12 | 개발 순서: D-경량 확정. 1단계에 Aside 참고 사이트 조사와 개발자 스택 확정(Task 074 이동), Antigravity가 화면 필드표 1장과 `docs/API.md` 초안을 쓰고 Claude가 백엔드 관점으로 검수한 뒤 개발자가 확정한다. 1~3단계는 백엔드 집중, 프론트 구현은 4단계 이후(할당량이 남으면 앞당김), 없는 API만 가짜 API로 두고 6단계에서 실제로 교체한다 | PRD 10장·12장 |
| 2026-12-12 | R-42: 화면 필드표(`docs/SCREENS.md`)·API 계약(`docs/API.md`) 확정을 1단계 통과 기준에 넣는다. R-43: 프론트 구현은 아무리 앞당겨도 3단계 완료 판정(Task 053) 뒤. R-44: 화면 필드표는 별도 파일 `docs/SCREENS.md`(개발자 확정. Antigravity 검수 의견과 Claude 추천이 일치) | PRD 10장 |
| 2026-12-13 | NAS 백업 업로드 방식은 "타임스탬프 최종 이름 + `.sha256` 표시 파일"로 결정(이름 바꾸기 거부 확인). 백업 전용 계정이 자기가 만든 파일의 권한을 바꾼 뒤 지울 수 있어 권한만으로 막지 못하므로 스냅샷으로 보호한다 | PRD 7.1, 이 문서 Task 010 |
| 2026-12-13 | 백엔드 버전·라이브러리 선정(개발자): Java 17(개발 PC Amazon Corretto 17.0.21.1), Spring Boot 4.2.0, Gradle 9.9.4, PostgreSQL 18.7, Ollama 0.40.21, OkHttp 5.5.1, jsoup 1.24.1, MockWebServer 5.5.1. DB 접근은 JPA + JdbcClient, 통합 테스트 DB는 Testcontainers, Lombok 미사용 | `docs/TECH.md`, 이 문서 Task 095 | <!-- secret-scan:allow 버전 번호 -->
| 2026-12-13 | `docs/TECH.md` PR은 프론트엔드 스택(Task 074)까지 채운 뒤 올린다(개발자 결정) | 이 문서 Task 095 |
| 2026-12-13 | 프론트엔드 기술(개발자): React + TypeScript + Vite, React Router, 시안 CSS 사용, UI 라이브러리 없음 | PRD 12장, `docs/TECH.md` 4절, 이 문서 Task 074 |
| 2026-12-13 | 가짜 API(개발자): MSW, 개발할 때 없는 API에만 사용 | PRD 10장, `docs/TECH.md` 4절, 이 문서 Task 074 |
| 2026-12-13 | 화면 제공(개발자): 백엔드가 정적 리소스로 함께 제공 | PRD 8장, `docs/TECH.md` 4절, 이 문서 Task 074 |
| 2026-12-13 | 사용자 범위(개발자): 회원가입(아이디·비밀번호·이름)과 관리자 승인. 하루 저장은 관리자 50개, 회원 20개. 구글 로그인은 검토 뒤 넣지 않음. 회원 관리 화면만 공개 주소에 두고 작업 큐 상태와 수동 요약은 Tailscale 전용 유지 | PRD 2장, FR-14, FR-15, SEC-09, SEC-10 |
| 2026-12-13 | 화면 검토(개발자): 외부 스킬을 설치하지 않고 프로젝트용 스킬을 직접 만든다 | PRD 9.1, 이 문서 Task 074 |
| 2026-12-13 | API 담당 에이전트(개발자): `docs/API.md` 작성·수정은 Claude의 `api-contract`, 백엔드 구현·화면의 API 연결이 계약대로인지 대조는 Antigravity의 `api-contract`(Gemini 4 Neon (High))가 맡는다. Antigravity가 구현한 API는 Claude가 대조한다 | PRD 9.1, `AGENTS.md` 3절 |
| 2026-12-13 | 회원가입·로그인 규칙(개발자): 비밀번호 10자 이상(72바이트 이하, BCrypt), 아이디 4\~32자, 이름 1\~50자. 가입은 같은 IP 1시간 5회·승인 대기 20명, 로그인 실패는 15분 동안 계정 5회·IP 20회 | PRD FR-14, SEC-01, SEC-02, SEC-10 |
| 2026-12-13 | 관리 포트 로그인(개발자): Tailscale로 들어와도 관리자 로그인을 따로 한다 | PRD SEC-06 |
| 2026-12-13 | 로그인 세션(개발자): PostgreSQL에 저장(Spring Session JDBC). 마지막 사용 뒤 공개 주소 7일, 관리 포트 30분 | PRD SEC-03, `docs/TECH.md` 2절 |
| 2026-12-13 | 태그 길이(개발자): 한 줄에 담기도록 최대 30자 | PRD 6.3 |
| 2026-12-13 | 이용 중지 회원의 대기 작업(개발자): 취소하지 않고 멈췄다가 다시 허용하면 이어서 처리한다. 회원 관리 목록에는 관리자·데모를 보여 주지 않는다 | PRD 4.3, FR-15 |
| 2026-12-15 | Lombok(개발자): 쓴다. 2026-12-13의 "미사용"은 Claude가 추천안에 넣은 것이었고, ottnavi와 같은 모양이 읽기 쉬워 바꿨다 | `docs/TECH.md` 1.2절·2절 |
| 2026-12-15 | 코딩 규칙(개발자): 백엔드는 ottnavi와 비슷한 구조, 프론트엔드 구현은 Claude에 위임, 테스트는 핵심 위주로 적게 쓴다 | `.claude/rules/backend.md`, `frontend.md`, `testing.md` |
| 2026-12-15 | 초기 세팅 역할(개발자): 개발자는 IntelliJ·Vite로 기본 프로젝트만 만들고, 라이브러리 추가·추가 파일은 `backend-dev`, Docker Compose 뼈대(Task 021)는 `infra-dev`가 맡는다 | PRD DP-11, 이 문서 Task 020 |
| 2026-12-15 | 정규화 주소 최대 길이(개발자): 최대 2,000자(압축되지 않는 3,000자 주소가 중복 방지 인덱스 한도 2,704바이트를 넘어 저장 실패 확인) | PRD 6.1, `docs/ERD.md` |
| 2026-12-15 | 제한·회로 차단 상태 저장(개발자): 로그인 실패 횟수, 가입 횟수, AI 회로 차단 상태를 시각까지 DB에 바로 저장한다(서버 메모리·Redis·모아 쓰기 비교). 제한이 끝난 기록은 하루 뒤 지운다 | `docs/ERD.md` 5절 |
| 2026-12-15 | 공통 응답·오류 형식(개발자): ottnavi의 큰 틀(`ProblemDetail` + `errorCode`, `ResponseEntityExceptionHandler` 상속)은 유지하고 다섯 가지를 변경(성공은 `data`만, `detail`은 고정 문구·자세한 이유는 로그, `BusinessException(ErrorCode)` 통합, 컨트롤러 밖 오류도 같은 형식, `instance` 제외(Spring Framework 7.1 기본)). 공통 오류 코드 `NOT_FOUND`·`METHOD_NOT_ALLOWED`·`INVALID_REQUEST` 추가 | `docs/API.md`, 이 문서 Task 019 |
| 2026-12-15 | 에이전트 운영(개발자): Claude 메인 세션이 유일한 리더. 작은 일은 리더가 직접 하고, 서브에이전트는 4개로 줄이고, API 대조는 PR 검수에 합친다. 이유, 바꾼 내용, 효과 측정은 따로 기록한다 | PRD 9.1, `AGENTS.md` 3·5절, `docs/AGENT-RULES-LOG.md` |
| 2026-12-16 | SSRF 결정 D1~D7(차단 대역, 포트 80/443, 자동 재시도 끔, DNS 실패 재시도, 테스트 방식) | `docs/guides/ssrf-scenarios.md` 8절 |
| 2026-12-16 | SafeDns는 모든 주소를 검사한 뒤 첫 주소 하나만 OkHttp에 넘긴다(OkHttp 5.5.1이 막힌 뒤 다음 주소로 다시 연결하므로) | 위 Task 052, ROADMAP Task 047 |
| 2026-12-16 | 차단 예외는 `UnknownHostException` 상속을 유지하고 `SafeHttpClient`가 먼저 잡아 SSRF_BLOCKED로 바꾼다 | REVIEW PR #67 |
| 2026-12-16 | 리다이렉트 Location 없음·4번째 리다이렉트는 INVALID_URL, 리다이렉트가 아닌 3xx·1xx는 HTTP_4XX, 리다이렉트 주소의 비표준 IP 표기는 SSRF_BLOCKED | PRD 4.6 |
| 2026-12-16 | 수집 제한값(15초, 3회, 5MB)은 `laterbox.fetch` 설정으로 둔다 | `.claude/rules/backend.md` |
| 2026-12-16 | 수집 본문은 바이트와 헤더 문자 집합으로 넘기고 추출 단계가 `Jsoup.parse(InputStream, …)`로 읽는다(EUC-KR 깨짐 방지) | PRD SSRF-10 결정 줄 |
| 2026-12-16 | 3단계의 개발자 설명 확인은 입문 가이드 작성으로 대신하고 전체 작업 완료 뒤로 미룬다(2026-12-31 완료) | ROADMAP Task 053 |
| 2026-12-17 | 화면 이동 중 표시(개발자): 상단 진행 막대 | `docs/TECH.md` 2절, `docs/SCREENS.md` 6.4 |
| 2026-12-17 | 가입 입력 규칙(개발자): 화면과 서버가 같은 규칙으로 검사 | `docs/TECH.md` 2절, `docs/SCREENS.md` 3.3 |
| 2026-12-17 | CSP 보안 헤더(개발자): 6단계 Task 112로 추가 | ROADMAP Task 112 |
| 2026-12-18 | 프롬프트 인젝션 방어(개발자): 판별 모델 없이 완화, Task 072에서 속는 비율 측정 | `docs/TECH.md` 2절, ROADMAP Task 072 |
| 2026-12-18 | 화면에서 숨긴 글(개발자): 정제 전에 빼고, 남는 글이 적어도 되돌리지 않음 | `docs/TECH.md` 2절 |
| 2026-12-18 | 타임아웃 뒤 Ollama 동작(개발자): 회로 차단 10분 유지, 코드 변경 없음 | 위 Task 071 |
| 2026-12-19 | 요약 모델(개발자): `gemma4:e4b` + 지시문 v2 확정, 수치는 모두 유지 | `docs/TECH.md` 2절 18번, 위 Task 072 |
| 2026-12-19 | 태그 표기(개발자): 규칙을 만들지 않고 한계로 기록(R-45) | ROADMAP 6.3 R-45 |
| 2026-12-19 | 프롬프트 인젝션(개발자): 판별 모델 대신 숨김 판정 보강과 출력 주소·전화번호 거르기, 보이는 사칭·반복은 한계 | `docs/TECH.md` 2절 13~17번, PRD 5.4 |
| 2026-12-21 | 관리 통로(개발자): nginx `stream` 중계기를 두고, 관리 포트를 admin 연결망의 api 고정 주소에만 묶는다(설계 검토 보강). 접속자 IP는 cloudflared 고정 주소만 믿는다 | 위 Task 081, `docs/TECH.md` 3절 |
| 2026-12-21 | 첫 배포 PR(develop → main) 검수는 외부 유출 점검과 배포 설정만 본다(기능 PR은 이미 하나씩 검수함) | 위 Task 081, `docs/REVIEW.md` PR #127 |
| 2026-12-21 | 가끔 실패하는 가입 IP 제한 테스트는 고치지 않고 둔다. CI가 이 테스트로 실패하면 다시 돌려 확인 | 위 Task 083 |
| 2026-12-22 | 노트북 기준 재계산(개발자): 하루 저장 한도 유지, 타임아웃 최악 낭비는 추정으로 기록, 요약 중 읽기 API 응답 시간은 Task 086 때 측정 | 위 Task 081, ROADMAP Task 071·072·086 |
| 2026-12-22 | 백업 개인키는 양자 내성 키, 보관은 개발 PC 전용 폴더와 비밀번호 관리자 2곳. 백업은 최근 30일치, 월 1회 NAS 관리 화면에서 정리 | 위 Task 084 |
| 2026-12-22 | 세션 표는 데이터를 빼고 구조만 백업한다 | 위 Task 085, ROADMAP R-52 |
| 2026-12-22 | 백업 결과는 디스코드로 알리고, 예약은 매일 19:00 평소 계정으로 로그온할 때만. Docker가 늦게 켜지면 10분 기다린다 | 위 Task 086·087, PRD 7.1·IC-04 |
| 2026-12-22 | 면접 현장에서 시연하지 않고, 화면과 데모는 README로 보인다 | 위 Task 090, ROADMAP R-37 |
| 2026-12-22 | 7단계는 단계 재리뷰 없이 PR별 검수로 대신하고 PASS로 판정 | 위 Task 091 |
| 2026-12-22 | 휴대폰 저장(개발자): 안드로이드 공유 메뉴로 받는다. 공유만으로 저장하지 않고 저장 창에서 확인한다 | PRD FR-17, `docs/TECH.md` 4절, 위 Task 113 |
| 2026-12-22 | 요청 횟수 제한(개발자): Redis 없이 Cloudflare 규칙 1개로 `/api/`의 짧은 폭주를 막는다 | 위 "저장소 공개 전 점검과 몰리는 요청 대비" |
| 2026-12-22 | 데모 로그인 횟수 제한(개발자): 앱에는 넣지 않는다. 짧은 폭주는 위 규칙이 줄이고 데모는 읽기 전용이다. 세션이 실제로 쌓이면 로그인 제한과 같은 방식(PostgreSQL)으로 넣는다 | 위 "저장소 공개 전 점검과 몰리는 요청 대비" |
| 2026-12-30 | 지운 글(개발자): 30일 뒤 DB에서 완전히 지운다 | PRD FR-09·6.4, 위 Task 114 |

**개발 순서 결정 상세(2026-12-12, 개발자 확정)**
- 비교한 안: A 백엔드 먼저·6단계 프론트(원래 안), B 클론 프론트 먼저, C API 계약 먼저 + 2단계부터 프론트 병행, D 화면 설계 → 계약 → 병행, D-경량(Gemini 추천).
- 근거: `backend-dev`와 `frontend-dev`가 같은 Claude 할당량을 쓰므로 2~3단계에 병행하면 핵심 구간(작업 큐·SSRF)에서 할당량을 나눠 쓴다. 조사와 초안을 Aside·Antigravity로 옮겨 Claude 할당량을 아낀다. Orca로 Antigravity에 의견을 물어 반영했다.
