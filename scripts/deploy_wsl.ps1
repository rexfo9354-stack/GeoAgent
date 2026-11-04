# deploy_wsl.ps1 — 把本机刚构建好的镜像同步部署到 WSL Linux 栈（双栈 CD 的 Linux 侧）
#
# 用途：deploy_mag_stack.ps1 -Build 在 Windows 本机 Docker 构建并部署成功后，
#       将本次 release 的镜像 docker save → WSL docker load → 执行 wsl_linux_prod.sh
#       （compose up -d --no-build，WSL 侧不编译），最后做宿主侧健康闸门 + 账本回写。
#
# 用法（一般由 .github/workflows/ci.yml 的 deploy job 调用）：
#   powershell -File scripts/deploy_wsl.ps1 -Version sha-1f8c1dc [-RepoRoot <repo根>] [-Distro Ubuntu]
#   手动全量同步也可：-Services mag-server,mag-front,device-gateway
#
# 前置：
#   - WSL 发行版在跑（计划任务 WSL-KeepAlive-SSH 保证）；WSL 内 docker 可用（root 直连）
#   - 本机已构建 mag-stack/<image>:local 镜像（deploy_mag_stack.ps1 -Build 产物）
param(
    [string]$Version = '',
    [string]$RepoRoot = (Split-Path -Parent $PSScriptRoot),
    [string]$Distro = 'Ubuntu',
    # 与 CI deploy job 的 MAG_ENV_FILE 保持一致（wsl_linux_prod.sh 默认也指向这里）
    [string]$EnvFile = 'C:\ProgramData\mag-act-runner\env\mag-stack.env',
    [string]$HealthUrl = 'http://127.0.0.1:18092/',
    [int]$HealthTimeoutSec = 240,
    [string[]]$Services = @(),
    # 只解析服务集 + 校验本机镜像齐备，不做 save/load/compose（安全演练用）
    [switch]$DryRun,
    [switch]$SkipHistory
)
$ErrorActionPreference = 'Stop'
$repo = 'mag-stack'
# 账本以 MAG_DEPLOY_HISTORY 为准（ci.yml 指向宿主仓库那份）：CI 的 checkout 里这份文件
# 不含运行期记录，只读它取不到本版本 services，会回落成 @('mag-server')，
# 于是 mag-front 镜像不同步、WSL 侧前端长期停在旧镜像（run#67 实测）。
$historyFile = if ($env:MAG_DEPLOY_HISTORY) { $env:MAG_DEPLOY_HISTORY } else { Join-Path $RepoRoot 'script\docker\deploy_history.jsonl' }
$workDir = 'C:\ProgramData\mag-act-runner'

function Get-ImageName([string]$svc) {
    if ($svc -eq 'mag-algo-ppigrf') { return 'algo-ppigrf' }
    return $svc
}

# Windows 路径 → WSL 路径（E:\a\b → /mnt/e/a/b）
function Convert-ToWslPath([string]$p) {
    $full = (Resolve-Path $p).ProviderPath.TrimEnd('\')
    $drive = $full.Substring(0, 1).ToLowerInvariant()
    $rest = $full.Substring(3) -replace '\\', '/'
    if ($rest) { return "/mnt/$drive/$rest" } else { return "/mnt/$drive" }
}

function Add-History([string]$status, [string]$note) {
    if ($SkipHistory) { return }
    $rec = [ordered]@{
        time    = (Get-Date).ToString('yyyy-MM-ddTHH:mm:ss')
        version = if ($Version) { $Version } else { 'manual-wsl' }
        action  = 'deploy'
        status  = $status
        target  = 'wsl'
        note    = $note
    }
    if ($services) { $rec.services = ($services -join ',') }
    ($rec | ConvertTo-Json -Compress) | Add-Content -Path $historyFile -Encoding utf8
}

# ---- 0. WSL 前置检查 ----
# run#78 复盘：WSL 空闲回收后冷启动，CI 在 1.4s 内跑 docker info，WSL 内 docker.service
# （systemd）尚未就绪 → 秒败。这里先显式拉起 daemon，再带 5 次退避重试。
# run#79 复盘：runner 以 SYSTEM 运行，WSL 发行版按用户注册在交互用户下——WSL 冷状态时
# SYSTEM 无法启动它（5 次重试均 0.1s 瞬败），只有发行版已在运行时可附加（run#69 实证）。
# 结论：预热重试只能解决 daemon 慢，解决不了跨用户冷启动。故 WSL 不可达时降级为
# 软跳过（写账本 + 显著告警），不拖垮已全绿的主部署；保持 WSL 常驻由运维侧解决
# （交互用户登录项常驻 `wsl -d Ubuntu -- exec sleep infinity` 或等效 keepalive）。
if (-not $DryRun) {
    wsl -d $Distro -u root -- sh -c 'systemctl start docker 2>/dev/null || service docker start 2>/dev/null || true' *> $null
    $wslOk = $false
    for ($wi = 1; $wi -le 5; $wi++) {
        wsl -d $Distro -u root -- docker info *> $null
        if ($LASTEXITCODE -eq 0) { $wslOk = $true; break }
        Write-Host "WSL($Distro) docker 未就绪（第 $wi/5 次），10s 后重试…" -ForegroundColor Yellow
        Start-Sleep -Seconds 10
    }
    if (-not $wslOk) {
        Write-Host '✘ WSL 不可达（发行版冷状态且 runner 为 SYSTEM，无法跨用户启动）——跳过 WSL Linux 环境同步' -ForegroundColor Red
        Write-Host '  提示：让交互用户保持 WSL 常驻（登录项: wsl -d Ubuntu -- exec sleep infinity），CI 即可附加并同步' -ForegroundColor Yellow
        Add-History 'wsl-skip' 'WSL 不可达（冷状态 + SYSTEM 无法跨用户启动），跳过 Linux 环境同步'
        exit 0
    }
}

# ---- 1. 确定本次 release 服务集 ----
$services = $Services
if (-not $services -or @($services).Count -eq 0) {
    # 默认从账本取「本版本最近一次本机成功部署」的服务清单（与 Get-DeployedServices 同构）
    # 兜底必须含 mag-front：只同步 mag-server 时，WSL 前端会留在上一版镜像（run#67 实测回退一版）。
    $services = @('mag-server', 'mag-front')
    if ($Version -and (Test-Path $historyFile)) {
        $hit = ''
        foreach ($line in Get-Content $historyFile) {
            try { $j = $line | ConvertFrom-Json } catch { continue }
            if ($j.version -eq $Version -and $j.action -eq 'deploy' -and $j.status -eq 'ok' -and $j.services) {
                $hit = [string]$j.services
            }
        }
        if ($hit) { $services = @($hit -split ',' | ForEach-Object { $_.Trim() } | Where-Object { $_ }) }
    }
}
# 账本里的服务清单可能不含 mag-front（该版本没改前端 → 只记了后端服务），
# 但本机存在 mag-front:local 就说明 Windows 侧有比 WSL 更新的前端产物，必须一并同步，
# 否则「删掉 WSL 前端挂载目录」这件事会悄悄把前端回退一版。
if ($services -notcontains 'mag-front') {
    docker image inspect "$repo/mag-front:local" *> $null
    if ($LASTEXITCODE -eq 0) {
        $services = @($services) + 'mag-front'
        Write-Host '  账本未含 mag-front，但本机有 :local 镜像 → 追加同步前端' -ForegroundColor Yellow
    }
}
Write-Host "→ WSL 同步部署 版本=$Version 服务: $($services -join ', ')" -ForegroundColor Cyan

# ---- 2. 校验镜像齐备（:local tag） ----
$refs = @($services | ForEach-Object { "$repo/$(Get-ImageName $_):local" })
$missing = @()
foreach ($ref in $refs) {
    docker image inspect $ref *> $null
    if ($LASTEXITCODE -ne 0) { $missing += $ref }
}
if ($missing) { throw "镜像缺失（先跑 deploy_mag_stack.ps1 -Build）: $($missing -join ', ')" }
if ($DryRun) {
    Write-Host "✓ DryRun：服务集与镜像齐备，未做任何变更（$($services -join ', ')）" -ForegroundColor Green
    return
}

# ---- 3. docker save → WSL docker load ----
New-Item -ItemType Directory -Force -Path $workDir | Out-Null
$tar = Join-Path $workDir 'mag-wsl-sync.tar'
docker save -o $tar @refs
if ($LASTEXITCODE -ne 0) { throw 'docker save 失败' }
Write-Host ("   tar: {0} MB → WSL docker load…" -f [Math]::Round((Get-Item $tar).Length / 1MB))
$tarWsl = Convert-ToWslPath $tar
wsl -d $Distro -u root -- docker load -i $tarWsl
if ($LASTEXITCODE -ne 0) { throw 'WSL docker load 失败' }
Remove-Item $tar -Force -ErrorAction SilentlyContinue
Write-Host '   镜像已导入 WSL' -ForegroundColor Green

# ---- 4. WSL 内起栈（不编译，compose up -d --no-build） ----
$wslRoot = Convert-ToWslPath $RepoRoot
$wslEnv = Convert-ToWslPath $EnvFile
& wsl -d $Distro -u root -- bash -lc "cd '$wslRoot' && MAG_ENV_FILE='$wslEnv' bash scripts/wsl_linux_prod.sh"
if ($LASTEXITCODE -ne 0) { Add-History 'fail' 'wsl compose up 失败'; throw 'WSL compose up 失败（见上方输出）' }

# ---- 5. 健康闸门（宿主侧访问 WSL 暴露的 18092） ----
Write-Host "→ 健康闸门 $HealthUrl" -ForegroundColor Cyan
$deadline = (Get-Date).AddSeconds($HealthTimeoutSec)
$ok = $false
while ((Get-Date) -lt $deadline) {
    try {
        $r = Invoke-WebRequest -Uri $HealthUrl -UseBasicParsing -TimeoutSec 5
        if ($r.StatusCode -eq 200) { $ok = $true; break }
    } catch { }
    Start-Sleep -Seconds 5
}
if (-not $ok) {
    Add-History 'fail' "健康闸门未通过: $HealthUrl"
    throw "WSL 栈健康检查未通过: $HealthUrl（compose up 成功但入口 240s 内未就绪）"
}
Write-Host '   WSL 栈健康 ✓' -ForegroundColor Green

# ---- 6. 账本（面板「部署历史 target=wsl」可见） ----
Add-History 'ok' "wsl=$Distro dist=$wslRoot"
Write-Host "✓ WSL Linux 栈已同步部署: http://127.0.0.1:18092  ($($services -join ', '))" -ForegroundColor Green
