<#
.SYNOPSIS
강제 종료 후 lease 복구 확인(Task 042, PRD 10장 2단계). 개발 PC Docker에서만 실행한다.

.DESCRIPTION
확인용 수집 처리기(40초 걸림)를 켠 api를 띄우고, 처리 중에 컨테이너를 강제 종료(docker compose kill)한 뒤 다시 켜서
점유 시간(2분)이 지나면 작업이 복구되는지 본다.
  시나리오 A: 한 번 죽인 뒤 다시 켜면 복구되어 완료된다
  시나리오 B: 처리 중 강제 종료를 4번 되풀이하면 4회째 복구에서 FAILED로 멈춘다
재시도 간격(1분 → 10분 → 1시간)은 기다리지 않고 DB에서 재시도 시각을 지금으로 당긴다. 점유 시간 만료와 복구는 실제로 기다린다.
infra/.env(DB 계정, 관리자 계정)가 있어야 한다. 기본 프로젝트(laterbox)가 떠 있거나 그 네트워크가 남아 있으면 고정 서브넷(public·admin 연결망)이 겹쳐 네트워크를 만들지 못하므로, 먼저 docker compose -f infra/docker-compose.yml down으로 내린다(Task 081). 끝나면 -Cleanup으로 이 확인 전용 프로젝트(laterbox-killtest)의 컨테이너와 볼륨만 지운다. 중간에 실패해도 지운다.

.EXAMPLE
.\infra\scripts\kill-recovery-test.ps1 -Cleanup
#>
param(
    [switch]$Cleanup # 끝난 뒤(실패해도) 확인 전용 컨테이너와 볼륨을 지운다
)

# docker는 진행 메시지를 표준 오류로 내보낸다. 'Stop'이면 PowerShell 5.1이 그걸 오류로 보고 멈추므로, 성공 여부는 종료 코드로만 판단한다
$ErrorActionPreference = 'Continue'
$infra = Split-Path $PSScriptRoot -Parent
# 프로젝트 이름을 따로 둔다. 기본 이름(laterbox)을 쓰면 down -v가 개발용 DB·Ollama 모델 볼륨까지 지운다
$composeArgs = @('compose', '-p', 'laterbox-killtest', '-f', "$infra\docker-compose.yml", '-f', "$infra\docker-compose.killtest.yml")

# docker compose를 실행하고 실패하면 멈춘다
function Invoke-Compose {
    param([string[]]$CommandArgs)
    & docker @composeArgs @CommandArgs
    if ($LASTEXITCODE -ne 0) { throw "docker compose 실패: $($CommandArgs -join ' ')" }
}

# db 컨테이너 안에서 SQL을 실행하고 결과 한 줄을 돌려준다. SQL은 표준 입력으로 넘긴다(인자 따옴표 문제를 피함).
# -q는 RETURNING 뒤에 붙는 "INSERT 0 1" 같은 완료 표시를 끈다. 없으면 마지막 줄이 값 대신 그 표시가 된다
function Invoke-Sql {
    param([string]$Sql)
    $result = $Sql | & docker @composeArgs exec -T db sh -c 'psql -U $POSTGRES_USER -d laterbox -qtA -v ON_ERROR_STOP=1'
    if ($LASTEXITCODE -ne 0) { throw "SQL 실패: $Sql" }
    return ($result | Select-Object -Last 1)
}

# 작업 상태를 "상태|시도 횟수"로 읽는다
function Get-JobState {
    param([long]$JobId)
    return Invoke-Sql "SELECT status || '|' || attempt_count FROM jobs WHERE id = $JobId;"
}

# 진행 기록 한 줄을 남긴다
function Write-Step {
    param([string]$Message)
    Write-Host ("[{0}] {1}" -f (Get-Date -Format 'HH:mm:ss'), $Message)
}

# 작업이 원하는 상태가 될 때까지 기다린다
function Wait-JobStatus {
    param([long]$JobId, [string[]]$Statuses, [int]$TimeoutSec)
    $deadline = (Get-Date).AddSeconds($TimeoutSec)
    while ((Get-Date) -lt $deadline) {
        $state = Get-JobState $JobId
        if ($Statuses -contains ($state -split '\|')[0]) { return $state }
        Start-Sleep -Seconds 1
    }
    throw "작업 $JobId 이(가) $TimeoutSec 초 안에 $($Statuses -join '/') 상태가 되지 않았다 (지금: $(Get-JobState $JobId))"
}

# 관리자 글과 수집 대기 작업을 하나 만든다
function New-TestJob {
    param([string]$Name)
    $url = "https://example.com/kill-test/$Name-$(Get-Date -Format 'HHmmss')"
    $articleId = Invoke-Sql ("INSERT INTO articles (user_id, original_url, normalized_url, source, extract_status, summary_status, fallback_type, is_read, created_at, updated_at) " +
        "SELECT id, '$url', '$url', 'example.com', 'PENDING', 'WAITING', 'NONE', false, now(), now() FROM users WHERE role = 'ADMIN' LIMIT 1 RETURNING id;")
    $jobId = Invoke-Sql ("INSERT INTO jobs (article_id, job_type, status, run_mode, attempt_count, next_retry_at, created_at, updated_at) " +
        "VALUES ($articleId, 'EXTRACT', 'PENDING', 'AUTO', 0, now(), now(), now()) RETURNING id;")
    return [pscustomobject]@{ ArticleId = [long]$articleId; JobId = [long]$jobId }
}

# 처리 중인 작업을 확인하고 api를 강제 종료한 뒤 다시 켜서 복구를 기다린다
function Invoke-KillAndRecover {
    param([long]$JobId, [int]$Round)
    $state = Wait-JobStatus $JobId @('PROCESSING') 120
    Write-Step "[$Round] 처리 중 확인: $state → api 강제 종료"
    Invoke-Compose @('kill', 'api')
    Write-Step "[$Round] 종료 직후: $(Get-JobState $JobId)"
    Invoke-Compose @('up', '-d', 'api')
    Write-Step "[$Round] api 다시 켬. 점유 시간(2분) 만료 뒤 복구를 기다림"
    $state = Wait-JobStatus $JobId @('PENDING', 'FAILED') 300
    Write-Step "[$Round] 복구 결과: $state"
    return $state
}

try {
    # 1. 확인용 처리기를 켠 api와 db를 띄운다
    Write-Step '확인용 처리기를 켠 api 기동'
    Invoke-Compose @('up', '-d', '--build', 'db', 'api')
    $ready = $false
    $deadline = (Get-Date).AddMinutes(3)
    while ((Get-Date) -lt $deadline) {
        try { if ((Invoke-Sql "SELECT count(*) FROM users WHERE role = 'ADMIN';") -eq '1') { $ready = $true; break } } catch { }
        Start-Sleep -Seconds 2
    }
    if (-not $ready) { throw '3분 안에 api 기동과 관리자 계정 생성이 끝나지 않았다. infra/.env의 ADMIN_* 설정과 api 로그를 확인한다' }

    # 2. 시나리오 A: 한 번 강제 종료 → 복구 → 완료
    $a = New-TestJob 'a'
    Write-Step "시나리오 A 시작: jobId=$($a.JobId)"
    Invoke-KillAndRecover $a.JobId 1 | Out-Null
    Invoke-Sql "UPDATE jobs SET next_retry_at = now() WHERE id = $($a.JobId);" | Out-Null
    $finalA = Wait-JobStatus $a.JobId @('COMPLETED', 'FAILED') 180
    $article = Invoke-Sql "SELECT extract_status || '/' || summary_status || ' ' || coalesce(title, '') FROM articles WHERE id = $($a.ArticleId);"
    Write-Step "시나리오 A 결과: 작업 $finalA, 글 $article"
    if ($finalA -ne 'COMPLETED|2') { throw "시나리오 A 실패: 기대 COMPLETED|2, 실제 $finalA" }

    # 3. 시나리오 B: 강제 종료 4번 → 4회째 복구에서 FAILED
    $b = New-TestJob 'b'
    Write-Step "시나리오 B 시작: jobId=$($b.JobId)"
    for ($round = 1; $round -le 4; $round++) {
        $state = Invoke-KillAndRecover $b.JobId $round
        if (($state -split '\|')[0] -eq 'PENDING') {
            Invoke-Sql "UPDATE jobs SET next_retry_at = now() WHERE id = $($b.JobId);" | Out-Null
        }
    }
    $finalB = Get-JobState $b.JobId
    $article = Invoke-Sql "SELECT extract_status || '/' || summary_status FROM articles WHERE id = $($b.ArticleId);"
    Write-Step "시나리오 B 결과: 작업 $finalB, 글 $article"
    if ($finalB -ne 'FAILED|4') { throw "시나리오 B 실패: 기대 FAILED|4, 실제 $finalB" }

    Write-Step '두 시나리오 모두 통과'
} finally {
    # 4. 정리: 실패해도 확인 전용 프로젝트의 컨테이너와 볼륨만 지운다
    if ($Cleanup) {
        & docker @composeArgs down -v
        Write-Step '확인 전용 컨테이너와 볼륨을 지웠다'
    }
}
