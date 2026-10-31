$d = $PSScriptRoot; while (-not (Test-Path (Join-Path $d 'scripts\magenv.ps1'))) { $d = Split-Path $d -Parent }
. (Join-Path $d 'scripts\magenv.ps1'); Import-MagEnv
$ErrorActionPreference = 'SilentlyContinue'
Write-Output '--- ry-vue data counts (MySQL 127.0.0.1, root / <MAG_DB_PASSWORD>) ---'
docker exec ruoyi-mysql mysql -uroot "-p$env:MAG_DB_PASSWORD" -N -e 'SELECT COUNT(*) FROM ry-vue.sys_user'
Write-Output "  exit=$LASTEXITCODE"
Write-Output '--- key containers port bindings ---'
docker ps --format '{{.Names}} | {{.Ports}} | {{.Status}}' | Select-String 'ruoyi-mysql|ruoyi-redis|mqtt-broker|mag-postgis|geoserver|mag-server|mag-front|device-gateway'