# Apply sync-prototype-menus.sql to Docker MySQL (ruoyi-mysql)
$ErrorActionPreference = "Stop"
$repo = Split-Path -Parent $MyInvocation.MyCommand.Path
$sql = Join-Path $repo "sync-prototype-menus.sql"
docker cp $sql ruoyi-mysql:/tmp/sync-prototype-menus.sql
docker exec ruoyi-mysql mysql --default-character-set=utf8mb4 -uroot -pMagDB@2026 ry-vue -e "source /tmp/sync-prototype-menus.sql"
Write-Host "Menu sync done. Re-login at http://localhost:81" -ForegroundColor Green
