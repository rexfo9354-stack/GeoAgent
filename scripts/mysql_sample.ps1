$ErrorActionPreference = 'SilentlyContinue'
Write-Output "=== mag_coverage_cell sample + extent ==="
docker exec ruoyi-mysql mysql -uroot -pMagDB@2026 -e 'SELECT id,mag_map_id,cell_x,cell_y,lon_min,lon_max,lat_min,lat_max,covered,sigma_nT FROM mag_coverage_cell ORDER BY id LIMIT 5' 'ry-vue' 2>$null | ForEach-Object { "  $_" }
docker exec ruoyi-mysql mysql -uroot -pMagDB@2026 -e 'SELECT MIN(lon_min) lo,MAX(lon_max) hi,MIN(lat_min) la,MAX(lat_max) ha,SUM(covered) cov,COUNT(*) n FROM mag_coverage_cell' 'ry-vue' 2>$null | ForEach-Object { "  $_" }

Write-Output ""
Write-Output "=== imu_gnss sample + extent ==="
docker exec ruoyi-mysql mysql -uroot -pMagDB@2026 -e 'SELECT id,device_id,ts,gnss_lat,gnss_lon,gnss_alt,heading FROM imu_gnss WHERE gnss_lat IS NOT NULL ORDER BY id LIMIT 5' 'ry-vue' 2>$null | ForEach-Object { "  $_" }
docker exec ruoyi-mysql mysql -uroot -pMagDB@2026 -e 'SELECT MIN(gnss_lat) la,MAX(gnss_lat) ha,MIN(gnss_lon) lo,MAX(gnss_lon) hi,COUNT(gnss_lat) n FROM imu_gnss' 'ry-vue' 2>$null | ForEach-Object { "  $_" }

Write-Output ""
Write-Output "=== mag_map_product ==="
docker exec ruoyi-mysql mysql -uroot -pMagDB@2026 -e 'SELECT id,map_code,name,version,status,coverage_ratio,resolution_m FROM mag_map_product' 'ry-vue' 2>$null | ForEach-Object { "  $_" }
