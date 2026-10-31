# 一键注册 mag 数据备份定时任务（需以管理员运行一次）。
# 用法：右键 PowerShell "以管理员身份运行" 后执行
#   powershell -ExecutionPolicy Bypass -File scripts\install_backup_task.ps1
# 任务：每日 03:00 调 scripts/backup_data.ps1（MySQL + PostGIS 备份，保留 14 份 ≈ 每日一份留两周）。
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$backup = Join-Path $root 'scripts\backup_data.ps1'
if (-not (Test-Path $backup)) { throw "backup script missing: $backup" }

$action    = New-ScheduledTaskAction -Execute 'powershell.exe' `
    -Argument "-NoProfile -ExecutionPolicy Bypass -File `"$backup`" -Keep 14" `
    -WorkingDirectory $root
$trigger   = New-ScheduledTaskTrigger -Daily -At 03:00
$settings  = New-ScheduledTaskSettingsSet -StartWhenAvailable -DontStopIfGoingOnBatteries `
    -ExecutionTimeLimit (New-TimeSpan -Hours 2)

Register-ScheduledTask -TaskName 'mag-data-backup' -Action $action -Trigger $trigger `
    -Settings $settings -Description '地磁平台数据备份（MySQL+PostGIS，每日 03:00）' -Force
Write-Host 'OK: 任务 mag-data-backup 已注册（每日 03:00）'
Get-ScheduledTask -TaskName 'mag-data-backup' | Format-Table TaskName, State
