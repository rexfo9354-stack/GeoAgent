# ============================================================================
# 宿主 act_runner 安装（cicd/ 目录：CD 补充产物）
#
# 为什么需要第二个 runner：容器 runner（mag-gitea-runner）的 job 跑在 Linux
# 容器里，没有 docker CLI 和 PowerShell，无法执行 deploy_mag_stack.ps1。
# 本脚本在 Windows 宿主安装 act_runner.exe（标签 deploy，无 docker:// 前缀 =
# host 直跑），专供 ci.yml 的 deploy job，并写入 Startup 文件夹实现登录自启。
#
# 自启方案说明：Windows 服务（New-Service）下 act_runner 以 LocalSystem 启动会
# 静默退出；改为「登录触发计划任务 + cmd 包装脚本」，既保留用户会话环境，又能把
# daemon 日志落盘（Startup 文件夹 vbs 无法重定向输出，排障时完全不可观测）。
#
# 前置：scripts/gitea_init.ps1 已跑过（.env 有 MAG_GITEA_RUNNER_TOKEN）；
#       宿主已有 git（deploy job 的 checkout 需要）。
# 用法（仓库根目录）：
#   powershell -ExecutionPolicy Bypass -File cicd\install_host_runner.ps1
#   重装（重下 exe + 重新注册）：… -Force
# 回滚：删除 Startup\mag-act-runner.vbs + Stop-Process -Name act_runner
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

# --- 登录自启：计划任务（AtLogOn，无窗口，计划任务托管 = 进程不随父 shell 退出） ---
$taskName = "mag-act-runner"
if (Get-ScheduledTask -TaskName $taskName -ErrorAction SilentlyContinue) {
  Unregister-ScheduledTask -TaskName $taskName -Confirm:$false
}
$action = New-ScheduledTaskAction -Execute $runCmd -WorkingDirectory $InstallDir
$trigger = New-ScheduledTaskTrigger -AtLogOn
$settings = New-ScheduledTaskSettingsSet -AllowStartIfOnBatteries -DontStopIfGoingOnBatteries `
  -StartWhenAvailable -ExecutionTimeLimit (New-TimeSpan -Days 0) `
  -RestartCount 3 -RestartInterval (New-TimeSpan -Minutes 1)
Register-ScheduledTask -TaskName $taskName -Action $action -Trigger $trigger -Settings $settings `
  -Description "mag-stack CD deploy runner (act_runner host mode, label=deploy)" -Force | Out-Null

Get-Process act_runner -ErrorAction SilentlyContinue | Stop-Process -Force
Start-Sleep -Seconds 1
Start-ScheduledTask -TaskName $taskName
Start-Sleep -Seconds 8
if (-not (Get-Process act_runner -ErrorAction SilentlyContinue)) {
  throw "act_runner 启动失败，查看日志 $log；或手工执行：$runCmd"
}

Write-Host ""
Write-Host "完成（登录自启已写入 $vbs）。" -ForegroundColor Green
Write-Host "验证：浏览器打开 $GiteaUrl -> 仓库 mag/mag-stack -> 设置 -> Actions -> Runners" -ForegroundColor Green
Write-Host "应出现 '$Name'（标签 deploy）。随后推 main/tag 即触发 ci.yml 的 deploy job 自动部署。"
