# Task 086·087: 노트북에서 백업 스크립트 첫 실행, 확인, 매일 자동 실행 등록

- 어디서: **노트북 서버**(PowerShell, 저장소 폴더), NAS(켜 둔 상태)
- 누가: 개발자. 명령을 실행하고 결과의 **성공·실패 여부만** 개발 PC 세션에 알린다. NAS 주소, 웹훅 주소, 공개키 값은 보내지 않는다
- 언제: 백업 기능이 들어간 `main`을 노트북에 받은 뒤. NAS 가동 시간(08~22시) 안이거나 NAS를 직접 켠 상태
- 흐름 설명: `docs/guides/backup-flow.md`

## 1. 준비 확인

| 준비 | 확인 방법 |
|---|---|
| `infra/.env`에 `BACKUP_AGE_RECIPIENT`, `BACKUP_NAS_DIR`, `BACKUP_DISCORD_WEBHOOK_URL` | 아래 명령. 값은 출력하지 않고 들어 있는지만 본다 |
| NAS 백업 계정이 Windows 자격 증명 관리자에 **NAS IP로** 저장됨 | 제어판 > 자격 증명 관리자 > Windows 자격 증명에 IP 항목이 있고 사용자 이름이 백업 계정 |
| 노트북 평소 Windows 계정으로 로그인 | 자격 증명을 저장한 그 계정 |

```powershell
# 값은 보이지 않고 "있음/없음"만 나온다
foreach ($k in 'BACKUP_AGE_RECIPIENT','BACKUP_NAS_DIR','BACKUP_DISCORD_WEBHOOK_URL') {
    $line = Select-String -Path infra/.env -Encoding UTF8 -Pattern ('^' + $k + '=.+') -Quiet
    if ($line) { "$k 있음" } else { "$k 없음" }
}
# NAS 폴더에 들어갈 수 있는지 (True여야 한다)
$p = ((Select-String -Path infra/.env -Encoding UTF8 -Pattern '^BACKUP_NAS_DIR=').Line -split '=', 2)[1].Trim().Trim('"', "'")
Test-Path -LiteralPath $p -PathType Container
```

- `BACKUP_NAS_DIR`은 `\\<NAS의 집 안 IP>\<백업 폴더>` 모양이다. 포트(`:5001` 등), `http://`, 끝의 `\`를 붙이지 않는다. 하위 폴더를 만들지 않고 공유 폴더 맨 위를 쓴다(백업 계정은 파일 쓰기만 된다).
- `False`면 경로 오타, NAS 꺼짐, 자격 증명 없음 중 하나다(5절).

## 2. 배포

- 먼저 전원 옵션을 "laterbox 서버"로 바꾼다(`setup-006-laptop-server.md` 3절). 평소 옵션이면 절전으로 요약·백업 도중 서버가 끊긴다(2026-12-22 실제로 겪음).

```powershell
git switch main
git pull --ff-only
docker compose -f infra/docker-compose.yml --profile server up -d --build
docker compose -f infra/docker-compose.yml --profile backup build backup
```

- 마지막 줄은 백업 이미지를 만든다. `up --build`는 이 이미지를 만들지 않으므로 배포할 때마다 함께 실행한다.

## 3. 첫 실행

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File infra/scripts/backup.ps1
"종료 코드: $LASTEXITCODE"
```

확인:

| # | 확인 | 기대 |
|---|---|---|
| 1 | 종료 코드 | `0` |
| 2 | 화면·로그 끝부분 | `[정보] 백업 성공: laterbox-<날짜>-<시각>.dump.age`, 그 뒤에 `[정보] 디스코드 알림을 보냈습니다` |
| 3 | NAS 폴더(탐색기로 `\\<IP>\<폴더>`) | 같은 이름의 `.dump.age`와 `.dump.age.sha256` 두 파일 |
| 4 | 노트북 `backups/` | `.dump.age` 파일이 남아 있지 않음(로컬은 지움) |
| 5 | 디스코드 채널 | `[laterbox] 백업 성공: …` 한 줄 |
| 6 | 서버 상태 | 서버를 띄워 둔 상태면 `docker compose -f infra/docker-compose.yml ps`에서 db·api가 그대로 Up |

로그 보기: `Get-Content backups/logs/backup-$(Get-Date -Format yyyy-MM).log -Encoding UTF8 -Tail 15`

## 4. 일부러 실패시키기 (PRD 7.1, ROADMAP Task 086 완료 기준)

NAS를 끄지 않는다(가족 공용). 아래는 모두 이번 PowerShell 창에서만 바뀌고 `.env`는 고치지 않는다.

### 4.1 NAS 접속 불가

```powershell
# 이 창에서만 NAS 경로를 없는 폴더로 바꾼다(환경 변수가 .env보다 먼저다)
$env:BACKUP_NAS_DIR = $p + '-no-such-folder'
powershell -NoProfile -ExecutionPolicy Bypass -File infra/scripts/backup.ps1
"종료 코드: $LASTEXITCODE"
Remove-Item Env:BACKUP_NAS_DIR
```

기대: 종료 코드 `1`, 로그 `[경고] 백업 실패: NAS 접속 불가`, **덤프를 만들지 않음**(로그에 "덤프" 줄이 없고 `backups/`에 파일 없음), 디스코드에 실패 한 줄.

### 4.2 Docker 꺼짐 → 켜질 때까지 기다림

노트북은 Docker Desktop이 자동으로 켜지지 않으므로(IC-04) 스크립트는 Docker가 꺼져 있으면 **최대 10분 기다린다**. 꺼졌다 켠 날 로그인 직후 도는 놓친 예약이 이 경우다.

1. 작업 표시줄의 Docker Desktop 아이콘 > **Quit Docker Desktop**(서버도 함께 멈춘다)
2. `powershell -NoProfile -ExecutionPolicy Bypass -File infra/scripts/backup.ps1` → 화면에 `[경고] Docker가 꺼져 있어 켜질 때까지 최대 10분 기다립니다`가 나온다
3. 그대로 두고 **Docker Desktop을 켠다**(10분 안에)
4. 기대: `[정보] Docker가 켜져 이어서 진행합니다` → `백업 성공`, `"종료 코드: $LASTEXITCODE"`가 `0`, 디스코드에 성공 한 줄
5. 서버를 다시 띄워야 하면 2절의 `up -d` 줄을 실행한다

- 10분 안에 켜지 않으면 `[오류] 백업 실패: Docker가 10분 안에 켜지지 않았습니다`, 종료 코드 `1`, 디스코드 실패 알림. 이 경우는 일부러 10분을 기다려 확인하지 않아도 된다(개발 PC에서 확인).

### 4.3 (선택) DB 준비 안 됨·덤프 실패

개발 PC에서 확인했다(공개키 비움 → `덤프·암호화에 실패했습니다(종료 코드 2)`, 스크립트가 켠 db는 다시 끔). 노트북에서는 생략해도 된다.

## 5. 막혔을 때

| 증상 | 확인 |
|---|---|
| `NAS 접속 불가`인데 NAS는 켜져 있음 | 1절 `Test-Path`가 `False`인지. 경로 오타(포트·`http://`·끝 `\`), 자격 증명이 **IP**로 저장됐는지(이름으로 저장하면 IP 접속에 쓰이지 않는다) |
| 탐색기·스크립트에서 오류 1219(다중 연결) | 같은 NAS IP에 다른 계정 연결이 있다. `net use`로 목록을 보고 그 연결을 끊는다. 다른 계정은 NAS **이름**으로 접속한다(`backup-flow.md` 4절) |
| `NAS 표시 파일(.sha256)을 쓰지 못했습니다` | 같은 이름의 표시 파일이 이미 있거나 권한 문제. 같은 초에 두 번 실행하지 않았는지 |
| `NAS 복사에 실패했습니다` | NAS 폴더 할당량(20GB)이 찼는지 DSM에서 확인. 오래된 백업 정리(월 1회) |
| 디스코드 알림이 안 옴 | 로그의 `디스코드 웹훅 주소 모양이 맞지 않아…`(주소 붙여 넣기 확인) 또는 `디스코드 알림을 보내지 못했습니다: … (HTTP 404)`(웹훅이 지워짐). 알림이 안 와도 백업 결과는 로그가 기준이다 |
| `다른 백업이 실행 중이라…` | 다른 창이나 작업 스케줄러가 돌고 있다. 끝난 뒤 다시 |
| 로그 한글이 깨짐 | `Get-Content … -Encoding UTF8`로 연다 |

## 6. 매일 자동 실행 등록 (Task 087)

3·4절이 통과한 뒤에 한다. **백업을 돌릴 평소 Windows 계정**(NAS 자격 증명을 저장한 계정)으로 로그인한 일반 PowerShell 창에서 실행한다. 관리자 창이 아니어도 된다.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File infra/scripts/register-backup-task.ps1
```

화면에 아래처럼 나오면 된다.

| 항목 | 기대 |
|---|---|
| 실행 시각 | 매일 19:00, 다음 실행이 오늘이나 내일 19:00 |
| 실행 계정 / 로그온 방식 | 지금 계정 / `Interactive`(로그온했을 때만, 비밀번호 저장 없음) |
| 놓친 예약 실행 | `True` |
| 시간 제한 / 겹칠 때 | `PT1H`(1시간) / `IgnoreNew` |
| 배터리에서 실행 | `True` |

바로 한 번 돌려 확인한다(19시를 기다리지 않음).

```powershell
Start-ScheduledTask -TaskName laterbox-backup
# 1~2분 뒤
Get-ScheduledTaskInfo -TaskName laterbox-backup | Select-Object LastRunTime, LastTaskResult
Get-Content backups/logs/backup-$(Get-Date -Format yyyy-MM).log -Encoding UTF8 -Tail 5
```

- `LastTaskResult`가 `0`이면 성공, `1`이면 실패다(로그에 이유). 화면에 창은 뜨지 않는다(숨김 실행).
- 작업 스케줄러 화면(시작 메뉴 > 작업 스케줄러 > 작업 스케줄러 라이브러리)에서도 `laterbox-backup`과 "마지막 실행 결과"를 볼 수 있다.
- 시각을 바꾸려면 `-Time 18:30`처럼 붙여 다시 실행한다(08:00~22:00만). 지우려면 `-Remove`를 붙인다.

### 6.1 Task 087 완료 확인 (그날 저녁·다음 날)

| # | 확인 | 기대 |
|---|---|---|
| 1 | 19시에 노트북이 켜져 로그인돼 있던 날 | 19:00쯤 로그에 성공 줄, NAS에 새 파일과 `.sha256`, 디스코드 성공 |
| 2 | 19시에 절전이었다가 22시 전에 깨워 잠금을 푼 날 | Docker가 켜진 채라 바로 돌아 성공 |
| 2-1 | 19시에 전원이 꺼져 있다가 22시 전에 켜고 로그인한 날 | 로그인 직후 돌기 시작해 Docker를 기다린다. **로그인 뒤 10분 안에 Docker Desktop을 켜면** 이어서 성공, 안 켜면 실패 알림(다음 날 19시에 다시 시도) |
| 3 | 22시 이후에 처음 켠 날 | 로그인 직후 돌아 `NAS 접속 불가` 실패, 디스코드 실패 알림. 다음 날 19시에 다시 시도 |

- 화면 잠금 상태도 로그인 상태라 1번에 해당한다. 재시작 뒤 로그인하지 않은 상태에서는 돌지 않는다(서버도 로그인해야 뜬다).

## 7. 끝나면 개발 PC 세션에 알릴 것

- 3절 확인 1~6, 4.1, 4.2, 6절 등록·바로 실행의 통과·실패(값은 빼고)
- 걸린 시간(로그의 시작~성공 시각), 백업 파일 크기
- 막힌 곳이 있었다면 증상과 로그의 고정 문구
