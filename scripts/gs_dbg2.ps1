$ErrorActionPreference = 'SilentlyContinue'
Write-Output "=== A) raw mysql query (with stderr) ==="
docker exec ruoyi-mysql mysql -N -B -e "SELECT COUNT(*) FROM mag_coverage_cell" 'ry-vue' 2>&1 | ForEach-Object { "  $_" }
Write-Output "--- with CONCAT ---"
docker exec ruoyi-mysql mysql -N -B -e "SELECT CONCAT('POLYGON((', lon_min, ' ', lat_min, ', ', lon_max, ' ', lat_min, ', ', lon_max, ' ', lat_max, ', ', lon_min, ' ', lat_max, ', ', lon_min, ' ', lat_min, '))') FROM mag_coverage_cell LIMIT 2" 'ry-vue' 2>&1 | ForEach-Object { "  $_" }

Write-Output ""
Write-Output "=== B) geoserver entrypoint/start scripts ==="
docker exec geoserver sh -c "ls /opt/geoserver/; echo ---; head -60 /opt/geoserver/entrypoint.sh 2>/dev/null || head -60 /opt/geoserver/start.sh 2>/dev/null" 2>&1 | Select-Object -First 80

Write-Output ""
Write-Output "=== C) mounts ==="
docker inspect geoserver --format "{{json .Mounts}}" 2>&1
