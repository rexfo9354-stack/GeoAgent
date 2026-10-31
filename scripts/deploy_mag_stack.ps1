### 地磁平台 · CD 部署流水线（单机/多目标可交付形态）
###
# 形态：
#   -Target local            本机部署（默认）
#   -Target tcp://host:port  远端 Docker daemon（演练位 DinD | 任意暴露 tcp 的 engine）
#   -Target ssh://user@host  经 SSH 访达的远端 Docker（真实第二台机器）
#   -Target <context>        已定义 docker context 名
#   任意非 local 目标必须带 -HealthUrl <转发后的 http://…/actuator/health URL>
#
# 用法：
#   powershell -File scripts/deploy_mag_stack.ps1                       # 本机部署,版本号自动生成
#   powershell -File scripts/deploy_mag_stack.ps1 -Version vX -Build    # 先构建再部署(仅本机)
#   powershell -File scripts/deploy_mag_stack.ps1 -Rollback [-To vX]    # 回滚
#   powershell -File scripts/deploy_mag_stack.ps1 -List [-Target t]     # 部署历史(按目标)
#
#   多目标(先 bootstrap_target.ps1 初始化目标机):
#     powershell -File scripts/deploy_mag_stack.ps1 -Target tcp://127.0.0.1:2378 `
#         -EnvFile script/docker/.env.target-dind -HealthUrl http://127.0.0.1:18083 -Version vX
#
#   registry 通道(替代 tar 流,docker login <reg> 后):
#     … -Push -Registry <reg-host[:port]> ; 目标机 env:MAG_IMAGE_PREFIX=<reg>/mag-stack
#
# 原则:① 部署/回滚一律 --no-build(严禁触发现场构建,防"分身镜像")
#     ② 健康闸门失败自动回滚上一稳定版 ③ JC 账目按目标分账(.deploy-current.<label>.txt)
param(
    [string]$Version,
    # 默认优先取 MAG_ENV_FILE（CI deploy job 就是这样注入的），否则回落到开发用 .env.dev。
    # 回滚演练踩过：手动跑不传 -EnvFile 时用 .env.dev，缺 MAG_AGENT_TOOL_KEY，
    # compose 在 ${VAR:?} 处直接中止，报错信息指向 .env，与实际读的文件不符，极易误判。
    [string]$EnvFile = $(if ($env:MAG_ENV_FILE) { $env:MAG_ENV_FILE } else { "script/docker/.env.dev" }),
    [string]$Target = 'local',
    [string]$HealthUrl = '',
    [switch]$Rollback,
    [string]$To,
    [switch]$List,
    [switch]$Build,
    [switch]$Push,
    [string]$Registry = '',
    [string]$RegistryPush = '',
    [int]$HealthTimeout = 180
)

$ErrorActionPreference = 'Stop'
Set-Location (Split-Path -Parent $PSScriptRoot)
$composeFile = (Resolve-Path 'script/docker/docker-compose.mag-stack.yml').Path
if (-not (Test-Path $EnvFile)) { throw "env file not found: $EnvFile" }
$envFilePath = (Resolve-Path $EnvFile).Path

# --- env 完整性前置校验 -------------------------------------------------------
# compose 里 `${VAR:?...}` 是硬必填：缺一个就整份文件解析失败，且在 `compose up` 阶段才炸
# （回滚时等于「回滚动作根本没开始」）。这里提前把缺的键一次性列清楚，避免读错文件瞎猜。
function Assert-EnvComplete {
    param([string]$composePath, [string]$envPath)
    $text = Get-Content $composePath -Raw
    $required = [regex]::Matches($text, '\$\{([A-Za-z_][A-Za-z0-9_]*):\?') |
        ForEach-Object { $_.Groups[1].Value } | Sort-Object -Unique
    if (-not $required) { return }
    $defined = @{}
    foreach ($line in (Get-Content $envPath)) {
        if ($line -match '^\s*#' -or $line -notmatch '^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=\s*(.*)$') { continue }
        $defined[$Matches[1]] = $Matches[2].Trim().Trim('"').Trim("'")
    }
    $missing = @($required | Where-Object { -not $defined.ContainsKey($_) -or [string]::IsNullOrWhiteSpace($defined[$_]) })
    if ($missing.Count -gt 0) {
        throw ("env 文件不完整，compose 必填变量缺失 {0} 个：{1}`n  实际读取: {2}`n  处理: 用 -EnvFile 指定完整文件（CI 部署位是 %MAG_ENV_FILE%，即 C:\ProgramData\mag-act-runner\env\mag-stack.env）" -f $missing.Count, ($missing -join ', '), $envPath)
    }
}
Assert-EnvComplete -composePath $composeFile -envPath $envFilePath

$repo = 'mag-stack'
$localHealth = 'http://127.0.0.1:8083/actuator/health'

# --- 目标解析 ---
function Resolve-Target {
    param([string]$t)
    $safe = ($t -replace '[^A-Za-z0-9_.-]', '-')
    if (-not $t -or $t -eq 'local') { return @{ Host = ''; Label = 'local'; DockerArgs = @(); LabelRaw = $t } }
    if ($t.StartsWith('tcp://')) { return @{ Host = $t;   Label = $safe; DockerArgs = @('-H', $t); LabelRaw = $t } }
    if ($t.StartsWith('ssh://')) { return @{ Host = $t;   Label = $safe; DockerArgs = @('-H', $t); LabelRaw = $t } }
    $meta = docker context inspect $t 2>$null | ConvertFrom-Json
    if (-not $meta) { throw "无法解析 -Target '$t'(tcp://|ssh://|docker context 名|local)" }
    $ep = [string]$meta[0].Endpoints.docker.Host
    $scheme = ($ep -split '://')[0]
    if ($scheme -in @('npipe', 'unix')) { return @{ Host = ''; Label = $safe; DockerArgs = @(); LabelRaw = $t } }
    return @{ Host = $ep; Label = $safe; DockerArgs = @('-H', $ep); LabelRaw = $t }
}
$T = Resolve-Target $Target
# 注意:compose 走 DOCKER_HOST 环境变量;docker CLI 走 -H 参数
$prevHost = $env:DOCKER_HOST
if ($T.Host) { $env:DOCKER_HOST = $T.Host }

try {
    # 账本默认落在 repo 内；CI 在 runner 工作区里执行时用 MAG_DEPLOY_HISTORY 指回仓库里的规范路径，
    # 否则部署记录会写进临时工作区，GoManege CI/CD 面板（读仓库内账本）看不到 CI 产生的部署。
    $historyFile = if ($env:MAG_DEPLOY_HISTORY) { $env:MAG_DEPLOY_HISTORY } else { 'script/docker/deploy_history.jsonl' }
    # 当前版本指针必须与账本同域：CI 每次都是干净 checkout 的临时工作区，指针若留在工作区里，
    # 下一次运行就丢失 → -Rollback 找不到目标。默认跟随账本目录，可用 MAG_DEPLOY_CURRENT 覆盖。
    $stateDir = if ($env:MAG_DEPLOY_CURRENT) { $env:MAG_DEPLOY_CURRENT }
                elseif ($env:MAG_DEPLOY_HISTORY) { Split-Path -Parent $env:MAG_DEPLOY_HISTORY }
                else { 'script/docker' }
    if ($T.Label -eq 'local') { $currentFile = Join-Path $stateDir '.deploy-current.txt' }
    else { $currentFile = Join-Path $stateDir ".deploy-current.$($T.Label).txt" }

    function Get-StableVersions {
        param([string[]]$Exclude)
        if (-not (Test-Path $historyFile)) { return @() }
        # 必须包 @()——单元素管线坍缩成标量字符串,$stable[-1] 会取到末字符(缺陷②已修)
        @(Get-Content $historyFile | ForEach-Object { $_ | ConvertFrom-Json } |
            Where-Object { $_.status -eq 'ok' -and $_.target -eq $T.Label -and $Exclude -notcontains $_.version } |
            Select-Object -ExpandProperty version)
    }

    function New-HistoryRecord {
        param([string]$ver, [string]$act, [string]$st, [string]$note)
        [pscustomobject]@{
            time = (Get-Date -Format 'yyyy-MM-ddTHH:mm:ss'); version = $ver
            action = $act; status = $st; target = $T.Label; note = $note
        } | ConvertTo-Json -Compress | Add-Content -Path $historyFile -Encoding utf8
    }

    function Wait-Healthy {
        param([string]$url, [int]$timeout)
        Write-Host "❤ 健康闸门($timeout s): $url" -ForegroundColor Cyan
        # 本地目标改探容器自身 HEALTHCHECK：compose 不向宿主发布 mag-server 端口（宿主 8083 上
        # 是反向代理，返回 502），宿主侧 HTTP 探测永远判失败 → CI 明明部署成功却记 fail 并触发回滚。
        $byContainer = -not $T.Host
        $deadline = (Get-Date).AddSeconds($timeout)
        while ((Get-Date) -lt $deadline) {
            Start-Sleep -Seconds 3
            if ($byContainer) {
                $st = (& docker inspect --format '{{if .State.Health}}{{.State.Health.Status}}{{else}}{{.State.Status}}{{end}}' mag-server 2>$null)
                if ($st -eq 'healthy') {
                    Write-Host '   container health = healthy ✓'
                    return $true
                }
                Write-Host "   $(Get-Date -Format HH:mm:ss) 未就绪($st),继续等待…"
                continue
            }
            try {
                $r = Invoke-WebRequest $url -UseBasicParsing -TimeoutSec 3
                $body = if ($r.Content -is [byte[]]) { [System.Text.Encoding]::UTF8.GetString($r.Content) } else { [string]$r.Content }
                if ($body -match '"status":"UP"') {
                    Write-Host '   /actuator/health = UP ✓'
                    return $true
                }
            } catch { Write-Host "   $(Get-Date -Format HH:mm:ss) 未就绪,继续等待…" }
        }
        return $false
    }

    # 需要流转的镜像集合(核心三件;可 -InfraTar 打进 infra)
    function Get-ImageSet {
        param([string]$ver)
        $set = @("${repo}/mag-server:$ver")
        docker images --format '{{.Repository}}:{{.Tag}}' | Out-Null; # 刷新
        if (docker images --format '{{.Repository}}:{{.Tag}}' | Where-Object { $_ -eq "${repo}/mag-front:local" }) { $set += "${repo}/mag-front:local" }
        if (docker images --format '{{.Repository}}:{{.Tag}}' | Where-Object { $_ -eq "${repo}/device-gateway:local" }) { $set += "${repo}/device-gateway:local" }
        return ,$set
    }

    if ($Push -and -not $Registry) { throw '-Push 需要 -Registry <host[:port]>' }
    if ($T.Host -and -not $HealthUrl -and -not $List) { throw "多目标必须提供 -HealthUrl(目标机/演练位转发后的健康检查 URL)" }
    $gateUrl = if ($T.Host) { $HealthUrl } else { $localHealth }
    $current = if (Test-Path $currentFile) { [string](Get-Content $currentFile | Select-Object -First 1) } else { '' }

    if ($List) {
        Write-Host "== 部署历史 target=$($T.Label) ==" -ForegroundColor Cyan
        if (Test-Path $currentFile) { Write-Host "当前运行版本: $current" }
        if (Test-Path $historyFile) {
            Get-Content $historyFile | ForEach-Object {
                $j = $_ | ConvertFrom-Json
                if ($j.target -eq $T.Label) { Write-Host $_ }
            } | Select-Object -Last 20
        } else { Write-Host '(空)' }
        return
    }

    if ($Rollback) {
        $target = if ($To) { $To } else {
            $stable = @(Get-StableVersions -Exclude @($current, 'local'))
            if (-not $stable) { throw "无可用稳定版本可回滚(目标=$($T.Label))" }
            $stable[-1]
        }
        Write-Host "⇚ 回滚[$($T.Label)]: $current → $target" -ForegroundColor Yellow
        docker @($T.DockerArgs) images "${repo}/mag-server:$target" --format '{{.Repository}}:{{.Tag}}' | Out-Null
        $exit = $LASTEXITCODE
        $found = docker @($T.DockerArgs) images --format '{{.Repository}}:{{.Tag}}' | Where-Object { $_ -eq "${repo}/mag-server:$target" }
        if (-not $found) { throw "回滚目标镜像不存在于目标机: ${repo}/mag-server:$target" }
        $env:MAG_SERVER_TAG = $target
        docker compose --env-file $envFilePath -f $composeFile up -d --no-build mag-server
        if ($LASTEXITCODE -ne 0) { throw "compose up(回滚)失败: ${repo}/mag-server:$target" }
        if (Wait-Healthy $gateUrl $HealthTimeout) {
            Set-Content -Path $currentFile -Value $target -NoNewline
            New-HistoryRecord $target 'rollback' 'ok' "回滚目标=$target"
            Write-Host "✔ 回滚完成,当前版本=$target" -ForegroundColor Green
        } else {
            New-HistoryRecord $target 'rollback' 'fail' '回滚后健康闸门仍不过'
            throw '回滚失败:目标版本健康检查未通过,请人工介入'
        }
        return
    }

    # ---- 正常部署 ----
    $sha = [string](git rev-parse --short HEAD)
    if (-not $Version) { $Version = "v$(Get-Date -Format 'yyyyMMdd-HHmmss')" }

    if ($Build) {
        if ($T.Host) { throw '-Build 仅支持本机(先本机构建,再经 -Target 分发)' }
        Write-Host '构建 jar + 镜像(local tag)…' -ForegroundColor Cyan
        & "$PSScriptRoot\build_mag_backend.ps1"
        if ($LASTEXITCODE -ne 0) { throw '构建失败' }
        docker compose --env-file $envFilePath -f $composeFile build mag-server
        if ($LASTEXITCODE -ne 0) { throw '镜像构建失败' }
    }

    Write-Host "→ 部署[$($T.Label)] 版本=$Version(git=$sha,env=$EnvFile)" -ForegroundColor Cyan

    # ---- 源机侧动作(打标/枚举镜像/save/registry push)必须面向本机 daemon ----
    # (脚本开头已把 DOCKER_HOST 切到目标;此处显式切回,动作序列与 bootstrap 同构)
    $env:DOCKER_HOST = if ($prevHost) { $prevHost } else { $null }
    docker tag "${repo}/mag-server:local" "${repo}/mag-server:$Version"
    if ($LASTEXITCODE -ne 0) { throw "版本打标失败(确认 ${repo}/mag-server:local 已构建)" }
    $set = Get-ImageSet $Version

    if ($T.Host) {
        if ($Push) {
            # 通道: 宿主 push 到 RegistryPush(默认=Registry);目标机从 Registry(目标机可解析地址)pull。
            # 引用前缀以 -Registry 为准(仓库内容与 push 端点无关);演练位 host push 走 127.0.0.1:2379
            # (localhost 默认豁免 TLS),嵌套 daemon 须 --insecure-registry 指向 Registry。
            $pushReg = if ($RegistryPush) { $RegistryPush } else { $Registry }
            foreach ($img in $set) {
                $ref = "$Registry/$img"
                & docker tag $img $ref
                if ($LASTEXITCODE -ne 0) { throw "registry tag 失败: $img → $ref" }
                if ($pushReg -ne $Registry) {
                    & docker tag $img "$pushReg/$img"
                    if ($LASTEXITCODE -ne 0) { throw "registry tag 失败: $img → $pushReg/$img" }
                }
                $pushRef = if ($pushReg -ne $Registry) { "$pushReg/$img" } else { $ref }
                & docker push $pushRef *> "$env:TEMP\mag-push.log"
                if ($LASTEXITCODE -ne 0) { throw "registry push 失败: $pushRef(先 docker login $pushReg)" }
                Write-Host ("   pushed: " + (Get-Content "$env:TEMP\mag-push.log" | Select-Object -Last 1).Trim())
                & docker rmi $ref *>> "$env:TEMP\mag-push.log"
            }
            Write-Host "→ 已推送 $($set.Count) 镜像 → ${Registry}/"

            # 目标机从 registry 拉本版本镜像并复原本地命名(compose 以本地 name 引用)
            $env:DOCKER_HOST = $T.Host
            foreach ($img in $set) {
                $ref = "$Registry/$img"
                & docker @($T.DockerArgs) pull -q $ref *> "$env:TEMP\mag-pull.log"
                if ($LASTEXITCODE -ne 0) { throw "目标机 pull 失败: $ref(嵌套 daemon 需 --insecure-registry=$Registry)" }
                & docker @($T.DockerArgs) tag $ref $img
                if ($LASTEXITCODE -ne 0) { throw "目标机 tag 复原失败: $ref → $img" }
                Write-Host "   target-pulled: $ref → $img"
            }
        } else {
            Write-Host '→ docker save|load 分发镜像到目标…' -ForegroundColor Cyan
            $tarFile = Join-Path ([IO.Path]::GetTempPath()) "mag-deploy-$($T.Label).tar"
            & docker save -o $tarFile @set          # save 面向本机(上面已切回)
            if ($LASTEXITCODE -ne 0) { throw 'docker save 失败' }
            Write-Host "   tar=$([Math]::Round((Get-Item $tarFile).Length/1MB)) MB"
            $env:DOCKER_HOST = $T.Host              # load 流式打到目标 daemon
            & docker load -i $tarFile
            if ($LASTEXITCODE -ne 0) { throw 'docker load 失败(通道/tar)' }
            Remove-Item $tarFile -Force -ErrorAction SilentlyContinue
        }
        # compose 在目标机跑会因 build: 段引用本地路径——up 一律 --no-build,这段仅被引用不执行 ✓
    }

    $env:MAG_SERVER_TAG = $Version
    docker compose --env-file $envFilePath -f $composeFile up -d --no-build mag-server
    if ($LASTEXITCODE -ne 0) { throw 'compose up 失败(目标机镜像/网络自查?-Build 或 bootstrap 分发)' }

    if (Wait-Healthy $gateUrl $HealthTimeout) {
        Set-Content -Path $currentFile -Value $Version -NoNewline
        New-HistoryRecord $Version 'deploy' 'ok' "git=$sha"
        Write-Host "✔ 部署成功[$($T.Label)]: $Version(上一版=$(if ($current) { $current } else { '无' }))" -ForegroundColor Green
    } else {
        New-HistoryRecord $Version 'deploy' 'fail' "git=$sha"
        Write-Host "✘ 健康闸门未通过($HealthTimeout s)——自动回滚" -ForegroundColor Red
        if ($current -and $current -ne $Version) {
            $env:MAG_SERVER_TAG = $current
            docker compose --env-file $envFilePath -f $composeFile up -d --no-build mag-server
            if ($LASTEXITCODE -ne 0) { New-HistoryRecord $current 'rollback' 'fail' '自动回滚 up 失败,请人工介入'; throw '自动回滚 up 失败——请人工介入' }
            if (Wait-Healthy $gateUrl $HealthTimeout) {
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
} finally {
    if ($prevHost -ne $null) { $env:DOCKER_HOST = $prevHost } else { Remove-Item Env:\DOCKER_HOST -ErrorAction SilentlyContinue }
}
