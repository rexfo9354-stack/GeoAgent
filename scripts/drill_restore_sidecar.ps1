# drill_restore_sidecar.ps1 — 旁路恢复演练（不碰生产库 ry-vue / mag_gis）
# 将最新 backup 导入临时库 ry_vue_drill / mag_gis_drill，校验后销毁。
# 真异机：拷贝 sql/backup/<stamp> 到目标机后对同一脚本执行即可。
# Usage: powershell -File scripts/drill_restore_sidecar.ps1 [-Stamp 20261025-202139]
param([string]$Stamp = '')
# mysql password warning on stderr must not abort (same as backup_data.ps1)
$ErrorActionPreference = 'Continue'
$d = $PSScriptRoot; while (-not (Test-Path (Join-Path $d 'scripts\magenv.ps1'))) { $d = Split-Path $d -Parent }
. (Join-Path $d 'scripts\magenv.ps1'); Import-MagEnv
$ROOT = $d
$bakRoot = Join-Path $ROOT 'sql\backup'
if (-not $Stamp) {
    $latest = Get-ChildItem $bakRoot -Directory -ErrorAction SilentlyContinue | Sort-Object Name -Descending | Select-Object -First 1
    if (-not $latest) { throw 'no sql/backup/* - run backup_data.ps1 first' }
    $Stamp = $latest.Name
}
$dir = Join-Path $bakRoot $Stamp
$ry = Join-Path $dir 'ry-vue.sql'
$pg = Join-Path $dir 'mag_gis.sql'
if (-not (Test-Path $ry)) { throw "missing $ry" }
if (-not (Test-Path $pg)) { throw "missing $pg" }

$dbPass = $env:MAG_DB_PASSWORD
if (-not $dbPass) { throw 'MAG_DB_PASSWORD empty' }

Write-Output "=== drill stamp=$Stamp ==="
Write-Output '--- MySQL -> ry_vue_drill ---'
$ryRewrite = Join-Path $env:TEMP "ry-vue-drill-$Stamp.sql"
$raw = [System.IO.File]::ReadAllText($ry)
$rewritten = $raw.Replace('`ry-vue`', '`ry_vue_drill`')
[System.IO.File]::WriteAllText($ryRewrite, $rewritten)
docker exec ruoyi-mysql mysql -uroot "-p$dbPass" -e "DROP DATABASE IF EXISTS ry_vue_drill; CREATE DATABASE ry_vue_drill DEFAULT CHARACTER SET utf8mb4;" 2>$null
if ($LASTEXITCODE -ne 0) { throw "create ry_vue_drill failed rc=$LASTEXITCODE" }
docker cp $ryRewrite 'ruoyi-mysql:/tmp/ry-vue-drill.sql'
docker exec ruoyi-mysql sh -c "mysql -uroot -p$dbPass ry_vue_drill < /tmp/ry-vue-drill.sql" 2>$null
if ($LASTEXITCODE -ne 0) { throw "mysql restore drill failed rc=$LASTEXITCODE" }
$tables = docker exec ruoyi-mysql mysql -uroot "-p$dbPass" -N -e "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='ry_vue_drill'" 2>$null
$users = docker exec ruoyi-mysql mysql -uroot "-p$dbPass" -N -e "SELECT COUNT(*) FROM ry_vue_drill.sys_user" 2>$null
Write-Output "  tables=$tables  sys_user=$users"
if ([int]$tables -lt 50) { throw "drill MySQL table count too low: $tables" }
if ([int]$users -lt 1) { throw "drill sys_user empty" }

Write-Output '--- PostGIS -> mag_gis_drill ---'
docker exec mag-postgis psql -U mag -d postgres -c "SELECT pg_terminate_backend(pid) FROM pg_stat_activity WHERE datname='mag_gis_drill' AND pid <> pg_backend_pid();" 2>$null | Out-Null
docker exec mag-postgis psql -U mag -d postgres -c "DROP DATABASE IF EXISTS mag_gis_drill;" 2>$null
docker exec mag-postgis psql -U mag -d postgres -c "CREATE DATABASE mag_gis_drill OWNER mag;" 2>$null
if ($LASTEXITCODE -ne 0) { throw "create mag_gis_drill failed" }
docker cp $pg 'mag-postgis:/tmp/mag_gis_drill.sql'
docker exec mag-postgis sh -c "psql -U mag -d mag_gis_drill -v ON_ERROR_STOP=0 -f /tmp/mag_gis_drill.sql >/tmp/pg_drill.log 2>&1" | Out-Null
$ext = (docker exec mag-postgis psql -U mag -d mag_gis_drill -tAc "SELECT COUNT(*) FROM pg_extension WHERE extname='postgis'" 2>$null).Trim()
$rel = (docker exec mag-postgis psql -U mag -d mag_gis_drill -tAc "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='public'" 2>$null).Trim()
Write-Output "  postgis_ext=$ext  public_tables=$rel"
if ($ext -ne '1' -and [int]$rel -lt 1) { throw 'drill PostGIS restore produced empty DB' }

Write-Output '--- cleanup drill DBs ---'
docker exec ruoyi-mysql mysql -uroot "-p$dbPass" -e "DROP DATABASE IF EXISTS ry_vue_drill;" 2>$null
docker exec mag-postgis psql -U mag -d postgres -c "DROP DATABASE IF EXISTS mag_gis_drill;" 2>$null
docker exec ruoyi-mysql rm -f /tmp/ry-vue-drill.sql 2>$null
docker exec mag-postgis rm -f /tmp/mag_gis_drill.sql 2>$null
Remove-Item $ryRewrite -Force -ErrorAction SilentlyContinue

Write-Output 'RESULT: RESTORE DRILL OK (sidecar only; production untouched)'
exit 0
