# Apply sync-prototype-menus.sql to Docker MySQL (ruoyi-mysql)
$d = $PSScriptRoot; while (-not (Test-Path (Join-Path $d 'scripts\magenv.ps1'))) { $d = Split-Path $d -Parent }
. (Join-Path $d 'scripts\magenv.ps1'); Import-MagEnv
$ErrorActionPreference = "Stop"
$repo = Split-Path -Parent $MyInvocation.MyCommand.Path
$sql = Join-Path $repo "sync-prototype-menus.sql"
docker cp $sql ruoyi-mysql:/tmp/sync-prototype-menus.sql
docker exec ruoyi-mysql mysql --default-character-set=utf8mb4 -uroot "-p$env:MAG_DB_PASSWORD" ry-vue -e "source /tmp/sync-prototype-menus.sql"
Write-Host "Menu sync done. Re-login at http://localhost:81" -ForegroundColor Green
