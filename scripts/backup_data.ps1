# backup_data.ps1 - disaster-recovery backup for the mag-stack single-track runtime.
# Backs up MySQL `ry-vue` (full dump) + PostGIS `mag_gis`, writes into sql/backup/<stamp>/,
# keeps the newest -Keep copies and prunes the rest. Byte-exact (container-side dump + docker cp,
# avoids PowerShell text re-encoding of UTF-8 SQL).
# Usage: powershell -File scripts/backup_data.ps1 [-Keep 7]
param([int]$Keep = 7)
# native docker stderr (mysqldump/pg_dump password warning) must not abort the run;
# success is asserted explicitly via $LASTEXITCODE.
$ErrorActionPreference = 'Continue'

$ROOT = if ($PSScriptRoot) { Split-Path -Parent $PSScriptRoot } else { (Get-Location).Path }
$stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$destDir = Join-Path $ROOT "sql\backup\$stamp"
New-Item -ItemType Directory -Force -Path $destDir | Out-Null
Write-Output "backup dir: $destDir"

# --- MySQL ry-vue ---
Write-Output '=== MySQL ry-vue ==='
docker exec ruoyi-mysql sh -c "mysqldump -uroot -pMagDB@2026 --single-transaction --set-gtid-purged=OFF --routines --triggers ry-vue > /tmp/ry-vue.sql" 2>$null
if ($LASTEXITCODE -ne 0) { throw "mysqldump failed rc=$LASTEXITCODE" }
docker cp ruoyi-mysql:/tmp/ry-vue.sql (Join-Path $destDir 'ry-vue.sql')
docker exec ruoyi-mysql rm -f /tmp/ry-vue.sql

# --- PostGIS mag_gis ---
Write-Output '=== PostGIS mag_gis ==='
docker exec mag-postgis sh -c "pg_dump -U mag -d mag_gis --clean --if-exists > /tmp/mag_gis.sql" 2>$null
if ($LASTEXITCODE -ne 0) { throw "pg_dump failed rc=$LASTEXITCODE" }
docker cp mag-postgis:/tmp/mag_gis.sql (Join-Path $destDir 'mag_gis.sql')
docker exec mag-postgis rm -f /tmp/mag_gis.sql

# --- report ---
$ry  = Get-Item (Join-Path $destDir 'ry-vue.sql')
$pg  = Get-Item (Join-Path $destDir 'mag_gis.sql')
if ($ry.Length -eq 0 -or $pg.Length -eq 0) { throw "empty backup artifact" }
Write-Output ("  ry-vue.sql   {0,10:N0} bytes" -f $ry.Length)
Write-Output ("  mag_gis.sql  {0,10:N0} bytes" -f $pg.Length)

# --- prune to newest -Keep ---
$parents = Join-Path $ROOT 'sql\backup'
$all = Get-ChildItem $parents -Directory | Sort-Object Name -Descending
if ($all.Count -gt $Keep) {
    $all | Select-Object -Skip $Keep | ForEach-Object {
        Remove-Item -Recurse -Force $_.FullName
        Write-Output ("  pruned {0}" -f $_.Name)
    }
}
Write-Output ("backup OK, kept {0} of {1}" -f [Math]::Min($all.Count,$Keep), $all.Count)