# ============================================================================
# 宿主 act_runner 安装（cicd/ 目录：CD 补充产物）
#
# 为什么需要第二个 runner：容器 runner（mag-gitea-runner）的 job 跑在 Linux
# 容器里，没有 docker CLI 和 PowerShell，无法执行 deploy_mag_stack.ps1。
# 本脚本在 Windows 宿主安装 act_runner.exe（标签 deploy，无 docker:// 前缀 =
# host 直跑），专供 ci.yml 的 deploy job。
#
# 自启方案（AtStartup + watchdog，脱离登录依赖）：
#   1. 计划任务 mag-act-runner-host：AtStartup 触发，SYSTEM 账户运行 run-runner.cmd，
#      解决"宿主重启后无人登录 → runner 离线 → deploy 静默停摆"的问题（旧方案 AtLogOn
#      仍要求有人登录，见 docs/CICD_MODULE_MAP_AND_RISKS.md 的 R6）。
#   2. 计划任务 mag-runner-host-watchdog：每 1 分钟探活 act_runner.exe，进程崩溃后
#      自动拉起（run#180 卡死的根因正是 runner 崩溃后无人拉起）。
#   3. run-runner.cmd 把 daemon 的 stdout/stderr 落盘到 runner.log，排障可观测。
#
# 前置：scripts/gitea_init.ps1 已跑过（.env 有 MAG_GITEA_RUNNER_TOKEN）；
#       宿主已有 git（deploy job 的 checkout 需要）。
# 用法（仓库根目录）：
#   powershell -ExecutionPolicy Bypass -File cicd\install_host_runner.ps1
#   重装（重下 exe + 重新注册）：… -Force
# 回滚：Unregister-ScheduledTask -TaskName mag-act-runner-host,mag-runner-host-watchdog
#       + Stop-Process -Name act_runner
# ============================================================================
param(
  [string]$GiteaUrl = "http://127.0.0.1:3300",
  [string]$EnvFile = "script/docker/.env",
  [string]$Name = "mag-runner-host",
  [string]$InstallDir = "$env:ProgramData\mag-act-runner",
  [switch]$Force
)
$ErrorActionPreference = "Stop"

# --- 读取 Runner 注册令牌（gitea_init.ps1 写入） ---
$tokenLine = Get-Content $EnvFile | Where-Object { $_ -match '^MAG_GITEA_RUNNER_TOKEN=(.+)$' }
if (-not $tokenLine) { throw "$EnvFile 缺少 MAG_GITEA_RUNNER_TOKEN，请先执行 scripts/gitea_init.ps1" }
$token = $Matches[1].Trim()

New-Item -ItemType Directory -Force -Path $InstallDir | Out-Null
$exe = Join-Path $InstallDir "act_runner.exe"
$cfg = Join-Path $InstallDir "config.yaml"

# --- 已在跑：默认幂等跳过 ---
if ((Get-Process act_runner -ErrorAction SilentlyContinue) -and -not $Force) {
  Write-Host "act_runner 已在运行，跳过安装。重装请先 Stop-Process -Name act_runner 后加 -Force。"
  exit 0
}
if ($Force) { Get-Process act_runner -ErrorAction SilentlyContinue | Stop-Process -Force }

# --- 下载 act_runner.exe（gitea.com 官方 latest，windows-amd64） ---
if (-not (Test-Path $exe) -or $Force) {
  Write-Host "下载 act_runner（gitea.com latest release）..."
  $rel = Invoke-RestMethod -Uri "https://gitea.com/api/v1/repos/gitea/act_runner/releases/latest" -TimeoutSec 60
  $asset = $rel.assets | Where-Object { $_.name -match 'windows-amd64\.exe$' } | Select-Object -First 1
  if (-not $asset) { throw "latest release 中未找到 windows-amd64.exe（离线请手工下载放至 $exe）" }
  Invoke-WebRequest -Uri $asset.browser_download_url -OutFile $exe -UseBasicParsing -TimeoutSec 300
  Write-Host "已下载 $($asset.name) -> $exe"
}

# --- 最小 config.yaml（host 模式无需 container 段；绝对路径防任意 cwd） ---
$runFile = (Join-Path $InstallDir ".runner") -replace '\\', '/'
$workDir = (Join-Path $InstallDir "workspace") -replace '\\', '/'
@"
log:
  level: info
runner:
  file: $runFile
  capacity: 1        # 部署排队串行，与 ci.yml deploy concurrency 一致
  timeout: 30m
host:
  workdir_parent: $workDir
"@ | Set-Content -Path $cfg -Encoding ASCII

# --- 注册（标签 deploy：无 docker:// 前缀 = host 直跑） ---
if (-not (Test-Path (Join-Path $InstallDir ".runner")) -or $Force) {
  & $exe register --no-interactive --config $cfg --instance $GiteaUrl --token $token --name $Name --labels "deploy"
  if ($LASTEXITCODE -ne 0) { throw "runner 注册失败（检查 Gitea 可达性与 token 有效性）" }
}

# --- 落盘日志 + cmd 包装脚本（daemon 的 stdout 必须重定向，否则崩了无据可查） ---
$log = Join-Path $InstallDir "runner.log"
$runCmd = Join-Path $InstallDir "run-runner.cmd"
@"
@echo off
cd /d $InstallDir
"$exe" daemon --config "$cfg" >> "$log" 2>&1
"@ | Set-Content -Path $runCmd -Encoding ASCII

# --- watchdog.ps1（每 1 分钟探活，进程崩溃后自动拉起；纯 ASCII 无中文，规避 PS5.1 无 BOM 坑） ---
$watchdog = Join-Path $InstallDir "watchdog.ps1"
@'
# watchdog.ps1 - host runner watchdog (auto-revive)
# Detects whether act_runner.exe is alive; if not, restarts the daemon.
$ErrorActionPreference = 'Stop'
$RunnerDir = 'C:\ProgramData\mag-act-runner'
$Exe       = Join-Path $RunnerDir 'act_runner.exe'
$Config    = Join-Path $RunnerDir 'config.yaml'
$LogFile   = Join-Path $RunnerDir 'runner.log'
$ErrFile   = Join-Path $RunnerDir 'runner.err.log'
$WdgLog    = Join-Path $RunnerDir 'watchdog.log'
$LockFile  = Join-Path $RunnerDir 'watchdog.lock'
function Write-WdgLog {
    param([string]$Msg)
    $line = '{0} {1}' -f (Get-Date -Format 'yyyy-MM-dd HH:mm:ss'), $Msg
    Add-Content -Path $WdgLog -Value $line -Encoding UTF8
}
try {
    $lock = [System.IO.File]::Open($LockFile, 'OpenOrCreate', 'ReadWrite', 'None')
} catch {
    exit 0
}
try {
    $proc = Get-Process -Name 'act_runner' -ErrorAction SilentlyContinue
    if ($proc) { exit 0 }
    Write-WdgLog 'act_runner.exe not running, starting daemon...'
    $startArgs = @{
        FilePath               = $Exe
        ArgumentList           = @('daemon', '--config', $Config)
        WorkingDirectory       = $RunnerDir
        WindowStyle            = 'Hidden'
        PassThru               = $true
        RedirectStandardOutput = $LogFile
        RedirectStandardError  = $ErrFile
    }
    $started = Start-Process @startArgs
    Start-Sleep -Seconds 3
    $alive = Get-Process -Id $started.Id -ErrorAction SilentlyContinue
    if ($alive) {
        Write-WdgLog ("started act_runner.exe pid={0}" -f $started.Id)
    } else {
        Write-WdgLog ("WARN: act_runner.exe pid={0} exited immediately, check {1}" -f $started.Id, $LogFile)
    }
} finally {
    $lock.Close()
}
'@ | Set-Content -Path $watchdog -Encoding ASCII

# --- 计划任务 1：AtStartup 自启（SYSTEM 账户，脱离登录依赖） ---
$taskName = "mag-act-runner-host"
if (Get-ScheduledTask -TaskName $taskName -ErrorAction SilentlyContinue) {
  Unregister-ScheduledTask -TaskName $taskName -Confirm:$false
}
$action = New-ScheduledTaskAction -Execute $runCmd -WorkingDirectory $InstallDir
$trigger = New-ScheduledTaskTrigger -AtStartup
$settings = New-ScheduledTaskSettingsSet
$settings.DontStopIfGoingOnBatteries = $true
$settings.StartWhenAvailable = $true
$settings.MultipleInstances = 'IgnoreNew'
$settings.ExecutionTimeLimit = 'PT0S'
$principal = New-ScheduledTaskPrincipal -UserId 'SYSTEM' -LogonType ServiceAccount -RunLevel Highest
Register-ScheduledTask -TaskName $taskName -Action $action -Trigger $trigger -Settings $settings -Principal $principal `
  -Description "mag-stack CD deploy runner (act_runner host mode, label=deploy, AtStartup)" -Force | Out-Null

# --- 计划任务 2：watchdog 每 1 分钟探活（崩溃自动拉起） ---
$wdTaskName = "mag-runner-host-watchdog"
if (Get-ScheduledTask -TaskName $wdTaskName -ErrorAction SilentlyContinue) {
  Unregister-ScheduledTask -TaskName $wdTaskName -Confirm:$false
}
$wdAction = New-ScheduledTaskAction -Execute 'powershell.exe' `
  -Argument '-NoProfile -ExecutionPolicy Bypass -WindowStyle Hidden -File "C:\ProgramData\mag-act-runner\watchdog.ps1"' `
  -WorkingDirectory $InstallDir
$wdBoot = New-ScheduledTaskTrigger -AtStartup
$wdRep  = New-ScheduledTaskTrigger -Once -At (Get-Date).AddMinutes(1) -RepetitionInterval (New-TimeSpan -Minutes 1)
# 别给 Repetition.Duration 赋值：写 'P1D' 会让「每 1 分钟探活」只重复一天就静默停止
# （2026-11-01 就是按 P1D 装的，11-02 起 watchdog 再没跑过，act_runner 崩了没人拉起，
#  11-03 run#62 的 deploy 因此一直排队到人工重启）。留空 = 无限重复。
$wdRep.Repetition.StopAtDurationEnd = $false
$wdSettings = New-ScheduledTaskSettingsSet
$wdSettings.DontStopIfGoingOnBatteries = $true
$wdSettings.StartWhenAvailable = $true
$wdSettings.MultipleInstances = 'IgnoreNew'
$wdSettings.ExecutionTimeLimit = 'PT0S'
$wdPrincipal = New-ScheduledTaskPrincipal -UserId 'SYSTEM' -LogonType ServiceAccount -RunLevel Highest
Register-ScheduledTask -TaskName $wdTaskName -Action $wdAction -Trigger @($wdBoot, $wdRep) `
  -Settings $wdSettings -Principal $wdPrincipal -Force | Out-Null

# --- 立即启动 runner 并验证 ---
Get-Process act_runner -ErrorAction SilentlyContinue | Stop-Process -Force
Start-Sleep -Seconds 1
Start-ScheduledTask -TaskName $taskName
Start-Sleep -Seconds 8
if (-not (Get-Process act_runner -ErrorAction SilentlyContinue)) {
  throw "act_runner 启动失败，查看日志 $log；或手工执行：$runCmd"
}

Write-Host ""
Write-Host "完成。已注册两个计划任务：" -ForegroundColor Green
Write-Host "  1) $taskName         —— AtStartup 自启（SYSTEM），脱离登录依赖"
Write-Host "  2) $wdTaskName —— 每 1 分钟探活，崩溃自动拉起"
Write-Host "验证：浏览器打开 $GiteaUrl -> 仓库 mag/mag-stack -> 设置 -> Actions -> Runners"
Write-Host "应出现 '$Name'（标签 deploy）。随后推 main/tag 即触发 ci.yml 的 deploy job 自动部署。"
