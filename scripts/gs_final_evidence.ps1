$ErrorActionPreference = 'SilentlyContinue'
$ROOT = (Get-Location).Path

function Get-PNG($url, $label) {
    try {
        $wc = New-Object System.Net.WebClient
        $bytes = $wc.DownloadData($url)
        $ct = $wc.ResponseHeaders['Content-Type']
        $magic = ($bytes.Length -ge 8) -and $bytes[0] -eq 137 -and $bytes[1] -eq 80 -and $bytes[2] -eq 78 -and $bytes[3] -eq 71
        Write-Output ("  {0}: type={1} bytes={2} png={3}" -f $label, $ct, $bytes.Length, $magic)
        $wc.Dispose()
    } catch {
        Write-Output ("  {0}: FAIL {1}" -f $label, $_.Exception.Message)
    }
}

Write-Output "=== 1) geoserver container ==="
docker ps --filter "name=^geoserver$" --format "  {{.Names}} | {{.Image}} | {{.Status}} | {{.Ports}}" | ForEach-Object { $_ }

Write-Output ""
Write-Output "=== 2) persisted data dir on E: ==="
$d = Join-Path $ROOT 'geoserver_data'
Write-Output ("  host dir exists: {0}" -f (Test-Path $d))
if (Test-Path $d) {
    $size = (Get-ChildItem $d -Recurse -File | Measure-Object Length -Sum).Sum / 1MB
    Write-Output ("  size: {0:N1} MB, shapefiles: {1}" -f $size, @(Get-ChildItem (Join-Path $d 'data\mag') -Filter *.shp -EA SilentlyContinue).Count)
}

Write-Output ""
Write-Output "=== 3) REST layers (admin auth) ==="
$hdr = @{ Authorization = 'Basic ' + [Convert]::ToBase64String([Text.Encoding]::ASCII.GetBytes("admin:$env:MAG_GEOSERVER_PASSWORD")) }
try {
    $r = Invoke-WebRequest 'http://127.0.0.1:8081/geoserver/rest/layers.xml' -Headers $hdr -UseBasicParsing -TimeoutSec 10 -ErrorAction Stop
    $names = [regex]::Matches([string]$r.Content, '<name>([^<]+)</name>') | ForEach-Object { $_.Groups[1].Value }
    Write-Output ("  HTTP {0} layers: {1}" -f [int]$r.StatusCode, ($names -join ', '))
} catch { Write-Output ("  FAIL {0}" -f $_.Exception.Message) }

Write-Output ""
Write-Output "=== 4) WMS GetMap PNG (direct :8081) ==="
Get-PNG 'http://127.0.0.1:8081/geoserver/wms?service=WMS&version=1.3.0&request=GetMap&layers=mag:coverage,mag:track&crs=EPSG:3857&bbox=13510000,3650000,13580000,3695000&width=512&height=256&format=image/png&transparent=true' '  :8081 WMS both-layers'

Write-Output ""
Write-Output "=== 5) full chain via :81 (mag-proxy -> vite proxy -> geoserver) ==="
Get-PNG 'http://127.0.0.1:81/geoserver/wms?service=WMS&version=1.3.0&request=GetMap&layers=mag:coverage&crs=EPSG:3857&bbox=13510000,3650000,13580000,3695000&width=256&height=128&format=image/png' '  :81  WMS coverage'
Get-PNG 'http://127.0.0.1:81/geoserver/gwc/service/wmts?layer=mag:coverage&style=&tilematrixset=EPSG:900913&Service=WMTS&Request=GetTile&Version=1.0.0&Format=image/png&TileMatrix=EPSG:900913:12&TileCol=3430&TileRow=1673' '  :81  WMTS tile z12'

Write-Output ""
Write-Output "=== 6) served frontend asset ==="
try {
    $r = Invoke-WebRequest 'http://127.0.0.1:81/pp/map-ol.js' -UseBasicParsing -TimeoutSec 10 -ErrorAction Stop
    $c = [string]$r.Content
    Write-Output ("  map-ol.js: /geoserver/wms={0} mag:coverage={1} ahocevar={2}" -f $c.Contains('/geoserver/wms'), $c.Contains('mag:coverage'), $c.Contains('ahocevar.com'))
    $r2 = Invoke-WebRequest 'http://127.0.0.1:81/pp/index.html' -UseBasicParsing -TimeoutSec 10 -ErrorAction Stop
    Write-Output ("  index.html: WMS checkbox checked={0}" -f ([string]$r2.Content).Contains('id="gisWmsToggle" checked'))
} catch { Write-Output ("  FAIL {0}" -f $_.Exception.Message) }