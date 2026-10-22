### 地磁平台 · CD 部署流水线（单机可交付形态）
###
# 远端仓库/镜像仓库缺失(R git remote 为空) → 本机流水线以「版本化镜像 + 健康闸门 + 自动回滚」交付；
# 上云/多机时仅需把第 4 步推镜像换成 registry push（见 ARCHITECTURE_REVIEW §7.2）。
#
# 用法（仓库根目录）:
#   部署最新构建(健康闸门不过自动回滚):
#     powershell -File scripts/deploy_mag_stack.ps1                 # 版本号自动生成
#     powershell -File scripts/deploy_mag_stack.ps1 -Version v20260101-001
#     powershell -File scripts/deploy_mag_stack.ps1 -Build          # 先 mvn package + compose build 再部署
#   回滚:
#     powershell -File scripts/deploy_mag_stack.ps1 -Rollback        # 回到上一个稳定版
#     powershell -File scripts/deploy_mag_stack.ps1 -Rollback -To v20260101-001
#   查看历史:
#     powershell -File scripts/deploy_mag_stack.ps1 -List
#
# 环境隔离: -EnvFile script/docker/.env.dev(默认) / .env.prod——端口与口令由 env 文件供给。
param(
    [string]$Version,
    [string]$EnvFile = "script/docker/.env.dev",
    [switch]$Rollback,
    [string]$To,
    [switch]$List,
    [switch]$Build,
    [int]$HealthTimeout = 180
)

$ErrorActionPreference = 'Stop'
Set-Location (Split-Path -Parent $PSScriptRoot)
$composeFile = 'script/docker/docker-compose.mag-stack.yml'
if (-not (Test-Path $EnvFile)) { throw "env file not found: $EnvFile" }
$envFilePath = Join-Path (Get-Location) $EnvFile
$historyFile = 'script/docker/deploy_history.jsonl'
$currentFile = 'script/docker/.deploy-current.txt'
$imageRepo = 'mag-stack/mag-server'

function Get-StableVersions {
    param([string[]]$Exclude)
    if (-not (Test-Path $historyFile)) { return @() }
    @(Get-Content $historyFile | ForEach-Object {
            $_ | ConvertFrom-Json
        } | Where-Object { $_.status -eq 'ok' -and $Exclude -notcontains $_.version } | Select-Object -ExpandProperty version)
}

function New-HistoryRecord {
    param([string]$ver, [string]$act, [string]$st, [string]$note)
    [pscustomobject]@{
        time   = (Get-Date -Format 'yyyy-MM-ddTHH:mm:ss')
        version = $ver
        action  = $act
        status  = $st
        note    = $note
    } | ConvertTo-Json -Compress | Add-Content -Path $historyFile -Encoding utf8
}

function Wait-Healthy {
    param([int]$timeout)
    Write-Host "❤ 健康闸门($timeout s):" -ForegroundColor Cyan
    $deadline = (Get-Date).AddSeconds($timeout)
    while ((Get-Date) -lt $deadline) {
        Start-Sleep -Seconds 3
        try {
            $r = Invoke-WebRequest 'http://127.0.0.1:8083/actuator/health' -UseBasicParsing -TimeoutSec 3
            # PS5.1 对无 charset 响应返回 byte[]——统一解码后再判
            $body = if ($r.Content -is [byte[]]) { [System.Text.Encoding]::UTF8.GetString($r.Content) } else { [string]$r.Content }
            if ($body -match '"status":"UP"') {
                Write-Host '   /actuator/health = UP ✓'
                return $true
            }
        } catch { Write-Host "   $(Get-Date -Format HH:mm:ss) 未就绪,继续等待…" }
    }
    return $false
}

if ($List) {
    Write-Host '== 部署历史(最近 15 条)==' -ForegroundColor Cyan
    if (Test-Path $currentFile) { Write-Host "当前运行版本: $(Get-Content $currentFile)" }
    if (Test-Path $historyFile) {
        Get-Content $historyFile | Select-Object -Last 15 | ForEach-Object { Write-Host $_ }
    } else { Write-Host '(空)' }
    exit 0
}

if ($Rollback) {
    $current = if (Test-Path $currentFile) { Get-Content $currentFile } else { '' }
    $target = if ($To) { $To } else {
        # 注意:必须包 @() —— 单元素管线会坍缩成标量字符串,$stable[-1] 会取到末字符
        $stable = @(Get-StableVersions -Exclude @($current, 'local'))
        if (-not $stable) { throw "无可用稳定版本可回滚(历史: $historyFile)" }
        $stable[-1]
    }
    Write-Host "⇚ 回滚: $current → $target" -ForegroundColor Yellow
    docker tag "${imageRepo}:$target" "${imageRepo}:$target" | Out-Null
    if ($LASTEXITCODE -ne 0) { throw "回滚目标镜像不存在: ${imageRepo}:$target" }
    $env:MAG_SERVER_TAG = $target
    # --no-build:回滚绝不触发现场构建(历史上曾因目标 tag 缺失被 compose 静默 build 出"分身")
    docker compose --env-file $envFilePath -f $composeFile up -d --no-build mag-server
    if ($LASTEXITCODE -ne 0) { throw "compose up(回滚)失败: ${imageRepo}:$target" }
    if (Wait-Healthy $HealthTimeout) {
        Set-Content -Path $currentFile -Value $target -NoNewline
        New-HistoryRecord $target 'rollback' 'ok' "回滚目标=$target"
        Write-Host "回滚完成,当前版本=$target" -ForegroundColor Green
    } else {
        New-HistoryRecord $target 'rollback' 'fail' '回滚后健康闸门仍不过'
        throw '回滚失败:目标版本健康检查未通过,请人工介入'
    }
    exit 0
}

# ---- 正常部署 ----
$sha = (git rev-parse --short HEAD) 2>$null
if (-not $Version) { $Version = "v$(Get-Date -Format 'yyyyMMdd-HHmmss')" }
$current = if (Test-Path $currentFile) { Get-Content $currentFile } else { '' }

if ($Build) {
    Write-Host '构建 jar + 镜像(local tag)…' -ForegroundColor Cyan
    & "$PSScriptRoot\build_mag_backend.ps1"
    if ($LASTEXITCODE -ne 0) { throw '构建失败' }
    docker compose --env-file $envFilePath -f $composeFile build mag-server
    if ($LASTEXITCODE -ne 0) { throw '镜像构建失败' }
}

Write-Host "→ 部署版本=$Version(基线 local,git=$(if ($sha) { $sha } else { 'n/a' }),env=$EnvFile)" -ForegroundColor Cyan
docker tag "${imageRepo}:local" "${imageRepo}:$Version"
if ($LASTEXITCODE -ne 0) { throw '版本打标失败(确认 mag-stack/mag-server:local 已构建)' }

$env:MAG_SERVER_TAG = $Version
docker compose --env-file $envFilePath -f $composeFile up -d --no-build mag-server
if ($LASTEXITCODE -ne 0) { throw "compose up 失败(镜像 ${imageRepo}:$Version 缺失?先 -Build 或手动构建)" }
if ($LASTEXITCODE -ne 0) { throw 'compose up 失败' }

if (Wait-Healthy $HealthTimeout) {
    Set-Content -Path $currentFile -Value $Version -NoNewline
    New-HistoryRecord $Version 'deploy' 'ok' "git=$sha"
    Write-Host "✔ 部署成功: $Version(上一版=$(if ($current) { $current } else { '无' }))" -ForegroundColor Green
} else {
    New-HistoryRecord $Version 'deploy' 'fail' "git=$sha"
    Write-Host "✘ 健康闸门未通过($HealthTimeout s)——自动回滚" -ForegroundColor Red
    if ($current -and $current -ne $Version) {
        $env:MAG_SERVER_TAG = $current
        docker compose --env-file $envFilePath -f $composeFile up -d --no-build mag-server
        if ($LASTEXITCODE -ne 0) { New-HistoryRecord $current 'rollback' 'fail' '自动回滚 up 失败,请人工介入'; throw '自动回滚 up 失败——请人工介入' }
        if (Wait-Healthy $HealthTimeout) {
            New-HistoryRecord $current 'rollback' 'ok' "部署 $Version 失败后自动回滚"
            Write-Host "✔ 已自动回滚到稳定版: $current" -ForegroundColor Yellow
        } else {
            New-HistoryRecord $current 'rollback' 'fail' '自动回滚后仍未恢复,请人工介入'
            throw '回滚后仍未健康——请人工介入'
        }
    } else {
        Write-Host '✘ 无上一稳定版本可回滚(首次部署失败),保留失败现场供排查' -ForegroundColor Red
        exit 2
    }
}

exit 0
