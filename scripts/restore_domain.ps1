# restore_domain.ps1 - restore one MySQL schema, or prove it with a side database.
# Drill creates <schema>_drill, loads a fresh dump, compares table counts, then drops the side database.
# Apply replaces the live schema from -File. It does not run unless -Confirm is also set.
# Usage:
#   powershell -File scripts/restore_domain.ps1 -Schema mag_alarm -Drill
#   powershell -File scripts/restore_domain.ps1 -Schema mag_alarm -File sql\backup\<stamp>\mag_alarm.sql -Confirm
param(
    [Parameter(Mandatory = $true)][string]$Schema,
    [string]$File,
    [switch]$Drill,
    [switch]$Confirm
)
$d = $PSScriptRoot; while (-not (Test-Path (Join-Path $d 'scripts\magenv.ps1'))) { $d = Split-Path $d -Parent }
. (Join-Path $d 'scripts\magenv.ps1'); Import-MagEnv
$ErrorActionPreference = 'Continue'

$allowed = @('ry-vue','mag_device','mag_mission','mag_spatial','mag_tele','mag_prod','mag_alarm')
if ($allowed -notcontains $Schema) { throw "schema must be one of: $($allowed -join ', ')" }
if (-not $env:MAG_DB_PASSWORD) { throw 'MAG_DB_PASSWORD is not set' }
if (-not $Drill -and -not $Confirm) { throw 'pass -Drill, or -Confirm together with -File' }
if (-not $Drill -and -not $File) { throw '-File is required when restoring a live schema' }

function Invoke-Mysql([string]$sql) {
    docker exec -e "MYSQL_PWD=$($env:MAG_DB_PASSWORD)" ruoyi-mysql mysql -uroot -N -e $sql 2>$null
    if ($LASTEXITCODE -ne 0) { throw "mysql failed rc=$LASTEXITCODE" }
}

if ($Drill) {
    $side = "${Schema}_drill"
    docker exec -e "MYSQL_PWD=$($env:MAG_DB_PASSWORD)" ruoyi-mysql sh -c "mysqldump -uroot --single-transaction --set-gtid-purged=OFF --databases '$Schema' > /tmp/magdrill.sql" 2>$null
    if ($LASTEXITCODE -ne 0) { throw "mysqldump $Schema failed rc=$LASTEXITCODE" }
    docker exec -e "MYSQL_PWD=$($env:MAG_DB_PASSWORD)" ruoyi-mysql sh -c "sed 's/``$Schema``/``$side``/g' /tmp/magdrill.sql | mysql -uroot" 2>$null
    if ($LASTEXITCODE -ne 0) { throw "drill restore failed rc=$LASTEXITCODE" }
    $src = (Invoke-Mysql "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='$Schema' AND table_type='BASE TABLE'").Trim()
    $dst = (Invoke-Mysql "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='$side' AND table_type='BASE TABLE'").Trim()
    Invoke-Mysql "DROP DATABASE IF EXISTS ``$side``" | Out-Null
    docker exec ruoyi-mysql rm -f /tmp/magdrill.sql | Out-Null
    if ($src -ne $dst -or [int]$src -lt 1) { throw "drill mismatch source=$src side=$dst" }
    Write-Output "DRILL_OK schema=$Schema tables=$src"
    return
}

if (-not (Test-Path $File)) { throw "dump not found: $File" }
docker cp $File ruoyi-mysql:/tmp/magrestore.sql | Out-Null
docker exec -e "MYSQL_PWD=$($env:MAG_DB_PASSWORD)" ruoyi-mysql sh -c "mysql -uroot < /tmp/magrestore.sql" 2>$null
if ($LASTEXITCODE -ne 0) { throw "restore failed rc=$LASTEXITCODE" }
docker exec ruoyi-mysql rm -f /tmp/magrestore.sql | Out-Null
Write-Output "RESTORE_OK schema=$Schema file=$File"
