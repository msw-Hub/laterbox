<#
DB 백업을 만들어 NAS에 올리고 체크섬으로 확인한다(PRD 7.1, IC-04·IC-10·IC-12, Task 086).

노트북 서버에서 작업 스케줄러가 매일 부른다(Task 087). 직접 실행할 때도 같다.
  powershell -NoProfile -ExecutionPolicy Bypass -File infra\scripts\backup.ps1

흐름(자세한 설명은 docs/guides/backup-flow.md):
  설정 읽기 → 남은 .partial 정리 → NAS 접속 확인(덤프 전) → Docker 확인 → db 켜기·준비 확인
  → backup 컨테이너(덤프+암호화) → NAS 복사 → 체크섬 비교 → .sha256 표시 파일 → 로컬 파일 삭제
  → (스크립트가 켠 db면 끄기) → 디스코드 알림
종료 코드: 성공 0, 실패 1. 어느 단계든 실패하면 성공으로 처리하지 않는다(PRD 7.1 6항).

설정은 infra/.env에서 세 값만 읽는다. 같은 이름의 환경 변수가 있으면 그것이 먼저다(Docker Compose와 같은 순서).
  BACKUP_NAS_DIR              NAS 백업 폴더(\\<IP>\<폴더>). NAS 백업 계정은 Windows 자격 증명 관리자에 IP로 저장돼 있어야 한다
  BACKUP_DIR                  백업 파일을 만들 폴더(비면 저장소 맨 위 backups). 상대 경로는 infra/ 기준(docker-compose.yml과 같음)
  BACKUP_DISCORD_WEBHOOK_URL  결과 알림. 비면 알림을 건너뛴다. 비밀 값이다
로그(backups/logs/backup-YYYY-MM.log)와 디스코드에는 고정 문구만 남긴다.
NAS 경로, 웹훅 주소, 예외 원문(경로·주소가 섞일 수 있음)은 남기지 않는다(SEC-08).
#>
[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'

# 경로는 모두 이 스크립트 위치에서 계산한다. 작업 스케줄러는 C:\Windows\System32에서 실행하기 때문이다
$infraDir = Split-Path -Parent $PSScriptRoot
$repoRoot = Split-Path -Parent $infraDir
$composeFile = Join-Path $infraDir 'docker-compose.yml'
$envFile = Join-Path $infraDir '.env'
$logDir = Join-Path $repoRoot 'backups\logs'
$logFile = Join-Path $logDir ('backup-' + (Get-Date -Format 'yyyy-MM') + '.log')
$utf8NoBom = New-Object System.Text.UTF8Encoding $false

$script:failReason = $null   # 실패 이유(고정 문구). 비어 있으면 성공
$script:failLevel = '오류'    # 실패 로그 수준. 예상 가능한 실패(NAS 꺼짐)는 경고
$script:succeeded = $false   # 마지막 단계까지 끝났는지. 중간에 끊기면(Ctrl+C, 작업 중지) catch를 건너뛰므로 이 값으로 성공을 판단한다
$startedDb = $false          # 이 스크립트가 db를 켰는지. 켰을 때만 끝나고 끈다
$localFile = $null           # 이번에 만든 로컬 백업 파일
$resultName = $null          # 성공한 백업 파일 이름
$resultSize = 0              # 성공한 백업 파일 크기(바이트)
$webhookUrl = $null          # 검사를 통과한 웹훅 주소
$backupContainer = 'laterbox-backup-run'  # 백업 컨테이너 고정 이름. 시간 초과 때 이 이름으로 찾아 지운다

# 로그 파일과 화면에 한 줄 남긴다. 수준: 정보(정상 흐름) / 경고(예상 가능한 실패) / 오류(예외 상황)
function Write-BackupLog([string]$level, [string]$message) {
    $line = (Get-Date -Format 'yyyy-MM-dd HH:mm:ss') + ' [' + $level + '] ' + $message
    Write-Host $line
    try {
        if (-not (Test-Path -LiteralPath $logDir -PathType Container)) {
            New-Item -ItemType Directory -Path $logDir -Force | Out-Null
        }
        [System.IO.File]::AppendAllText($logFile, $line + "`r`n", $utf8NoBom)
    } catch {
        Write-Host '로그 파일에 쓰지 못했습니다'
    }
}

# 실패 이유를 남기고 흐름을 멈춘다. 이유는 고정 문구만 쓴다
function Stop-Backup([string]$reason, [string]$level = '오류') {
    $script:failReason = $reason
    $script:failLevel = $level
    throw 'BACKUP_STOP'
}

# infra/.env에서 필요한 키만 읽는다. BOM·빈 줄·주석·양끝 따옴표를 처리하고, 다른 비밀 값은 읽지 않는다
function Read-EnvValues([string]$path, [string[]]$keys) {
    $values = @{}
    $lines = [System.IO.File]::ReadAllLines($path, [System.Text.Encoding]::UTF8)
    foreach ($rawLine in $lines) {
        $line = $rawLine.Trim()
        if ($line -eq '' -or $line.StartsWith('#')) { continue }
        $parts = $line.Split([char[]]@('='), 2)
        if ($parts.Count -ne 2) { continue }
        $key = $parts[0].Trim()
        if ($keys -notcontains $key) { continue }
        $value = $parts[1].Trim()
        if ($value.Length -ge 2) {
            $first = $value[0]
            $last = $value[$value.Length - 1]
            if (($first -eq '"' -and $last -eq '"') -or ($first -eq "'" -and $last -eq "'")) {
                $value = $value.Substring(1, $value.Length - 2)
            }
        }
        $values[$key] = $value
    }
    return $values
}

# 환경 변수가 있으면 그 값, 없으면 .env 값을 쓴다
function Get-Setting([string]$name, [hashtable]$fileValues) {
    $fromEnv = [Environment]::GetEnvironmentVariable($name)
    if ($fromEnv) { return $fromEnv.Trim() }
    if ($fileValues.ContainsKey($name)) { return $fileValues[$name] }
    return ''
}

# 명령 인자 하나를 Windows 명령줄 규칙에 맞게 감싼다(공백·따옴표가 있을 때만)
function ConvertTo-ArgText([string]$arg) {
    if ($arg -eq '') { return '""' }
    if ($arg -notmatch '[\s"]') { return $arg }
    return '"' + ($arg -replace '"', '\"') + '"'
}

# 네이티브 프로그램(docker)을 실행해 종료 코드와 표준 출력·오류를 따로 받는다.
# PowerShell 5.1은 네이티브 프로그램의 오류 출력을 오류 레코드로 감싸므로 Process로 직접 실행한다. 시간을 넘기면 끝낸다
function Invoke-Native([string]$fileName, [string[]]$arguments, [int]$timeoutSeconds) {
    $argTexts = @()
    foreach ($arg in $arguments) { $argTexts += (ConvertTo-ArgText $arg) }
    $info = New-Object System.Diagnostics.ProcessStartInfo
    $info.FileName = $fileName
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
    # 두 출력을 동시에 읽어야 버퍼가 차서 멈추는 일이 없다
    $outTask = $process.StandardOutput.ReadToEndAsync()
    $errTask = $process.StandardError.ReadToEndAsync()
    try {
        if ($process.WaitForExit($timeoutSeconds * 1000)) {
            # 1. 제때 끝났으면 출력을 끝까지 읽는다
            $process.WaitForExit()
            return [pscustomobject]@{
                ExitCode = $process.ExitCode
                StdOut   = $outTask.Result
                StdErr   = $errTask.Result
                TimedOut = $false
            }
        }
        # 2. 시간을 넘기면 자식 프로그램까지 함께 끝낸다.
        #    docker.exe는 docker-compose를 자식으로 띄우고, 자식이 출력 통로를 쥐고 있으면 부모만 끝내도 읽기가 끝나지 않는다
        try {
            & taskkill.exe /T /F /PID $process.Id *> $null
        } catch { }
        try {
            if (-not $process.HasExited) { $process.Kill() }
        } catch { }
        # 3. 출력은 짧게만 기다린다. 그래도 안 닫히면 읽지 않고 넘어간다
        [void]$process.WaitForExit(5000)
        $stdOut = ''
        $stdErr = ''
        if ($outTask.Wait(5000)) { $stdOut = $outTask.Result }
        if ($errTask.Wait(5000)) { $stdErr = $errTask.Result }
        return [pscustomobject]@{
            ExitCode = -1
            StdOut   = $stdOut
            StdErr   = $stdErr
            TimedOut = $true
        }
    } finally {
        $process.Dispose()
    }
}

# docker compose 명령을 이 저장소의 Compose 파일로 실행한다(작업 폴더와 무관하게 infra/.env를 쓴다)
function Invoke-Compose([string[]]$arguments, [int]$timeoutSeconds) {
    $all = @('compose', '-f', $composeFile) + $arguments
    return Invoke-Native 'docker' $all $timeoutSeconds
}

# 지금 실행 중인 Compose 서비스 이름 목록. 확인에 실패하면 "아무것도 없음"으로 보지 않고 예외를 던진다
# (빈 목록으로 돌려주면 떠 있는 db를 꺼진 것으로 보거나, 서버가 돌고 있는데 db를 끌 수 있다)
function Get-RunningServices {
    $r = Invoke-Compose @('ps', '--status', 'running', '--services') 60
    if ($r.TimedOut -or $r.ExitCode -ne 0) { throw 'COMPOSE_PS_FAILED' }
    $names = @()
    foreach ($line in ($r.StdOut -split "`r?`n")) {
        if ($line.Trim() -ne '') { $names += $line.Trim() }
    }
    return $names
}

# 컨테이너 오류 출력에서 backup.sh의 고정 문구 줄([backup])만 로그에 옮긴다
function Write-ContainerLog([string]$stdErr) {
    foreach ($line in ($stdErr -split "`r?`n")) {
        if ($line.StartsWith('[backup]')) { Write-BackupLog '정보' ('컨테이너: ' + $line) }
    }
}

# 디스코드로 결과 한 줄을 보낸다. 실패해도 백업 결과는 바꾸지 않고 상태 코드와 예외 종류만 남긴다
function Send-DiscordNotice([string]$text) {
    if (-not $webhookUrl) { return }
    try {
        # PowerShell 5.1은 TLS 1.2를 기본으로 켜지 않는다
        [Net.ServicePointManager]::SecurityProtocol = [Net.ServicePointManager]::SecurityProtocol -bor [Net.SecurityProtocolType]::Tls12
        # 멘션은 모두 막는다. 한글이 깨지지 않게 UTF-8 바이트로 보낸다
        $body = @{ content = $text; allowed_mentions = @{ parse = @() } } | ConvertTo-Json -Compress
        $bytes = $utf8NoBom.GetBytes($body)
        # wait=true: 디스코드가 메시지를 저장했는지 응답으로 확인한다
        Invoke-RestMethod -Method Post -Uri ($webhookUrl + '?wait=true') -ContentType 'application/json; charset=utf-8' -Body $bytes -TimeoutSec 15 | Out-Null
        Write-BackupLog '정보' '디스코드 알림을 보냈습니다'
    } catch {
        $status = ''
        try {
            if ($_.Exception.Response) { $status = ' (HTTP ' + [int]$_.Exception.Response.StatusCode + ')' }
        } catch { }
        Write-BackupLog '경고' ('디스코드 알림을 보내지 못했습니다: ' + $_.Exception.GetType().Name + $status)
    }
}

# 0. 같은 백업이 이미 돌고 있으면 아무것도 건드리지 않고 끝낸다
$mutex = New-Object System.Threading.Mutex($false, 'Global\laterbox-backup')
$hasMutex = $false
try {
    $hasMutex = $mutex.WaitOne(0)
} catch [System.Threading.AbandonedMutexException] {
    # 이전 실행이 강제로 끝나 잠금이 버려졌다. 소유권은 이미 넘어왔으므로 이어서 진행한다
    $hasMutex = $true
    Write-BackupLog '경고' '이전 백업이 비정상으로 끝난 흔적이 있어 잠금을 이어받았습니다'
}
if (-not $hasMutex) {
    Write-BackupLog '경고' '다른 백업이 실행 중이라 이번 실행은 건너뜁니다'
    $mutex.Dispose()
    exit 1
}

Write-BackupLog '정보' '백업을 시작합니다'
try {
    # 1. 설정을 읽는다
    if (-not (Test-Path -LiteralPath $envFile -PathType Leaf)) {
        Stop-Backup '설정 파일(infra/.env)이 없습니다'
    }
    $fileValues = Read-EnvValues $envFile @('BACKUP_NAS_DIR', 'BACKUP_DIR', 'BACKUP_DISCORD_WEBHOOK_URL')
    $nasDir = Get-Setting 'BACKUP_NAS_DIR' $fileValues
    $rawBackupDir = Get-Setting 'BACKUP_DIR' $fileValues
    $rawWebhook = Get-Setting 'BACKUP_DISCORD_WEBHOOK_URL' $fileValues

    # 알림 주소는 모양이 맞을 때만 쓴다. 틀리면 엉뚱한 곳으로 요청이 나가지 않게 알림만 끈다
    if ($rawWebhook) {
        if ($rawWebhook -match '^https://([a-z]+\.)?discord(app)?\.com/api/(v\d+/)?webhooks/\d+/[A-Za-z0-9_-]+$') {
            $webhookUrl = $rawWebhook
        } else {
            Write-BackupLog '경고' '디스코드 웹훅 주소 모양이 맞지 않아 알림을 보내지 않습니다'
        }
    }

    # 백업 폴더 기준은 docker-compose.yml과 같다: 비면 저장소 맨 위 backups, 상대 경로는 infra/ 기준
    if (-not $rawBackupDir) {
        $backupDir = Join-Path $repoRoot 'backups'
    } elseif ([System.IO.Path]::IsPathRooted($rawBackupDir)) {
        $backupDir = $rawBackupDir
    } else {
        $backupDir = [System.IO.Path]::GetFullPath((Join-Path $infraDir $rawBackupDir))
    }

    # 2. 지난번에 남은 반쪽 파일(.partial)을 지운다. 이런 파일은 절대 NAS에 올리지 않는다
    if (Test-Path -LiteralPath $backupDir -PathType Container) {
        foreach ($leftover in (Get-ChildItem -LiteralPath $backupDir -Filter '*.partial' -File)) {
            Write-BackupLog '경고' ('남아 있던 반쪽 파일을 지웁니다: ' + $leftover.Name)
            Remove-Item -LiteralPath $leftover.FullName -Force
        }
        # 지난 실행이 덤프 직후 끊겨 남은 완성 파일도 지운다. 로컬 파일은 매번 지우는 것이 원칙이라 남아 있으면 안 된다.
        # 올렸는지 확인할 수 없는 파일이므로 NAS에 올리지 않고, 이번 실행이 새로 만든다
        foreach ($leftover in (Get-ChildItem -LiteralPath $backupDir -Filter 'laterbox-*.dump.age' -File)) {
            Write-BackupLog '경고' ('지난 실행에서 남은 백업 파일을 지웁니다: ' + $leftover.Name)
            Remove-Item -LiteralPath $leftover.FullName -Force
        }
    }

    # 3. 덤프를 만들기 전에 NAS 접속부터 확인한다. NAS는 08~22시에만 켜져 있다(IC-10)
    if (-not $nasDir) {
        Stop-Backup 'NAS 백업 폴더 설정(BACKUP_NAS_DIR)이 비었습니다'
    }
    $nasReachable = $false
    try {
        $nasReachable = Test-Path -LiteralPath $nasDir -PathType Container
    } catch {
        $nasReachable = $false
    }
    if (-not $nasReachable) {
        Stop-Backup 'NAS 접속 불가' '경고'
    }
    Write-BackupLog '정보' 'NAS 접속을 확인했습니다'

    # 4. Docker Desktop이 켜져 있는지 확인한다. 꺼져 있으면 최대 10분 기다린다(개발자 결정 2026-12-22).
    #    이 노트북은 Docker Desktop이 자동으로 켜지지 않아(IC-04), 꺼졌다 켠 날 로그인 직후 도는 놓친 예약은
    #    개발자가 Docker Desktop을 켤 때까지 기다려야 성공할 수 있다
    $dockerReady = $false
    $dockerDeadline = (Get-Date).AddMinutes(10)
    $waitLogged = $false
    while ($true) {
        $r = Invoke-Native 'docker' @('info', '--format', '{{.ServerVersion}}') 60
        if (-not $r.TimedOut -and $r.ExitCode -eq 0) {
            $dockerReady = $true
            break
        }
        if ((Get-Date) -ge $dockerDeadline) { break }
        if (-not $waitLogged) {
            Write-BackupLog '경고' 'Docker가 꺼져 있어 켜질 때까지 최대 10분 기다립니다'
            $waitLogged = $true
        }
        Start-Sleep -Seconds 15
    }
    if (-not $dockerReady) {
        Stop-Backup 'Docker가 10분 안에 켜지지 않았습니다'
    }
    if ($waitLogged) { Write-BackupLog '정보' 'Docker가 켜져 이어서 진행합니다' }

    # 5. db를 켜고 준비될 때까지 기다린다. 원래 꺼져 있었으면 끝나고 다시 끈다
    try {
        $dbWasRunning = (Get-RunningServices) -contains 'db'
    } catch {
        Stop-Backup 'DB 상태를 확인하지 못했습니다'
    }
    if (-not $dbWasRunning) { $startedDb = $true }
    $r = Invoke-Compose @('up', '-d', 'db') 180
    if ($r.TimedOut -or $r.ExitCode -ne 0) {
        Stop-Backup 'DB 컨테이너를 켜지 못했습니다'
    }
    $ready = $false
    $deadline = (Get-Date).AddSeconds(60)
    while ((Get-Date) -lt $deadline) {
        # db의 healthcheck와 같은 확인(컨테이너 안의 계정 변수를 쓴다)
        $r = Invoke-Compose @('exec', '-T', 'db', 'sh', '-c', 'pg_isready -U "$POSTGRES_USER" -d laterbox') 30
        if (-not $r.TimedOut -and $r.ExitCode -eq 0) {
            $ready = $true
            break
        }
        Start-Sleep -Seconds 2
    }
    if (-not $ready) {
        Stop-Backup 'DB가 60초 안에 준비되지 않았습니다'
    }
    Write-BackupLog '정보' 'DB 준비를 확인했습니다'

    # 6. 백업 컨테이너로 덤프를 만들어 잠근다. 종료 코드를 먼저 보고, 출력은 파일 이름 정확히 한 줄이어야 한다
    #    지난번에 강제로 끝나 남은 같은 이름의 컨테이너가 있으면 먼저 지운다(없으면 오류가 나지만 무시한다)
    #    -v: 기반 이미지(postgres)가 데이터 자리를 볼륨으로 정해 두어 컨테이너마다 이름 없는 빈 볼륨이 따라 생기므로 함께 지운다
    [void](Invoke-Native 'docker' @('rm', '-f', '-v', $backupContainer) 60)
    $r = Invoke-Compose @('run', '--rm', '-T', '--name', $backupContainer, 'backup') 1800
    Write-ContainerLog $r.StdErr
    if ($r.TimedOut) {
        # 프로그램을 끝내도 Docker 엔진 안의 컨테이너는 계속 돌 수 있어 이름으로 지운다. 남은 .partial은 다음 실행의 2단계가 지운다
        [void](Invoke-Native 'docker' @('rm', '-f', '-v', $backupContainer) 60)
        Stop-Backup '덤프·암호화가 30분 안에 끝나지 않았습니다'
    }
    if ($r.ExitCode -ne 0) {
        Stop-Backup ('덤프·암호화에 실패했습니다(종료 코드 ' + $r.ExitCode + ')')
    }
    $outLines = @()
    foreach ($line in ($r.StdOut -split "`r?`n")) {
        if ($line.Trim() -ne '') { $outLines += $line.Trim() }
    }
    if ($outLines.Count -ne 1 -or $outLines[0] -notmatch '^laterbox-\d{8}-\d{6}\.dump\.age$') {
        Stop-Backup '백업 컨테이너의 출력이 파일 이름 한 줄이 아닙니다'
    }
    $name = $outLines[0]
    $localFile = Join-Path $backupDir $name
    if (-not (Test-Path -LiteralPath $localFile -PathType Leaf)) {
        Stop-Backup '백업 파일을 찾지 못했습니다'
    }
    $size = (Get-Item -LiteralPath $localFile).Length
    if ($size -le 0) {
        Stop-Backup '백업 파일이 비어 있습니다'
    }
    Write-BackupLog '정보' ('덤프·암호화를 마쳤습니다: ' + $name + ' (' + $size + ' 바이트)')

    # 7. NAS에 같은 이름으로 복사한다. 이미 있으면 덮어쓰지 않고 실패한다(백업 계정은 이름 바꾸기·덮어쓰기가 안 된다)
    $nasFile = Join-Path $nasDir $name
    try {
        [System.IO.File]::Copy($localFile, $nasFile, $false)
    } catch {
        Stop-Backup 'NAS 복사에 실패했습니다'
    }

    # 8. NAS에 저장된 파일을 다시 읽어 원본과 체크섬을 비교한다. 둘 다 64자 값이어야 한다
    try {
        $localHash = (Get-FileHash -LiteralPath $localFile -Algorithm SHA256).Hash.ToLowerInvariant()
        $nasHash = (Get-FileHash -LiteralPath $nasFile -Algorithm SHA256).Hash.ToLowerInvariant()
    } catch {
        Stop-Backup '체크섬을 계산하지 못했습니다'
    }
    if ($localHash -notmatch '^[0-9a-f]{64}$' -or $nasHash -notmatch '^[0-9a-f]{64}$') {
        Stop-Backup '체크섬 값이 올바르지 않습니다'
    }
    if ($localHash -ne $nasHash) {
        # NAS 파일은 지울 권한이 없어 그대로 둔다. 표시 파일이 없으므로 복구 때 쓰이지 않는다
        Stop-Backup 'NAS 파일의 체크섬이 원본과 다릅니다'
    }

    # 9. 체크섬이 같을 때만 표시 파일을 쓴다. sha256sum 형식(소문자 값, 공백 두 칸, 이름, LF), BOM 없음, 새 파일로만
    try {
        $markerText = $localHash + '  ' + $name + "`n"
        $markerBytes = $utf8NoBom.GetBytes($markerText)
        $stream = [System.IO.File]::Open($nasFile + '.sha256', [System.IO.FileMode]::CreateNew, [System.IO.FileAccess]::Write)
        try {
            $stream.Write($markerBytes, 0, $markerBytes.Length)
        } finally {
            $stream.Dispose()
        }
    } catch {
        Stop-Backup 'NAS 표시 파일(.sha256)을 쓰지 못했습니다'
    }
    Write-BackupLog '정보' 'NAS 체크섬이 일치해 표시 파일을 썼습니다'

    $resultName = $name
    $resultSize = $size
    $script:succeeded = $true
} catch {
    # Stop-Backup이 아닌 예외는 종류만 남긴다(원문에 경로·주소가 섞일 수 있다)
    if (-not $script:failReason) {
        $script:failReason = '예상하지 못한 오류(' + $_.Exception.GetType().Name + ')'
        $script:failLevel = '오류'
    }
} finally {
    # 10. 로컬 암호화 파일은 성공·실패 모두 지운다. 실패한 날의 파일이 쌓이지 않게 하고, 다음 실행이 새로 만든다(개발자 결정)
    if ($localFile -and (Test-Path -LiteralPath $localFile)) {
        try {
            Remove-Item -LiteralPath $localFile -Force
        } catch {
            Write-BackupLog '경고' '로컬 백업 파일을 지우지 못했습니다'
        }
    }

    # 11. 스크립트가 켠 db는 끈다. 그사이 서버(api)가 떠 있으면 그대로 둔다. 끄기 실패는 결과를 바꾸지 않는다(개발자 결정)
    if ($startedDb) {
        try {
            if ((Get-RunningServices) -contains 'api') {
                Write-BackupLog '정보' '서버가 실행 중이라 db를 그대로 둡니다'
            } else {
                $r = Invoke-Compose @('stop', 'db') 120
                if ($r.TimedOut -or $r.ExitCode -ne 0) {
                    Write-BackupLog '경고' 'db를 끄지 못했습니다'
                } else {
                    Write-BackupLog '정보' '백업을 위해 켰던 db를 껐습니다'
                }
            }
        } catch {
            # 상태 확인 실패도 여기로 온다. 서버가 돌고 있을 수 있으니 끄지 않는다
            Write-BackupLog '경고' 'db 상태를 확인하지 못했거나 끄지 못해 그대로 둡니다'
        }
    }

    # 12. 결과를 기록하고 알린다. 마지막 단계까지 오지 못했으면 이유가 비어 있어도 실패다
    if (-not $script:succeeded -and -not $script:failReason) {
        $script:failReason = '백업이 중간에 중단되었습니다'
    }
    if ($script:failReason) {
        Write-BackupLog $script:failLevel ('백업 실패: ' + $script:failReason)
        Send-DiscordNotice ('[laterbox] 백업 실패: ' + $script:failReason)
    } else {
        Write-BackupLog '정보' ('백업 성공: ' + $resultName)
        Send-DiscordNotice ('[laterbox] 백업 성공: ' + $resultName + ' (' + $resultSize + ' 바이트)')
    }

    $mutex.ReleaseMutex()
    $mutex.Dispose()
}

if (-not $script:succeeded -or $script:failReason) { exit 1 }
exit 0
