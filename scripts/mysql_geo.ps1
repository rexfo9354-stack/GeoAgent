$ErrorActionPreference = 'SilentlyContinue'
foreach ($t in 'mag_coverage_cell','imu_gnss','mag_map_product','device','mission_device') {
    Write-Output "=== $t ==="
    docker exec ruoyi-mysql mysql -uroot -pMagDB@2026 -N -e "SHOW COLUMNS FROM $t" 'ry-vue' 2>$null | ForEach-Object { "  $_" }
    $cnt = docker exec ruoyi-mysql mysql -uroot -pMagDB@2026 -N -e "SELECT COUNT(*) FROM $t" 'ry-vue' 2>$null
    Write-Output "  rows: $cnt"
    Write-Output ""
}
