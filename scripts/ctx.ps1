$ErrorActionPreference = 'SilentlyContinue'
# 1) check if any jar contains geoserver
$root = (Get-Location).Path
"=== 1) jar scan for geoserver ==="
Get-ChildItem -Path $root -Recurse -Include *.jar -EA SilentlyContinue | Where-Object { $_.FullName -notmatch 'cache|\.m2' } | Select-Object -First 10 | ForEach-Object { "  " + ($_.FullName -replace [regex]::Escape($root+'\'), '') + " [" + [math]::Round($_.Length/1MB,1) + "MB]" }
"=== 2) mag-proxy routes ==="
Get-Content "$root\RuoYi-Vue-Plus\script\docker\mag-proxy\main.go" | Select-Object -First 50 | Out-String
"=== 3) gateway platform urls ==="
(Get-Content "$root\device-gateway\manifest\config\config.yaml") | ForEach-Object { if ($_ -match 'ingest|geoserver|wms|wfs') { "  " + $_ } } | Select-Object -First 15
"=== 4) docker images (geoserver) ==="
docker images --format "table {{.Repository}}:{{.Tag}}\t{{.Size}}" 2>&1 | Where-Object { $_ -match 'geoserver' } | Select-Object -First 5