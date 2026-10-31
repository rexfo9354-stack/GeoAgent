# backup_data.ps1 - per-schema backup for the mag-stack runtime.
# Writes sql/backup/<stamp>/{ry-vue,mag_device,mag_mission,mag_spatial,mag_tele,mag_prod,mag_alarm,mag_gis,mag_knowledge}.sql
# Keeps the newest -Keep copies. Dumps stay byte-exact via docker cp.
# Usage: powershell -File scripts/backup_data.ps1 [-Keep 7]
param([int]$Keep = 7)
$d = $PSScriptRoot; while (-not (Test-Path (Join-Path $d 'scripts\magenv.ps1'))) { $d = Split-Path $d -Parent }
. (Join-Path $d 'scripts\magenv.ps1'); Import-MagEnv
$ErrorActionPreference = 'Continue'

$ROOT = if ($PSScriptRoot) { Split-Path -Parent $PSScriptRoot } else { (Get-Location).Path }
$stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$destDir = Join-Path $ROOT "sql\backup\$stamp"
New-Item -ItemType Directory -Force -Path $destDir | Out-Null
Write-Output "backup dir: $destDir"

if (-not $env:MAG_DB_PASSWORD) { throw 'MAG_DB_PASSWORD is not set' }
if (-not $env:MAG_POSTGIS_PASSWORD) { throw 'MAG_POSTGIS_PASSWORD is not set' }
if (-not $env:MAG_KNOWLEDGE_MIGRATOR_PASSWORD) { throw 'MAG_KNOWLEDGE_MIGRATOR_PASSWORD is not set' }

$mysqlSchemas = @('ry-vue','mag_device','mag_mission','mag_spatial','mag_tele','mag_prod','mag_alarm')
foreach ($schema in $mysqlSchemas) {
    Write-Output "=== MySQL $schema ==="
    docker exec -e "MYSQL_PWD=$($env:MAG_DB_PASSWORD)" ruoyi-mysql sh -c "mysqldump -uroot --single-transaction --set-gtid-purged=OFF --routines --triggers --databases '$schema' > /tmp/magbackup.sql" 2>$null
    if ($LASTEXITCODE -ne 0) { throw "mysqldump $schema failed rc=$LASTEXITCODE" }
    docker cp ruoyi-mysql:/tmp/magbackup.sql (Join-Path $destDir "$schema.sql") | Out-Null
    docker exec ruoyi-mysql rm -f /tmp/magbackup.sql | Out-Null
}

Write-Output '=== PostGIS mag_gis ==='
docker exec -e "PGPASSWORD=$($env:MAG_POSTGIS_PASSWORD)" mag-postgis sh -c "pg_dump -U mag -d mag_gis --clean --if-exists > /tmp/magbackup.sql" 2>$null
if ($LASTEXITCODE -ne 0) { throw "pg_dump mag_gis failed rc=$LASTEXITCODE" }
docker cp mag-postgis:/tmp/magbackup.sql (Join-Path $destDir 'mag_gis.sql') | Out-Null
docker exec mag-postgis rm -f /tmp/magbackup.sql | Out-Null

Write-Output '=== Postgres mag_knowledge ==='
docker exec -e "PGPASSWORD=$($env:MAG_KNOWLEDGE_MIGRATOR_PASSWORD)" mag-knowledge-db sh -c "pg_dump -U mag_knowledge_m -d mag_knowledge --clean --if-exists > /tmp/magbackup.sql" 2>$null
if ($LASTEXITCODE -ne 0) { throw "pg_dump mag_knowledge failed rc=$LASTEXITCODE" }
docker cp mag-knowledge-db:/tmp/magbackup.sql (Join-Path $destDir 'mag_knowledge.sql') | Out-Null
docker exec mag-knowledge-db rm -f /tmp/magbackup.sql | Out-Null

$empty = @()
Get-ChildItem $destDir -Filter *.sql | ForEach-Object {
    Write-Output ("  {0,-22} {1,10:N0} bytes" -f $_.Name, $_.Length)
    if ($_.Length -eq 0) { $empty += $_.Name }
}
if ($empty.Count -gt 0) { throw ("empty backup: " + ($empty -join ', ')) }

$parents = Join-Path $ROOT 'sql\backup'
$all = @(Get-ChildItem $parents -Directory | Sort-Object Name -Descending)
if ($all.Count -gt $Keep) {
    $all | Select-Object -Skip $Keep | ForEach-Object {
        Remove-Item -Recurse -Force $_.FullName
        Write-Output ("  pruned {0}" -f $_.Name)
    }
}
Write-Output ("backup OK, kept {0} of {1}" -f [Math]::Min($all.Count, $Keep), $all.Count)
