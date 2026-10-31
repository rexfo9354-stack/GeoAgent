$d = $PSScriptRoot; while (-not (Test-Path (Join-Path $d 'scripts\magenv.ps1'))) { $d = Split-Path $d -Parent }
. (Join-Path $d 'scripts\magenv.ps1'); Import-MagEnv
$ErrorActionPreference = 'SilentlyContinue'
Write-Output "=== tables in ry-vue ==="
docker exec ruoyi-mysql mysql -uroot "-p$env:MAG_DB_PASSWORD" -N -e 'SHOW TABLES' 'ry-vue' 2>$null | ForEach-Object { "  $_" }
