$ErrorActionPreference = 'SilentlyContinue'

Write-Output "=== 1) served map-ol.js points at local GeoServer ==="
try {
    $r = Invoke-WebRequest 'http://127.0.0.1:81/pp/map-ol.js' -UseBasicParsing -TimeoutSec 10 -ErrorAction Stop
    $c = [string]$r.Content
    Write-Output ("  :81/pp/map-ol.js HTTP {0} bytes={1}" -f [int]$r.StatusCode, $r.RawContentLength)
    Write-Output ("  has '/geoserver/wms'        : " + $c.Contains("/geoserver/wms"))
    Write-Output ("  has '/geoserver/gwc'        : " + $c.Contains("/geoserver/gwc/service/wmts"))
    Write-Output ("  has 'mag:coverage'          : " + $c.Contains("mag:coverage"))
    Write-Output ("  no ahocevar demo            : " + (-not $c.Contains("ahocevar.com")))
} catch { Write-Output "  ERR $($_.Exception.Message)" }

Write-Output ""
Write-Output "=== 2) host data-dir persistence (E:\...\geoserver_data) ==="
$ws = Join-Path (Get-Location).Path 'geoserver_data\workspaces\mag'
if (Test-Path $ws) {
    Get-ChildItem $ws -Recurse -File | Select-Object -First 20 | ForEach-Object { "  " + $_.FullName.Replace((Get-Location).Path, '<root>') }
} else { Write-Output "  MISSING $ws" }

Write-Output ""
Write-Output "=== 3) :8092 identity (mag-web) ==="
try {
    $r = Invoke-WebRequest 'http://127.0.0.1:8092/' -UseBasicParsing -TimeoutSec 8 -ErrorAction Stop
    $entry = [regex]::Match([string]$r.Content, 'src="(/assets/[^"]+\.js)"').Groups[1].Value
    Write-Output ("  :8092 HTTP {0} entry={1}" -f [int]$r.StatusCode, $entry)
} catch { Write-Output "  ERR $($_.Exception.Message)" }
