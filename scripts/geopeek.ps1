$ErrorActionPreference = 'SilentlyContinue'
try {
    $r = Invoke-WebRequest 'http://127.0.0.1:8080/geoserver/' -UseBasicParsing -TimeoutSec 5 -ErrorAction Stop
    Write-Output ([int]$r.StatusCode)
    if ($r.Content.Length -gt 0) { Write-Output $r.Content.Substring(0,160) }
} catch {
    $e = $_.Exception.Response
    if ($e) { Write-Output ([int]$e.StatusCode) } else { Write-Output 'ERR' }
}