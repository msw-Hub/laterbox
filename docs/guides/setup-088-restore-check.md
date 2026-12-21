# Task 088: NAS 백업으로 실제 복원해 보기

- 목표: NAS에 있는 백업으로 빈 DB를 되살릴 수 있음을 증명한다(PRD 7.2, 1.4의 핵심 검증 목표 3)
- 누가: 개발자. 1절은 **노트북 서버**, 2~4절은 **개발 PC**
- 언제: NAS가 켜져 있을 때(08~22시, 또는 직접 켠 상태)
- 흐름 설명: `docs/guides/backup-flow.md` 6절
- 개인키는 개발 PC에만 있다. 노트북으로 옮기지 않는다. 스크립트에는 **경로만** 넣는다

```
[노트북] 건수 기록 → 백업 1회 → 건수 다시 기록 (둘이 같으면 그 백업의 "정답")
   ↓ NAS
[개발 PC] .dump.age · .sha256 · 건수 파일을 내려받음
   ↓
[개발 PC] restore-check.ps1: 체크섬 → 임시 DB → 풀면서 복원 → 건수·샘플 비교 → 임시 DB 삭제
```

## 1. 노트북: 정답 건수와 백업 만들기

노트북 PowerShell(저장소 폴더)에서 한 번에 붙여 넣는다. 서버가 떠 있는 상태에서 한다.

```powershell
$q = @'
set time zone 'UTC'; select 'count,' || c.relname || ',' || (xpath('/row/n/text()', query_to_xml(format('select count(*) as n from public.%I', c.relname), false, true, '')))[1]::text from pg_class c join pg_namespace s on s.oid = c.relnamespace where s.nspname = 'public' and c.relkind in ('r', 'p') union all select 'sample,articles:' || a.id || ',' || md5(a::text) from (select * from articles order by id desc limit 3) a order by 1;
'@
$q | docker compose -f infra/docker-compose.yml exec -T db sh -c 'psql -U $POSTGRES_USER -d laterbox -q -At' > backups/counts-before.txt
powershell -NoProfile -ExecutionPolicy Bypass -File infra/scripts/backup.ps1
$q | docker compose -f infra/docker-compose.yml exec -T db sh -c 'psql -U $POSTGRES_USER -d laterbox -q -At' > backups/counts-after.txt
if (Compare-Object (Get-Content backups/counts-before.txt) (Get-Content backups/counts-after.txt)) { '건수가 바뀜: 다시 하기' } else { '건수 같음: 정답으로 씀' }
```

- 위 SQL은 `infra/scripts/restore-check.ps1` 안의 것과 같다. 표별 건수와, 최근 글 3개의 행 전체를 md5 지문으로 바꾼 값을 낸다. 본문이나 개인정보는 나오지 않는다.
- 마지막 줄이 `건수 같음`이면 백업하는 동안 데이터가 바뀌지 않은 것이다. `건수 바뀜`이면 (요약·저장이 그사이 돌았다는 뜻) 다시 한다.
- `backup.ps1` 화면의 `백업 성공: laterbox-<날짜>-<시각>.dump.age` 이름을 적어 둔다.
- `backups/counts-before.txt`를 개발 PC로 옮긴다. 비밀 값이 없는 파일이라 NAS 백업 폴더에 같이 올려도 된다(탐색기로 복사, 이름 예: `counts-<백업 이름>.txt`). 다른 방법이 편하면 그것을 써도 된다.

## 2. 개발 PC: 파일 내려받기

1. 개발 PC에 빈 폴더를 만든다. 예: `$env:USERPROFILE\Downloads\laterbox-restore`
2. NAS 백업 폴더에서 1절의 백업 이름으로 된 **두 파일**(`.dump.age`, `.dump.age.sha256`)과 건수 파일을 이 폴더로 복사한다. 평소 개발 PC에서 NAS에 들어가는 방법을 쓴다.
3. 걸린 시간을 재려면 복사를 시작한 시각을 적어 둔다(PRD 7.2 "소요 시간").

## 3. 개발 PC: 복원 확인 실행

개발 PC PowerShell(저장소 폴더, develop 최신)에서 실행한다. Docker Desktop이 켜져 있어야 한다.

```powershell
# 백업 이미지가 없으면 한 번 만든다(age와 pg_restore가 들어 있다)
docker compose -f infra/docker-compose.yml --profile backup build backup

$dir = "$env:USERPROFILE\Downloads\laterbox-restore"
$backup = (Get-ChildItem "$dir\laterbox-*.dump.age").FullName
powershell -NoProfile -ExecutionPolicy Bypass -File infra/scripts/restore-check.ps1 `
    -BackupFile $backup `
    -KeyFile "$env:USERPROFILE\laterbox-keys\laterbox-backup-pq.key" `
    -ExpectedCounts (Get-ChildItem "$dir\counts-*.txt").FullName
"종료 코드: $LASTEXITCODE"
```

- 폴더에 `.dump.age`가 하나만 있어야 한다. 여러 개면 `$backup`에 전체 경로를 직접 넣는다.
- 개인키 경로는 Task 084에서 만든 위치다. 스크립트는 키를 열어 보지 않고 임시 컨테이너에 읽기 전용으로만 연결한다.
- 개발용 DB(`laterbox-db-1`)는 건드리지 않는다. 별도 임시 DB(`laterbox-restore-db`)를 띄웠다가 끝나면 지운다.

### 기대 결과

| 단계 | 화면 |
|---|---|
| 체크섬 | `[정보] 체크섬 일치: laterbox-… (… 바이트)` |
| 임시 DB | `[정보] 빈 임시 DB를 띄웠습니다` |
| 복원 | `[정보] 복호화·복원을 마쳤습니다: …초` |
| 비교표 | 모든 `count:` 줄과 `sample:` 3줄이 `일치`. `spring_session`·`spring_session_attributes` 두 줄만 `제외(세션 데이터는 백업하지 않음)` |
| 끝 | `[정보] 복구 확인 끝 (전체 …초). 임시 DB는 지웠습니다`, 종료 코드 `0` |

- 세션 표는 Task 085 결정으로 구조만 백업하므로 복원 쪽이 0이다. 복구하면 모두 다시 로그인하게 된다(의도).

### 실패할 때

| 화면 | 뜻 |
|---|---|
| `표시 파일(.sha256)의 형식이 올바르지 않거나…` | 표시 파일을 다른 도구로 열어 저장했거나(줄 끝이 바뀜) 다른 백업의 것을 가져왔다. NAS에서 다시 복사 |
| `백업 파일 체크섬이 표시 파일과 다릅니다` | 내려받는 중 깨졌다. 다시 복사. 계속 다르면 그 백업은 쓰지 않는다 |
| `복호화·복원에 실패했습니다` + `no identity matched` | 키가 다르다. 경로 확인 |
| 비교표에 `불일치` | 1절의 건수 파일이 다른 백업 것이거나, 백업 중 데이터가 바뀌었다. 1절부터 다시 |

## 4. 끝나면

- `Downloads\laterbox-restore` 폴더를 지운다(잠긴 파일이라 남아도 위험하지는 않지만 쌓이지 않게).
- 노트북의 `backups/counts-*.txt`도 지운다.
- 개발 PC 세션에 알릴 것: 비교표의 결과 열(일치·제외·불일치 개수), 복원 초, 전체 초, 내려받기를 포함한 대략의 전체 시간, 백업 크기
