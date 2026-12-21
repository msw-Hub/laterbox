# 복구 런북

노트북 서버가 고장 나거나 DB가 망가졌을 때, NAS의 암호화 백업으로 서비스를 되살리는 절차다(PRD 7.2, Task 089).
값(비밀번호, 키, 주소)은 이 문서에 적지 않는다. **어디에 보관하는지만** 적는다.

> 이 문서의 명령은 화면에서 복사할 때 깨지지 않도록 별표, 세로줄 두 개, 역슬래시를 쓰지 않는다(경로는 `/`). 고칠 때도 지킨다.

## 0. 언제 무엇을 하나

| 상황 | 할 일 | 서비스 영향 |
|---|---|---|
| 백업이 진짜로 되살아나는지 정기 확인 | 3절(개발 PC에서 임시 DB에 복원해 비교) | 없음 |
| 노트북을 새로 세우거나 DB 볼륨을 잃음 | 1절 확인 → 2절 → 4절 | 복구가 끝날 때까지 서비스 중단 |
| 오래된 백업 정리(월 1회) | 5절 | 없음 |

**되살리는 범위**: 백업에 들어 있는 것은 PostgreSQL DB 하나다. 나머지는 아래 원본에서 다시 만든다.

| 구성 요소 | 원본 | 복구 방법 |
|---|---|---|
| DB 데이터(글, 본문, 요약, 태그, 회원, 작업 큐, 한도 기록, Flyway 기록) | NAS 백업(`.dump.age`) | 4절 |
| 로그인 세션 | 백업하지 않는다(Task 085) | 복구 뒤 모두 다시 로그인 |
| 코드, Compose, 스크립트 | GitHub `main` | `git clone` |
| Docker 이미지 | 코드 | 다시 빌드 |
| AI 모델 | Ollama 저장소 | 다시 내려받기 |
| 설정 값 `infra/.env` | 1절 표의 보관 위치 | 보관본에서 다시 만든다 |

## 1. 보관 위치 (복구 전에 미리 갖춰 둘 것)

복구는 아래 네 가지가 있어야 시작할 수 있다. 하나라도 없으면 복구가 막힌다. 평소에 한 번씩 있는지 확인한다.

| 무엇 | 보관 위치 | 없으면 |
|---|---|---|
| age 개인키(백업을 푸는 열쇠) | ① 개발 PC 사용자 폴더 아래 전용 폴더(저장소·OneDrive 밖) ② 비밀번호 관리자 보안 메모. 노트북과 NAS에는 두지 않는다(PRD 7.1, Task 084) | 백업을 영영 풀 수 없다 |
| `infra/.env` 전체 내용 | ① 비밀번호 관리자 보안 메모 ② 개발 PC 사용자 폴더 아래 전용 폴더(저장소·OneDrive 밖). 2026-12-22 개발자가 둠. 노트북의 `infra/.env`가 사용 중인 원본이다. 메신저·메일에는 두지 않는다 | DB 비밀번호, 공개키, 터널 토큰 등을 다시 만들어야 한다 |
| NAS 백업 전용 계정 비밀번호 | 비밀번호 관리자(2026-12-22 확인). 노트북에는 Windows 자격 증명으로만 저장되어 있어 새 노트북에서는 다시 넣는다 | NAS에서 백업을 내려받거나 노트북이 올릴 수 없다 |
| GitHub, Cloudflare, Tailscale 계정 | 개발자 계정 | 코드·공개 주소·관리 통로를 되살릴 수 없다 |

**`.env`를 바꿀 때마다 두 사본을 함께 고친다 (노트북, 개발자)**: 메모장으로 `infra/.env`를 열어 전체를 복사해 보안 메모와 개발 PC 사본을 바꾼다. 채팅·문서·메일에는 붙이지 않는다. 메모가 옛 값이면 복구한 서비스가 터널·관리 통로·백업에 연결되지 않는다.

```powershell
notepad infra/.env
```

## 2. 백업 고르기

1. NAS는 08:00~22:00에만 켜져 있다(IC-10). 이 시간 안에 한다.
2. NAS 백업 폴더에서 가장 최근의 **짝**을 고른다. 짝은 같은 이름의 `laterbox-<날짜>-<시각>.dump.age`와 `.dump.age.sha256` 두 파일이다.
   - `.sha256`이 없는 `.dump.age`는 올리는 중 끊긴 파일일 수 있다. 쓰지 않는다(PRD 7.1).
   - 이름의 시각은 한국 시간이다.
3. 두 파일을 복구할 PC로 복사한다. 아래 4-5에서 체크섬을 확인한다.

## 3. 정기 확인: 백업이 되살아나는지 (개발 PC, 서비스 영향 없음)

`docs/guides/setup-088-restore-check.md`를 따른다. 노트북에서 백업 앞뒤 건수를 기록하고, 개발 PC의 임시 DB에 복원해 표별 건수와 최근 글 3개의 지문을 비교한다. 임시 DB는 끝나면 데이터 볼륨까지 지운다.

## 4. 전체 복구: 노트북을 새로 세울 때

순서가 중요하다. **db만 먼저 켜서 비어 있는 상태로 복원하고, 그 뒤에 api를 켠다.** api를 먼저 켜면 Flyway가 빈 표를 만들어 복원이 충돌한다.

```
4-1 노트북 준비 → 4-2 코드 받기 → 4-3 .env 되살리기 → 4-4 이미지 빌드
→ 4-5 백업 가져와 체크섬 확인 → 4-6 db만 켜기 → 4-7 복원(개인키 잠깐 사용) → 4-8 개인키 지우기
→ 4-9 건수 확인 → 4-10 AI 모델 받기 → 4-11 서비스 켜기 → 4-12 통로·백업 예약 되살리기 → 4-13 기록
```

### 4-1. 노트북 준비

- 전원 옵션과 Wi-Fi: `docs/guides/setup-006-laptop-server.md` 2~3절. 서버로 쓸 때는 "laterbox 서버" 전원 옵션이어야 절전으로 끊기지 않는다.
- Docker Desktop: `docs/guides/setup-007-docker-wsl.md`.

### 4-2. 코드 받기

`docs/guides/setup-081-laptop-deploy.md` 2절(처음 한 번). `main`을 받는다.

### 4-3. `.env` 되살리기

비밀번호 관리자의 보안 메모 내용을 `infra/.env`로 붙여 넣는다(1절). 값이 화면에 나오지 않게 이름만 확인한다.

```powershell
notepad infra/.env
Select-String -Path infra/.env -Pattern '^[A-Z_]+=' | ForEach-Object { ($_.Line -split '=')[0] }
```

- 보안 메모가 없으면 `docs/guides/setup-081-laptop-deploy.md` 3절 표대로 새로 만든다. 이때 `DB_PASSWORD`는 새로 정해도 된다(복원은 새 DB에 하므로). `BACKUP_AGE_RECIPIENT`는 개인키에서 다시 얻는다(`age-keygen -y`).

### 4-4. 이미지 빌드

```powershell
docker compose -f infra/docker-compose.yml --profile server build
docker compose -f infra/docker-compose.yml --profile backup build backup
```

### 4-5. 백업 가져와 체크섬 확인

1. 빈 폴더를 만든다(git 무시 폴더 `backups/` 아래).
   ```powershell
   New-Item -ItemType Directory -Path backups/restore -Force | Out-Null
   ```
2. 2절에서 고른 짝 **한 쌍만** 탐색기로 이 폴더에 복사한다.
3. 파일 수, 표시 파일 속 이름, 체크섬을 확인한다.

```powershell
$items = @(Get-ChildItem backups/restore | Where-Object { $_.Name.EndsWith('.dump.age') })
"백업 파일 수: $($items.Count)"
$backup = $items[0].FullName
$parts = (Get-Content -Raw ($backup + '.sha256')).Trim().Split(' ')
$got = (Get-FileHash -Algorithm SHA256 $backup).Hash.ToLower()
if ($parts[-1] -ne $items[0].Name) { '표시 파일의 이름이 다름: 멈춘다' } elseif ($parts[0] -ne $got) { '체크섬 다름: 멈추고 다른 백업을 고른다' } else { '체크섬 일치' }
```

- 백업 파일 수가 `1`이고 `체크섬 일치`여야 다음으로 간다. 수가 `1`이 아니면 폴더에 다른 파일이 있다. 고른 짝만 남긴다.

### 4-6. db만 켜기 (비어 있어야 한다)

```powershell
docker compose -f infra/docker-compose.yml up -d --wait db
docker compose -f infra/docker-compose.yml exec -T db sh -c 'psql -U $POSTGRES_USER -d laterbox -q -At -c "select count(1) from information_schema.tables where table_schema = current_schema()"'
```

- 마지막 숫자가 `0`이어야 한다(빈 DB). `0`이 아니면 이미 api가 표를 만들었거나 옛 데이터가 남은 것이다. 멈추고, 옛 데이터를 버려도 되는지 확인한 뒤 아래 **db 볼륨만 지우기**를 하고 4-6을 다시 한다.

**db 볼륨만 지우기** (4-6, 4-7 재시도, 6절에서 쓴다)

```powershell
docker rm -f -v laterbox-restore-run
docker compose -f infra/docker-compose.yml rm -s -f db
docker volume rm laterbox_db-data
```

- `docker rm`이 "No such container"라고 하면 남은 복원 컨테이너가 없는 것이다. 그대로 넘어간다.
- `docker compose down -v`는 쓰지 않는다. AI 모델(`ollama-models`)과 Tailscale 기기 상태(`tailscale-state`) 볼륨까지 지운다.
- **역할과 확장**: DB 사용자(`DB_USERNAME`)는 db 컨테이너가 처음 켜질 때 관리자 권한으로 만든다. 표의 소유자는 복원할 때 이 사용자로 바뀐다(`--no-owner`). 지금(V1~V10) 쓰는 확장은 없다. 나중에 확장(`pg_trgm` 등)을 쓰게 되면 `pg_dump`가 확장 생성 문장을 백업에 넣고, 관리자 권한인 이 사용자로 복원되므로 따로 만들 필요가 없다.

### 4-7. 복원 (개인키를 잠깐 노트북에 둔다)

개인키의 보관 장소는 1절의 두 곳이고, 노트북에는 두지 않는다(PRD 7.1). 노트북은 인터넷에 열린 서버라, 침해되었을 때 키까지 있으면 NAS의 모든 백업을 풀 수 있기 때문이다. 복원은 노트북의 DB에 해야 하므로 보관본에서 **복사본을 잠깐** 가져와 쓰고 4-8에서 바로 지운다. 보관본은 그대로 남는다.

1. 비밀번호 관리자에서 개인키 보안 메모 내용을 복사한 뒤, 클립보드 내용을 바로 파일로 쓴다. 메모장을 거치지 않는다(메모장은 닫은 탭 내용을 따로 저장해 두고, `.txt`를 붙여 저장할 수 있다). 저장소 폴더 안에 두지 않는다.
   ```powershell
   $key = 'C:/laterbox-key-temp/restore.key'
   New-Item -ItemType Directory -Path C:/laterbox-key-temp -Force | Out-Null
   Get-Clipboard -Raw | Set-Content -Encoding ascii $key
   Set-Clipboard -Value ' '
   Test-Path $key -PathType Leaf
   ```
   - `True`여야 한다. 키 내용은 화면에 내지 않는다(`Get-Content`로 열지 않는다).
2. 복원한다. 복원 컨테이너에 개인키와 백업 파일을 읽기 전용으로만 연결한다.

```powershell
docker compose -f infra/docker-compose.yml --profile backup run --rm -T --name laterbox-restore-run -v "${key}:/run/restore/key:ro" -v "${backup}:/run/restore/backup.age:ro" --entrypoint bash backup -c 'set -euo pipefail; age -d -i /run/restore/key /run/restore/backup.age | pg_restore --no-owner --no-privileges --exit-on-error -h db -U "$DB_USERNAME" -d laterbox'
"복원 종료 코드: $LASTEXITCODE"
```

- 종료 코드가 `0`이어야 한다. 아니면 4-8로 키를 먼저 지우고 오류를 본다. 다시 할 때는 4-6의 **db 볼륨만 지우기**를 하고 4-6부터 한다(반쯤 복원된 DB에 다시 넣으면 충돌한다).
- 평문은 파일로 남지 않는다. 복호화한 내용은 컨테이너 안 파이프로 바로 `pg_restore`에 들어간다(PRD 7.1).

### 4-8. 개인키 지우기

```powershell
Remove-Item -Recurse -Force C:/laterbox-key-temp
Test-Path C:/laterbox-key-temp
```

- `False`가 나와야 한다. 휴지통을 거치지 않는다.
- Windows 클립보드 기록(`Win + V`)을 켜 두었다면 기록 창에서 개인키 항목을 지우거나 "모두 지우기"를 누른다. 기록에 남아 있으면 노트북에 키가 남은 것이다.
- 비밀번호 관리자의 "클립보드 자동 비우기"가 켜져 있어도 기록 창은 따로 지워야 한다.

### 4-9. 건수 확인

표별 건수와 최근 글 3개의 지문을 본다. SQL은 `docs/guides/setup-088-restore-check.md` 1-1, `infra/scripts/restore-check.ps1`과 같다.

```powershell
$q = @'
set time zone 'UTC'; select concat('count,', c.relname, ',', (xpath('/row/n/text()', query_to_xml(format('select count(1) as n from public.%I', c.relname), false, true, '')))[1]) from pg_class c join pg_namespace s on s.oid = c.relnamespace where s.nspname = 'public' and c.relkind in ('r', 'p') union all (select concat('sample,articles:', a.id, ',', md5(a::text)) from articles a order by a.id desc limit 3) order by 1;
'@
$q | docker compose -f infra/docker-compose.yml exec -T db sh -c 'psql -U $POSTGRES_USER -d laterbox -q -At'
```

- `articles`, `users` 건수가 0이 아니고, `spring_session` 두 표는 0이어야 한다.
- 고장 전 건수 기록이 있으면 비교한다. 없으면 최근 글 지문 대신 4-11에서 화면으로 최근 글을 확인한다.

### 4-10. AI 모델 받기 (api보다 먼저)

복원된 DB에는 고장 때 끝나지 않은 요약 작업이 남아 있을 수 있다. 모델이 없는 채로 api를 켜면 api가 그 작업을 바로 집어 실패로 끝낸다(2026-12-22 연습에서 확인: 재시도가 남지 않은 요약 작업 하나가 "작업 최종 실패"로 끝남). 그래서 ollama만 먼저 켜서 모델을 받는다.

```powershell
docker compose -f infra/docker-compose.yml up -d ollama
docker compose -f infra/docker-compose.yml exec ollama ollama pull gemma4:e4b
docker compose -f infra/docker-compose.yml exec ollama ollama list
```

- `.env`에서 `OLLAMA_MODEL`을 바꿨다면 그 이름으로 받는다. 용량이 커서 시간이 걸린다(`setup-081-laptop-deploy.md` 6절).

### 4-11. 서비스 켜기

켜기 전에 통로 두 가지를 먼저 확인한다(`setup-081-laptop-deploy.md` 3~5절).

1. **Tailscale 옛 기기 지우기**: 관리 콘솔 > Machines에서 고장 난 노트북의 기기(`laterbox-server`)를 지운다. 남아 있으면 새 기기가 `laterbox-server-1`처럼 다른 이름을 받고, `.env`의 `ADMIN_ALLOWED_ORIGINS`와 달라져 관리 로그인이 403이 된다.
2. **`TS_AUTHKEY` 만료 확인**: 보안 메모의 키가 만료됐으면 관리 콘솔에서 새로 발급해 `.env`(와 두 사본)에 넣는다.

```powershell
docker compose -f infra/docker-compose.yml --profile server up -d
docker compose -f infra/docker-compose.yml --profile server ps
docker compose -f infra/docker-compose.yml --profile server logs --tail 30 api cloudflared tailscale admin-relay
```

- cloudflared는 연결 등록 문구, tailscale은 로그인 성공, admin-relay는 `[emerg]`가 없어야 한다.

- api 로그에 Flyway 오류가 없어야 한다. 복원된 `flyway_schema_history`가 있으므로 새로 적용할 마이그레이션이 없거나, `main`이 더 새 버전이면 그만큼만 적용된다.
- 관리자 계정과 데모 글은 이미 있으므로 새로 만들어지지 않는다.
- 공개 주소로 로그인해 최근 글과 요약이 보이는지 확인한다. 세션은 복원되지 않으므로 모든 사용자가 다시 로그인한다.

### 4-12. 통로·백업 예약 되살리기

| 할 일 | 문서 |
|---|---|
| Cloudflare 터널 대상 확인, Tailscale 새 기기 이름이 `ADMIN_ALLOWED_ORIGINS`와 같은지 | `setup-081-laptop-deploy.md` 4~5절 |
| 복구에 쓴 백업 파일 정리 | `Remove-Item -Recurse -Force backups/restore` (다음 복구 때 옛 파일이 섞이지 않게) |
| NAS 자격 증명 저장(`cmdkey`) | `docs/guides/setup-086-laptop-backup.md` 1절 |
| 백업 첫 실행과 매일 예약 등록 | `setup-086-laptop-backup.md` 3절, 6절 |

### 4-13. 기록

`docs/DEVLOG.md`에 날짜, 고른 백업 이름, 4-7 복원 시간, 4-9 건수, 걸린 전체 시간, 막힌 곳을 남긴다.

**연습 기록 (2026-12-22, 개발 PC)**: 개발 DB를 임시 키로 백업한 뒤, 따로 띄운 빈 프로젝트(`-p laterbox-drill`)에 4-5~4-11 명령 그대로 복원했다. 체크섬 일치, 빈 DB 표 0개, 복원 1.1초, 건수·최근 글 지문이 세션 두 표(복원 쪽 0건)를 빼고 모두 같음, api 기동 때 Flyway "10개 검증, 적용할 것 없음", 4-5부터 api 기동까지 약 49초(모델 받기·통로 제외). 노트북에서 실제 키로 한 기록은 Task 088 증명 때 더한다.

## 5. 오래된 백업 정리 (월 1회, NAS 관리자 계정)

- 보관: 최근 30일치(30개). Task 084 결정.
- 백업 스크립트와 백업 전용 계정은 지우지 않는다(지울 권한도 없다). 정리는 개발자가 NAS 관리 화면에 관리자 계정으로 들어가 직접 한다.
- 30일 지난 `.dump.age`와 짝 `.sha256`을 **함께** 지운다. 하나만 남기지 않는다.
- 가장 최근 짝은 날짜와 상관없이 지우지 않는다(백업이 한동안 멈췄을 때 대비).
- NAS 스냅샷에도 남으므로 완전히 사라지는 시점은 스냅샷 보관 기간을 따른다.

## 6. 막혔을 때

| 증상 | 확인할 것 |
|---|---|
| `age: error: no identity matched any of the recipients` | 다른 키다. 1절의 개인키 보관본이 백업할 때의 공개키(`BACKUP_AGE_RECIPIENT`)와 짝인지 본다 |
| `pg_restore: error: ... already exists` | DB가 비어 있지 않았다. 4-6의 db 볼륨만 지우기를 하고 4-6부터 |
| 복원 명령이 `laterbox-restore-run` 이름 충돌로 멈춤 | 앞 시도가 남긴 컨테이너다. 4-6의 db 볼륨만 지우기를 하고 4-6부터 |
| api가 Flyway 검증 오류로 멈춤 | 복원한 DB보다 오래된 `main`을 받은 경우다. 최신 `main`을 받는다 |
| NAS 폴더가 안 열림 | 08:00~22:00인지, NAS 자격 증명이 저장됐는지(`setup-086` 1절) |
