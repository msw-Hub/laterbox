# 가이드: Task 081 노트북 서버 배포로 공개·관리 경로 연결

이 문서는 ROADMAP Task 081을 개발자가 노트북 앞에서 따라 하는 절차다. 노트북에서 `main`을 받아 본 서비스(db, api, ollama)와 두 통로(Cloudflare Tunnel, Tailscale)를 한 번에 띄운다.

- 근거: PRD IC-08(공개 통로), IC-09(관리 통로), SEC-06(관리 포트는 호스트에 매핑하지 않음), SEC-02(로그인 실패 제한), IC-11(노트북에서 코드를 고치지 않음), IC-07(서버로 쓸 때만 띄움), 8장
- 갱신: 2026-12-22 (저장소 공개에 맞춰 받는 방법 수정)
- 어디서: 노트북(PowerShell), Cloudflare 대시보드, Tailscale 관리 콘솔, 관리용 기기(tailnet에 들어 있는 개발 PC 또는 휴대폰)
- 준비물: Task 008·009를 끝낸 노트북, 개발 PC에서 테스트를 마친 `main`
- 설정 파일: `infra/docker-compose.yml`(profile `server`), `infra/tailscale/serve.json`, `infra/admin-relay/nginx.conf`

## 0. 노트북에서 Claude Code로 진행할 때

- 언제: 1절(전원·Docker)과 2절(`main` 받기)을 Claude 없이 마친 뒤, 저장소 폴더(`C:\laterbox`)에서 켠다. 6절의 모델 받기는 오래 걸리므로 그보다 먼저 Claude 밖에서 따로 해 둘 수 있다(6절 "미리 받아 두기").
- 노트북 Claude는 저장소의 `AGENTS.md`·`CLAUDE.md`와 이 문서를 읽고 따라간다. 개발 PC의 로컬 메모(`docs/HANDOFF.md` 등)는 노트북에 없으므로 필요한 것은 모두 이 문서에 있다.
- 노트북 Claude는 **리더가 아니라 실행 담당**이다. 결과는 12절 항목대로 정리해 개발자에게 넘기고, 개발 PC의 리더 세션이 DEVLOG·진행표에 옮긴다.
- 첫 지시(그대로 붙여 넣는다):

  ```text
  너는 laterbox 노트북 서버의 실행 담당이다. 리더는 개발 PC의 Claude Code 세션이고, 너는 리더가 아니다.
  docs/guides/setup-081-laptop-deploy.md를 읽고, 1~2절 준비가 끝났는지 확인한 뒤 3절부터 순서대로 Task 081 배포와 확인을 진행해라. 단계마다 무엇을 할지 말하고 내 허락을 받은 뒤 명령을 실행해라.
  지킬 것: 코드·설정·문서 어떤 파일도 만들거나 고치지 않는다(docs/HANDOFF.md·PENDING-DOCS.md·DEVLOG.md 포함, IC-11. 막히면 멈추고 증상만 정리한다). infra/.env는 읽거나 출력하지 않는다(내가 직접 쓴다). 토큰·비밀번호·공개 도메인·tailnet 전체 주소·IP를 출력에 옮기지 않는다. 커밋·푸시하지 않는다.
  끝나면 12절 항목대로 결과를 정리해 docs 밖 임시 파일이 아니라 대화로 보여 줘라.
  ```

## 구성 한눈에 보기

```
인터넷 --> Cloudflare --> cloudflared --(public 네트워크)--> api:8080  (화면+API)
                                                              |
tailnet 기기 --> Tailscale --> 127.0.0.1:8081 (admin-relay) --(admin 네트워크)--> api:8081 (관리 포트)
                                                              |
                                                api --(default 네트워크)--> db, ollama
```

- 노트북 호스트에 열리는 포트는 하나도 없다(`docker compose ps`의 포트 열이 비어 있어야 한다).
- cloudflared는 public 네트워크에만 붙어 DB·Ollama·Tailscale에는 닿지 않는다. api는 public에도 붙어 있지만 관리 포트(8081)는 admin 연결망의 api 주소에서만 받으므로 cloudflared 쪽에서 8081로 오면 연결이 거부된다. 그 위에 터널 대상을 `http://api:8080` 하나로 두고(대시보드, 4절) 백엔드 공개 포트가 `/internal/**`을 404로 막는다(Task 027).
- 로그인 실패 제한에 쓰는 접속자 IP는 cloudflared의 고정 내부 주소(`172.30.10.2`)에서 온 요청일 때만 `CF-Connecting-IP`를 믿는다. <!-- secret-scan:allow Docker 내부 주소 -->
- admin-relay는 Tailscale Serve가 `127.0.0.1`만 프록시할 수 있어서 둔 중계기다. TCP를 그대로 넘기므로 `Host`·`Origin` 헤더가 바뀌지 않는다.

## 1. 켜기 전 준비 (노트북)

1. 충전기를 꽂고 전용 전원 옵션으로 바꾼다(Task 006 "켤 때" 1~2번, `setup-006-laptop-server.md` 3절).
   ```powershell
   powercfg /setactive <laterbox 서버 GUID>
   powercfg /getactivescheme   # "laterbox 서버"인지 확인
   ```
2. Docker Desktop을 켠다(Task 007). 켜졌는지 확인한다.
   ```powershell
   docker version   # Client와 Server 둘 다 버전이 나오면 된다
   ```

## 2. `main` 받기 (노트북)

노트북에서는 코드를 고치지 않는다(IC-11). 받기만 한다.

**처음 한 번(저장소가 노트북에 없을 때)**: 0단계에서는 `infra/stage0` 폴더만 `C:\laterbox-stage0`로 복사해 썼으므로 노트북에 저장소가 없을 수 있다. Git for Windows를 설치하고 받는다. 공개 저장소라 받기만 할 때는 GitHub 로그인이 필요 없다.

```powershell
git --version           # 없으면 Git for Windows 설치
cd C:\
git clone <저장소 주소> laterbox   # 개발 PC의 git remote get-url origin 과 같은 주소
cd C:\laterbox
```

**매번**:

```powershell
cd <저장소 폴더>
git status              # "nothing to commit"이어야 한다. 바뀐 파일이 있으면 멈추고 개발 PC에서 처리한다
git fetch origin
git switch main
git merge --ff-only origin/main
git log -1 --oneline    # 개발 PC에서 테스트를 마친 커밋인지 확인
```

## 3. `infra/.env` 만들기 (노트북)

`infra/.env.example`을 복사해 `infra/.env`를 만들고 값을 채운다. `.env`는 커밋하지 않는다. 값은 채팅·문서에 붙이지 않는다.

```powershell
Copy-Item infra\.env.example infra\.env
notepad infra\.env
```

| 변수 | 값을 얻는 곳 / 쓰는 값 |
|---|---|
| `DB_USERNAME`, `DB_PASSWORD` | 직접 정한다. 비밀번호는 길고 무작위로 |
| `ADMIN_USERNAME`, `ADMIN_PASSWORD`, `ADMIN_NAME` | 관리자 계정. 처음 기동할 때만 만들고, 이미 있으면 바꾸지 않는다 |
| `ALLOWED_ORIGINS` | `https://우리도메인` (공개 도메인 주소 그대로, 끝에 `/` 없이) |
| `ADMIN_ALLOWED_ORIGINS` | `https://<Tailscale 기기 이름>.<tailnet 이름>.ts.net` (5절에서 기기 이름을 확인한 뒤 채우거나 고친다). `=` 바로 뒤에 `https://`, 끝에 `/` 없이, 앞뒤 공백·따옴표·변수 이름 중복 없이. 글자 하나만 달라도 관리 로그인이 403이 된다(10절) |
| `CLOUDFLARE_TUNNEL_TOKEN` | Cloudflare 대시보드 > Zero Trust > Networks > Tunnels > 0단계에서 만든 터널 > 커넥터 설치 화면의 토큰(`setup-008` 참고) |
| `TS_AUTHKEY` | Tailscale 관리 콘솔 > Settings > Keys > Generate auth key(Reusable 켬, Ephemeral 끔, `setup-009` 3절). 0단계 `.env`의 키가 아직 유효하면 같은 값을 써도 된다 |
| `TS_HOSTNAME` | 비워 두면 `laterbox-server` |
| `OLLAMA_*` | 비워 두면 기본값(모델 `gemma4:e4b`) |

- `TRUSTED_PROXIES`는 변수가 아니다. `docker-compose.yml`에 cloudflared의 고정 내부 IP로 들어 있으므로 `.env`에 적지 않는다.
- 값을 채운 뒤 비밀 값이 화면에 나오지 않게 변수 이름만 확인한다.
  ```powershell
  Select-String -Path infra\.env -Pattern '^[A-Z_]+=' | ForEach-Object { ($_.Line -split '=')[0] }
  ```

## 4. Cloudflare 터널의 서비스 대상 바꾸기 (대시보드)

0단계에서는 공개 호스트 이름이 시험 페이지(`http://test-web:80`)를 가리킨다. 본 서비스의 api로 바꾼다.

1. Cloudflare 대시보드 > Zero Trust > Networks > Tunnels > 터널 선택 > **Edit** > **Published application routes**(또는 Public Hostname).
2. 공개 도메인 항목의 Service를 `http://test-web:80`에서 **`http://api:8080`**으로 바꿔 저장한다.
3. 관리 포트(8081)를 가리키는 항목을 만들지 않는다(IC-08).

(메뉴 이름은 대시보드 개편으로 달라질 수 있다. 미확인)

## 5. 0단계 컨테이너 내리기 → 본 서비스 띄우기 (노트북)

1. 0단계 컨테이너가 떠 있는지 본다. 떠 있으면 같은 터널 토큰·같은 기기 이름을 쓰므로 먼저 내린다.
   ```powershell
   docker ps --format "table {{.Names}}\t{{.Status}}"
   cd C:\laterbox-stage0
   docker compose --profile admin down
   docker ps --format "table {{.Names}}\t{{.Status}}"   # 0단계 컨테이너가 없어야 한다
   cd <저장소 폴더>
   ```
   - 0단계 볼륨(`tailscale-state`)은 지우지 않는다. 본 서비스는 새 볼륨을 쓰므로 tailnet에 **새 기기**로 들어온다.
   - **띄우기 전에** Tailscale 관리 콘솔 > Machines에서 0단계 기기(`laterbox-server`)를 삭제한다. 남아 있으면 새 기기가 `laterbox-server-1`처럼 다른 이름을 받는다. 지운 뒤 띄우면 처음부터 원래 이름을 받으므로 `ADMIN_ALLOWED_ORIGINS`를 3절에서 한 번에 채울 수 있다.
2. 본 서비스를 빌드해서 띄운다(통로 포함, `--profile server`). 처음에는 이미지 빌드로 몇 분 걸린다.
   ```powershell
   docker compose -f infra/docker-compose.yml --profile server up -d --build
   docker compose -f infra/docker-compose.yml --profile server ps
   ```
   - `db`, `api`, `ollama`, `cloudflared`, `tailscale`, `admin-relay`가 Up이고 db는 healthy여야 한다.
   - 관리자 계정과 데모 예시 글은 api가 처음 뜰 때 저절로 만든다(따로 실행하는 시드 명령은 없다, Task 022·075). api 로그에 데모 예시 글을 넣었다는 문구가 보이면 된다. 다시 띄워도 늘지 않는다.
3. Tailscale 기기 이름을 확인한다.
   - Tailscale 관리 콘솔 > Machines에서 새 기기의 전체 이름(`<이름>.<tailnet 이름>.ts.net`)을 본다.
   - 이미 `-1`이 붙었다면 컨테이너를 다시 만들어도 이름이 돌아오지 않는다(상태가 볼륨에 저장됨). 콘솔에서 기기 이름을 고치거나, 지금 이름 그대로 쓴다.
   - 확인한 주소가 3절에 적은 값과 다르면 `infra\.env`의 `ADMIN_ALLOWED_ORIGINS`(`https://<기기 이름>.<tailnet 이름>.ts.net`)를 고치고 api를 다시 만든다.
     ```powershell
     docker compose -f infra/docker-compose.yml --profile server up -d api
     ```
4. 로그를 훑어 오류가 없는지 본다.
   ```powershell
   docker compose -f infra/docker-compose.yml --profile server logs --tail 30 cloudflared tailscale admin-relay api
   ```
   - cloudflared: 연결 등록 문구, tailscale: 로그인 성공, admin-relay: `[emerg]`나 `unknown directive "stream"`이 없어야 한다.
   - `unknown directive "stream"`이 나오면 이미지에 stream 모듈이 없는 것이다. 멈추고 개발자에게 알린다(대안은 nginx `http` 프록시로 바꾸고 `Host` 헤더를 유지하는 것이며, 개발 PC에서 고쳐 다시 배포한다).

## 6. Ollama 모델 받기 (노트북)

본 서비스는 새 Compose 프로젝트(`laterbox`)라 모델 볼륨(`laterbox_ollama-models`)이 새로 생긴다. 0단계에서 받은 모델은 다른 볼륨에 있어 쓰이지 않는다. 아래 "미리 받아 두기"를 했다면 `ollama list`로 확인만 한다. 기본 모델 이름은 `OLLAMA_MODEL`의 기본값 `gemma4:e4b`다(`.env`에서 바꿨다면 그 값).

```powershell
docker compose -f infra/docker-compose.yml exec ollama ollama pull gemma4:e4b
docker compose -f infra/docker-compose.yml exec ollama ollama list   # gemma4:e4b가 보이면 된다
```

- 용량이 커서 시간이 걸린다.

**미리 받아 두기(배포 전, Claude 없이, 저장소 없이도 된다)**: 본 서비스가 쓸 이름 그대로 볼륨을 먼저 만들고 받아 둔다. 기동 때 Compose가 "Compose가 만든 볼륨이 아니다"라는 경고를 내지만 그대로 쓰인다(2026-12-22 노트북에서 확인).

```powershell
docker volume create laterbox_ollama-models
docker run -d --name ollama-prefetch -v laterbox_ollama-models:/root/.ollama ollama/ollama:0.40.21
docker exec ollama-prefetch ollama pull gemma4:e4b
docker exec ollama-prefetch ollama list
docker rm -f ollama-prefetch
```

## 7. 확인 (완료 기준)

| # | 어디서 | 확인 | 기대 결과 |
|---|---|---|---|
| 1 | 노트북 | `docker compose -f infra/docker-compose.yml --profile server ps` | 포트(PORTS) 열에 `0.0.0.0`·`127.0.0.1`로 시작하는 매핑이 없다. 컨테이너 내부 포트(`8080/tcp` 등)만 나올 수 있다 |
| 2 | 외부 기기(tailnet 밖, 휴대폰 LTE) | `https://우리도메인` | 로그인 화면이 열리고 로그인된다 |
| 3 | 외부 기기 | `https://우리도메인/internal/auth/csrf` | 404 또는 접근 불가(200이 아니어야 한다) |
| 4 | tailnet 기기(Tailscale 켬) | 아래 PowerShell | 200과 `XSRF-TOKEN` 쿠키 |
| 5 | tailnet 기기에서 Tailscale 끔 | 같은 주소 | 열리지 않음 |
| 6 | tailnet 기기 | 관리자 로그인 후 수동 요약 실행. 대상 글은 먼저 관리자로 공개 도메인에서 글 하나를 저장해 수집이 끝난 것을 쓴다(데모 예시 글 번호는 쓰지 않는다) | 요약이 `COMPLETED` |
| 7 | 서로 다른 네트워크의 기기 2대 | 접속자 IP가 제대로 읽히는지(11절) | 기기마다 다른 IP로 기록된다 |
| 8 | 노트북 | `infra\scripts\check-versions.ps1` | Docker·Compose·이미지 태그 줄이 개발 PC와 같다. 노트북의 Java·Node·npm·에이전트 도구 줄은 `확인 불가`나 `불일치`여도 정상이다(빌드는 이미지 안에서 하므로 노트북에 따로 깔린 버전과 무관) |

**4번 (tailnet 기기, PowerShell)**
```powershell
$admin = "https://<기기 이름>.<tailnet 이름>.ts.net"
$r = Invoke-WebRequest "$admin/internal/auth/csrf" -SessionVariable s -UseBasicParsing
$r.StatusCode                      # 200
$s.Cookies.GetCookies($admin)      # XSRF-TOKEN이 보이면 관리 포트까지 닿은 것이다
```

**6번 수동 요약 (tailnet 기기, PowerShell)** — 요청 형식은 `docs/API.md` 4.1절·21번이 기준이다.
```powershell
# 1. CSRF 토큰 받기
$r = Invoke-WebRequest "$admin/internal/auth/csrf" -SessionVariable s -UseBasicParsing
$token = $s.Cookies.GetCookies($admin)["XSRF-TOKEN"].Value
$h = @{ "X-XSRF-TOKEN" = $token; "Origin" = $admin }
# 2. 관리자 로그인 (비밀번호는 화면에 남지 않게 입력받는다)
$cred = Get-Credential -UserName "<관리자 아이디>" -Message "관리자 로그인"
$body = @{ username = $cred.UserName; password = $cred.GetNetworkCredential().Password } | ConvertTo-Json
Invoke-RestMethod "$admin/internal/auth/login" -Method Post -WebSession $s -Headers $h -ContentType "application/json" -Body $body
# 3. 로그인 뒤 토큰이 바뀌므로 다시 받는다(API.md 2장)
Invoke-WebRequest "$admin/internal/auth/csrf" -WebSession $s -UseBasicParsing | Out-Null
$h["X-XSRF-TOKEN"] = $s.Cookies.GetCookies($admin)["XSRF-TOKEN"].Value
# 4. 수집이 끝난 글 하나의 요약 실행(202)
Invoke-RestMethod "$admin/internal/articles/<글 번호>/summarize" -Method Post -WebSession $s -Headers $h
# 5. 작업 상태 조회로 COMPLETED 확인
Invoke-RestMethod "$admin/internal/jobs/status" -WebSession $s
```
- 시간대(01:00~07:00) 밖에 실행해 `MANUAL`로 요약이 끝나는지 본다. 같은 흐름(토큰 → 로그인 → 토큰 다시 받기 → 요약 → 상태 조회)을 2026-12-22 개발 PC(Tailscale 로그인)에서 실행해 `COMPLETED`까지 확인했다. 관리 주소는 `tailscale status --json`의 `laterbox-server` 기기 이름으로 채우면 화면에 내지 않고 쓸 수 있다.

## 8. 요약 중 API 응답 시간 측정 (6.3 측정 항목)

배포된 `main` 그대로 측정한다. 노트북에서 코드·설정을 고치지 않는다(IC-11).

1. 위 6번처럼 수동 요약을 시작한다.
2. 요약이 도는 동안(`GET /internal/jobs/status`로 PROCESSING 확인) 일반 사용자 로그인 세션으로 목록·읽기 API를 반복 호출해 시간을 잰다.
   ```powershell
   # 일반 사용자 세션 $us는 공개 도메인 로그인으로 만든다(docs/API.md 1~3번). 주소·글 번호는 API.md의 목록·상세 경로를 쓴다
   1..20 | ForEach-Object {
     (Measure-Command { Invoke-WebRequest "https://우리도메인/<목록 API 경로>" -WebSession $us -UseBasicParsing | Out-Null }).TotalMilliseconds
     Start-Sleep -Seconds 1
   }
   ```
3. 요약이 없는 평소 상태에서도 같은 호출을 20번 재서 비교한다. 두 묶음의 중앙값·최댓값을 DEVLOG에 적는다.
- 공개 도메인 경유 값에는 인터넷 왕복 시간이 섞인다. 노트북 안(`docker compose exec api ...`)에서 잰 값을 함께 적으면 비교하기 쉽다(미확인: 컨테이너 안에 curl이 있는지).

## 9. 끝낼 때

1. 서비스를 내린다(통로까지 내리려면 `--profile server`가 반드시 필요하다).
   ```powershell
   docker compose -f infra/docker-compose.yml --profile server down
   ```
   - `-v`는 붙이지 않는다. DB·모델·Tailscale 상태 볼륨이 지워진다.
2. Docker Desktop은 필요 없으면 종료한다.
3. 원래 전원 옵션으로 되돌린다(Task 006 "끌 때").
   ```powershell
   powercfg /setactive <원래 옵션 GUID>
   powercfg /getactivescheme
   ```

## 10. 막혔을 때

| 증상 | 확인할 것 |
|---|---|
| 공개 도메인이 502·1033 | `cloudflared` 로그, 4절의 Service가 `http://api:8080`인지, `TUNNEL_TOKEN`(`CLOUDFLARE_TUNNEL_TOKEN`)이 비어 있지 않은지 |
| cloudflared가 바로 종료 | `.env`의 토큰이 비어 있거나 틀림 |
| Machines에 기기가 안 생김 | `TS_AUTHKEY` 값·만료, `docker compose -f infra/docker-compose.yml --profile server logs tailscale` |
| 관리 주소는 열리는데 오류 | `admin-relay`와 `api`가 Up인지. `docker compose -f infra/docker-compose.yml --profile server logs admin-relay` |
| `api`가 계속 재시작 | `docker compose -f infra/docker-compose.yml logs api`. `DB_*`·관리자 변수 확인 |
| 네트워크 생성 오류(주소 겹침) | `172.30.10.0/24`·`172.30.20.0/24`가 이미 쓰이는지 `docker network ls`·`docker network inspect`로 확인. 겹치면 개발 PC에서 `docker-compose.yml`의 subnet과 짝이 되는 값(`TRUSTED_PROXIES` 또는 `ADMIN_PORT_ADDRESS`)을 함께 바꾼다 | <!-- secret-scan:allow Docker 내부 주소 -->
| 관리 주소 로그인이 403 `CSRF_INVALID` (공개 도메인 로그인은 됨) | 출처 거부와 토큰 오류는 같은 응답이다. 대개 `.env`의 `ADMIN_ALLOWED_ORIGINS`가 실제 관리 주소와 글자 하나라도 다른 것이다(끝의 `/`, 변수 이름 중복, 공백). 값을 화면에 내지 않고 비교: `$n = (docker compose -f infra/docker-compose.yml --profile server exec -T tailscale tailscale status --json \| ConvertFrom-Json).Self.DNSName.TrimEnd('.')` → `$v = ((Select-String -Path infra/.env -Pattern '^ADMIN_ALLOWED_ORIGINS=').Line -split '=', 2)[1].Trim()` → `$v -eq ('https://' + $n)`. 고친 뒤 `docker compose -f infra/docker-compose.yml --profile server up -d api`(5절 3번) |
| 휴대폰에서 관리 주소가 `DNS_PROBE_FINISHED_NXDOMAIN` (Tailscale 켬) | 크롬 설정 > 개인 정보 보호 및 보안 > 보안 DNS가 특정 제공업체(Cloudflare 등)로, 또는 안드로이드 프라이빗 DNS가 호스트 이름(AdGuard 등)으로 지정돼 있으면 `…ts.net`을 외부 DNS에 물어 못 찾는다. 관리 주소를 쓸 때만 "현재 서비스 제공업체 사용"·"자동"으로 바꾼다 |

## 11. 접속자 IP 확인 (로그인 실패 제한, Task 025·101)

- 준비: 네트워크가 다른 기기 2대(예: 휴대폰 LTE와 집 Wi-Fi PC). 같은 집 Wi-Fi의 기기들은 밖에서 보면 같은 공인 IP라 함께 계산되는 것이 정상이다.
- 방법 A(빠름): 두 기기에서 각각 없는 아이디로 로그인을 한 번씩 틀린 뒤, 노트북에서 기록된 IP의 **개수만** 본다(실제 IP는 출력하지 않는다). `LOGIN_IP`의 `ip_count`가 2이고 `has_proxy_ip`가 `f`면 된다. DB 계정은 컨테이너 안의 값을 쓰므로 `.env`를 읽지 않는다. <!-- secret-scan:allow Docker 내부 주소 -->
  ```powershell
  "select limit_type, count(distinct limit_key) as ip_count, bool_or(limit_key = '172.30.10.2') as has_proxy_ip from request_limits where limit_type <> 'LOGIN_ACCOUNT' group by 1;" | docker compose -f infra/docker-compose.yml exec -T db sh -c 'psql -U "$POSTGRES_USER" -d laterbox'  # secret-scan:allow Docker 내부 주소
  ```
- 방법 B(가입 제한 Task 101 확인 겸용): 한쪽 네트워크에서 가입 신청을 6번 해 6번째가 막히는지, 다른 네트워크에서는 막히지 않는지 본다. 만든 시험 계정은 관리자 화면에서 정리한다. 계정당 제한(5회)이 IP 제한(20회)보다 먼저 걸리므로 로그인 실패 몇 번으로는 IP 제한을 판별할 수 없다.
- 모든 외부 요청이 하나의 IP(`172.30.10.2`)로 계산되면 `CF-Connecting-IP`를 못 읽는 것이다. 개발자에게 알린다. 2026-12-22 노트북에서 방법 A로 확인했다(기기 2대가 서로 다른 IP 2개로 기록, cloudflared 주소 섞이지 않음). <!-- secret-scan:allow Docker 내부 주소 -->
- 관리 포트 로그인은 연결 주소를 쓴다(API.md 18번). 중계기를 거치므로 관리자 접속은 모두 같은 내부 주소로 보인다. 관리자 한 명뿐이라 문제는 없다.

## 12. 기록할 것 (DEVLOG)

- 7절 표 각 줄의 실제 결과, check-versions.ps1 비교(차이가 있으면 원인), 8절 응답 시간 측정값(조건: 모델, 글 수, 측정 횟수)
- 실패했다면 증상·원인·해결
- **적지 않는 것**: 토큰·auth key·비밀번호, 공개 도메인 전체 주소, tailnet 전체 주소, IP 주소
