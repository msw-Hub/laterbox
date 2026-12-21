# 가이드: Task 007 노트북의 Docker Desktop·WSL2 실행 환경 확인

이 문서는 ROADMAP Task 007을 개발자가 혼자 끝낼 수 있게 정리한 것이다. 노트북 서버에서 PostgreSQL, Ollama, 백엔드, cloudflared, Tailscale을 컨테이너로 돌릴 실행 환경을 확인한다.

- 근거: PRD IC-01(Windows 11 Home 유지, Docker Desktop만 사용), IC-02(WSL2 메모리 상한), IC-07(노트북 설정 최소화), IC-08·IC-09(cloudflared·Tailscale은 컨테이너로 실행)
- 결정(2026-12-11): 노트북은 개인용으로 계속 쓰므로 **설정을 새로 만들거나 바꾸지 않는다.** WSL2 메모리는 기본 상한(전체 메모리의 50%, 이 노트북은 16GB)을 쓰고 `.wslconfig`는 만들지 않는다.
- 어디서: **노트북 서버**
- 걸리는 시간: 이미 설치되어 있으면 10분

**용어**
- **WSL2**: Windows 안에서 리눅스를 돌리는 기능. Windows 11 Home에서 Docker Desktop은 WSL2 위에서 동작한다.
- **`.wslconfig`**: WSL2가 쓸 메모리·CPU 상한을 정하는 설정 파일. 사용자 폴더(`%UserProfile%`)에 둔다. **노트북의 WSL 전체(이 프로젝트 밖의 사용 포함)에 적용된다.** 없으면 메모리 상한은 전체 메모리의 50%다.

**바꾸지 않는 것**: Docker Desktop의 기존 설정(로그인 시 자동 시작 여부 포함), WSL 설정. 서버로 켤 때 Docker Desktop을 직접 실행하면 된다(Task 006 가이드 3절).

---

## 1. 설치되어 있는지 확인

```powershell
wsl --version
docker version
```

- 두 명령 모두 버전을 보여 주면 설치되어 있는 것이다. 2절로 간다.
- `docker version`의 Server 부분에서 오류가 나면 Docker Desktop이 꺼져 있는 것이다. 시작 메뉴에서 Docker Desktop을 실행하고, 창 왼쪽 아래가 **Engine running**이 될 때까지 기다린 뒤 다시 실행한다.
- 설치되어 있지 않으면 부록 A를 따른다.

## 2. 메모리 상한 확인 (완료 기준)

1. `.wslconfig`가 없는지 확인한다(`False`면 없음). 경로의 `\`를 빠뜨리지 않는다.
   ```powershell
   Test-Path "$env:USERPROFILE\.wslconfig"
   ```
   - `True`면 이미 만들어 둔 설정이 있는 것이다. 지우거나 고치지 말고 내용(`Get-Content "$env:USERPROFILE\.wslconfig"`)을 Claude에게 알린다.
2. 컨테이너가 쓸 수 있는 메모리를 확인한다(Docker Desktop이 Engine running 상태여야 한다).
   ```powershell
   docker run --rm alpine free -m
   ```
   - `Mem:` 줄의 `total`이 **약 15,000~16,000(MB)** 이면 기본 상한 16GB가 적용된 것이다.
3. 확인용으로 받은 `alpine` 이미지는 지워도 된다(선택): `docker image rm alpine:latest`

> 2026-12-11 실제 결과: `.wslconfig` 없음, `total` 15,774MB(used 828, available 14,737), Swap 4,096MB.

## 3. 막혔을 때

| 증상 | 확인할 것 |
|---|---|
| `open //./pipe/docker_engine: The system cannot find the file specified` | Docker Desktop이 꺼져 있다. 실행하고 Engine running을 기다린다. 메시지의 "elevated privileges(관리자 권한)"는 함께 나오는 안내라 관리자 창이 필요한 것은 아니다. 계속되면 `docker context ls` 결과를 Claude에게 알린다 |
| `Test-Path`가 늘 `False`인데 파일이 있는 것 같다 | 경로에 `\`가 있는지(`"$env:USERPROFILE\.wslconfig"`) |
| Docker Desktop이 "WSL 2 installation is incomplete"를 띄운다 | `wsl --update` 후 재부팅 |

## 4. 기록할 것 (DEVLOG)

결과를 Claude에게 알려 주면 DEVLOG에 정리한다. 버전은 `.claude/rules/versions.md`에 따라 기록한다.

- `wsl --version` 결과(WSL 버전), `docker version`의 Client·Server 버전, Docker Desktop 버전
- `.wslconfig` 유무, `docker run --rm alpine free -m`의 total 값
- **적지 않는 것**: Docker 계정 정보(로그인했다면)

---

## 부록 A. 설치되어 있지 않을 때

1. 관리자 PowerShell(시작 버튼 우클릭 → 터미널(관리자))에서 WSL을 설치하고 재부팅한다.
   ```powershell
   wsl --install
   ```
2. Docker 공식 사이트(https://www.docker.com/products/docker-desktop/)에서 **Docker Desktop for Windows**를 내려받아 설치한다. 설치 화면에서 WSL 2 사용이 선택되어 있는지 확인한다(Windows 11 Home은 Hyper-V가 없다). 가상 머신은 만들지 않는다(IC-01).
3. 설치 뒤 1절부터 한다.

## 부록 B. 메모리 상한을 바꿔야 할 때 (5단계 측정 뒤, 필요할 때만)

Ollama 측정(Task 072 등)에서 상한을 바꿔야 한다고 정해지면 그때 한다. 노트북의 WSL 전체에 적용되므로 프로젝트가 끝나면 지운다.

**만들기**
1. 메모장으로 파일을 만든다.
   ```powershell
   notepad "$env:USERPROFILE\.wslconfig"
   ```
2. 내용을 넣고 저장한다(값은 측정 결과로 정한다).
   ```ini
   [wsl2]
   memory=<정한 값>GB
   ```
3. 이름이 `.wslconfig.txt`로 저장되지 않았는지 본다: `Get-Item "$env:USERPROFILE\.wslconfig" | Select-Object Name, Extension`
4. 반영: Docker Desktop 종료(작업 표시줄 아이콘 우클릭 → Quit Docker Desktop) → `wsl --shutdown` → Docker Desktop 다시 실행 → 2절 2번으로 `total` 확인.

**되돌리기**
```powershell
Remove-Item "$env:USERPROFILE\.wslconfig"
wsl --shutdown    # Docker Desktop을 먼저 종료한 뒤
```

## 출처

- `.wslconfig` 위치·설정 항목·기본값(메모리 기본 50%), `wsl --shutdown` 후 반영: Microsoft WSL 문서 https://learn.microsoft.com/windows/wsl/wsl-config (context7 `/microsoftdocs/wsl`로 2026-12-11 확인)
- Docker Desktop 설치 화면·설정 메뉴 이름은 공식 문서로 다시 확인하지 않았다(미확인).
