# 가이드: Task 008 Cloudflare Tunnel로 테스트 페이지 공개

이 문서는 ROADMAP Task 008을 개발자가 혼자 끝낼 수 있게 정리한 것이다. 노트북에서 테스트 페이지를 Docker 컨테이너로 띄우고, cloudflared 컨테이너로 `https://laterbox.store`에 공개한다.

- 근거: PRD IC-08(외부 공개, cloudflared는 컨테이너로 실행), 8장(시스템 구성), SEC-06(관리 포트는 Tunnel 경로에 넣지 않음)
- 어디서: Cloudflare 대시보드(아무 PC), **노트북**, 휴대폰(LTE)
- 준비물: Task 005(도메인 Cloudflare 등록), Task 007(노트북 Docker)
- 걸리는 시간: 30~40분
- 설정 파일: `infra/stage0/` (`compose.yaml`, `.env.example`, `test-web/index.html`)

**개념 한 줄**: cloudflared는 노트북이 Cloudflare로 먼저 연결을 걸어 두는 프로그램이다. 공유기 설정을 바꾸지 않고, 집 IP도 드러나지 않는다(`architecture-and-concepts.md` 4.5절).

**노트북에 남는 것**: Docker 이미지와 컨테이너뿐이다(Task 008은 2개, Task 009까지 하면 4개). 프로그램을 설치하지 않는다.

---

## 1. Cloudflare에서 터널 만들기 (아무 PC의 브라우저)

1. Cloudflare 대시보드에 로그인한다.
2. **Networking → Tunnels**로 간다. 메뉴 이름이 다르면 대시보드 검색창에 `Tunnels`를 입력한다(대시보드 메뉴는 자주 바뀐다. 예전 화면에서는 Zero Trust → Networks → Tunnels).
3. 터널을 새로 만든다. 연결 방식은 **Cloudflared**, 이름은 `laterbox`로 한다.
4. 설치 방법 화면에서 **Docker**를 고른다. 화면에 나오는 명령 안의 `--token` 뒤 긴 문자열이 **터널 토큰**이다. 복사해 둔다.
   - 명령을 노트북에서 그대로 실행하지 않는다. 토큰만 쓴다(2절).
   - **토큰은 비밀 값이다.** 채팅·문서·커밋에 붙이지 않는다.
5. 공개 주소(라우트)를 연결한다. Tunnels 목록에서 **터널 이름(`laterbox`)을 눌러 들어간 화면**의 **Routes** 탭(또는 Public Hostname) → **Add route** → **Published application**.
   - 왼쪽 메뉴의 **Networks → Routes**가 아니다. 그곳은 사설 네트워크용(Tunnel CIDR, Mesh 등)이라 고르지 않는다(2026-12-12 Task 008에서 헷갈린 곳). 터널을 처음 만드는 중이면 토큰 화면에서 **Next**를 누르면 이 단계가 바로 나온다.
   - 도메인: `laterbox.store` (하위 이름 칸은 비운다)
   - Service: `http://test-web:80`
   - `test-web`은 같은 Docker 안의 테스트 페이지 컨테이너 이름이다. 노트북 주소(`localhost`)가 아니다.
6. 저장하면 Cloudflare가 DNS 레코드(CNAME)를 자동으로 추가한다. DNS → Records에서 `laterbox.store` 줄의 프록시 상태가 **주황색 구름(Proxied)** 인지 본다.

## 2. 노트북에 설정 파일 놓기

본 서비스 배포(6단계)에서는 Git으로 받지만, 0단계 시험은 파일 몇 개라 **복사**로 한다. 노트북에 Git 계정 연결을 하지 않아도 된다.

1. 개발 PC의 `infra/stage0` 폴더를 노트북의 `C:\laterbox-stage0`로 복사한다. USB, 클라우드 드라이브 등 편한 방법으로 한다.
   - 폴더 안에 `compose.yaml`, `.env.example`, `test-web\index.html`, `tailscale\serve.json`이 있어야 한다.
2. 노트북 PowerShell에서 `.env`를 만든다.
   ```powershell
   cd C:\laterbox-stage0
   Copy-Item .env.example .env
   notepad .env
   ```
3. `CLOUDFLARE_TUNNEL_TOKEN=` 뒤에 1절의 토큰을 붙이고 저장한다. 나머지 줄은 Task 009에서 채운다(지금은 비워 둔다).

## 3. 띄우기 (노트북)

1. Docker Desktop을 켜고 **Engine running**을 기다린다(자동으로 켜지지 않는다).
2. 실행한다.
   ```powershell
   cd C:\laterbox-stage0
   docker compose up -d
   docker compose ps
   ```
   - `test-web`, `cloudflared` 두 개가 `Up`(또는 `running`)이면 된다. Tailscale 쪽은 Task 009에서 켜므로 지금은 나오지 않는다.
3. cloudflared가 연결됐는지 본다.
   ```powershell
   docker compose logs cloudflared --tail 20
   ```
   - `Registered tunnel connection` 같은 줄이 보이면 연결된 것이다. Cloudflare 대시보드의 터널 상태도 **HEALTHY**(정상)로 바뀐다.

## 4. 확인 (완료 기준)

1. **휴대폰 Wi-Fi를 끄고 LTE로** `https://laterbox.store`에 접속한다. "laterbox 0단계 공개 테스트" 페이지가 보이면 통과다.
   - LTE로 하는 이유: 집 Wi-Fi에서 접속하면 "밖에서도 되는지"를 증명하지 못한다.
2. `http://laterbox.store`(s 없이)로도 들어가 본다. 자동으로 `https://`로 바뀌면 **Always Use HTTPS**가 켜진 것이다. 안 바뀌면 대시보드 SSL/TLS → Edge Certificates에서 **Always Use HTTPS**를 켠다.
3. 공유기 포트 포워딩을 하지 않았음을 확인한다(이 가이드에서는 공유기를 건드리지 않았다).
4. 관리 포트용 경로를 터널에 넣지 않았음을 확인한다. 1절 5번의 라우트는 `test-web` 하나뿐이어야 한다.

## 5. 끄기와 되돌리기

- 시험이 끝나면 내린다(서버로 계속 쓸 때가 아니면).
  ```powershell
  cd C:\laterbox-stage0
  docker compose --profile admin down
  ```
- 내리면 `https://laterbox.store`는 Cloudflare 오류 화면(530 등)이 나온다. 노트북을 꺼 둔 동안의 정상 동작이다(PRD 11장).
- 프로젝트가 끝나면: `C:\laterbox-stage0` 폴더 삭제, `docker image rm`으로 이미지 삭제, Cloudflare에서 터널 삭제.

## 6. 막혔을 때

| 증상 | 확인할 것 |
|---|---|
| `docker compose up`이 `CLOUDFLARE_TUNNEL_TOKEN을 설정한다`로 멈춘다 | `.env`가 `compose.yaml`과 같은 폴더에 있는지, 토큰 줄에 값이 있는지. 메모장이 `.env.txt`로 저장하지 않았는지(`Get-ChildItem -Force`) |
| 로그에 인증 실패(`Unauthorized`, `invalid token`) | 토큰을 끝까지 복사했는지. 대시보드에서 토큰을 다시 복사 |
| 터널은 HEALTHY인데 접속하면 502·`Bad gateway` | 1절 5번 Service가 `http://test-web:80`인지(`localhost`가 아님), `docker compose ps`에서 `test-web`이 Up인지 |
| 접속하면 DNS 오류 | DNS → Records에 `laterbox.store` CNAME이 생겼는지, 프록시가 켜져 있는지 |
| `docker` 명령이 `docker_engine` 파이프 오류 | Docker Desktop이 꺼져 있다(가이드 007 3절) |

## 7. 기록할 것 (DEVLOG)

결과를 Claude에게 알려 주면 DEVLOG에 정리한다.

- 터널 이름, 라우트(도메인 → `http://test-web:80`), 대시보드 터널 상태
- LTE 접속 결과(성공/실패), `http://` → `https://` 전환 여부, 프록시(주황 구름) 여부
- 실패했다면 증상·원인·해결
- **적지 않는 것**: 터널 토큰, 계정 이메일

## 출처

- 원격 관리 터널을 Docker로 실행(`tunnel --no-autoupdate run --token`): Cloudflare 문서 https://developers.cloudflare.com/cloudflare-one/networks/connectors/cloudflare-tunnel/ (context7 `/websites/developers_cloudflare_cloudflare-one`, 2026-12-11 확인). `compose.yaml`은 토큰을 환경 변수 `TUNNEL_TOKEN`으로 넘긴다.
- 대시보드 메뉴 이름(Networking → Tunnels, Routes → Add route → Published application)은 `infra-dev`가 문서에서 확인한 이름이다. 터널을 처음 만드는 화면의 세부 이름은 미확인이며, 화면이 다르면 비슷한 이름을 고른다.
- 이미지 태그(`cloudflare/cloudflared:2026.12.0`, `nginx:1.30.9-alpine`): Docker Hub 태그 목록, 2026-12-11 확인.
