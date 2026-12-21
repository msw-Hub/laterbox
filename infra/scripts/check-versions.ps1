<#
.SYNOPSIS
  설치된 도구와 컨테이너 이미지 버전을 docs/TECH.md 버전 표와 비교한다 (ROADMAP Task 096, .claude/rules/versions.md 3절).

.DESCRIPTION
  항목마다 버전 표의 값, 실제 값, 결과(일치 / 불일치 / 확인 불가 / 표에 없음)를 Markdown 표로 출력한다.
  출력은 docs/DEVLOG.md에 그대로 붙인다. 도구가 없거나 버전 명령이 실패해도 멈추지 않고 "확인 불가"로 적는다.
  비밀 값은 읽지 않는다. .env 파일을 열지 않고, 명령 출력에서 첫 줄만 쓴다.

.PARAMETER TechPath
  비교할 버전 표 파일. 기본은 docs/TECH.md. 불일치 표시를 시험할 때 값을 바꾼 복사본을 넘긴다.

.EXAMPLE
  .\infra\scripts\check-versions.ps1
#>
param(
    [string]$TechPath = ""
)

$ErrorActionPreference = "Continue"
$root = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
if ($TechPath -eq "") {
    $TechPath = Join-Path $root "docs\TECH.md"
}
$techLines = Get-Content -Path $TechPath -Encoding UTF8
$results = New-Object System.Collections.Generic.List[object]

# 버전 표에서 첫 칸이 $name인 행의 $column번째 칸(0부터) 값을 돌려준다. 없으면 빈 문자열
function Get-TechValue([string]$name, [int]$column) {
    foreach ($line in $techLines) {
        if (-not $line.StartsWith("|")) { continue }
        $cells = $line.Trim().Trim("|").Split("|")
        if ($cells.Count -le $column) { continue }
        $first = $cells[0].Trim().Replace('`', '')
        if ($first -eq $name) {
            return $cells[$column].Trim().Replace('`', '')
        }
    }
    return ""
}

# 명령을 실행해 출력 첫 줄을 돌려준다. 없거나 실패하거나 15초를 넘기면 빈 문자열
function Get-CommandLine([string]$command) {
    try {
        $info = New-Object System.Diagnostics.ProcessStartInfo
        $info.FileName = "cmd.exe"
        $info.Arguments = "/c $command 2>&1"
        $info.RedirectStandardOutput = $true
        $info.UseShellExecute = $false
        $info.CreateNoWindow = $true
        $info.StandardOutputEncoding = [System.Text.Encoding]::UTF8
        $process = [System.Diagnostics.Process]::Start($info)
        # 출력을 먼저 동기로 읽으면 멈춘 명령에서 15초 제한까지 가지 못하므로 비동기로 읽기 시작한다(PR #50 검수)
        $readTask = $process.StandardOutput.ReadToEndAsync()
        if (-not $process.WaitForExit(15000)) {
            try { $process.Kill() } catch {}
            return ""
        }
        $output = $readTask.GetAwaiter().GetResult()
        if ($process.ExitCode -ne 0) { return "" }
        foreach ($line in $output.Split("`n")) {
            if ($line.Trim() -ne "") { return $line.Trim() }
        }
    } catch {
        return ""
    }
    return ""
}

# 문자열에서 첫 번째 버전 모양(숫자.숫자...)을 꺼낸다
function Get-VersionText([string]$text) {
    $match = [regex]::Match($text, "\d+(\.\d+)+([.\-][0-9A-Za-z]+)*")
    if ($match.Success) { return $match.Value }
    return ""
}

# 결과 한 줄을 더한다. 실제값이 비면 "확인 불가", 기대값이 비면 "표에 없음"
function Add-Result([string]$item, [string]$expected, [string]$actual, [string]$compareAs) {
    $status = "일치"
    # 실제 값이 없으면 표에 있든 없든 "확인 불가"다(PR #50 검수)
    if ($actual -eq "") {
        $status = "확인 불가"
    } elseif ($expected -eq "") {
        $status = "표에 없음"
    } elseif ($compareAs -eq "major") {
        # 표가 "17 (LTS)"처럼 주 버전만 정한 항목은 주 버전만 비교한다
        $expectedMajor = $expected.Split(" ")[0]
        if ($actual.Split(".")[0] -ne $expectedMajor) { $status = "불일치" }
    } elseif ($actual -ne $expected) {
        $status = "불일치"
    }
    if ($expected -eq "") { $expected = "-" }
    if ($actual -eq "") { $actual = "-" }
    $results.Add([pscustomobject]@{ Item = $item; Expected = $expected; Actual = $actual; Status = $status })
}

# 1. 개발 도구: Java, Gradle wrapper, Node.js, npm
Add-Result "Java" (Get-TechValue "Java" 1) (Get-VersionText (Get-CommandLine "java -version")) "major"
$wrapperFile = Join-Path $root "backend\gradle\wrapper\gradle-wrapper.properties"
$gradleActual = ""
if (Test-Path $wrapperFile) {
    # distributionUrl의 gradle-9.9.4-bin.zip 에서 버전만 꺼낸다
    $urlLine = (Get-Content $wrapperFile | Select-String "distributionUrl") -join ""
    $gradleMatch = [regex]::Match($urlLine, "gradle-(\d+(\.\d+)+)-")
    if ($gradleMatch.Success) { $gradleActual = $gradleMatch.Groups[1].Value }
}
Add-Result "Gradle (wrapper)" (Get-TechValue "Gradle (wrapper)" 1) $gradleActual "exact"
Add-Result "Node.js" (Get-TechValue "Node.js (개발 PC)" 1) (Get-VersionText (Get-CommandLine "node -v")) "exact"
Add-Result "npm" (Get-TechValue "npm (개발 PC)" 1) (Get-VersionText (Get-CommandLine "npm -v")) "exact"

# 2. 컨테이너 실행 도구와 에이전트 도구: 버전 표에 없으므로 실제 버전만 적는다
Add-Result "Docker" "" (Get-VersionText (Get-CommandLine "docker version --format {{.Server.Version}}")) "exact"
Add-Result "Docker Compose" "" (Get-VersionText (Get-CommandLine "docker compose version --short")) "exact"
Add-Result "Claude Code" "" (Get-VersionText (Get-CommandLine "claude --version")) "exact"
Add-Result "Antigravity CLI" "" (Get-VersionText (Get-CommandLine "agy --version")) "exact"
Add-Result "Orca" "" (Get-VersionText (Get-CommandLine "orca --version")) "exact"

# 3. 컨테이너 이미지: Compose 파일과 Dockerfile에 적힌 태그를 버전 표 3절과 비교한다
$imageFiles = @("infra\docker-compose.yml", "infra\stage0\compose.yaml", "infra\stage0\ollama\compose.yaml", "backend\Dockerfile", "infra\backup\Dockerfile")
$seen = @{}
foreach ($relative in $imageFiles) {
    $path = Join-Path $root $relative
    if (-not (Test-Path $path)) { continue }
    foreach ($line in (Get-Content $path -Encoding UTF8)) {
        $match = [regex]::Match($line, "^\s*(image:|FROM)\s+([^\s#]+)")
        if (-not $match.Success) { continue }
        $reference = $match.Groups[2].Value
        if (-not $reference.Contains(":")) { continue }
        $name = $reference.Substring(0, $reference.LastIndexOf(":"))
        $tag = $reference.Substring($reference.LastIndexOf(":") + 1)
        if ($name.StartsWith("laterbox-")) { continue } # 직접 빌드한 이미지
        $key = "$name`:$tag"
        if ($seen.ContainsKey($key)) { continue }
        $seen[$key] = $true
        # 표의 태그 칸에 "17.0.21-al2023 (빌드), ..."처럼 여러 태그가 있으면 그중 하나와 같으면 일치로 본다
        $expectedCell = Get-TechValue $name 1
        $expected = $expectedCell
        foreach ($part in $expectedCell.Split(",")) {
            if ($part.Trim().Split(" ")[0] -eq $tag) { $expected = $tag }
        }
        Add-Result "이미지 $name ($relative)" $expected $tag "exact"
    }
}

# 4. 실행 중인 컨테이너의 이미지(있을 때만). 이름과 태그만 적는다
$running = Get-CommandLine "docker ps --format {{.Image}}"
if ($running -eq "") {
    $runningNote = "실행 중인 컨테이너 없음 또는 Docker 확인 불가"
} else {
    $runningNote = "실행 중인 컨테이너 이미지(첫 줄): $running"
}

# 5. DEVLOG에 붙일 표로 출력한다
$date = Get-Date -Format "yyyy-MM-dd HH:mm"
Write-Output "버전 확인 ($date, 기준: $(Split-Path -Leaf $TechPath))"
Write-Output ""
Write-Output "| 항목 | 버전 표 | 실제 | 결과 |"
Write-Output "|---|---|---|---|"
foreach ($row in $results) {
    Write-Output "| $($row.Item) | $($row.Expected) | $($row.Actual) | $($row.Status) |"
}
Write-Output ""
Write-Output "- $runningNote"
$mismatch = @($results | Where-Object { $_.Status -eq "불일치" }).Count
$unknown = @($results | Where-Object { $_.Status -eq "확인 불가" }).Count
Write-Output "- 불일치 $mismatch, 확인 불가 $unknown"
