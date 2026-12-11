# 가이드: Task 007 노트북에 Docker Desktop과 `.wslconfig` 설정

이 문서는 ROADMAP Task 007을 개발자가 혼자 끝낼 수 있게 정리한 것이다. 노트북 서버에서 PostgreSQL, Ollama, 백엔드를 컨테이너로 돌리기 위한 실행 환경을 만든다.

- 근거: PRD IC-01(Windows 11 Home 유지, Docker Desktop만 사용), IC-02(WSL2 메모리 상한), 1.3(실행 환경)
- 어디서: **노트북 서버**
- 걸리는 시간: 30~60분(재부팅 포함)

**용어**
- **WSL2**: Windows 안에서 리눅스를 돌리는 기능. Windows 11 Home에서 Docker Desktop은 WSL2 위에서 동작한다.
- **`.wslconfig`**: WSL2가 쓸 메모리·CPU 상한을 정하는 설정 파일. 사용자 폴더(`%UserProfile%`)에 둔다. 이 값이 Docker 컨테이너 전체가 쓸 수 있는 메모리 상한이 된다.

---

## 1. WSL2 준비

1. 관리자 PowerShell을 연다(시작 버튼 우클릭 → 터미널(관리자)).
2. WSL을 설치하거나 최신으로 올린다.
   ```powershell
   wsl --install      # 처음이면 설치. 이미 있으면 안내만 나온다
   wsl --update       # 최신 버전으로
   ```
3. 설치 안내가 나오면 **재부팅**한다.
4. 재부팅 후 버전을 확인한다. `WSL 버전`이 표시되면 된다.
   ```powershell
   wsl --version
   ```

## 2. Docker Desktop 설치

1. Docker 공식 사이트(https://www.docker.com/products/docker-desktop/)에서 **Docker Desktop for Windows**를 내려받는다.
2. 설치 화면에서 **"Use WSL 2 instead of Hyper-V"**(WSL 2 사용)가 선택되어 있는지 확인하고 설치한다. Windows 11 Home은 Hyper-V가 없으므로 WSL 2가 기본이다.
3. 설치 후 Docker Desktop을 실행하고 약관에 동의한다. 로그인(Docker 계정)은 하지 않아도 된다.
4. Docker Desktop **Settings(톱니바퀴)** 에서 확인·설정한다.
   - General → **Use the WSL 2 based engine**: 켜짐
   - General → **Start Docker Desktop when you sign in to your computer**: **켜기** (재부팅 후 로그인하면 Docker가 자동으로 켜진다, IC-04)
5. 가상 머신(VirtualBox, Hyper-V VM 등)은 만들지 않는다(IC-01).

## 3. `.wslconfig`로 메모리 상한 설정

노트북 RAM은 32GB다. 상한이 없으면 WSL2가 기본으로 전체 메모리의 절반까지 쓴다. PRD는 **약 16GB에서 시작**해 측정값을 보고 조정한다(5단계).

1. PowerShell(관리자 아니어도 됨)에서 메모장으로 파일을 연다. 없으면 새로 만들지 묻는다 → **예**.
   ```powershell
   notepad "$env:USERPROFILE\.wslconfig"
   ```
2. 아래 내용을 붙여 넣고 저장한다.
   ```ini
   # laterbox 노트북 서버: WSL2(= Docker 컨테이너 전체) 자원 상한
   [wsl2]
   memory=16GB
   ```
   - `processors`(CPU 수)와 `swap`은 넣지 않는다(기본값 사용). 측정 후 필요하면 5단계에서 조정한다.
3. 파일 이름이 `.wslconfig.txt`로 저장되지 않았는지 확인한다. 아래 명령이 파일을 찾고 `Extension`이 `.wslconfig`여야 한다.
   ```powershell
   Get-Item "$env:USERPROFILE\.wslconfig" | Select-Object Name, Extension, Length
   ```
   - `.txt`가 붙었으면: `Rename-Item "$env:USERPROFILE\.wslconfig.txt" .wslconfig`

## 4. 설정 반영

`.wslconfig`는 WSL2가 다시 시작될 때만 읽힌다.

1. 작업 표시줄의 Docker 아이콘 우클릭 → **Quit Docker Desktop**.
2. PowerShell에서 WSL2를 완전히 끈다.
   ```powershell
   wsl --shutdown
   ```
3. 약 10초 뒤 Docker Desktop을 다시 실행하고, 아이콘이 "Engine running"(실행 중)이 될 때까지 기다린다.

## 5. 제대로 됐는지 확인 (완료 기준)

```powershell
docker info --format "{{.ServerVersion}} / 메모리: {{.MemTotal}}"
docker run --rm alpine free -m
```

- 첫 명령이 오류 없이 버전과 메모리(바이트)를 보여 주면 Docker가 동작하는 것이다.
- 두 번째 명령 결과의 `Mem:` 줄 `total`이 **약 15,000~16,000(MB)** 이면 16GB 상한이 반영된 것이다. 32GB의 절반인 16GB와 겹치므로, 상한이 실제로 먹는지 확실히 보고 싶으면 잠깐 `memory=12GB`로 바꿔 4절을 다시 하고 `total`이 약 12,000으로 줄어드는지 본 뒤 16GB로 되돌린다(선택).
- `alpine` 이미지는 확인용으로만 받는다. 확인이 끝나면 지워도 된다: `docker image rm alpine`

## 6. 막혔을 때

| 증상 | 확인할 것 |
|---|---|
| `wsl --install`이 가상화 오류를 낸다 | BIOS에서 가상화(Intel VT-x)가 켜져 있는지. 작업 관리자 → 성능 → CPU → "가상화: 사용" 확인 |
| Docker Desktop이 "WSL 2 installation is incomplete"를 띄운다 | `wsl --update` 후 재부팅 |
| `docker info`가 연결 오류 | Docker Desktop이 아직 시작 중. 아이콘이 실행 중이 될 때까지 대기 |
| `free -m`의 total이 그대로다 | `.wslconfig` 위치·이름(3-3), Docker 종료 후 `wsl --shutdown`을 했는지 |

## 7. 기록할 것 (DEVLOG)

결과를 Claude에게 알려 주면 DEVLOG에 정리한다. 버전은 `.claude/rules/versions.md`에 따라 기록한다.

- `wsl --version` 결과(WSL 버전), `docker version`의 Client·Server 버전, Docker Desktop 버전
- `.wslconfig` 내용(`memory=16GB`)
- `docker run --rm alpine free -m`의 total 값
- **적지 않는 것**: Docker 계정 정보(로그인했다면)

## 출처

- `.wslconfig` 위치·설정 항목·기본값(메모리 기본 50%), `wsl --shutdown` 후 반영: Microsoft WSL 문서 https://learn.microsoft.com/windows/wsl/wsl-config (context7 `/microsoftdocs/wsl`로 2026-12-11 확인)
- Docker Desktop 설치 화면·설정 메뉴 이름은 공식 문서로 다시 확인하지 않았다(미확인). 이름이 다르면 Settings 검색창에 "WSL", "sign in"을 입력해 찾는다.
