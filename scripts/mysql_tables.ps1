$ErrorActionPreference = 'SilentlyContinue'
Write-Output "=== tables in ry-vue ==="
docker exec ruoyi-mysql mysql -uroot -pMagDB@2026 -N -e 'SHOW TABLES' 'ry-vue' 2>$null | ForEach-Object { "  $_" }
