$ErrorActionPreference = 'SilentlyContinue'
$ROOT = (Get-Location).Path
$src = Join-Path $ROOT 'scripts\gsdata'

Write-Output "=== [1/4] copy csv into container ==="
docker cp (Join-Path $src 'mag_coverage.csv') 'geoserver:/tmp/mag_coverage.csv' 2>&1 | ForEach-Object { "  $_" }
docker cp (Join-Path $src 'mag_track.csv') 'geoserver:/tmp/mag_track.csv' 2>&1 | ForEach-Object { "  $_" }

Write-Output ""
Write-Output "=== [2/4] prepare target dir ==="
docker exec geoserver sh -c "mkdir -p /opt/geoserver/data_dir/data/mag; ls -la /tmp/mag_*.csv" 2>&1 | ForEach-Object { "  $_" }

Write-Output ""
Write-Output "=== [3/4] ogr2ogr CSV -> Shapefile (WKT geom, EPSG:4326) ==="
Write-Output "--- coverage ---"
docker exec geoserver ogr2ogr -f "ESRI Shapefile" /opt/geoserver/data_dir/data/mag/coverage.shp /tmp/mag_coverage.csv -oo GEOM_POSSIBLE_NAMES=wkt -a_srs EPSG:4326 -nln coverage 2>&1 | ForEach-Object { "  $_" }
Write-Output "--- track ---"
docker exec geoserver ogr2ogr -f "ESRI Shapefile" /opt/geoserver/data_dir/data/mag/track.shp /tmp/mag_track.csv -oo GEOM_POSSIBLE_NAMES=wkt -a_srs EPSG:4326 -nln track 2>&1 | ForEach-Object { "  $_" }

Write-Output ""
Write-Output "=== [4/4] verify shapefiles ==="
docker exec geoserver sh -c "ls -la /opt/geoserver/data_dir/data/mag/" 2>&1 | ForEach-Object { "  $_" }
Write-Output "--- ogrinfo coverage ---"
docker exec geoserver ogrinfo -so -al /opt/geoserver/data_dir/data/mag/coverage.shp 2>&1 | Select-Object -First 22 | ForEach-Object { "  $_" }
Write-Output "--- ogrinfo track ---"
docker exec geoserver ogrinfo -so -al /opt/geoserver/data_dir/data/mag/track.shp 2>&1 | Select-Object -First 18 | ForEach-Object { "  $_" }
