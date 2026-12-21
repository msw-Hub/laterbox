# 가이드: Task 009 Tailscale로 관리 통로 만들기

이 문서는 ROADMAP Task 009를 개발자가 혼자 끝낼 수 있게 정리한 것이다. 노트북의 관리 테스트 서버를 **내 기기에서만** 열리게 한다.

- 근거: PRD IC-09(원격 관리, 노트북 쪽 Tailscale은 컨테이너), SEC-06(관리 포트는 호스트에 매핑하지 않고 Tailscale 컨테이너만 연결), 8장
- 어디서: Tailscale 관리 콘솔(브라우저), **노트북**, 관리용 기기 1대(개발 PC 또는 휴대폰)
- 준비물: Task 008이 끝난 노트북(`C:\laterbox-stage0`, `.env`)
- 걸리는 시간: 30~40분
- 설정 파일: `infra/stage0/compose.yaml`(`tailscale`, `admin-test`, profile `admin`), `infra/stage0/tailscale/serve.json`

**개념 한 줄**: Tailscale은 내 기기끼리만 쓰는 사설 네트워크(tailnet)를 만든다. `tailscale serve`는 "이 관리 창구를 tailnet 안에만 보여 줘"라는 기능이다(`architecture-and-concepts.md` 4.2절).

**구성**: 노트북 쪽은 Tailscale 컨테이너(설치 없음). 관리 테스트 서버(`admin-test`, "admin ok"를 답함)는 Tailscale 컨테이너와 네트워크를 함께 써서, 노트북 바깥 포트는 하나도 열리지 않는다.

---

## 1. Tailscale 계정과 관리용 기기 (처음 한 번)

1. Tailscale 공식 사이트에서 계정을 만든다(개인 무료 요금제). Google·GitHub 등 기존 계정으로 로그인하는 방식이다.
2. **관리용 기기 1대**에 Tailscale 앱을 설치하고 같은 계정으로 로그인한다.
   - 휴대폰: 앱 스토어에서 Tailscale 설치
   - 또는 개발 PC: Tailscale 공식 사이트에서 Windows용 설치
   - 노트북에는 설치하지 않는다.
3. 관리 콘솔(https://login.tailscale.com/admin 또는 https://console.tailscale.com/admin)의 **Machines**에 그 기기가 보이면 된다.

## 2. HTTPS 켜기 (관리 콘솔, 처음 한 번)

`serve.json`은 tailnet 안에서 HTTPS(443)로 관리 창구를 연다. tailnet에 HTTPS 인증서 기능이 켜져 있어야 한다.

1. 관리 콘솔 **DNS** 페이지(https://console.tailscale.com/admin/dns)로 간다.
2. **MagicDNS**가 꺼져 있으면 켠다. MagicDNS는 tailnet 기기를 이름으로 부를 수 있게 하는 기능이다.
3. **HTTPS Certificates**에서 **Enable HTTPS**를 누른다.
   - 켜면 기기 이름이 Tailscale의 공개 인증서 기록에 남는다는 안내가 나온다. 기기 이름(`laterbox-server`)만 남고 관리 창구 내용이 공개되는 것은 아니다.

## 3. auth key 발급 (관리 콘솔)

auth key는 노트북의 Tailscale 컨테이너가 로그인 화면 없이 tailnet에 들어오게 하는 일회성 열쇠다.

1. 관리 콘솔 **Settings → Keys**(https://console.tailscale.com/admin/settings/keys) → **Generate auth key**.
2. 옵션:
   - **Reusable: 켬.** 컨테이너를 내렸다 올려도 다시 쓸 수 있다.
   - **Ephemeral: 끔.** 켜면 컨테이너를 내릴 때마다 기기가 지워진다.
   - Expiration(만료): 기본값을 둔다. 키가 만료돼도 이미 들어온 노트북 기기는 그대로 남는다.
   - Tags: 쓰지 않는다.
3. 만들어진 키(`tskey-`로 시작)를 복사한다. **비밀 값이다.** 채팅·문서·커밋에 붙이지 않는다.

## 4. 노트북 `.env` 채우기

```powershell
cd C:\laterbox-stage0
notepad .env
```
- `TS_AUTHKEY=` 뒤에 3절의 키를 붙인다.
- `TS_HOSTNAME=`은 `laterbox-server`로 쓴다(비워 두면 같은 이름이 기본값이다). tailnet에서 보일 노트북 쪽 이름이다.

## 5. 띄우기 (노트북)

1. Docker Desktop이 켜져 있는지 본다.
2. 관리 통로까지 함께 띄운다(`--profile admin`).
   ```powershell
   cd C:\laterbox-stage0
   docker compose --profile admin up -d
   docker compose --profile admin ps
   ```
   - `test-web`, `cloudflared`, `tailscale`, `admin-test` 네 개가 Up이면 된다.
3. Tailscale이 들어왔는지 본다.
   ```powershell
   docker compose logs tailscale --tail 30
   ```
   - 관리 콘솔 **Machines**에 `laterbox-server`가 생기면 성공이다.
4. 관리 콘솔에서 `laterbox-server`의 전체 이름을 확인한다. `laterbox-server.<tailnet 이름>.ts.net` 꼴이다. 이것이 관리 창구 주소다.

## 6. 확인 (완료 기준)

| 어디서 | 주소 | 기대 결과 |
|---|---|---|
| 관리용 기기(Tailscale 켬) | `https://laterbox-server.<tailnet 이름>.ts.net` | **admin ok** |
| 관리용 기기에서 Tailscale 앱을 끄고 | 같은 주소 | 열리지 않음 |
| 휴대폰 LTE(Tailscale 끔) | 같은 주소 | 열리지 않음 |
| 휴대폰 LTE | `https://laterbox.store/` | 테스트 페이지만(admin ok가 아님) |

- 위 네 가지 결과가 모두 기대대로면 통과다. 0단계 완료 기준인 "외부에서 테스트 페이지가 열리고, tailnet에서만 관리 포트 테스트 응답이 온다"가 충족된다.
- 첫 HTTPS 접속은 인증서를 받느라 몇 초~1분 걸릴 수 있다.

## 7. 끄기와 되돌리기

```powershell
cd C:\laterbox-stage0
docker compose --profile admin down
```
- named volume(`tailscale-state`)은 남는다. 그래서 다음에 켜면 같은 `laterbox-server`로 다시 들어온다.
- 프로젝트가 끝나면: `docker compose --profile admin down -v`(볼륨까지 삭제), 관리 콘솔 Machines에서 `laterbox-server` 삭제, Keys에서 키 폐기(Revoke), 관리용 기기의 Tailscale 앱은 원하면 삭제.

## 8. 막혔을 때

| 증상 | 확인할 것 |
|---|---|
| Machines에 `laterbox-server`가 안 생긴다 | `.env`의 `TS_AUTHKEY` 값, 키가 만료·폐기되지 않았는지, `docker compose logs tailscale` |
| `tailscale` 컨테이너가 계속 재시작된다 | 로그 문구를 Claude에게 알린다. 권한(`cap_add`)이 필요한 경우가 있다(미확인, 출처 절) |
| 주소가 열리지 않거나 인증서 오류 | 2절 HTTPS·MagicDNS가 켜졌는지, 관리용 기기의 Tailscale이 켜져 있는지 |
| 휴대폰에서 `DNS_PROBE_FINISHED_NXDOMAIN` (Tailscale 켬) | 크롬 보안 DNS가 특정 제공업체로, 또는 안드로이드 프라이빗 DNS가 호스트 이름으로 지정돼 있으면 `…ts.net`을 못 찾는다. 관리 주소를 쓸 때만 "현재 서비스 제공업체 사용"·"자동"으로 바꾼다(2026-12-22, Task 081) |
| 열리는데 `admin ok`가 아니고 오류 | `docker compose --profile admin ps`에서 `admin-test`가 Up인지 |

## 9. 기록할 것 (DEVLOG)

- 관리용 기기 종류(휴대폰/개발 PC), auth key 옵션(Reusable, Ephemeral 끔)
- 6절 표 네 줄의 실제 결과
- 실패했다면 증상·원인·해결
- **적지 않는 것**: auth key, tailnet 이름 전체 주소, 계정 이메일

## 출처

- Docker 매개변수(`TS_AUTHKEY`, `TS_STATE_DIR`, `TS_SERVE_CONFIG`는 폴더로 마운트): https://tailscale.com/docs/features/containers/docker/docker-params (context7 `/websites/tailscale`, 2026-12-11 확인)
- serve 프록시 대상은 `http://127.0.0.1`만 지원 → `admin-test`가 Tailscale 컨테이너 네트워크를 함께 쓰게 함(R-39): https://tailscale.com/docs/reference/tailscale-cli/serve
- auth key 옵션(Reusable, Ephemeral): https://tailscale.com/docs/features/access-control/auth-keys
- 미확인: Tailscale 컨테이너가 기본으로 userspace 네트워킹을 써서 추가 권한 없이 동작하는지(공식 문서는 userspace가 기본이라고 하나 이 구성으로 실행해 보지 않았다), 관리 콘솔 메뉴 이름의 현재 화면 표기, 개인 무료 요금제의 현재 조건.
- 이미지 태그(`tailscale/tailscale:v1.104.7`, `busybox:1.38.0`): Docker Hub 태그 목록, 2026-12-11 확인.
