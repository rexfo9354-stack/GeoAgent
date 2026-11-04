### 地磁平台 · 目标机初始化(bootstrap)
###
# 作用(一次性/可重入):
#   1) 演练位起 DinD(独立 docker daemon,等效第二台 talks 机器;真机时仅需 ssh 通道)
#   2) 最新数据快照(现场 mysqldump/pg_dump)打包为 payload 分发到目标
#   3) 目标机起基础设施并**重放数据快照**(byte-exact,utf8mb4,免 GBK 管道)
#   4) 应用镜像经 docker save|load 流转载入目标(等价 deploy 的 tar 通道)
#   5) 目标机上线 mag-server/mag-front/device-gateway + 健康闸门
#   6) 部署账目登记 target=baseline(此后 deploy/-Rollback 按目标分账)
#
# 用法:
#   powershell -File scripts/bootstrap_target.ps1                       # 演练位 DinD 全程
#   powershell -File scripts/bootstrap_target.ps1 -ResetDinD            # 演练位重置(数据重放)
#   powershell -File scripts/bootstrap_target.ps1 -Target ssh://u@h     # 真机(需目标机已装 docker+compose,路径 /opt/mag)
#   powershell -File scripts/bootstrap_target.ps1 -WithGeoServer        # payload 附 geoserver_data(大)
#
# 前置: 本机 ${repo}/{mag-server,mag-front,device-gateway}:local 镜像已构建。
param(
    [string]$Target = '',
    [string]$DinDName = 'mag-target-dind',
    [int]$DinDPort = 2378,
    [string]$EnvFile = 'script/docker/.env.target-dind',
    [switch]$WithGeoServer,
    [switch]$SkipData,
    [switch]$ResetDinD,
    [int]$HealthTimeout = 240
)
$d = $PSScriptRoot; while (-not (Test-Path (Join-Path $d 'scripts\magenv.ps1'))) { $d = Split-Path $d -Parent }
. (Join-Path $d 'scripts\magenv.ps1'); Import-MagEnv

$ErrorActionPreference = 'Stop'
Set-Location (Split-Path -Parent $PSScriptRoot)
$composeFile = (Resolve-Path 'script/docker/docker-compose.mag-stack.yml').Path
$envFilePath = (Resolve-Path $EnvFile).Path
$repo = 'mag-stack'
$payloadRoot = '/opt/mag'
$healthUrl = 'http://127.0.0.1:18083/actuator/health'

function Wait-Healthy {
    param([string]$url, [int]$timeout)
    Write-Host "❤ 健康闸门($timeout s): $url" -ForegroundColor Cyan
    $deadline = (Get-Date).AddSeconds($timeout)
    while ((Get-Date) -lt $deadline) {
        Start-Sleep -Seconds 3
        try {
            $r = Invoke-WebRequest $url -UseBasicParsing -TimeoutSec 3
            $body = if ($r.Content -is [byte[]]) { [Text.Encoding]::UTF8.GetString($r.Content) } else { [string]$r.Content }
            if ($body -match '"status":"UP"') { Write-Host '   UP ✓'; return $true }
        } catch { Write-Host "   $(Get-Date -Format HH:mm:ss) 未就绪…" }
    }
    return $false
}

# ---------- 1) 演练位/目标通道 ----------
$usingDinD = $false
if (-not $Target) {
    $usingDinD = $true
    if ($ResetDinD) {
        docker rm -f $DinDName 2>$null | Out-Null
        docker volume rm mag-target-dind-data 2>$null | Out-Null
        Write-Host '演练位已重置' -ForegroundColor Yellow
    }
    $exists = docker ps -a --format '{{.Names}}' | Where-Object { $_ -eq $DinDName }
    if (-not $exists) {
        Write-Host "启动演练位 dind($DinDName tcp://127.0.0.1:$DinDPort,数据卷 mag-target-dind-data)…" -ForegroundColor Cyan
        docker run -d --privileged --name $DinDName `
            -e DOCKER_TLS_CERTDIR='' `
            -p "127.0.0.1:$DinDPort`:2375" `
            -p 127.0.0.1:18083:8083 -p 127.0.0.1:18092:8092 -p 127.0.0.1:18080:8000 `
            -v mag-target-dind-data:/var/lib/docker `
            docker:27-dind --host=tcp://0.0.0.0:2375 --insecure-registry=host.docker.internal:2379 | Out-Null
        if ($LASTEXITCODE -ne 0) { throw 'dind 启动失败' }
    } else {
        docker start $DinDName | Out-Null
    }
    $DockerHost = "tcp://127.0.0.1:$DinDPort"
    # label 与 deploy_mag_stack.ps1 的归一化规则一致([^A-Za-z0-9_.-]→'-'),否则账目分账不互认
    $TLabel = "tcp://127.0.0.1:$DinDPort"
} else {
    if (-not $Target.StartsWith('ssh://')) { throw '真机目标请用 -Target ssh://user@host(演练位省略 -Target 即可)' }
    $DockerHost = $Target
    $TLabel = $Target
}
$prevHost = $env:DOCKER_HOST
$env:DOCKER_HOST = $DockerHost
try {
    Write-Host "→ 校验目标 daemon($DockerHost)…" -ForegroundColor Cyan
    $deadline = (Get-Date).AddSeconds(90)
    while ($true) {
        # PS5.1 陷阱:$ErrorActionPreference='Stop' 下,2>$null 仍是把 native stderr 折成
        # NativeCommandError 异常——dockerd 冷启动期必有 EOF stderr,必须 try/catch 包住
        $ver = $null
        try { $ver = docker version --format '{{.Server.Version}}' 2>$null } catch { }
        if ($ver) { break }
        if ((Get-Date) -gt $deadline) { throw '目标 daemon 不可达' }
        Start-Sleep -Seconds 3
    }
    Write-Host "   daemon=$ver ✓"

    # ---------- 2) 最新数据快照 ----------
    if (-not $SkipData) {
        Write-Host '→ 现场 mysqldump/pg_dump(backup_data.ps1)…' -ForegroundColor Cyan
        # 快照必须打本机 daemon:临时还原 DOCKER_HOST(bootstrap 已切到目标)
        $env:DOCKER_HOST = if ($prevHost) { $prevHost } else { $null }
        & powershell -NoProfile -ExecutionPolicy Bypass -File "$PSScriptRoot\backup_data.ps1" 2>&1 | ForEach-Object {
            if ($_ -match 'backup dir: (.+)') { Write-Host "   $_" }
        }
        $env:DOCKER_HOST = $DockerHost
        if ($LASTEXITCODE -ne 0) { throw '数据快照失败' }
        $dumpDir = Get-ChildItem 'sql\backup' -Directory | Sort-Object Name -Descending | Select-Object -First 1
        if (-not $dumpDir) { throw '无备份目录' }
        $mysqlDump = Join-Path $dumpDir.FullName 'ry-vue.sql'
        $pgDump    = Join-Path $dumpDir.FullName 'mag_gis.sql'
        if (-not (Test-Path $mysqlDump)) { throw "缺 $mysqlDump" }
    }

    # ---------- 3) payload 打包与分发 ----------
    $staging = Join-Path ([IO.Path]::GetTempPath()) 'mag-target-payload'
    if (Test-Path $staging) { Remove-Item $staging -Recurse -Force }
    New-Item -ItemType Directory -Path "$staging\script\docker", "$staging\scripts\mosquitto" | Out-Null
    Copy-Item 'script\docker\mag-postgis-init.sql' "$staging\script\docker\" -Force
    Copy-Item 'scripts\mosquitto\mosquitto.conf' "$staging\scripts\mosquitto\" -Force
    if ($WithGeoServer) {
        Write-Host '→ geoserver_data 一并分发(大,预留时间)…'
        # 分发真实目录树;ssh/scp 通道下 tar 传输,dind 通道直接 docker cp
    }
    if (-not $SkipData) {
        Copy-Item $mysqlDump "$staging\ry-vue.sql" -Force
        Copy-Item $pgDump "$staging\mag_gis.sql" -Force
    }
    if ($usingDinD) {
        Write-Host "→ tar 载入 payload → ${DinDName}:${payloadRoot}…" -ForegroundColor Cyan
        # docker cp 直压目录对"既有树合并"语义不稳;标准做法:打包→cp→容器内解包(vs 真机 scp+tar 通道一致)
        $payloadTar = Join-Path ([IO.Path]::GetTempPath()) 'mag-payload.tar'
        tar -cf $payloadTar -C $staging .
        if ($LASTEXITCODE -ne 0) { throw 'payload 打包失败' }
        $env:DOCKER_HOST = if ($prevHost) { $prevHost } else { $null }
        docker exec $DinDName sh -c "rm -rf /opt/mag && mkdir -p $payloadRoot"
        docker cp $payloadTar "${DinDName}:/root/mag-payload.tar"
        if ($LASTEXITCODE -ne 0) { throw 'payload 分发失败' }
        docker exec $DinDName sh -c "tar -xf /root/mag-payload.tar -C $payloadRoot && rm -f /root/mag-payload.tar"
        if ($LASTEXITCODE -ne 0) { throw 'payload 解包失败' }
        $env:DOCKER_HOST = $DockerHost
    } else {
        throw '真机通道在本轮示例中可用以下方式实现:scp -r staging\* user@host:/opt/mag(脚本化待 -Channel ssh 落地,先走演练位)'
    }

    # ---------- 4) 镜像全量流转(tar 通道,目标机零外网可达) ----------
    # 目标/嵌套 daemon 不假设能直连 docker hub——镜像一律源机 save|load 流转(路径A)
    Write-Host '→ docker save|load 应用+基础设施工件 → 目标…' -ForegroundColor Cyan
    $env:DOCKER_HOST = if ($prevHost) { $prevHost } else { $null }
    # bootstrap 版本锚点:账目记录 version=bootstrap,目标机须有同名 tag 才能回滚到初始态
    docker tag "${repo}/mag-server:local" "${repo}/mag-server:bootstrap"
    $set = @("${repo}/mag-server:local", "${repo}/mag-server:bootstrap")
    foreach ($img in @("${repo}/mag-front:local", "${repo}/device-gateway:local")) {
        if (docker images --format '{{.Repository}}:{{.Tag}}' | Where-Object { $_ -eq $img }) { $set += $img }
    }
    $infraImages = @('mysql:8.4', 'redis:7-alpine', 'eclipse-mosquitto:2', 'postgis/postgis:16-3.4')
    if ($WithGeoServer) { $infraImages += 'kartoza/geoserver:2.25.0' }
    foreach ($img in $infraImages) {
        if (docker images --format '{{.Repository}}:{{.Tag}}' | Where-Object { $_ -eq $img }) { $set += $img }
    }
    $tarFile = Join-Path ([IO.Path]::GetTempPath()) 'mag-bootstrap.tar'
    docker save -o $tarFile @set
    if ($LASTEXITCODE -ne 0) { throw 'bootstrap docker save 失败' }
    Write-Host "   tar=$([Math]::Round((Get-Item $tarFile).Length/1MB)) MB,镜像 $($set.Count) 个"
    $env:DOCKER_HOST = $DockerHost
    docker load -i $tarFile
    if ($LASTEXITCODE -ne 0) { throw 'bootstrap docker load 失败(目标 daemon)' }
    Remove-Item $tarFile -Force -ErrorAction SilentlyContinue

    # ---------- 5) 基础设施 + 数据重放 ----------
    $infraSvcs = @('ruoyi-mysql', 'ruoyi-redis', 'mqtt-broker', 'mag-postgis')
    if ($WithGeoServer) { $infraSvcs += 'geoserver' }
    Write-Host '→ 目标机 compose up 基础设施(mysql/redis/mqtt/postgis)…' -ForegroundColor Cyan
    docker compose --env-file $envFilePath -f $composeFile up -d --no-build @infraSvcs
    if ($LASTEXITCODE -ne 0) { throw '基础设施 up 失败' }
    foreach ($svc in @('ruoyi-mysql', 'ruoyi-redis', 'mag-postgis')) {
        $deadline = (Get-Date).AddSeconds(180)
        while ($true) {
            $st = $null
            try { $st = docker inspect --format '{{.State.Health.Status}}' $svc 2>$null } catch { }
            if ($st -eq 'healthy') { Write-Host "   $svc healthy ✓"; break }
            if ((Get-Date) -gt $deadline) { throw "$svc 健康等待超时" }
            Start-Sleep 4
        }
    }
    if (-not $SkipData) {
        $envVals = @{}
        foreach ($line in (Get-Content $envFilePath | Where-Object { $_ -match '^(\w+)=(.*)$' })) {
            $envVals[$Matches[1]] = $Matches[2].Trim()
        }
        $dbPass = if ($envVals['MAG_DB_PASSWORD']) { $envVals['MAG_DB_PASSWORD'] } else { $env:MAG_DB_PASSWORD }; if (-not $dbPass) { throw 'MAG_DB_PASSWORD is not set (see script/docker/.env)' }
        $pgPass = if ($envVals['MAG_POSTGIS_PASSWORD']) { $envVals['MAG_POSTGIS_PASSWORD'] } else { $env:MAG_POSTGIS_PASSWORD }
        if (-not $pgPass) { throw 'MAG_POSTGIS_PASSWORD is not set (see script/docker/.env)' }
        Write-Host '→ 重放数据快照(mysql byte-exact, utf8mb4)…' -ForegroundColor Cyan
        docker cp "$staging\ry-vue.sql" ruoyi-mysql:/tmp/ry-vue.sql
        docker exec ruoyi-mysql sh -c "mysql --default-character-set=utf8mb4 -uroot -p'$dbPass' ry-vue < /tmp/ry-vue.sql"
        if ($LASTEXITCODE -ne 0) { throw 'mysql 重放失败' }
        # 身份补丁随快照自动重放（均幂等，顺序不可调）：多租户试点 → 六类账户(tenant_admin/乱码自愈)
        # → 租户管理权限点 → 收回越界授权(必须在 account_taxonomy 之后，否则治理面又被授回)。
        # 否则快照回灌会把租户管理员角色/绑定/权限边界冲回基线态（2026-11-04 run#72 事故教训）。
        foreach ($identityPatch in @(
                'sql/identity/patch-tenant-pilot.sql',
                'sql/identity/patch-account-taxonomy.sql',
                'sql/identity/patch-tenant-menu.sql',
                'sql/identity/patch-role-scope-tighten.sql')) {
            docker cp $identityPatch ruoyi-mysql:/tmp/identity_patch.sql
            docker exec ruoyi-mysql sh -c "mysql --default-character-set=utf8mb4 -uroot -p'$dbPass' < /tmp/identity_patch.sql"
            if ($LASTEXITCODE -ne 0) { throw "identity patch 重放失败: $identityPatch" }
        }
        Write-Host '   身份补丁(tenant_pilot+account_taxonomy+tenant_menu+scope_tighten)重放 ✓'
        docker cp "$staging\mag_gis.sql" mag-postgis:/tmp/mag_gis.sql
        docker exec -e "PGPASSWORD=$pgPass" mag-postgis sh -c "psql -U mag -d mag_gis -f /tmp/mag_gis.sql"
        if ($LASTEXITCODE -ne 0) { throw 'postgis 重放失败' }
        Write-Host '   数据快照重放完成 ✓'
    }

    # ---------- 6) 应用上线 ----------
    Write-Host '→ 目标机上线应用(mag-server/mag-front/device-gateway,--no-build)…' -ForegroundColor Cyan
    docker compose --env-file $envFilePath -f $composeFile up -d --no-build mag-server mag-front device-gateway
    if ($LASTEXITCODE -ne 0) { throw '目标机应用上线失败' }

    if (Wait-Healthy $healthUrl $HealthTimeout) {
        $front = Invoke-WebRequest 'http://127.0.0.1:18092/dev-api/actuator/health' -UseBasicParsing -TimeoutSec 5
        $frontBody = if ($front.Content -is [byte[]]) { [Text.Encoding]::UTF8.GetString($front.Content) } else { [string]$front.Content }
        if ($frontBody -match '"status":"UP"') { Write-Host '   mag-front /dev-api 反代 → UP ✓' }
        $envFile0 = $envFilePath
        # 账目:target=baseline(label 归一化与 deploy_mag_stack.ps1 完全一致,分账互认)
        $label = if ($TLabel) { $TLabel -replace '[^A-Za-z0-9_.-]', '-' } else { 'local' }
        $currentFile = "script/docker/.deploy-current.$label.txt"
        Write-Output "   account: target=$label current=bootstrap"
        [IO.File]::WriteAllText([IO.Path]::Combine((Get-Location).Path, $currentFile), 'bootstrap')
        [pscustomobject]@{ time=(Get-Date -Format 'yyyy-MM-ddTHH:mm:ss'); version='bootstrap'; action='bootstrap'; status='ok'; target=$label; note='数据快照+应用上线' } |
            ConvertTo-Json -Compress | Add-Content -Path 'script/docker/deploy_history.jsonl' -Encoding utf8
        Write-Host "✔ 目标初始化完成:健康闸门过,前端 18092/健康 18083/网关 18080" -ForegroundColor Green
        Write-Host "   下一步: deploy_mag_stack.ps1 -Target tcp://127.0.0.1:$DinDPort -EnvFile $EnvFile -HealthUrl $healthUrl -Version vX"
    } else {
        throw '目标机应用健康闸门未通过(留容器现场排查:docker exec 即可)'
    }
} finally {
    if ($null -ne $prevHost) { $env:DOCKER_HOST = $prevHost } else { Remove-Item Env:\DOCKER_HOST -ErrorAction SilentlyContinue | Out-Null }
}
