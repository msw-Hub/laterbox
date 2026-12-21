<#
.SYNOPSIS
  docs/ROADMAP.md를 읽어 진행 상황을 한 장짜리 HTML(docs/roadmap.html)로 만들고 브라우저로 연다.

.DESCRIPTION
  ROADMAP의 Task 제목 끝 상태 표시(✅ 🔄 ⬜ ⏸)와 체크 항목(- [ ] / - [x]), 선행 Task,
  6절 리스크 표를 세어 단계별 진행률, 지금 착수할 수 있는 Task, 결정이 남은 리스크를 보여 준다.
  ROADMAP을 고치지 않고 읽기만 한다. 생성된 HTML은 커밋하지 않는다(.gitignore).

.EXAMPLE
  .\infra\scripts\roadmap-view.ps1           # 만들고 브라우저로 연다
  .\infra\scripts\roadmap-view.ps1 -NoOpen   # 만들기만 한다
#>
param(
    [switch]$NoOpen # 브라우저를 열지 않는다
)

$ErrorActionPreference = 'Stop'

# 상태 표시 문자. 🔄는 BMP 밖 문자라 코드 포인트로 만든다(PowerShell 5.1 호환)
$S_DONE = [string][char]0x2705                     # ✅
$S_PROG = [char]::ConvertFromUtf32(0x1F504)        # 🔄
$S_WAIT = [string][char]0x2B1C                     # ⬜
$S_HOLD = [string][char]0x23F8                     # ⏸

$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
$mdPath   = Join-Path $repoRoot 'docs\ROADMAP.md'
$outPath  = Join-Path $repoRoot 'docs\roadmap.html'

# 마크다운 한 줄을 HTML 조각으로 바꾼다(이스케이프 후 `코드`와 **강조**만 처리)
function Convert-Inline([string]$text) {
    $t = [System.Net.WebUtility]::HtmlEncode($text)
    $t = [regex]::Replace($t, '`([^`]+)`', '<code>$1</code>')
    $t = [regex]::Replace($t, '\*\*([^*]+)\*\*', '<b>$1</b>')
    $t = [regex]::Replace($t, '~~([^~]+)~~', '<s>$1</s>')
    return $t
}

# Task 제목 끝의 상태 표시를 상태 이름으로 바꾼다
function Get-Status([string]$mark) {
    if ($mark.Contains($S_DONE)) { return 'done' }
    if ($mark.Contains($S_PROG)) { return 'prog' }
    if ($mark.Contains($S_HOLD)) { return 'hold' }
    return 'wait'
}

# "선행: Task 005~015, 019" 같은 문구에서 Task 번호 목록을 뽑는다
function Get-Prereqs([string]$meta) {
    $list = New-Object System.Collections.Generic.List[int]
    $m = [regex]::Match($meta, '선행:\s*([^·]+)')
    if (-not $m.Success) { return $list }
    foreach ($r in [regex]::Matches($m.Groups[1].Value, '(\d{3})(?:\s*~\s*(\d{3}))?')) {
        $a = [int]$r.Groups[1].Value
        $b = if ($r.Groups[2].Success) { [int]$r.Groups[2].Value } else { $a }
        for ($i = $a; $i -le $b; $i++) { $list.Add($i) }
    }
    return $list
}

# 1. ROADMAP을 UTF-8로 읽는다
if (-not (Test-Path $mdPath)) { throw "ROADMAP을 찾을 수 없습니다: $mdPath" }
$lines = [System.IO.File]::ReadAllLines($mdPath, [System.Text.Encoding]::UTF8)

# 2. 단계·Task·체크 항목과 리스크 표를 한 줄씩 읽어 모은다
$stages = New-Object System.Collections.Generic.List[object]
$tasks  = @{}                                      # Task 번호 → Task 객체
$risks  = New-Object System.Collections.Generic.List[object]
$stage  = $null                                    # 지금 읽고 있는 단계
$task   = $null                                    # 지금 읽고 있는 Task
$inRisk = $false                                   # 6절(리스크) 안인지

foreach ($line in $lines) {
    # 2-1. 큰 절이 바뀌면 단계·리스크 읽기 상태를 정한다
    if ($line -match '^## (\d+)\.') {
        $sec = [int]$Matches[1]
        $inRisk = ($sec -eq 6)
        if ($sec -ge 6) { $stage = $null; $task = $null }
        continue
    }
    # 2-2. 단계 제목: "### 0단계: 사전 세팅 (4/16) 🔄" 또는 "### 5.1 선택 기능"
    if ($line -match '^### (\d)단계:\s*(.+?)\s*\(\d+/\d+\)') {
        $stage = [pscustomobject]@{ Key = [int]$Matches[1]; Name = $Matches[2]; Optional = $false; Tasks = New-Object System.Collections.Generic.List[object] }
        $stages.Add($stage); $task = $null; continue
    }
    if ($line -match '^### 5\.1\s+(.+)$') {
        $stage = [pscustomobject]@{ Key = 99; Name = $Matches[1]; Optional = $true; Tasks = New-Object System.Collections.Generic.List[object] }
        $stages.Add($stage); $task = $null; continue
    }
    if ($line -match '^### ' -and $stage -ne $null -and -not ($line -match '^### (\d)단계')) { $stage = $null; $task = $null; continue }

    # 2-3. Task 제목: "#### Task 017: 제목 🔄"
    if ($stage -ne $null -and $line -match '^#### Task (\d{3}):\s*(.+?)\s+(\S+)\s*$') {
        $task = [pscustomobject]@{
            Num = [int]$Matches[1]; Title = $Matches[2]; Status = (Get-Status $Matches[3])
            Tag = ''; Owner = ''; Prereqs = @(); Items = New-Object System.Collections.Generic.List[object]
            Stage = $stage
        }
        $stage.Tasks.Add($task); $tasks[$task.Num] = $task; continue
    }

    # 2-4. Task 본문: 태그·담당·선행 줄과 체크 항목
    if ($task -ne $null) {
        if ($line -match '^- 태그:\s*(.+)$') {
            $meta = $Matches[1]
            $tm = [regex]::Match($meta, '\[[A-Z]\](?:\s*\[[A-Z]\])*'); if ($tm.Success) { $task.Tag = $tm.Value }
            $om = [regex]::Match($meta, '담당:\s*([^·]+)');            if ($om.Success) { $task.Owner = $om.Groups[1].Value.Trim() }
            $task.Prereqs = @(Get-Prereqs $meta)
        }
        elseif ($line -match '^- \[( |x|X)\]\s*(.+)$') {
            $task.Items.Add([pscustomobject]@{ Done = ($Matches[1] -ne ' '); Text = $Matches[2] })
        }
    }

    # 2-5. 리스크 표 행: "| R-29 | 내용 | ... |"
    if ($inRisk -and $line -match '^\|\s*(R-\d+[a-z]?)\s*\|(.+)\|\s*$') {
        $id = $Matches[1]
        $cells = $Matches[2].Split('|') | ForEach-Object { $_.Trim() }
        $whole = $cells -join ' '
        # 결정·해결·확인됐거나 다른 행을 참조만 하는 행은 열린 리스크에서 뺀다
        $closed = ($whole -match '결정됨|해결|확인됨|6\.1 참조')
        $risks.Add([pscustomobject]@{ Id = $id; Text = $cells[0]; Closed = $closed })
    }
}

# 3. 단계별·전체 수치를 계산한다
$required = @($stages | Where-Object { -not $_.Optional })
$reqTasks = @($required | ForEach-Object { $_.Tasks })
$doneCnt  = @($reqTasks | Where-Object { $_.Status -eq 'done' }).Count
$progCnt  = @($reqTasks | Where-Object { $_.Status -eq 'prog' }).Count
$allItems = @($reqTasks | ForEach-Object { $_.Items })
$itemDone = @($allItems | Where-Object { $_.Done }).Count
$pctTask  = if ($reqTasks.Count) { [math]::Round(100.0 * $doneCnt / $reqTasks.Count) } else { 0 }
$pctItem  = if ($allItems.Count) { [math]::Round(100.0 * $itemDone / $allItems.Count) } else { 0 }

# 4. 지금 착수할 수 있는 Task: 끝나지 않았고 선행 Task가 모두 ✅인 것 (번호가 없는 선행은 무시)
function Test-Ready($t) {
    if ($t.Status -eq 'done' -or $t.Status -eq 'hold') { return $false }
    foreach ($p in $t.Prereqs) {
        if ($tasks.ContainsKey($p) -and $tasks[$p].Status -ne 'done') { return $false }
    }
    return $true
}
$ready = @($reqTasks | Where-Object { Test-Ready $_ })

# 5. git 정보(어느 커밋 기준인지)
$gitInfo = ''
$prevEncoding = [Console]::OutputEncoding
try {
    # git은 UTF-8로 출력하는데 PowerShell 5.1은 시스템 코드 페이지(CP949)로 읽어 한글이 깨진다
    [Console]::OutputEncoding = New-Object System.Text.UTF8Encoding($false)
    $branch = (& git -C $repoRoot rev-parse --abbrev-ref HEAD 2>$null)
    $commit = (& git -C $repoRoot log -1 --format='%h %s' 2>$null)
    if ($branch) { $gitInfo = "$branch · $commit" }
} catch { }
finally { [Console]::OutputEncoding = $prevEncoding } # 이 창의 원래 설정으로 되돌린다

# 6. HTML 조각을 만든다
$statusLabel = @{ done = '완료'; prog = '진행 중'; wait = '대기'; hold = '보류' }

function Get-TaskRow($t, [switch]$Open) {
    $iDone = @($t.Items | Where-Object { $_.Done }).Count
    $iAll  = $t.Items.Count
    $pre   = if ($t.Prereqs.Count) { '선행 ' + (($t.Prereqs | Select-Object -Unique | ForEach-Object { '{0:000}' -f $_ }) -join ', ') } else { '' }
    $items = ($t.Items | ForEach-Object {
        $cls = if ($_.Done) { 'ck done' } else { 'ck' }
        $box = if ($_.Done) { '&#10003;' } else { '' }
        "<li class='$cls'><span class='box'>$box</span><span>$(Convert-Inline $_.Text)</span></li>"
    }) -join ''
    $openAttr = if ($Open) { ' open' } else { '' }
    return @"
<details class='task $($t.Status)'$openAttr>
  <summary>
    <span class='chip $($t.Status)'>$($statusLabel[$t.Status])</span>
    <span class='num'>Task $('{0:000}' -f $t.Num)</span>
    <span class='ttl'>$(Convert-Inline $t.Title)</span>
    <span class='meta'>$([System.Net.WebUtility]::HtmlEncode($t.Tag)) · $(Convert-Inline $t.Owner)</span>
    <span class='cnt'>$iDone/$iAll</span>
  </summary>
  <div class='pre'>$pre</div>
  <ul>$items</ul>
</details>
"@
}

# 6-1. 단계 카드
$cards = ($stages | ForEach-Object {
    $st = $_
    $n  = $st.Tasks.Count
    $d  = @($st.Tasks | Where-Object { $_.Status -eq 'done' }).Count
    $p  = @($st.Tasks | Where-Object { $_.Status -eq 'prog' }).Count
    $its = @($st.Tasks | ForEach-Object { $_.Items })
    $id  = @($its | Where-Object { $_.Done }).Count
    $pct = if ($its.Count) { [math]::Round(100.0 * $id / $its.Count) } else { 0 }
    $state = if ($n -gt 0 -and $d -eq $n) { 'done' } elseif ($d -gt 0 -or $p -gt 0) { 'prog' } else { 'wait' }
    $label = if ($st.Optional) { '선택' } else { "$($st.Key)단계" }
    $anchor = "stage-$($st.Key)"
    @"
<a class='card $state' href='#$anchor'>
  <div class='ck-top'><span class='lbl'>$label</span><span class='chip $state'>$($statusLabel[$state])</span></div>
  <div class='nm'>$(Convert-Inline $st.Name)</div>
  <div class='bar'><i style='width:$pct%'></i></div>
  <div class='nums'>Task $d/$n 완료 · 진행 $p · 체크 $id/$($its.Count)</div>
</a>
"@
}) -join "`n"

# 6-2. 지금 착수할 수 있는 Task
$readyHtml = if ($ready.Count) { ($ready | ForEach-Object { Get-TaskRow $_ }) -join "`n" } else { "<p class='muted'>착수할 수 있는 Task가 없습니다.</p>" }

# 6-3. 단계별 전체 Task (진행 중인 단계는 펼쳐 둔다)
$detail = ($stages | ForEach-Object {
    $st = $_
    $label = if ($st.Optional) { '선택 기능' } else { "$($st.Key)단계" }
    $active = @($st.Tasks | Where-Object { $_.Status -ne 'wait' }).Count -gt 0 -and @($st.Tasks | Where-Object { $_.Status -ne 'done' }).Count -gt 0
    $rows = ($st.Tasks | ForEach-Object { Get-TaskRow $_ }) -join "`n"
    $openAttr = if ($active) { ' open' } else { '' }
    "<details class='stage' id='stage-$($st.Key)'$openAttr><summary><h3>$label · $(Convert-Inline $st.Name)</h3></summary>$rows</details>"
}) -join "`n"

# 6-4. 결정이 남은 리스크
$openRisks = @($risks | Where-Object { -not $_.Closed })
$riskHtml = if ($openRisks.Count) {
    '<ul class="risks">' + (($openRisks | ForEach-Object { "<li><b>$($_.Id)</b> $(Convert-Inline $_.Text)</li>" }) -join '') + '</ul>'
} else { "<p class='muted'>열린 리스크가 없습니다.</p>" }

$generated = Get-Date -Format 'yyyy-MM-dd HH:mm'

# 7. 한 장짜리 HTML로 합친다(외부 파일·네트워크 없이 열린다)
$html = @"
<!DOCTYPE html>
<html lang="ko">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>laterbox 로드맵 진행 현황</title>
<style>
:root { --bg:#f7f7f5; --fg:#1d1d1b; --muted:#6b6b66; --card:#ffffff; --line:#e3e2dc;
        --done:#2f8f5b; --prog:#2b6cb0; --wait:#9a9a93; --hold:#b7791f; --barbg:#ecebe6; }
@media (prefers-color-scheme: dark) {
  :root { --bg:#161615; --fg:#ececea; --muted:#9a9a93; --card:#21211f; --line:#33332f;
          --done:#4cb87f; --prog:#5a9be0; --wait:#77776f; --hold:#d69e2e; --barbg:#2c2c29; }
}
* { box-sizing:border-box; }
body { margin:0; background:var(--bg); color:var(--fg); font:15px/1.55 "Pretendard","Malgun Gothic",system-ui,sans-serif; }
main { max-width:1080px; margin:0 auto; padding:28px 20px 60px; }
h1 { font-size:22px; margin:0 0 4px; } h2 { font-size:17px; margin:34px 0 12px; } h3 { display:inline; font-size:15px; margin:0; }
.muted, .sub { color:var(--muted); font-size:13px; }
code { font:12.5px ui-monospace,Consolas,monospace; background:var(--barbg); padding:1px 4px; border-radius:4px; }
.hero { display:grid; grid-template-columns:repeat(auto-fit,minmax(180px,1fr)); gap:12px; margin-top:18px; }
.kpi { background:var(--card); border:1px solid var(--line); border-radius:10px; padding:14px 16px; }
.kpi .v { font-size:26px; font-weight:700; } .kpi .k { color:var(--muted); font-size:13px; }
.bar { height:8px; background:var(--barbg); border-radius:99px; overflow:hidden; margin:8px 0 6px; }
.bar i { display:block; height:100%; background:var(--done); border-radius:99px; }
.grid { display:grid; grid-template-columns:repeat(auto-fill,minmax(230px,1fr)); gap:12px; }
.card { display:block; text-decoration:none; color:inherit; background:var(--card); border:1px solid var(--line);
        border-left:4px solid var(--wait); border-radius:10px; padding:12px 14px; }
.card.done { border-left-color:var(--done); } .card.prog { border-left-color:var(--prog); }
.card:hover { border-color:var(--fg); }
.ck-top { display:flex; justify-content:space-between; align-items:center; }
.lbl { font-weight:700; } .nm { font-size:13.5px; margin-top:4px; min-height:40px; } .nums { color:var(--muted); font-size:12.5px; }
.chip { font-size:11.5px; font-weight:600; padding:1px 8px; border-radius:99px; color:#fff; background:var(--wait); white-space:nowrap; }
.chip.done { background:var(--done); } .chip.prog { background:var(--prog); } .chip.hold { background:var(--hold); }
details.task { background:var(--card); border:1px solid var(--line); border-radius:8px; margin:6px 0; }
details.task > summary { display:grid; grid-template-columns:auto auto 1fr auto auto; gap:10px; align-items:center;
        padding:9px 12px; cursor:pointer; list-style:none; }
details.task > summary::-webkit-details-marker { display:none; }
.num { font-weight:700; white-space:nowrap; } .ttl { min-width:0; } .meta { color:var(--muted); font-size:12.5px; }
.cnt { font-variant-numeric:tabular-nums; color:var(--muted); font-size:12.5px; }
details.task .pre { color:var(--muted); font-size:12.5px; padding:0 14px; }
details.task ul { margin:6px 0 10px; padding:0 14px 0 14px; list-style:none; }
li.ck { display:flex; gap:8px; font-size:13.5px; padding:2px 0; }
li.ck .box { flex:0 0 16px; height:16px; margin-top:3px; border:1.5px solid var(--wait); border-radius:4px;
        font-size:11px; line-height:13px; text-align:center; color:#fff; }
li.ck.done .box { background:var(--done); border-color:var(--done); } li.ck.done span:last-child { color:var(--muted); }
details.stage { margin:10px 0; } details.stage > summary { cursor:pointer; padding:6px 0; }
ul.risks { padding-left:18px; } ul.risks li { margin:4px 0; font-size:13.5px; }
@media (max-width:640px) { details.task > summary { grid-template-columns:auto 1fr auto; } .meta, .num { display:none; } }
</style>
</head>
<body>
<main>
  <h1>laterbox 로드맵 진행 현황</h1>
  <div class="sub">원본 <code>docs/ROADMAP.md</code> · 생성 $generated$(if ($gitInfo) { ' · ' + [System.Net.WebUtility]::HtmlEncode($gitInfo) })</div>

  <div class="hero">
    <div class="kpi"><div class="k">필수 Task 완료</div><div class="v">$doneCnt / $($reqTasks.Count)</div>
      <div class="bar"><i style="width:$pctTask%"></i></div><div class="k">$pctTask% · 진행 중 $progCnt</div></div>
    <div class="kpi"><div class="k">체크 항목 완료</div><div class="v">$itemDone / $($allItems.Count)</div>
      <div class="bar"><i style="width:$pctItem%"></i></div><div class="k">$pctItem%</div></div>
    <div class="kpi"><div class="k">지금 착수 가능</div><div class="v">$($ready.Count)</div><div class="k">선행 Task가 모두 끝난 Task</div></div>
    <div class="kpi"><div class="k">결정이 남은 리스크</div><div class="v">$($openRisks.Count)</div><div class="k">6절 표 기준</div></div>
  </div>

  <h2>단계</h2>
  <div class="grid">$cards</div>

  <h2>지금 착수할 수 있는 Task</h2>
  <div class="sub" style="margin-bottom:6px">끝나지 않았고 선행 Task가 모두 완료된 Task입니다. 눌러서 남은 체크 항목을 봅니다.</div>
  $readyHtml

  <h2>결정이 남은 리스크</h2>
  $riskHtml

  <h2>단계별 전체 Task</h2>
  $detail
</main>
</body>
</html>
"@

# 8. BOM 없는 UTF-8로 저장하고 결과를 알린다
[System.IO.File]::WriteAllText($outPath, $html, (New-Object System.Text.UTF8Encoding($false)))
Write-Host "생성: $outPath"
Write-Host ("필수 Task {0}/{1} 완료 ({2}%), 진행 중 {3}, 착수 가능 {4}, 열린 리스크 {5}" -f $doneCnt, $reqTasks.Count, $pctTask, $progCnt, $ready.Count, $openRisks.Count)
if (-not $NoOpen) { Start-Process $outPath }
