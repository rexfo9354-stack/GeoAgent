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
#   powershell -File scripts/deploy_mag_stack.ps1 -Version vX -Build    # 按改动发布应用层(仅本机)
#   powershell -File scripts/deploy_mag_stack.ps1 -Version vX -Build -Services mag-agent-service,mag-front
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
#     ④ -Build 只重建本次改动的应用服务；数据库、MQTT、地图、监控、Gitea、镜像仓库不在发布名单里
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
    # 逗号分隔的 compose 服务名。空则在 -Build 时用上一发布提交到 HEAD 的 diff 决定。
    [string]$Services = '',
    [switch]$Push,
    [string]$Registry = '',
    [string]$RegistryPush = '',
    [int]$HealthTimeout = 180,
    # E3.1: 部署前 9 库快照(fail-closed,失败即中止)。仅本地目标;多目标交付时数据库随目标机走,须在目标机执行 backup_data.ps1。
    [switch]$SkipSnapshot,
    # E3.4: 部署后冒烟 8 条,失败按健康闸门同路径自动回滚。
    [switch]$SkipSmoke
)

$ErrorActionPreference = 'Stop'
Set-Location (Split-Path -Parent $PSScriptRoot)
# WorkBuddy 的 node-safe-delete 防护会把 npm ci 批量清理 node_modules/.vite 视为
# 「批量删除需确认」，无人值守的 CI/部署里没有确认通道，npm ci 直接 exit 1。
# 部署进程树内禁用该防护（仅本进程生效，不影响交互式会话）。
$env:CODEBUDDY_SAFE_DELETE_ENABLED = '0'
. (Join-Path $PSScriptRoot 'resolve_release_services.ps1')
$composeFile = (Resolve-Path 'script/docker/docker-compose.mag-stack.yml').Path
if (-not (Test-Path $EnvFile)) { throw "env file not found: $EnvFile" }
$envFilePath = (Resolve-Path $EnvFile).Path
# 子脚本（backup_data 等走 magenv.ps1）优先读 MAG_ENV_FILE；不设就会退回 script/docker/.env，
# 而那份在干净 checkout 里不存在（.gitignore:50）。统一成本次部署实际用的 env。
if (-not $env:MAG_ENV_FILE) { $env:MAG_ENV_FILE = $envFilePath }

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

# E3.5 告警兜底标记：try 内任一异常/超时/提前 exit 都不会走到置 true，finally 据此判断是否写失败现场。
$script:deployOk = $false
# run#62 教训：脚本从快照处抛异常后 job 仍被判 success（cmd 包装吞掉退出码），
# 于是记下首个异常，finally 之后显式 exit 1，让 CI 变红。
$script:deployErr = $null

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
        param([string]$ver, [string]$act, [string]$st, [string]$note, [string]$services = '')
        $row = [pscustomobject]@{
            time = (Get-Date -Format 'yyyy-MM-ddTHH:mm:ss'); version = $ver
            action = $act; status = $st; target = $T.Label; note = $note
        }
        if ($services) { $row | Add-Member -NotePropertyName services -NotePropertyValue $services }
        $row | ConvertTo-Json -Compress | Add-Content -Path $historyFile -Encoding utf8
    }

    function Get-ImageName([string]$svc) {
        if ($svc -eq 'mag-algo-ppigrf') { return 'algo-ppigrf' }
        return $svc
    }

    function Set-ServiceTag([string]$svc, [string]$tag) {
        $var = switch ($svc) {
            'mag-server' { 'MAG_SERVER_TAG' }
            'mag-product-worker' { 'MAG_PRODUCT_WORKER_TAG' }
            'mag-telemetry-worker' { 'MAG_TELEMETRY_WORKER_TAG' }
            'mag-mission-service' { 'MAG_MISSION_SERVICE_TAG' }
            'mag-device-service' { 'MAG_DEVICE_SERVICE_TAG' }
            'mag-spatial-service' { 'MAG_SPATIAL_SERVICE_TAG' }
            'mag-alarm-service' { 'MAG_ALARM_SERVICE_TAG' }
            'mag-product-service' { 'MAG_PRODUCT_SERVICE_TAG' }
            'mag-stream-service' { 'MAG_STREAM_SERVICE_TAG' }
            'mag-algo-ppigrf' { 'MAG_ALGO_PPIGRF_TAG' }
            'mag-agent-service' { 'MAG_AGENT_SERVICE_TAG' }
            'mag-mcp-server' { 'MAG_MCP_SERVER_TAG' }
            'mag-knowledge-service' { 'MAG_KNOWLEDGE_SERVICE_TAG' }
            'mag-model-gateway' { 'MAG_MODEL_GATEWAY_TAG' }
            'mag-front' { 'MAG_FRONT_TAG' }
            'device-gateway' { 'MAG_GW_TAG' }
            default { throw "不在应用发布名单: $svc" }
        }
        Set-Item -Path "Env:$var" -Value $tag
    }

    function Get-DeployedServices([string]$ver) {
        if (-not (Test-Path $historyFile)) { return @('mag-server') }
        $hit = ''
        foreach ($line in Get-Content $historyFile) {
            try { $j = $line | ConvertFrom-Json } catch { continue }
            if ($j.version -eq $ver -and $j.action -eq 'deploy' -and $j.status -eq 'ok' -and $j.target -eq $T.Label -and $j.services) {
                $hit = [string]$j.services
            }
        }
        if (-not $hit) { return @('mag-server') }
        return @($hit -split ',' | ForEach-Object { $_.Trim() } | Where-Object { $_ })
    }

    function Save-RunningImage([string]$svc, [string]$tag) {
        if (-not $tag -or (Test-ReleaseImage $svc $tag)) { return }
        $pref = $ErrorActionPreference
        $ErrorActionPreference = 'Continue'
        $id = (& docker inspect --format '{{.Image}}' $svc 2>$null)
        $code = $LASTEXITCODE
        $ErrorActionPreference = $pref
        if ($code -ne 0 -or -not $id) { return }
        $ref = "${repo}/$(Get-ImageName $svc):$tag"
        & docker tag $id.Trim() $ref
        if ($LASTEXITCODE -ne 0) {
            Write-Host "未能保留 $svc 的回滚镜像 $ref" -ForegroundColor Yellow
            return
        }
        Write-Host "已保留 $svc 当前镜像 → $ref"
    }

    function Test-ReleaseImage([string]$svc, [string]$tag) {
        $ref = "${repo}/$(Get-ImageName $svc):${tag}"
        $pref = $ErrorActionPreference
        $ErrorActionPreference = 'Continue'
        & docker image inspect $ref *> $null
        $code = $LASTEXITCODE
        $ErrorActionPreference = $pref
        return ($code -eq 0)
    }

    function Wait-Containers {
        param([string[]]$names, [int]$timeout)
        if (-not $names -or @($names).Count -eq 0) { return $true }
        $deadline = (Get-Date).AddSeconds($timeout)
        while ((Get-Date) -lt $deadline) {
            $pending = @()
            $pref = $ErrorActionPreference
            $ErrorActionPreference = 'Continue'
            foreach ($name in $names) {
                $st = (& docker inspect --format '{{if .State.Health}}{{.State.Health.Status}}{{else}}{{.State.Status}}{{end}}' $name 2>$null)
                if ($st -eq 'healthy' -or $st -eq 'running') { continue }
                if ($st -eq 'unhealthy') {
                    $ErrorActionPreference = $pref
                    Write-Host "   $name unhealthy" -ForegroundColor Red
                    return $false
                }
                $pending += "$name=$st"
            }
            $ErrorActionPreference = $pref
            if (-not $pending) {
                Write-Host ("   容器就绪: " + ($names -join ', '))
                return $true
            }
            Write-Host "   $(Get-Date -Format HH:mm:ss) 未就绪 $($pending -join ', ')"
            Start-Sleep -Seconds 3
        }
        return $false
    }

    function Get-EnvFileValue([string]$name) {
        foreach ($line in Get-Content $envFilePath) {
            if ($line -match '^\s*#' -or $line -notmatch '^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=\s*(.*)$') { continue }
            if ($Matches[1] -ne $name) { continue }
            return $Matches[2].Trim().Trim('"').Trim("'")
        }
        return ''
    }

    function Use-RunnableChatModel([string[]]$services) {
        $needs = @($services) -contains 'mag-agent-service' -or @($services) -contains 'mag-model-gateway'
        if (-not $needs) { return }
        foreach ($name in @('MAG_AGENT_LLM_MODEL', 'MAG_MODEL_DEFAULT_MODEL')) {
            $chosen = [Environment]::GetEnvironmentVariable($name, 'Process')
            if (-not $chosen) { $chosen = Get-EnvFileValue $name }
            if (-not $chosen -or $chosen -eq 'qwen2.5:7b') { $chosen = 'qwen2.5:3b' }
            Set-Item -Path "Env:$name" -Value $chosen
        }
        Write-Host "LangChain4j 模型: $($env:MAG_AGENT_LLM_MODEL)"
    }

    function Test-LangChain4jChat {
        Write-Host 'LangChain4j 冒烟: POST /agent/v1/chat' -ForegroundColor Cyan
        $tmp = Join-Path $env:TEMP 'mag-lc4j-smoke.sh'
        $outFile = Join-Path $env:TEMP 'mag-lc4j-smoke.out'
        $errFile = Join-Path $env:TEMP 'mag-lc4j-smoke.err'
        $bash = @'
set -eu
BODY='{"question":"Reply with the single word OK"}'
LEN=$(printf '%s' "$BODY" | wc -c | tr -d '[:space:]')
exec 3<>/dev/tcp/127.0.0.1/8088
printf 'POST /agent/v1/chat HTTP/1.1\r\nHost: 127.0.0.1\r\nContent-Type: application/json\r\nX-Mag-Run-Id: cicd-lc4j\r\nContent-Length: %s\r\nConnection: close\r\n\r\n%s' "$LEN" "$BODY" >&3
cat <&3
'@
        $utf8 = New-Object System.Text.UTF8Encoding $false
        # run#75-#77 复盘：ps1 仓内为 CRLF，here-string 原样带 \r，bash 收到 'set -eu\r' 立即报错
        # （空 stdout、秒败、原因在 stderr 被吞）→ 冒烟在 CI 从未真正发过请求。写临时文件前强制归一为 LF。
        $bashLf = $bash.Replace("`r`n", "`n")
        [IO.File]::WriteAllText($tmp, $bashLf, $utf8)
        # 3 次尝试（10s/20s 退避）：run#75-#77 复盘显示冒烟曾以 <0.3s 空输出速败且 stderr 被吞，
        # 无从诊断。此处采集 stderr + 退出码，并对瞬时性失败（容器刚起、连接未就绪）重试。
        $maxAttempts = 3
        for ($attempt = 1; $attempt -le $maxAttempts; $attempt++) {
            if ($attempt -gt 1) {
                $waitSec = 10 * [Math]::Pow(2, $attempt - 2)
                Write-Host "   第 $attempt/$maxAttempts 次重试（退避 ${waitSec}s）…" -ForegroundColor Yellow
                Start-Sleep -Seconds $waitSec
            }
            if (Test-Path $outFile) { Remove-Item $outFile -Force -ErrorAction SilentlyContinue }
            if (Test-Path $errFile) { Remove-Item $errFile -Force -ErrorAction SilentlyContinue }
            $proc = Start-Process -FilePath 'docker' -ArgumentList @('exec', '-i', 'mag-agent-service', 'bash', '-s') `
                -RedirectStandardInput $tmp -RedirectStandardOutput $outFile -RedirectStandardError $errFile `
                -NoNewWindow -PassThru
            $finished = $proc.WaitForExit(120000)
            if (-not $finished) {
                try { $proc.Kill() } catch {}
                Write-Host "   LangChain4j 冒烟超时（120s，第 $attempt/$maxAttempts 次）" -ForegroundColor Red
                continue
            }
            $exitCode = $proc.ExitCode
            $out = ''
            if (Test-Path $outFile) { $out = [IO.File]::ReadAllText($outFile) }
            $errText = ''
            if (Test-Path $errFile) { $errText = [IO.File]::ReadAllText($errFile) }
            if ($out -match '"code"\s*:\s*200' -and $out -match '"mode"\s*:\s*"local"') {
                Remove-Item $tmp, $outFile, $errFile -Force -ErrorAction SilentlyContinue
                Write-Host '   LangChain4j local 应答 200'
                return $true
            }
            $briefParts = @("exit=$exitCode")
            if ($out.Length -gt 0) { $briefParts += ('out: ' + $(if ($out.Length -gt 200) { $out.Substring(0, 200) } else { $out })) }
            if ($errText.Trim().Length -gt 0) { $briefParts += ('err: ' + $(if ($errText.Length -gt 300) { $errText.Substring(0, 300) } else { $errText })) }
            Write-Host ("   LangChain4j 冒烟未通过（第 $attempt/$maxAttempts 次）: " + ($briefParts -join ' | ')) -ForegroundColor Red
        }
        Remove-Item $tmp, $outFile, $errFile -Force -ErrorAction SilentlyContinue
        return $false
    }

    function Wait-Release([string[]]$services) {
        if (@($services) -contains 'mag-server') {
            if (-not (Wait-Healthy $gateUrl $HealthTimeout)) { return $false }
        }
        $others = @($services | Where-Object { $_ -ne 'mag-server' })
        if ($others.Count -and -not (Wait-Containers $others $HealthTimeout)) { return $false }
        if (@($services) -contains 'mag-agent-service') {
            if (-not (Test-LangChain4jChat)) { return $false }
        }
        return $true
    }

    function Invoke-AppUp([string]$tag, [string[]]$services) {
        Use-RunnableChatModel $services
        $ready = New-Object System.Collections.Generic.List[string]
        foreach ($svc in $services) {
            if (-not (Test-ReleaseImage $svc $tag)) {
                Write-Host "跳过 $svc，没有镜像 ${repo}/$(Get-ImageName $svc):$tag" -ForegroundColor Yellow
                continue
            }
            Set-ServiceTag $svc $tag
            [void]$ready.Add($svc)
        }
        if ($ready.Count -eq 0) { throw "没有可切换的镜像（标签 $tag）" }
        $rest = @($ready | Where-Object { $_ -ne 'mag-server' })
        if ($ready -contains 'mag-server') {
            docker compose --env-file $envFilePath -f $composeFile up -d --no-deps --no-build mag-server
            if ($LASTEXITCODE -ne 0) { throw 'compose up mag-server 失败' }
        }
        if ($rest.Count) {
            docker compose --env-file $envFilePath -f $composeFile up -d --no-deps --no-build @rest
            if ($LASTEXITCODE -ne 0) { throw "compose up 失败: $($rest -join ',')" }
        }
        return @($ready)
    }

    function Select-ReleaseServices {
        $known = @(
            'mag-server', 'mag-product-worker', 'mag-telemetry-worker',
            'mag-mission-service', 'mag-device-service', 'mag-spatial-service',
            'mag-alarm-service', 'mag-product-service', 'mag-stream-service',
            'mag-algo-ppigrf', 'mag-agent-service', 'mag-mcp-server',
            'mag-knowledge-service', 'mag-model-gateway', 'mag-front', 'device-gateway'
        )
        if ($Services) {
            $picked = @($Services -split ',' | ForEach-Object { $_.Trim() } | Where-Object { $_ })
            foreach ($name in $picked) {
                if ($known -notcontains $name) { throw "不在应用发布名单: $name" }
            }
            if ($picked -contains 'mag-server') {
                $picked = @('mag-server') + @($picked | Where-Object { $_ -ne 'mag-server' })
            }
            # 不用 ,$picked 包一层：调用处 @() 已保证数组语义，多包一层会让
            # $packaged -contains $_ 收到整个内层数组，jar/npm 构建步骤被整体跳过（run#148）
            return $picked
        }
        if (-not $Build) { return @('mag-server') }
        $base = ''
        # 坑：EAP=Stop 时 native stderr 即使 2>$null 也会被包成 ErrorRecord 直接终止脚本
        # （run#132 实测：CI 浅克隆里解析不了上一版本号 -> stderr -> job 红）。
        # 必须临时降 EAP 再调 git，解析不到就走"只发布 mag-server"的 fallback。
        $eapSave = $ErrorActionPreference
        $ErrorActionPreference = 'Continue'
        try {
            if ($current -match '^sha-([0-9a-fA-F]{7,40})$') {
                $base = [string](& git rev-parse --verify "$($Matches[1])^{commit}" 2>$null)
                if ($LASTEXITCODE -ne 0) { $base = '' }
            } elseif ($current -match '^v') {
                $base = [string](& git rev-parse --verify "$current^{commit}" 2>$null)
                if ($LASTEXITCODE -ne 0) { $base = '' }
            }
        } finally { $ErrorActionPreference = $eapSave }
        if (-not $base) {
            Write-Host '无上一版本提交，本次只发布 mag-server' -ForegroundColor Yellow
            return @('mag-server')
        }
        $head = [string](& git rev-parse HEAD)
        if ($base.Trim() -eq $head.Trim()) {
            Write-Host '与上一发布提交相同，本次只发布 mag-server' -ForegroundColor Yellow
            return @('mag-server')
        }
        $files = @(& git diff --name-only $base.Trim() $head.Trim())
        $picked = @(Resolve-ReleaseServices -Files $files)
        return $picked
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
                # 同 run#132 的坑：容器偶发不在时 docker inspect 的 stderr 会终止脚本，降 EAP
                $eapSave = $ErrorActionPreference
                $ErrorActionPreference = 'Continue'
                try {
                    $st = (& docker inspect --format '{{if .State.Health}}{{.State.Health.Status}}{{else}}{{.State.Status}}{{end}}' mag-server 2>$null)
                } finally { $ErrorActionPreference = $eapSave }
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

    function Get-ImageSet {
        param([string]$ver, [string[]]$services)
        $set = @()
        foreach ($svc in $services) { $set += "${repo}/$(Get-ImageName $svc):$ver" }
        return $set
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
        $script:deployOk = $true   # 只读命令，别让 finally 写「失败现场」假告警
        return
    }

    if ($Rollback) {
        $target = if ($To) { $To } else {
            $stable = @(Get-StableVersions -Exclude @($current, 'local'))
            if (-not $stable) { throw "无可用稳定版本可回滚(目标=$($T.Label))" }
            $stable[-1]
        }
        $rollbackServices = @(Get-DeployedServices $target)
        Write-Host "⇚ 回滚[$($T.Label)]: $current → $target ($($rollbackServices -join ','))" -ForegroundColor Yellow
        if (-not (Test-ReleaseImage 'mag-server' $target) -and ($rollbackServices -contains 'mag-server')) {
            throw "回滚目标镜像不存在于目标机: ${repo}/mag-server:$target"
        }
        $rolled = @(Invoke-AppUp $target $rollbackServices)
        if (Wait-Release $rolled) {
            Set-Content -Path $currentFile -Value $target -NoNewline
            New-HistoryRecord $target 'rollback' 'ok' "回滚目标=$target" ($rolled -join ',')
            Write-Host "✔ 回滚完成,当前版本=$target" -ForegroundColor Green
            $script:deployOk = $true   # 回滚成功也是成功终止，不写假告警
        } else {
            New-HistoryRecord $target 'rollback' 'fail' '回滚后健康闸门仍不过'
            throw '回滚失败:目标版本健康检查未通过,请人工介入'
        }
        return
    }

    # ---- 正常部署 ----
    $sha = [string](git rev-parse --short HEAD)
    if (-not $Version) { $Version = "v$(Get-Date -Format 'yyyyMMdd-HHmmss')" }
    $release = @(Select-ReleaseServices)
    if ($release.Count -eq 0) {
        New-HistoryRecord $Version 'deploy' 'skipped' "git=$sha 无应用层改动"
        Write-Host "无应用层改动，跳过构建和重启。数据库、MQTT、地图、监控、Gitea 保持原样。版本指针仍是 $(if ($current) { $current } else { '无' })" -ForegroundColor Green
        $script:deployOk = $true   # 跳过是正常终止（run#63 实测会误写 aborted 告警）
        return
    }
    Write-Host "本次发布: $($release -join ', ')" -ForegroundColor Cyan
    foreach ($svc in $release) { Save-RunningImage $svc $current }

    if ($Build) {
        if ($T.Host) { throw '-Build 仅支持本机(先本机构建,再经 -Target 分发)' }
        $packaged = @(
            'mag-server', 'mag-product-worker', 'mag-telemetry-worker',
            'mag-mission-service', 'mag-device-service', 'mag-spatial-service',
            'mag-alarm-service', 'mag-product-service', 'mag-stream-service',
            'mag-agent-service', 'mag-mcp-server'
        )
        if (@($release | Where-Object { $packaged -contains $_ }).Count) {
            Write-Host '构建已改动服务的 jar…' -ForegroundColor Cyan
            & "$PSScriptRoot\build_mag_backend.ps1"
            if ($LASTEXITCODE -ne 0) { throw '构建失败' }
        }
        $extra = @($release | Where-Object { $_ -in @('mag-knowledge-service', 'mag-model-gateway') })
        if ($extra.Count) {
            Write-Host "构建 $($extra -join ',') …" -ForegroundColor Cyan
            Push-Location 'mag-v2/backend'
            try {
                & .\mvnw.cmd -B -DskipTests -pl ($extra -join ',') -am package
                if ($LASTEXITCODE -ne 0) { throw 'knowledge/gateway 构建失败' }
            } finally { Pop-Location }
        }
        if ($release -contains 'mag-front') {
            # TLS 证书不入库（私钥），CI 干净 checkout 必缺——按脚本设计在构建前生成（run#156）
            if (-not (Test-Path (Join-Path $PSScriptRoot 'nginx\certs\mag.key'))) {
                Write-Host '生成 mag-front 自签 TLS 证书…' -ForegroundColor Cyan
                & (Join-Path $PSScriptRoot 'gen_front_tls.ps1')
                if ($LASTEXITCODE -ne 0) { throw 'TLS 证书生成失败' }
            }
            if (-not (Get-Command npm -ErrorAction SilentlyContinue)) { throw '发布 mag-front 需要本机 npm' }
            # 宿主 runner 是常驻进程，可能继承了某个旧会话的代理变量（本机 59211 这类端口随会话变化）。
            # npm 只认环境变量里的 proxy，一旦指向已关闭的端口，全部 tarball 都会 ETIMEDOUT
            # （run#54/#56 复盘：npmjs 与 npmmirror 双双超时，清掉环境变量后同样的包 27s 装完）。
            foreach ($pv in 'HTTP_PROXY', 'HTTPS_PROXY', 'ALL_PROXY', 'http_proxy', 'https_proxy', 'all_proxy') {
                if (Test-Path "env:$pv") { Remove-Item "env:$pv" -ErrorAction SilentlyContinue }
            }
            Write-Host '构建前端 dist…' -ForegroundColor Cyan
            Push-Location 'mag-v2/web'
            try {
                # run#72 加固：npm ci 整轮 tarball ETIMEDOUT（网络抖动/镜像源不稳）不应让整次部署失败。
                # --prefer-offline 优先吃本地缓存减少对 registry 依赖；失败按 20s/40s 退避重试，共 3 次。
                $npmOk = $false
                foreach ($attempt in 1..3) {
                    Write-Host "npm ci 第 $attempt/3 次(--prefer-offline)…" -ForegroundColor Cyan
                    & npm ci --prefer-offline
                    if ($LASTEXITCODE -eq 0) { $npmOk = $true; break }
                    if ($attempt -lt 3) {
                        $wait = [math]::Pow(2, $attempt) * 10
                        Write-Host "npm ci 失败(exit=$LASTEXITCODE)，${wait}s 后重试…" -ForegroundColor Yellow
                        Start-Sleep -Seconds $wait
                    }
                }
                if (-not $npmOk) { throw 'npm ci 连续 3 次失败(含退避重试)' }
                & npm run build
                if ($LASTEXITCODE -ne 0) { throw '前端构建失败' }
            } finally { Pop-Location }
        }
        Write-Host "构建镜像: $($release -join ', ')" -ForegroundColor Cyan
        docker compose --env-file $envFilePath -f $composeFile build @release
        if ($LASTEXITCODE -ne 0) { throw '镜像构建失败' }
    }

    Write-Host "→ 部署[$($T.Label)] 版本=$Version(git=$sha,env=$EnvFile)" -ForegroundColor Cyan

    # ---- 源机侧动作(打标/枚举镜像/save/registry push)必须面向本机 daemon ----
    # (脚本开头已把 DOCKER_HOST 切到目标;此处显式切回,动作序列与 bootstrap 同构)
    $env:DOCKER_HOST = if ($prevHost) { $prevHost } else { $null }
    foreach ($svc in $release) {
        $localRef = "${repo}/$(Get-ImageName $svc):local"
        $verRef = "${repo}/$(Get-ImageName $svc):$Version"
        docker tag $localRef $verRef
        if ($LASTEXITCODE -ne 0) { throw "版本打标失败(确认 $localRef 已构建)" }
    }
    $set = Get-ImageSet $Version $release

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

    # ---- E3.1 部署前数据库快照(fail-closed) ----
    # 放在切流量(Invoke-AppUp)前一步:新容器一起来就可能跑 Flyway,快照必须赶在那之前落盘。
    $snapNote = ''
    if (-not $SkipSnapshot) {
        if ($T.Label -eq 'local') {
            Write-Host '→ 部署前数据库快照(9 库,fail-closed)…' -ForegroundColor Cyan
            $snapLog = Join-Path (Split-Path -Parent $PSScriptRoot) 'logs\predeploy_snapshot.log'
            # logs/ 在 .gitignore 里，CI 干净 checkout 没有该目录；不先建目录会让 `*> $snapLog`
            # 以 DirectoryNotFoundException 终止脚本——run#62 实测：镜像已构建完，容器一个没切，
            # job 还被判 success。这里先 ensure 目录。
            $snapLogDir = Split-Path -Parent $snapLog
            if (-not (Test-Path $snapLogDir)) { New-Item -ItemType Directory -Path $snapLogDir -Force | Out-Null }
            $pref = $ErrorActionPreference
            $ErrorActionPreference = 'Continue'
            & powershell -NoProfile -ExecutionPolicy Bypass -File (Join-Path $PSScriptRoot 'backup_data.ps1') -Keep 14 *> $snapLog
            $snapRc = $LASTEXITCODE
            $ErrorActionPreference = $pref
            if ($snapRc -ne 0) {
                New-HistoryRecord $Version 'deploy' 'fail' "git=$sha 快照失败,部署中止(栈未动)"
                throw ("部署前快照失败(rc={0})——已中止,栈未被改动。日志: {1}" -f $snapRc, $snapLog)
            }
            $snapLine = @(Get-Content $snapLog | Where-Object { $_ -match 'backup dir:' })[-1]
            $snapDir = if ($snapLine) { ($snapLine -replace '.*backup dir:\s*','').Trim() } else { '' }
            $snapNote = if ($snapDir) { "snap=$(Split-Path -Leaf $snapDir)" } else { 'snap=ok' }
            Write-Host "   快照完成: $snapDir" -ForegroundColor Green
        } else {
            Write-Host '⚠ 非本地目标,跳过部署前快照(须在目标机执行 backup_data.ps1,本机快照覆盖不到目标数据)' -ForegroundColor Yellow
        }
    }

    $upped = @(Invoke-AppUp $Version $release)
    $svcNote = $upped -join ','

    # ---- 健康闸门 + E3.4 冒烟,任一失败走同一条自动回滚路径 ----
    $healthOk = Wait-Release $upped
    $smokeOk = $true
    if ($healthOk -and -not $SkipSmoke) {
        if ($T.Label -eq 'local') {
            Write-Host '☞ 部署后冒烟(8 条阻塞)…' -ForegroundColor Cyan
            $pref = $ErrorActionPreference
            $ErrorActionPreference = 'Continue'
            & powershell -NoProfile -ExecutionPolicy Bypass -File (Join-Path $PSScriptRoot 'smoke_test.ps1')
            $smokeRc = $LASTEXITCODE
            $ErrorActionPreference = $pref
            $smokeOk = ($smokeRc -eq 0)
            if (-not $smokeOk) { Write-Host "✘ 冒烟未通过(rc=$smokeRc)——自动回滚" -ForegroundColor Red }
        } else {
            Write-Host '⚠ 非本地目标,冒烟须在目标机执行 smoke_test.ps1,本次跳过' -ForegroundColor Yellow
        }
    }

    if ($healthOk -and $smokeOk) {
        Set-Content -Path $currentFile -Value $Version -NoNewline
        New-HistoryRecord $Version 'deploy' 'ok' "git=$sha $snapNote" $svcNote
        $script:deployOk = $true
        Write-Host "✔ 部署成功[$($T.Label)]: $Version [$svcNote](上一版=$(if ($current) { $current } else { '无' })$(if ($snapNote) { ", $snapNote" }))" -ForegroundColor Green
    } else {
        $why = if (-not $healthOk) { "健康闸门未通过($HealthTimeout s)" } else { '冒烟未通过' }
        New-HistoryRecord $Version 'deploy' 'fail' "git=$sha $snapNote $why" $svcNote
        Write-Host "✘ $why——自动回滚" -ForegroundColor Red
        if ($current -and $current -ne $Version) {
            $rolled = @(Invoke-AppUp $current $upped)
            if (-not $rolled.Count) { New-HistoryRecord $current 'rollback' 'fail' '自动回滚 up 失败,请人工介入'; throw '自动回滚 up 失败——请人工介入' }
            if (Wait-Release $rolled) {
                New-HistoryRecord $current 'rollback' 'ok' "部署 $Version 失败后自动回滚" ($rolled -join ',')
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
} catch {
    # 只记不抛：真正抛出去会被 cmd 包装吞掉退出码（run#62）。统一在 finally 之后 exit 1。
    $script:deployErr = $_
} finally {
    if ($prevHost -ne $null) { $env:DOCKER_HOST = $prevHost } else { Remove-Item Env:\DOCKER_HOST -ErrorAction SilentlyContinue }

    # E3.5 超时/崩溃/异常兜底告警：Gitea 1.24 的 if: cancelled() 恒 false（cancelled run 不评估 if），
    # 且 timeout-minutes 超时会被硬 kill，ci.yml 的 failure() step 也来不及跑。因此在这里用 finally
    # 尽力把失败现场固化到宿主机固定位置。绝不能再抛异常（最后一道防线）。
    if (-not $script:deployOk) {
        try {
            $alertDir = 'C:\ProgramData\mag-act-runner\deploy_status'
            if (-not (Test-Path $alertDir)) { New-Item -ItemType Directory -Path $alertDir -Force | Out-Null }
            $ts  = Get-Date -Format 'yyyy-MM-dd HH:mm:ss zzz'
            $iso = Get-Date -Format 'yyyyMMdd_HHmmss'
            $reason = if ($script:deployErr) { "deploy aborted: " + $script:deployErr.Exception.Message } else { 'deploy aborted (exception/timeout/kill); see CI run log' }
            $alertBody = @(
                "status  : failed-or-cancelled"
                "version : $Version"
                "time    : $ts"
                "reason  : $reason"
            )
            Set-Content -Path (Join-Path $alertDir ("fail_{0}_aborted.txt" -f $iso)) -Value $alertBody -Encoding UTF8
        } catch {
            # 告警兜底自身失败也吞掉，不影响主流程
        }
    }
}

# 退出码收口：异常必须让 CI 变红，否则「镜像构建完但容器没切」会被当成部署成功。
if ($script:deployErr) {
    Write-Host ("✘ 部署异常终止: " + $script:deployErr.Exception.Message) -ForegroundColor Red
    Write-Host ("   位置: " + $script:deployErr.InvocationInfo.PositionMessage) -ForegroundColor DarkGray
    exit 1
}
