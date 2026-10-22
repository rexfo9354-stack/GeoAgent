$ErrorActionPreference = 'SilentlyContinue'
Write-Output '--- ry-vue data counts (MySQL 127.0.0.1, root / MagDB@2026) ---'
docker exec ruoyi-mysql mysql -uroot -pMagDB@2026 -N -e 'SELECT COUNT(*) FROM ry-vue.sys_user'
Write-Output "  exit=$LASTEXITCODE"
Write-Output '--- key containers port bindings ---'
docker ps --format '{{.Names}} | {{.Ports}} | {{.Status}}' | Select-String 'ruoyi-mysql|ruoyi-redis|mqtt-broker|mag-postgis|geoserver|mag-server|mag-front|device-gateway'