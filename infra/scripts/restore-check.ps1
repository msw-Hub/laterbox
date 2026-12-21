<#
NAS에서 가져온 백업으로 빈 DB에 실제 복원해 보고, 노트북에서 기록한 표별 건수·샘플과 비교한다(PRD 7.2, 1.4(3), Task 088).

개발 PC에서 개발자가 실행한다. 개인키는 경로만 받고, 읽기 전용으로 임시 컨테이너 안에만 연결한다(복사·출력하지 않는다).
  powershell -NoProfile -ExecutionPolicy Bypass -File infra\scripts\restore-check.ps1 `
      -BackupFile <...\laterbox-YYYYMMDD-HHMMSS.dump.age> -KeyFile <개인키 파일> -ExpectedCounts <노트북에서 만든 건수 파일>

흐름(자세한 설명은 docs/guides/setup-088-restore-check.md):
  표시 파일(.sha256) 모양·체크섬 확인 → 운영·개발 DB와 분리된 임시 PostgreSQL을 띄움(포트 없음, 외부로 나가지 않는 연결망)
  → backup 이미지 안에서 개인키로 풀면서 바로 pg_restore(풀린 덤프를 파일로 남기지 않음)
  → 표별 건수와 최근 글 3개의 행 지문(md5)을 노트북 기록과 비교 → 임시 컨테이너·연결망 삭제
종료 코드: 모두 일치 0, 하나라도 다르거나 실패 1.
#>
[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)][string]$BackupFile,   # NAS에서 복사해 온 .dump.age (같은 폴더에 .sha256이 있어야 한다)
    [Parameter(Mandatory = $true)][string]$KeyFile,      # age 개인키 파일 경로. 내용은 읽지 않고 컨테이너에 읽기 전용으로만 연결한다
    [Parameter(Mandatory = $true)][ValidateNotNullOrEmpty()][string]$ExpectedCounts  # 노트북에서 백업 앞뒤로 만든 건수 파일. 비교 없이는 복구 증명이 아니므로 필수다
)

$ErrorActionPreference = 'Stop'
$utf8NoBom = New-Object System.Text.UTF8Encoding $false

$dbImage = 'postgres:18.7'               # 운영 db와 같은 이미지(infra/docker-compose.yml)
$restoreImage = 'laterbox-backup:local'  # age와 pg_restore가 들어 있는 백업 이미지(Task 085)
$network = 'laterbox-restore-net'        # 복원 전용 연결망(--internal: 밖으로 나가지 않음)
$dbContainer = 'laterbox-restore-db'     # 복원 전용 임시 DB
$restoreContainer = 'laterbox-restore-run'  # 풀면서 복원하는 컨테이너(개인키가 연결됨). 중단돼도 이 이름으로 찾아 지운다
# 세션 표는 백업에서 데이터만 뺀다(Task 085). 그래서 복원 쪽에 표가 있고 0건일 때만 "제외"로 통과시킨다
$sessionTables = @('spring_session', 'spring_session_attributes')

# 표별 건수와 최근 글 3개의 행 지문을 한 열로 낸다. 내용 대신 md5만 내므로 본문·개인정보가 화면에 나오지 않는다.
# 행 지문은 시각을 글자로 바꾼 값이 들어가므로, DB마다 다른 시간대 설정에 흔들리지 않게 UTC로 맞춘다(-q로 SET 표시를 숨긴다).
# 노트북에서 쓰는 명령(docs/guides/setup-088-restore-check.md 1절)과 같은 SQL이어야 한다. 바꾸면 둘 다 바꾼다.
# 가이드를 화면에서 복사할 때 별표·세로줄·역슬래시가 꾸밈 기호로 사라진 일이 있어 이 세 글자를 쓰지 않는다(count(1), concat)
$countSql = "set time zone 'UTC'; select concat('count,', c.relname, ',', (xpath('/row/n/text()', query_to_xml(format('select count(1) as n from public.%I', c.relname), false, true, '')))[1]) from pg_class c join pg_namespace s on s.oid = c.relnamespace where s.nspname = 'public' and c.relkind in ('r', 'p') union all (select concat('sample,articles:', a.id, ',', md5(a::text)) from articles a order by a.id desc limit 3) order by 1;"

$script:failed = $false     # 하나라도 실패·불일치면 true
$script:succeeded = $false  # 비교까지 끝났는지. 중간에 끊기면(Ctrl+C) catch를 건너뛰므로 이 값으로 성공을 판단한다

# 결과 줄을 남긴다. 수준: 정보 / 경고 / 오류
function Write-Step([string]$level, [string]$message) {
    Write-Host ((Get-Date -Format 'HH:mm:ss') + ' [' + $level + '] ' + $message)
}

# 명령 인자 하나를 Windows 명령줄 규칙에 맞게 감싼다(공백·따옴표가 있을 때만)
function ConvertTo-ArgText([string]$arg) {
    if ($arg -eq '') { return '""' }
    if ($arg -notmatch '[\s"]') { return $arg }
    return '"' + ($arg -replace '"', '\"') + '"'
}

# docker를 실행해 종료 코드와 출력을 받는다. PowerShell 5.1의 오류 출력 감싸기를 피하려고 Process로 직접 실행한다(backup.ps1과 같은 방식)
function Invoke-Docker([string[]]$arguments, [int]$timeoutSeconds) {
    $argTexts = @()
    foreach ($arg in $arguments) { $argTexts += (ConvertTo-ArgText $arg) }
    $info = New-Object System.Diagnostics.ProcessStartInfo
    $info.FileName = 'docker'
    $info.Arguments = ($argTexts -join ' ')
    $info.UseShellExecute = $false
    $info.CreateNoWindow = $true
    $info.RedirectStandardOutput = $true
    $info.RedirectStandardError = $true
    $info.StandardOutputEncoding = $utf8NoBom
    $info.StandardErrorEncoding = $utf8NoBom
    $process = New-Object System.Diagnostics.Process
    $process.StartInfo = $info
    [void]$process.Start()
    $outTask = $process.StandardOutput.ReadToEndAsync()
    $errTask = $process.StandardError.ReadToEndAsync()
    try {
        if ($process.WaitForExit($timeoutSeconds * 1000)) {
            $process.WaitForExit()
            return [pscustomobject]@{ ExitCode = $process.ExitCode; StdOut = $outTask.Result; StdErr = $errTask.Result; TimedOut = $false }
        }
        # 시간을 넘기면 자식 프로그램까지 함께 끝낸다
        try { & taskkill.exe /T /F /PID $process.Id *> $null } catch { }
        return [pscustomobject]@{ ExitCode = -1; StdOut = ''; StdErr = ''; TimedOut = $true }
    } finally {
        $process.Dispose()
    }
}

# 건수·샘플 줄("count,표,N" / "sample,articles:번호,md5")을 이름 → 값 표로 바꾼다
function ConvertTo-CountTable([string[]]$lines) {
    $table = [ordered]@{}
    foreach ($raw in $lines) {
        $line = $raw.Trim()
        if ($line -eq '') { continue }
        $parts = $line.Split(',')
        if ($parts.Count -ne 3 -or ($parts[0] -ne 'count' -and $parts[0] -ne 'sample')) { continue }
        $table[$parts[0] + ':' + $parts[1]] = $parts[2]
    }
    return $table
}

# 임시 컨테이너와 연결망을 지운다(없으면 조용히 넘어간다).
# -v: postgres 이미지는 데이터 폴더를 익명 볼륨으로 두므로, 볼륨까지 지워야 복원된 평문 데이터가 디스크에 남지 않는다
function Remove-RestoreResources {
    [void](Invoke-Docker @('rm', '-f', '-v', $restoreContainer) 60)
    [void](Invoke-Docker @('rm', '-f', '-v', $dbContainer) 60)
    [void](Invoke-Docker @('network', 'rm', $network) 60)
}

# 확인 흐름 전체. 실패하면 $script:failed를 켜고 return으로 빠진다(스크립트 맨 위에서 return하면 종료 코드가 0이 되므로 함수로 감싼다)
function Invoke-RestoreCheck {
    # 1. 입력 파일을 확인한다
    $BackupFile = [System.IO.Path]::GetFullPath($BackupFile)
    $KeyFile = [System.IO.Path]::GetFullPath($KeyFile)
    $markerFile = $BackupFile + '.sha256'
    foreach ($path in @($BackupFile, $markerFile, $KeyFile)) {
        if (-not (Test-Path -LiteralPath $path -PathType Leaf)) {
            Write-Step '오류' ('파일이 없습니다: ' + [System.IO.Path]::GetFileName($path))
            $script:failed = $true
            return
        }
    }
    $name = [System.IO.Path]::GetFileName($BackupFile)
    if ($name -notmatch '^laterbox-\d{8}-\d{6}\.dump\.age$') {
        Write-Step '오류' '백업 파일 이름이 laterbox-YYYYMMDD-HHMMSS.dump.age 모양이 아닙니다'
        $script:failed = $true
        return
    }

    # 2. 표시 파일 모양을 확인한다: 소문자 64자 값, 공백 두 칸, 같은 파일 이름, LF로 끝(backup.ps1이 쓰는 형식)
    $markerText = [System.IO.File]::ReadAllText($markerFile, $utf8NoBom)
    $match = [regex]::Match($markerText, '^([0-9a-f]{64})  (\S+)\n$')
    if (-not $match.Success -or $match.Groups[2].Value -ne $name) {
        Write-Step '오류' '표시 파일(.sha256)의 형식이 올바르지 않거나 다른 파일을 가리킵니다'
        $script:failed = $true
        return
    }

    # 3. 실제 파일 체크섬이 표시 파일 값과 같아야 복원에 쓴다
    $actualHash = (Get-FileHash -LiteralPath $BackupFile -Algorithm SHA256).Hash.ToLowerInvariant()
    if ($actualHash -ne $match.Groups[1].Value) {
        Write-Step '오류' '백업 파일 체크섬이 표시 파일과 다릅니다. 이 파일로는 복원하지 않습니다'
        $script:failed = $true
        return
    }
    Write-Step '정보' ('체크섬 일치: ' + $name + ' (' + (Get-Item -LiteralPath $BackupFile).Length + ' 바이트)')

    # 4. Docker와 백업 이미지를 확인한다
    $r = Invoke-Docker @('image', 'inspect', $restoreImage, '--format', '{{.Id}}') 60
    if ($r.TimedOut -or $r.ExitCode -ne 0) {
        Write-Step '오류' ('Docker가 꺼져 있거나 백업 이미지(' + $restoreImage + ')가 없습니다. docker compose -f infra/docker-compose.yml --profile backup build backup')
        $script:failed = $true
        return
    }

    # 5. 지난번에 남은 임시 자원을 지우고, 분리된 연결망과 빈 DB를 띄운다.
    #    포트를 열지 않고 밖으로 나가지 않는 연결망이라 비밀번호 없이(trust) 접속하게 둔다. 끝나면 지운다
    Remove-RestoreResources
    $r = Invoke-Docker @('network', 'create', '--internal', $network) 60
    if ($r.ExitCode -ne 0) { Write-Step '오류' '복원 전용 연결망을 만들지 못했습니다'; $script:failed = $true; return }
    $r = Invoke-Docker @('run', '-d', '--name', $dbContainer, '--network', $network, '--network-alias', 'restoredb',
        '-e', 'POSTGRES_HOST_AUTH_METHOD=trust', '-e', 'POSTGRES_DB=laterbox', $dbImage) 300
    if ($r.TimedOut -or $r.ExitCode -ne 0) { Write-Step '오류' '임시 DB를 띄우지 못했습니다'; $script:failed = $true; return }

    # 6. 임시 DB 준비를 기다린다. 첫 초기화 중에는 소켓으로만 열려 있으므로 TCP(127.0.0.1)로 확인해야 진짜 준비다
    $ready = $false
    $deadline = (Get-Date).AddSeconds(90)
    while ((Get-Date) -lt $deadline) {
        $r = Invoke-Docker @('exec', $dbContainer, 'pg_isready', '-h', '127.0.0.1', '-U', 'postgres', '-d', 'laterbox') 30
        if (-not $r.TimedOut -and $r.ExitCode -eq 0) { $ready = $true; break }
        Start-Sleep -Seconds 2
    }
    if (-not $ready) { Write-Step '오류' '임시 DB가 90초 안에 준비되지 않았습니다'; $script:failed = $true; return }
    Write-Step '정보' '빈 임시 DB를 띄웠습니다'

    # 7. 개인키로 풀면서 바로 복원한다. 키와 백업은 읽기 전용으로만 연결하고, 풀린 덤프는 파일로 남지 않는다
    $restoreWatch = [System.Diagnostics.Stopwatch]::StartNew()
    $r = Invoke-Docker @('run', '--rm', '--name', $restoreContainer, '--network', $network,
        '-v', ($KeyFile + ':/run/restore/key:ro'), '-v', ($BackupFile + ':/run/restore/backup.age:ro'),
        '--entrypoint', 'bash', $restoreImage, '-c',
        'set -euo pipefail; age -d -i /run/restore/key /run/restore/backup.age | pg_restore --no-owner --no-privileges --exit-on-error -h restoredb -U postgres -d laterbox') 1800
    $restoreWatch.Stop()
    if ($r.TimedOut -or $r.ExitCode -ne 0) {
        Write-Step '오류' ('복호화·복원에 실패했습니다(종료 코드 ' + $r.ExitCode + '). 키가 맞는지 확인하세요')
        # pg_restore·age 오류 문구만 보여 준다(키 내용은 출력되지 않는다)
        foreach ($line in ($r.StdErr -split "`r?`n" | Select-Object -Last 5)) { if ($line.Trim()) { Write-Host ('    ' + $line) } }
        $script:failed = $true
        return
    }
    Write-Step '정보' ('복호화·복원을 마쳤습니다: ' + [math]::Round($restoreWatch.Elapsed.TotalSeconds, 1) + '초')

    # 8. 복원된 DB의 표별 건수와 최근 글 3개 지문을 낸다
    $r = Invoke-Docker @('exec', $dbContainer, 'psql', '-h', '127.0.0.1', '-U', 'postgres', '-d', 'laterbox', '-q', '-At', '-c', $countSql) 120
    if ($r.TimedOut -or $r.ExitCode -ne 0) { Write-Step '오류' '복원된 DB의 건수를 읽지 못했습니다'; $script:failed = $true; return }
    $restored = ConvertTo-CountTable ($r.StdOut -split "`r?`n")

    # 9. 노트북 기록과 비교한다
    #    (비교를 생략하는 길은 두지 않는다: 건수 파일 없이 끝나면 복구 증명이 아니다)
    # if (-not $ExpectedCounts) {
    #     Write-Step '경고' '비교할 건수 파일(-ExpectedCounts)이 없어 복원 결과만 보여 줍니다'
    #     foreach ($key in $restored.Keys) { Write-Host ('    ' + $key + ' = ' + $restored[$key]) }
    #     return
    # }
    if (-not (Test-Path -LiteralPath $ExpectedCounts -PathType Leaf)) {
        Write-Step '오류' '건수 파일이 없습니다'
        $script:failed = $true
        return
    }
    # PowerShell 5.1의 > 는 UTF-16으로 저장하므로 Get-Content로 인코딩을 알아서 읽는다
    $expected = ConvertTo-CountTable (Get-Content -LiteralPath $ExpectedCounts)
    if ($expected.Count -eq 0) {
        Write-Step '오류' '건수 파일에서 읽은 줄이 없습니다'
        $script:failed = $true
        return
    }
    Write-Host ''
    Write-Host ('{0,-44} {1,10} {2,10}  {3}' -f '항목', '노트북', '복원', '결과')
    $allKeys = @()
    foreach ($key in $expected.Keys) { $allKeys += $key }
    foreach ($key in $restored.Keys) { if ($allKeys -notcontains $key) { $allKeys += $key } }
    foreach ($key in $allKeys) {
        $want = '(없음)'
        $got = '(없음)'
        if ($expected.Contains($key)) { $want = $expected[$key] }
        if ($restored.Contains($key)) { $got = $restored[$key] }
        $tableName = $key.Substring($key.IndexOf(':') + 1)
        # 세션 표는 복원 쪽에 표가 있고 0건일 때만 통과. 표가 없거나 데이터가 들어갔으면(양쪽 건수가 같아도) 불일치
        if ($key.StartsWith('count:') -and $sessionTables -contains $tableName) {
            if ($restored.Contains($key) -and $got -eq '0') {
                $verdict = '제외(세션 데이터는 백업하지 않음)'
            } else {
                $verdict = '불일치'
                $script:failed = $true
            }
        } elseif ($want -eq $got) {
            $verdict = '일치'
        } else {
            $verdict = '불일치'
            $script:failed = $true
        }
        # 지문(md5)은 앞 8자만 보여 준다
        if ($key.StartsWith('sample:')) {
            if ($want.Length -gt 8) { $want = $want.Substring(0, 8) }
            if ($got.Length -gt 8) { $got = $got.Substring(0, 8) }
        }
        Write-Host ('{0,-44} {1,10} {2,10}  {3}' -f $key, $want, $got, $verdict)
    }
    Write-Host ''
    $script:succeeded = $true
}

$totalWatch = [System.Diagnostics.Stopwatch]::StartNew()
try {
    Invoke-RestoreCheck
} catch {
    Write-Step '오류' ('예상하지 못한 오류: ' + $_.Exception.GetType().Name)
    $script:failed = $true
} finally {
    # 10. 임시 DB와 연결망을 지운다. 복원된 데이터는 남기지 않는다
    try { Remove-RestoreResources } catch { Write-Step '경고' '임시 DB를 지우지 못했습니다. docker rm -f -v laterbox-restore-run laterbox-restore-db' }
    $totalWatch.Stop()
    if ($script:failed -or -not $script:succeeded) {
        Write-Step '오류' ('복구 확인 실패 (전체 ' + [math]::Round($totalWatch.Elapsed.TotalSeconds, 1) + '초)')
    } else {
        Write-Step '정보' ('복구 확인 끝 (전체 ' + [math]::Round($totalWatch.Elapsed.TotalSeconds, 1) + '초). 임시 DB는 지웠습니다')
    }
}

if ($script:failed -or -not $script:succeeded) { exit 1 }
exit 0
