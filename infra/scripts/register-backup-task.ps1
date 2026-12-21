<#
매일 백업(backup.ps1)을 Windows 작업 스케줄러에 등록하거나 지운다(PRD 7.1, IC-10, Task 087).

노트북 서버에서, 백업을 돌릴 평소 Windows 계정으로 로그인한 PowerShell에서 한 번 실행한다(관리자 창 아님).
  powershell -NoProfile -ExecutionPolicy Bypass -File infra\scripts\register-backup-task.ps1
  powershell -NoProfile -ExecutionPolicy Bypass -File infra\scripts\register-backup-task.ps1 -Remove

등록하는 작업(개발자 결정 2026-12-22):
  - 이름 laterbox-backup, 매일 19:00. NAS 가동 시간(08~22시) 안이고 NAS 스냅샷(20:00)보다 앞이다
  - 지금 로그인한 계정으로 "사용자가 로그온할 때만 실행"(Interactive). 비밀번호를 저장하지 않는다.
    NAS 백업 계정은 이 계정의 자격 증명 관리자에 있으므로 이 계정으로 돌아야 NAS에 들어갈 수 있다.
    S4U(비밀번호 저장 안 함 + 로그온 여부 무관)는 네트워크 폴더에 접근하지 못해 쓰지 않는다
  - 놓친 예약은 켜지고 로그인하면 바로 실행(StartWhenAvailable). 22시가 지나면 backup.ps1이 "NAS 접속 불가"로 끝낸다
  - 배터리여도 실행, 1시간 넘으면 강제 종료(backup.ps1 자체 제한: Docker 기다리기 10분 + 덤프 30분), 이미 돌고 있으면 새로 시작하지 않음
다시 실행하면 같은 이름의 작업을 새 설정으로 덮어쓴다.
#>
[CmdletBinding()]
param(
    [string]$Time = '19:00',   # 매일 실행 시각(HH:mm). NAS 가동 시간 안으로 정한다
    [switch]$Remove            # 붙이면 등록된 작업을 지운다
)

$ErrorActionPreference = 'Stop'

$taskName = 'laterbox-backup'
$backupScript = Join-Path $PSScriptRoot 'backup.ps1'
$repoRoot = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)

# 1. 지우기 요청이면 작업만 지우고 끝낸다
if ($Remove) {
    if (Get-ScheduledTask -TaskName $taskName -ErrorAction SilentlyContinue) {
        Unregister-ScheduledTask -TaskName $taskName -Confirm:$false
        Write-Host "[정보] 작업 '$taskName'을 지웠습니다"
    } else {
        Write-Host "[정보] 지울 작업 '$taskName'이 없습니다"
    }
    exit 0
}

# 2. 입력과 백업 스크립트 위치를 확인한다
if ($Time -notmatch '^([01]\d|2[0-3]):[0-5]\d$') {
    Write-Host '[오류] 시각은 HH:mm 모양이어야 합니다(예: 19:00)'
    exit 1
}
$hour = [int]$Time.Substring(0, 2)
if ($hour -lt 8 -or $hour -ge 22) {
    Write-Host '[오류] NAS 가동 시간(08:00~22:00) 안의 시각만 등록합니다'
    exit 1
}
if (-not (Test-Path -LiteralPath $backupScript -PathType Leaf)) {
    Write-Host '[오류] backup.ps1을 찾지 못했습니다'
    exit 1
}

# 3. 실행할 명령: 창을 숨긴 PowerShell로 backup.ps1을 전체 경로로 부른다. 종료 코드가 작업의 "마지막 실행 결과"가 된다
$argument = '-NoProfile -NonInteractive -ExecutionPolicy Bypass -WindowStyle Hidden -File "' + $backupScript + '"'
$action = New-ScheduledTaskAction -Execute 'powershell.exe' -Argument $argument -WorkingDirectory $repoRoot

# 4. 매일 같은 시각
$trigger = New-ScheduledTaskTrigger -Daily -At $Time

# 5. 지금 로그인한 계정으로, 로그온해 있을 때만(비밀번호 저장 없음), 일반 권한
$userId = $env:USERDOMAIN + '\' + $env:USERNAME
$principal = New-ScheduledTaskPrincipal -UserId $userId -LogonType Interactive -RunLevel Limited

# 6. 놓친 예약 바로 실행, 배터리여도 실행, 1시간 제한, 겹치면 새 실행 무시
$settings = New-ScheduledTaskSettingsSet -StartWhenAvailable -AllowStartIfOnBatteries -DontStopIfGoingOnBatteries `
    -ExecutionTimeLimit (New-TimeSpan -Hours 1) -MultipleInstances IgnoreNew

# 7. 등록한다. 같은 이름이 있으면 덮어쓴다
$description = 'laterbox DB 백업(덤프·암호화·NAS 복사·체크섬). infra/scripts/register-backup-task.ps1로 등록'
Register-ScheduledTask -TaskName $taskName -Description $description -Action $action -Trigger $trigger `
    -Principal $principal -Settings $settings -Force | Out-Null

# 8. 실제로 등록된 값을 다시 읽어 보여 준다
$task = Get-ScheduledTask -TaskName $taskName
$info = Get-ScheduledTaskInfo -TaskName $taskName
Write-Host "[정보] 작업 '$taskName'을 등록했습니다"
Write-Host ('  실행 시각       : 매일 ' + $Time + ' (다음 실행 ' + $info.NextRunTime + ')')
Write-Host ('  실행 계정       : ' + $task.Principal.UserId + ' / 로그온 방식 ' + $task.Principal.LogonType)
Write-Host ('  놓친 예약 실행  : ' + $task.Settings.StartWhenAvailable)
Write-Host ('  시간 제한       : ' + $task.Settings.ExecutionTimeLimit + ' / 겹칠 때 ' + $task.Settings.MultipleInstances)
Write-Host ('  배터리에서 실행 : ' + (-not $task.Settings.DisallowStartIfOnBatteries))
Write-Host '바로 한 번 돌려 보려면: Start-ScheduledTask -TaskName laterbox-backup'
exit 0
