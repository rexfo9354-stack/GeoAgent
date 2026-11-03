### mag-stack · 一键导出（离线交付包，EXPORT_MANIFEST 格式）
###
### 用法（仓库根目录）:
###   powershell -File scripts/export_bundle.ps1                       # 默认导出到 E:\GeoAgent\mag-export
###   powershell -File scripts/export_bundle.ps1 -OutDir E:\tmp\b1     # 指定输出目录
###   powershell -File scripts/export_bundle.ps1 -SkipImages           # 只导 db/卷/代码/清单（镜像走 registry 通道时）
###   powershell -File scripts/export_bundle.ps1 -SkipGit              # 跳过 mix源码 bundle
###
### 前置: mag-stack 栈在运行（ruoyi-mysql/ruoyi-redis/mqtt-broker/mag-postgis 须 running；
###       geoserver bind 源在仓库根 geoserver_data）。redis SAVE + mqtt SIGUSR1 均不打断在线业务。
param(
    [string]$OutDir = 'E:\GeoAgent\mag-export',
    [string]$EnvFile = 'script/docker/.env.dev',
    [switch]$SkipImages,
    [switch]$SkipGit
)
$d = $PSScriptRoot; while (-not (Test-Path (Join-Path $d 'scripts\magenv.ps1'))) { $d = Split-Path $d -Parent }
. (Join-Path $d 'scripts\magenv.ps1'); Import-MagEnv
# 注意: PS5.1 下 EAP=Stop 会把原生命令(如 redis-cli 密码提示)的 stderr 升格成中断错误;
# 故此处用 Continue —— 全部成败断言走显式 $LASTEXITCODE / 输出校验。
$ErrorActionPreference = 'Continue'
$ROOT = Split-Path -Parent $PSScriptRoot
Set-Location $ROOT

# ---- 读 env 基线（口令与运行栈同源） ----
$envKV = @{}
if (Test-Path "$ROOT/$EnvFile") {
    Get-Content "$ROOT/$EnvFile" | ForEach-Object {
        if ($_ -match '^\s*([A-Z][A-Z0-9_]+)\s*=\s*(.*)\s*$') { $envKV[$Matches[1]] = $Matches[2] }
    }
}
$DbPass     = $envKV['MAG_DB_PASSWORD'];    if (-not $DbPass)     { $DbPass     = $env:MAG_DB_PASSWORD }; if (-not $DbPass) { throw 'MAG_DB_PASSWORD is not set (see script/docker/.env)' }
$RedisPass  = $envKV['MAG_REDIS_PASSWORD']; if (-not $RedisPass)  { $RedisPass  = $env:MAG_REDIS_PASSWORD }; if (-not $RedisPass) { throw 'MAG_REDIS_PASSWORD is not set (see script/docker/.env)' }
$MqttSvc    = 'mqtt-broker'

# ---- 0. 前置断言 ----
Write-Host '[0/7] precheck' -ForegroundColor Cyan
docker info *> $null
if (-not $?) { throw 'docker daemon 不可达' }
foreach ($c in 'ruoyi-mysql','ruoyi-redis',$MqttSvc,'mag-postgis') {
    $st = docker inspect -f '{{.State.Status}}' $c 2>$null
    if ($st -ne 'running') { throw "容器 $c 状态=$st（须 running 才可导出数据面）" }
}

# ---- 1. 目录骨架 ----
Write-Host '[1/7] layout' -ForegroundColor Cyan
foreach ($d in 'images','db','data\redis-data','data\mqtt-data','code') {
    New-Item -ItemType Directory -Force -Path (Join-Path $OutDir $d) | Out-Null
}

$artifacts = [System.Collections.Generic.List[object]]::new()
function Add-Artifact {
    param([string]$file, [string]$ref, [string]$kind, [string]$realpath)
    if ($kind -eq 'dir') {
        $sz = [math]::Round(((Get-ChildItem -LiteralPath $realpath -Recurse -Force -File | Measure-Object Length -Sum).Sum) / 1MB, 2)
        $h = '-'
    } else {
        $sz = [math]::Round((Get-Item -LiteralPath $realpath).Length / 1MB, 2)
        $h  = (Get-FileHash -LiteralPath $realpath -Algorithm SHA256).Hash
    }
    $artifacts.Add(@{ file = $file; sha256 = $h; size_mb = $sz; ref = $ref; kind = $kind }) | Out-Null
    Write-Host ("    + {0}  {1} mb" -f $file, $sz)
}

# ---- 2. 数据面刷新（flush → 再拷贝，保证快照一致） ----
Write-Host '[2/7] flush data faces (redis SAVE / mqtt SIGUSR1)' -ForegroundColor Cyan
$dockerBins = @() + (docker exec ruoyi-redis redis-cli -a $RedisPass SAVE 2>$null)
if ($dockerBins[-1] -ne 'OK') { throw "redis SAVE 失败: $($dockerBins)" }
docker exec $MqttSvc sh -c 'kill -USR1 1' 2>$null
Start-Sleep -Seconds 2

# ---- 3. 逐张导出镜像 ----
if (-not $SkipImages) {
    Write-Host '[3/7] docker save images' -ForegroundColor Cyan
    $images = @(
        @{ ref='mag-stack/mag-server:local';            file='mag-stack__mag-server_local.tar' }
        @{ ref='mag-stack/mag-product-worker:local';    file='mag-stack__mag-product-worker_local.tar' }
        @{ ref='mag-stack/mag-telemetry-worker:local';  file='mag-stack__mag-telemetry-worker_local.tar' }
        @{ ref='mag-stack/mag-mission-service:local';   file='mag-stack__mag-mission-service_local.tar' }
        @{ ref='mag-stack/mag-device-service:local';    file='mag-stack__mag-device-service_local.tar' }
        @{ ref='mag-stack/mag-spatial-service:local';   file='mag-stack__mag-spatial-service_local.tar' }
        @{ ref='mag-stack/mag-alarm-service:local';     file='mag-stack__mag-alarm-service_local.tar' }
        @{ ref='mag-stack/mag-product-service:local';   file='mag-stack__mag-product-service_local.tar' }
        @{ ref='mag-stack/mag-stream-service:local';    file='mag-stack__mag-stream-service_local.tar' }
        @{ ref='mag-stack/mag-agent-service:local';     file='mag-stack__mag-agent-service_local.tar' }
        @{ ref='mag-stack/mag-knowledge-service:local'; file='mag-stack__mag-knowledge-service_local.tar' }
        @{ ref='mag-stack/mag-model-gateway:local';     file='mag-stack__mag-model-gateway_local.tar' }
        @{ ref='mag-stack/mag-mcp-server:local';        file='mag-stack__mag-mcp-server_local.tar' }
        @{ ref='mag-stack/mag-algo-ppigrf:local';       file='mag-stack__mag-algo-ppigrf_local.tar' }
        @{ ref='mag-stack/mag-front:local';             file='mag-stack__mag-front_local.tar' }
        @{ ref='mag-stack/device-gateway:local';        file='mag-stack__device-gateway_local.tar' }
        @{ ref='mysql:8.4';                             file='mysql_8.4.tar' }
        @{ ref='redis:7-alpine';                        file='redis_7-alpine.tar' }
        @{ ref='eclipse-mosquitto:2';                   file='eclipse-mosquitto_2.tar' }
        @{ ref='postgis/postgis:16-3.4';                file='postgis__postgis_16-3.4.tar' }
        @{ ref='pgvector/pgvector:pg16';                file='pgvector__pgvector_pg16.tar' }
        @{ ref='kartoza/geoserver:2.25.0';              file='kartoza__geoserver_2.25.0.tar' }
        @{ ref='prom/prometheus:v2.53.0';               file='prom__prometheus_v2.53.0.tar' }
        @{ ref='grafana/grafana:11.1.0';                file='grafana__grafana_11.1.0.tar' }
        # 2026-11-03 补：对象存储 + 全链路追踪（compose 默认栈已含）
        @{ ref='minio/minio:RELEASE.2024-09-13T20-26-02Z'; file='minio__minio_RELEASE.2024-09-13T20-26-02Z.tar' }
        @{ ref='minio/mc:RELEASE.2024-09-16T17-43-14Z';    file='minio__mc_RELEASE.2024-09-16T17-43-14Z.tar' }
        @{ ref='otel/opentelemetry-collector-contrib:0.111.0'; file='otel__opentelemetry-collector-contrib_0.111.0.tar' }
        @{ ref='grafana/tempo:2.6.1';                   file='grafana__tempo_2.6.1.tar' }
    )
    foreach ($im in $images) {
        $tgt = Join-Path $OutDir ('images\' + $im.file)
        if (-not (docker image inspect $im.ref 2>$null)) {
            Write-Host "    ! 缺镜像 $($im.ref)，跳过（先 docker build/pull）" -ForegroundColor Yellow; continue
        }
        docker save -o $tgt $im.ref
        if ($LASTEXITCODE -ne 0) { throw "docker save $($im.ref) 失败" }
        Add-Artifact -file ("images\" + $im.file) -ref $im.ref -kind 'image' -realpath $tgt
    }
}

# ---- 4. 数据库导出（容器内落盘 → docker cp，免控制台编码损耗） ----
Write-Host '[4/7] db dumps' -ForegroundColor Cyan
docker exec ruoyi-mysql sh -c "mysqldump -uroot -p'$DbPass' --databases ry-vue --single-transaction --routines --triggers --events --default-character-set=utf8mb4 > /tmp/r.sql 2>/dev/null"
if ($LASTEXITCODE -ne 0) { throw 'mysqldump 失败' }
docker cp ruoyi-mysql:/tmp/r.sql (Join-Path $OutDir 'db\ry-vue_full.sql') *> $null
if (-not (Test-Path (Join-Path $OutDir 'db\ry-vue_full.sql'))) { throw 'mysql dump cp 失败' }
docker exec ruoyi-mysql sh -c 'rm -f /tmp/r.sql' *> $null
Add-Artifact -file 'db\ry-vue_full.sql' -ref 'ry-vue (schema+data+flyway history, --databases)' -kind 'db-mysql' -realpath (Join-Path $OutDir 'db\ry-vue_full.sql')

docker exec mag-postgis sh -c 'pg_dump -U mag -d mag_gis -Fc -f /tmp/m.dump 2>/dev/null'
if ($LASTEXITCODE -ne 0) { throw 'pg_dump 失败' }
docker cp mag-postgis:/tmp/m.dump (Join-Path $OutDir 'db\mag_gis.dump') *> $null
if (-not (Test-Path (Join-Path $OutDir 'db\mag_gis.dump'))) { throw 'postgis dump cp 失败' }
docker exec mag-postgis sh -c 'rm -f /tmp/m.dump' *> $null
Add-Artifact -file 'db\mag_gis.dump' -ref 'mag_gis (custom format, pg_restore --clean --if-exists)' -kind 'db-postgis' -realpath (Join-Path $OutDir 'db\mag_gis.dump')

# ---- 5. 数据卷快照 ----
Write-Host '[5/7] volume snapshots' -ForegroundColor Cyan
docker cp ruoyi-redis:/data/dump.rdb (Join-Path $OutDir 'data\redis-data\dump.rdb') *> $null
Add-Artifact -file 'data\redis-data\dump.rdb' -ref 'ruoyi-redis /data (BGSAVE snapshot after SAVE)' -kind 'vol-redis' -realpath (Join-Path $OutDir 'data\redis-data\dump.rdb')

docker cp "${MqttSvc}:/mosquitto/data/mosquitto.db" (Join-Path $OutDir 'data\mqtt-data\mosquitto.db') *> $null
Add-Artifact -file 'data\mqtt-data\mosquitto.db' -ref 'mosquitto /mosquitto/data (SIGUSR1 flushed persistence)' -kind 'vol-mqtt' -realpath (Join-Path $OutDir 'data\mqtt-data\mosquitto.db')

$gsSrc = Join-Path $ROOT 'geoserver_data'
$gsDst = Join-Path $OutDir 'data\geoserver_data'
robocopy $gsSrc $gsDst /MIR /XD logs /NFL /NDL /NJH /NJS | Out-Null
if ($LASTEXITCODE -ge 8) { throw 'geoserver_data 拷贝失败' }
Add-Artifact -file 'data\geoserver_data (目录)' -ref 'geoserver data_dir (host bind-source, logs excluded)' -kind 'dir' -realpath $gsDst

# ---- 6. 源码 git bundle ----
if (-not $SkipGit) {
    Write-Host '[6/7] git bundle --all' -ForegroundColor Cyan
    git -C $ROOT bundle create (Join-Path $OutDir 'code\mag-repo.bundle') --all
    if ($LASTEXITCODE -ne 0) { throw 'git bundle 失败' }
    Add-Artifact -file 'code\mag-repo.bundle' -ref "git bundle (--all refs, head=$(git -C $ROOT rev-parse --short HEAD))" -kind 'code' -realpath (Join-Path $OutDir 'code\mag-repo.bundle')
}

# ---- 7. 清单 + RESTORE.md ----
Write-Host '[7/7] manifest + RESTORE.md' -ForegroundColor Cyan
$dirty = (git -C $ROOT status --porcelain 2>$null | Measure-Object).Count -gt 0
$manifest = [ordered]@{
    git_clean = (-not $dirty)
    git_head  = (git -C $ROOT rev-parse HEAD)
    notes     = @(
        'geoserver logs excluded (regenerable)',
        'prometheus/grafana TSDB 与 mag-server 日志卷未导(可再生数据); dump.rdb 为 SAVE 后一致快照',
        'restore: scripts/restore_bundle.ps1 或 RESTORE.md 原文; 部署链 deploy_mag_stack.ps1 可复现'
    )
    created   = Get-Date -Format 'yyyy-MM-dd HH:mm:ss'
    artifacts = @($artifacts)
}
$manifest | ConvertTo-Json -Depth 5 | Set-Content -LiteralPath (Join-Path $OutDir 'EXPORT_MANIFEST.json') -Encoding utf8

@'
# 还原步骤(目标机,按序执行):
# 0. 前置: docker daemon 就绪; 源码: git clone code\mag-repo.bundle <tree> 后取 compose/env/conf
# 1. docker load -i images\<每个 tar> ; 起存储面:
#    docker compose --env-file script/docker/.env.dev -f script/docker/docker-compose.mag-stack.yml up -d ruoyi-mysql ruoyi-redis mqtt-broker mag-postgis geoserver
# 2. MySQL 回灌: docker cp db\ry-vue_full.sql ruoyi-mysql:/tmp/r.sql
#    docker exec ruoyi-mysql sh -c "mysql -uroot -p'<MAG_DB_PASSWORD>' < /tmp/r.sql"
# 3. PostGIS 回灌: docker cp db\mag_gis.dump mag-postgis:/tmp/m.dump
#    docker exec mag-postgis sh -c "pg_restore -U mag -d mag_gis --clean --if-exists /tmp/m.dump"
# 4. 数据面: geoserver_data -> .env.dev 的 MAG_HOST_ROOT 对应 bind 源;
#    redis: docker cp data\redis-data\. ruoyi-redis:/data/ 后 docker restart ruoyi-redis
#    mqtt: docker cp data\mqtt-data\. mqtt-broker:/mosquitto/data/ 后 docker restart mqtt-broker
# 5. 起应用面: docker compose ... up -d mag-server mag-front device-gateway [--profile monitoring]
#    验证: powershell -File scripts/stack_health.ps1  (应 PASS=27 FAIL=0)
'@ | Set-Content -LiteralPath (Join-Path $OutDir 'RESTORE.md') -Encoding utf8

Write-Host ''
Write-Host ("FINISHED: {0}  ({1} artifacts)" -f $OutDir, $artifacts.Count) -ForegroundColor Green
Write-Host ('manifest: ' + (Join-Path $OutDir 'EXPORT_MANIFEST.json'))
