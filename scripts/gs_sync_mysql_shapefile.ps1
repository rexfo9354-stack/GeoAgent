# MySQL ry-vue -> GeoServer Shapefile（PostGIS 镜像不可拉取时的等价接入路径）
$ErrorActionPreference = 'Stop'
$ROOT = (Get-Location).Path
Set-Location $ROOT

Write-Output "=== MySQL export ==="
powershell -NoProfile -ExecutionPolicy Bypass -File (Join-Path $ROOT 'scripts\gs_export.ps1')
powershell -NoProfile -ExecutionPolicy Bypass -File (Join-Path $ROOT 'scripts\gs_export_spatial.ps1')

Write-Output ""
Write-Output "=== ogr2ogr -> geoserver data_dir ==="
docker cp (Join-Path $ROOT 'scripts\gsdata\mag_coverage.csv') geoserver:/tmp/mag_coverage.csv
docker cp (Join-Path $ROOT 'scripts\gsdata\mag_track.csv') geoserver:/tmp/mag_track.csv
docker cp (Join-Path $ROOT 'scripts\gsdata\mag_spatial_poly.csv') geoserver:/tmp/mag_spatial_poly.csv
docker cp (Join-Path $ROOT 'scripts\gsdata\mag_spatial_line.csv') geoserver:/tmp/mag_spatial_line.csv
docker cp (Join-Path $ROOT 'scripts\gsdata\mag_spatial_pt.csv') geoserver:/tmp/mag_spatial_pt.csv
docker exec geoserver sh -c "mkdir -p /opt/geoserver/data_dir/data/mag"
docker exec geoserver ogr2ogr -f "ESRI Shapefile" /opt/geoserver/data_dir/data/mag/coverage.shp /tmp/mag_coverage.csv -oo GEOM_POSSIBLE_NAMES=wkt -a_srs EPSG:4326 -nln coverage -overwrite
docker exec geoserver ogr2ogr -f "ESRI Shapefile" /opt/geoserver/data_dir/data/mag/track.shp /tmp/mag_track.csv -oo GEOM_POSSIBLE_NAMES=wkt -a_srs EPSG:4326 -nln track -overwrite
docker exec geoserver ogr2ogr -f "ESRI Shapefile" /opt/geoserver/data_dir/data/mag/spatial_poly.shp /tmp/mag_spatial_poly.csv -oo GEOM_POSSIBLE_NAMES=wkt -a_srs EPSG:4326 -nln spatial_poly -overwrite
docker exec geoserver ogr2ogr -f "ESRI Shapefile" /opt/geoserver/data_dir/data/mag/spatial_line.shp /tmp/mag_spatial_line.csv -oo GEOM_POSSIBLE_NAMES=wkt -a_srs EPSG:4326 -nln spatial_line -overwrite
docker exec geoserver ogr2ogr -f "ESRI Shapefile" /opt/geoserver/data_dir/data/mag/spatial_pt.shp /tmp/mag_spatial_pt.csv -oo GEOM_POSSIBLE_NAMES=wkt -a_srs EPSG:4326 -nln spatial_pt -overwrite

Write-Output ""
Write-Output "=== publish spatial layer (REST) ==="
python (Join-Path $ROOT 'scripts\gs_publish_spatial_shp.py')

Write-Output ""
Write-Output "=== reload GeoServer ==="
python -c "import base64,os,urllib.request; p=os.environ['MAG_GEOSERVER_PASSWORD']; h={'Authorization':'Basic '+base64.b64encode(('admin:'+p).encode()).decode()}; urllib.request.urlopen(urllib.request.Request('http://127.0.0.1:8081/geoserver/rest/reload',data=b'',method='POST',headers=h))"
