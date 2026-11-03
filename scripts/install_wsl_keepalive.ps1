# install_wsl_keepalive.ps1 - 注册/修复 WSL 保活计划任务（幂等）
#
# 背景：WSL Ubuntu 里跑着完整 Linux 栈（mag-front / Gitea / act_runner 等）。
#   没有进程常驻时 WSL 发行版会被回收，dockerd 与全部容器跟着重启一轮，
#   Gitea(13300) 与 runner 掉线，CI 的 run 会被 cancel。
#
# 任务做两件事：systemctl start ssh（FinalShell 走 127.0.0.1:22）+ exec sleep infinity（钉住发行版）。
#
# 用法：
#   powershell -NoProfile -ExecutionPolicy Bypass -File scripts\install_wsl_keepalive.ps1
#   powershell ... -File scripts\install_wsl_keepalive.ps1 -Distro Ubuntu -Restart   # 重建实例
#
# 历史坑（都已在下面规避）：
#   1) 只给 AtLogOn 一个触发器、没有重复 -> 进程被判 Ctrl+C/关窗口(0xC000013A)后永远不再起来；
#   2) Repetition.Duration 写死 'P1D' -> 一天后周期探活静默失效（CI runner watchdog 踩过同一个坑）；
#   3) IdleSettings.StopOnIdleEnd 默认 true -> 机器从空闲转忙碌时任务被掐掉。
param(
    [string]$Distro = 'Ubuntu',
    [string]$TaskName = 'WSL-KeepAlive-SSH',
    [switch]$Restart
)
$ErrorActionPreference = 'Stop'

$action = New-ScheduledTaskAction -Execute 'C:\Windows\System32\wsl.exe' `
    -Argument ('-d {0} -u root -- bash -lc "systemctl start ssh; exec sleep infinity"' -f $Distro)

# 登录触发 + 2 分钟绝对重复（Duration 留空 = 无限重复，不是一天）
# 周期即最坏自愈延迟：实测进程被杀后，发行版在空窗内被回收、全部容器重启，所以窗口不宜太长
$trigLogon = New-ScheduledTaskTrigger -AtLogOn
$trigRepeat = New-ScheduledTaskTrigger -Once -At (Get-Date).AddMinutes(2) -RepetitionInterval (New-TimeSpan -Minutes 2)

$principal = New-ScheduledTaskPrincipal -UserId $env:USERNAME -LogonType Interactive -RunLevel Highest

# 不限时长、已在跑就忽略新实例、崩溃后 1 分钟重试 3 次、错过的时间窗补跑
$settings = New-ScheduledTaskSettingsSet -AllowStartIfOnBatteries -DontStopIfGoingOnBatteries `
    -StartWhenAvailable -Hidden -MultipleInstances IgnoreNew `
    -ExecutionTimeLimit ([TimeSpan]::Zero) -RestartCount 3 -RestartInterval (New-TimeSpan -Minutes 1)

if ($Restart -and (Get-ScheduledTask -TaskName $TaskName -ErrorAction SilentlyContinue)) {
    Stop-ScheduledTask -TaskName $TaskName
    Start-Sleep -Seconds 2
    Write-Host "已停止旧实例 $TaskName" -ForegroundColor Yellow
}

Register-ScheduledTask -TaskName $TaskName -Action $action -Trigger @($trigLogon, $trigRepeat) `
    -Principal $principal -Settings $settings -Force | Out-Null

# New-ScheduledTaskSettingsSet 不暴露 StopOnIdleEnd，注册后回读再改（CIM 客户端实例会被拒：0x80041010）
$t = Get-ScheduledTask -TaskName $TaskName
$t.Settings.Hidden = $true
$t.Settings.IdleSettings.StopOnIdleEnd = $false
Set-ScheduledTask -TaskName $TaskName -Settings $t.Settings | Out-Null

if ((Get-ScheduledTask -TaskName $TaskName).State -ne 'Running') {
    Start-ScheduledTask -TaskName $TaskName
    Start-Sleep -Seconds 5
}

$t = Get-ScheduledTask -TaskName $TaskName
$info = Get-ScheduledTaskInfo -TaskName $TaskName
Write-Host ""
Write-Host "任务   : $TaskName" -ForegroundColor Cyan
Write-Host "状态   : $($t.State)"
Write-Host "触发器 : $($t.Triggers.Count) 个（登录 + 每 2 分钟探活，无限重复）"
Write-Host "守护   : StopOnIdleEnd=$($t.Settings.IdleSettings.StopOnIdleEnd) Restart=$($t.Settings.RestartCount)/$($t.Settings.RestartInterval) 不限时长=$($t.Settings.ExecutionTimeLimit)"
Write-Host "上次   : $($info.LastRunTime)  下次: $($info.NextRunTime)"

# 实机校验：发行版里必须能看到 sleep infinity
$alive = wsl -d $Distro -u root -- bash -lc 'ps -eo cmd | grep -c "^sleep infinity"' 2>$null
if ($alive -and [int]$alive -ge 1) {
    Write-Host "校验   : OK，$Distro 内存在 sleep infinity 常驻进程" -ForegroundColor Green
} else {
    Write-Host "校验   : 未检测到 sleep infinity，请检查 $Distro 是否可启动" -ForegroundColor Red
    exit 1
}
