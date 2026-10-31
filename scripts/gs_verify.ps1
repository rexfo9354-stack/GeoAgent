$ErrorActionPreference = 'SilentlyContinue'
$u = 'http://127.0.0.1:8081/geoserver'
$b = "admin:$env:MAG_GEOSERVER_PASSWORD"
$hdr = @{ Authorization = 'Basic ' + [Convert]::ToBase64String([Text.Encoding]::ASCII.GetBytes($b)) }

Write-Output "=== 1) version ==="
try {
    $r = Invoke-WebRequest "$u/rest/about/version.xml" -Headers $hdr -UseBasicParsing -TimeoutSec 6 -ErrorAction Stop
    $m = [regex]::Matches($r.Content, '<name>GeoServer</name>\s*<version>([^<]+)</version>')
    if ($m.Count -gt 0) { Write-Output ("  GeoServer " + $m[0].Groups[1].Value) } else { Write-Output "  version xml parsed fail" }
} catch { Write-Output "  ERR $($_.Exception.Message)" }

Write-Output ""
Write-Output "=== 2) layers ==="
try {
    $r = Invoke-WebRequest "$u/rest/layers.xml" -Headers $hdr -UseBasicParsing -TimeoutSec 6 -ErrorAction Stop
    $m = [regex]::Matches($r.Content, '<layer>\s*<name>([^<]+)</name>')
    if ($m.Count -eq 0) { Write-Output "  (no layers)" }
    foreach ($x in $m) { Write-Output ("  " + $x.Groups[1].Value) }
} catch { Write-Output "  ERR $($_.Exception.Message)" }

Write-Output ""
Write-Output "=== 3) WMS GetCapabilities (public, no auth) ==="
try {
    $r = Invoke-WebRequest "$u/wms?service=WMS&version=1.3.0&request=GetCapabilities" -UseBasicParsing -TimeoutSec 10 -ErrorAction Stop
    $names = [regex]::Matches($r.Content, '<Name>([^<]+)</Name>') | Select-Object -First 12
    Write-Output ("  HTTP " + [int]$r.StatusCode + " len=" + $r.RawContentLength)
    foreach ($n in $names) { Write-Output ("  layer: " + $n.Groups[1].Value) }
} catch { Write-Output "  ERR $($_.Exception.Message)" }

Write-Output ""
Write-Output "=== 4) GetMap smoke (first layer, 64x64 png) ==="
try {
    $r = Invoke-WebRequest "$u/wms?service=WMS&version=1.3.0&request=GetMap&layers=topp%3Astates&width=64&height=64&crs=EPSG%3A4326&bbox=20,0,40,20&format=image/png" -UseBasicParsing -TimeoutSec 10 -ErrorAction Stop
    $ct = $r.Headers['Content-Type']
    Write-Output ("  HTTP " + [int]$r.StatusCode + " type=" + $ct + " bytes=" + $r.RawContentLength)
} catch { Write-Output "  ERR $($_.Exception.Message)" }
