<#
  Task 012: Ollama 모델 후보별 처리 시간 측정 (Windows PowerShell 5.1, 한글 포함이므로 UTF-8 BOM 저장)
  실행 위치: 노트북 서버, compose.yaml로 ollama 컨테이너를 띄우고 모델을 pull한 뒤에 실행한다.
  호스트 포트가 없으므로 같은 Docker 네트워크의 일회용 curl 컨테이너로 API를 호출한다.
  예: powershell -ExecutionPolicy Bypass -File .\bench.ps1 -ArticlePath .\article.txt  (실행 정책 설정은 바꾸지 않고 이번 실행에만 허용)
#>
param(
    [string]$ArticlePath = (Join-Path $PSScriptRoot 'article.txt'),   # 개발자가 준비한 한국어 기술 글
    [string[]]$Models = @('qwen3:8b', 'gemma4:e4b'),                  # Task 011 후보
    [int]$NumCtx = 8192,                  # 측정용 임시값: 공식 기본(4096)은 긴 글을 자를 수 있어 두 모델에 같게 지정
    [string]$ContainerName = 'ollama-stage0',
    [string]$Network = 'ollama-stage0-net',
    [string]$CurlImage = 'curlimages/curl:8.24.0'
)

$ErrorActionPreference = 'Stop'
Set-StrictMode -Version 2.0

# 정상 / 예상 가능한 실패 / 예외를 구분해 출력한다
function Write-Log {
    param([string]$Level, [string]$Message)
    $color = @{ 'INFO' = 'Green'; 'WARN' = 'Yellow'; 'ERROR' = 'Red' }[$Level]
    Write-Host ("[{0}] [{1}] {2}" -f (Get-Date -Format 'HH:mm:ss'), $Level, $Message) -ForegroundColor $color
}

# BOM 없는 UTF-8로 쓴다: 요청 JSON에 BOM이 있으면 서버가 JSON으로 읽지 못한다
$Utf8NoBom = New-Object System.Text.UTF8Encoding($false)

# 요청 파일을 컨테이너에 마운트해 curl로 POST하고 응답을 파일로 받는다. 성공 여부를 반환한다
# 왜 파일인가: PowerShell 5.1은 네이티브 프로그램의 입출력 인코딩·따옴표 처리가 불안정하다(environment.md)
function Invoke-OllamaApi {
    param([string]$ReqPath, [string]$RespPath)

    $workDir = Split-Path -Parent $ReqPath
    $reqName = Split-Path -Leaf $ReqPath
    $respName = Split-Path -Leaf $RespPath

    docker run --rm --network $Network -v "${workDir}:/work" $CurlImage `
        -sS --fail-with-body --max-time 1800 `
        -H 'Content-Type: application/json' `
        --data-binary "@/work/$reqName" `
        -o "/work/$respName" `
        'http://ollama:11434/api/generate'
    return ($LASTEXITCODE -eq 0)
}

# 1. 사전 확인: docker, 입력 글, 컨테이너 상태
if (-not (Get-Command docker -ErrorAction SilentlyContinue)) {
    Write-Log 'ERROR' 'docker 명령을 찾을 수 없습니다.'; exit 1
}
if (-not (Test-Path -LiteralPath $ArticlePath)) {
    Write-Log 'ERROR' "입력 글 파일이 없습니다: $ArticlePath"; exit 1
}
$running = (docker inspect -f '{{.State.Running}}' $ContainerName | Out-String).Trim()
if ($LASTEXITCODE -ne 0 -or $running -ne 'true') {
    Write-Log 'ERROR' "컨테이너 $ContainerName 가 실행 중이 아닙니다. 먼저 docker compose up -d 를 실행하세요."; exit 1
}

# 2. 모델이 내려받아져 있는지 확인 (없으면 측정 시간에 다운로드가 섞이므로 중단)
$installed = docker exec $ContainerName ollama list | Out-String
if ($LASTEXITCODE -ne 0) { Write-Log 'ERROR' 'ollama list 실행에 실패했습니다.'; exit 1 }
foreach ($m in $Models) {
    if ($installed -notmatch [regex]::Escape($m)) {
        Write-Log 'ERROR' "모델 $m 이 없습니다. docker exec $ContainerName ollama pull $m 을 먼저 실행하세요."; exit 1
    }
}

# 3. 입력 글을 읽고 프롬프트를 만든다 (두 모델에 같은 프롬프트)
$article = [System.IO.File]::ReadAllText((Resolve-Path -LiteralPath $ArticlePath).Path, [System.Text.Encoding]::UTF8)
$prompt = "다음 한국어 기술 글을 한국어로 3~5문장으로 요약하세요. 요약 문장만 출력하고 다른 설명은 붙이지 마세요.`n`n---`n$article"
Write-Log 'INFO' ("입력 글 {0}자, num_ctx={1}" -f $article.Length, $NumCtx)

# 4. 결과 폴더 (results/는 .gitignore 대상)
$stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$outDir = Join-Path $PSScriptRoot "results\$stamp"
New-Item -ItemType Directory -Force -Path $outDir | Out-Null
$rows = @()
$failed = $false

# 5. 모델별로 첫 실행(로딩 포함)과 두 번째 실행(이미 로드됨)을 측정
foreach ($model in $Models) {
    $safe = $model -replace '[^A-Za-z0-9._-]', '_'

    # 5-1. 후보 모델을 모두 내려 첫 실행이 항상 콜드 로딩이 되게 한다 (keep_alive 0 = 즉시 언로드, 공식 API 문서)
    foreach ($m in $Models) {
        $unloadReq = Join-Path $outDir 'unload-req.json'
        $unloadResp = Join-Path $outDir 'unload-resp.json'
        [System.IO.File]::WriteAllText($unloadReq, (@{ model = $m; keep_alive = 0 } | ConvertTo-Json -Compress), $Utf8NoBom)
        if (-not (Invoke-OllamaApi -ReqPath $unloadReq -RespPath $unloadResp)) {
            Write-Log 'WARN' "모델 $m 언로드 요청 실패: 첫 실행이 콜드가 아닐 수 있습니다."
        }
    }

    foreach ($run in 1, 2) {
        $label = if ($run -eq 1) { '첫 실행(로딩 포함)' } else { '두 번째 실행' }
        Write-Log 'INFO' "$model $label 측정 시작"

        # 5-2. 요청 JSON을 BOM 없는 UTF-8 파일로 쓴다. think=false로 두 모델의 조건을 맞춘다
        $reqPath = Join-Path $outDir "$safe-run$run-req.json"
        $respPath = Join-Path $outDir "$safe-run$run-resp.json"
        $body = @{
            model   = $model
            prompt  = $prompt
            stream  = $false
            think   = $false
            options = @{ num_ctx = $NumCtx }
        }
        [System.IO.File]::WriteAllText($reqPath, ($body | ConvertTo-Json -Depth 5 -Compress), $Utf8NoBom)

        # 5-3. 호출. 벽시계 시간도 같이 잰다 (컨테이너 기동 시간이 섞이므로 참고용)
        $sw = [System.Diagnostics.Stopwatch]::StartNew()
        $ok = Invoke-OllamaApi -ReqPath $reqPath -RespPath $respPath
        $sw.Stop()
        if (-not $ok -or -not (Test-Path -LiteralPath $respPath) -or (Get-Item -LiteralPath $respPath).Length -eq 0) {
            Write-Log 'ERROR' "$model $label 호출 실패 (종료 코드 $LASTEXITCODE). 응답 파일: $respPath"
            $failed = $true
            break
        }

        # 5-4. 응답 JSON을 읽어 필수 필드를 확인
        $resp = [System.IO.File]::ReadAllText($respPath, [System.Text.Encoding]::UTF8) | ConvertFrom-Json
        $names = $resp.PSObject.Properties.Name
        $missing = @('response', 'total_duration', 'load_duration', 'prompt_eval_count', 'prompt_eval_duration', 'eval_count', 'eval_duration') |
            Where-Object { $names -notcontains $_ }
        # response가 없으면 -or 앞쪽에서 걸러져 StrictMode에서 $resp.response를 읽지 않는다(오류 응답에서 중단 방지)
        if ($missing -or [string]::IsNullOrWhiteSpace($resp.response)) {
            Write-Log 'ERROR' "$model $label 응답에 필드가 없거나 요약이 비었습니다: $($missing -join ', ')"
            $failed = $true
            break
        }
        if ($names -contains 'done_reason' -and $resp.done_reason -ne 'stop') {
            Write-Log 'WARN' "$model $label done_reason=$($resp.done_reason) (정상 종료가 아님)"
        }
        if (($resp.prompt_eval_count + $resp.eval_count) -ge $NumCtx) {
            Write-Log 'WARN' "$model $label 토큰 합계가 num_ctx 이상: 입력이 잘렸을 수 있습니다."
        }

        # 5-5. 나노초를 초로, 초당 토큰을 계산해 한 줄로 모은다
        $evalSec = $resp.eval_duration / 1e9
        $rows += [pscustomobject]@{
            Model        = $model
            Run          = $run
            Total_s      = [math]::Round($resp.total_duration / 1e9, 2)
            Load_s       = [math]::Round($resp.load_duration / 1e9, 2)
            PromptTok    = $resp.prompt_eval_count
            PromptEval_s = [math]::Round($resp.prompt_eval_duration / 1e9, 2)
            EvalTok      = $resp.eval_count
            Eval_s       = [math]::Round($evalSec, 2)
            TokPerSec    = if ($evalSec -gt 0) { [math]::Round($resp.eval_count / $evalSec, 2) } else { 0 }
            Wall_s       = [math]::Round($sw.Elapsed.TotalSeconds, 2)
        }

        # 5-6. 요약 텍스트 저장 (Task 072 품질 비교용). 메모장에서도 읽히도록 BOM 포함 UTF-8
        $sumPath = Join-Path $outDir "$safe-run$run-summary.txt"
        [System.IO.File]::WriteAllText($sumPath, $resp.response, (New-Object System.Text.UTF8Encoding($true)))
        Write-Log 'INFO' "$model $label 완료, 요약 저장: $sumPath"
    }
}

# 6. 표 출력과 CSV 저장
if ($rows.Count -gt 0) {
    $rows | Format-Table -AutoSize | Out-String | Write-Host
    $csvPath = Join-Path $outDir 'results.csv'
    $rows | Export-Csv -LiteralPath $csvPath -NoTypeInformation -Encoding UTF8
    Write-Log 'INFO' "결과 폴더: $outDir"
}

# 7. 하나라도 실패했으면 성공으로 끝내지 않는다
if ($failed) { Write-Log 'ERROR' '일부 측정이 실패했습니다.'; exit 1 }
Write-Log 'INFO' '측정을 모두 마쳤습니다.'
exit 0
