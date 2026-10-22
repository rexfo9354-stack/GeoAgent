# MySQL -> PostGIS -> GeoServer 全链路同步（汇总表「未接入」项一键补齐）
$ErrorActionPreference = 'Stop'
$ROOT = (Get-Location).Path
Set-Location $ROOT

Write-Output "=== [1/4] PostGIS container (mag-postgis :5433, 由 start_all 纳管) ==="
# PostGIS 已接入（旁路副本）：容器 running 时先做 MySQL -> PG 三表同步；
# GeoServer mag:* 图层仍为 shapefile 支撑（magshp），因此 shp 刷新恒执行，
# PG datastore 迁移（gs_publish_postgis.py，需先处理同名 featuretype）为手动未来项。
$pg = docker inspect -f "{{.State.Status}}" mag-postgis 2>$null
Write-Output "  mag-postgis status=$pg"

Write-Output ""
Write-Output "=== [2/4] MySQL -> PostGIS sync ==="
$usedPostgis = $false
if ((docker inspect -f "{{.State.Status}}" mag-postgis 2>$null) -eq 'running') {
    python (Join-Path $ROOT 'scripts\gs_sync_postgis.py')
    if ($LASTEXITCODE -eq 0) {
        $usedPostgis = $true
        Write-Output "  MySQL -> PostGIS OK (mag_spatial_feature / mag_coverage / mag_track)"
    }
}
if (-not $usedPostgis) {
    Write-Output "  PostGIS sync skipped/unavailable"
}

Write-Output ""
Write-Output "=== [3/4] MySQL -> shapefile sync (mag:* 图层数据源) ==="
powershell -NoProfile -ExecutionPolicy Bypass -File (Join-Path $ROOT 'scripts\gs_sync_mysql_shapefile.ps1')

Write-Output ""
Write-Output "=== [4/4] OGC smoke ==="
try {
    $r = Invoke-WebRequest 'http://127.0.0.1:8081/geoserver/wms?service=WMS&version=1.3.0&request=GetCapabilities' -UseBasicParsing -TimeoutSec 15
    foreach ($n in 'mag:spatial', 'mag:coverage', 'mag:track') {
        $ok = ([string]$r.Content).Contains($n)
        Write-Output ("  WMS layer {0} => {1}" -f $n, $(if ($ok) { 'OK' } else { '--' }))
    }
} catch {
    Write-Output "  WMS ERR $($_.Exception.Message)"
}
