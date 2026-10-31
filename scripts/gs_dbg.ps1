$ErrorActionPreference = 'SilentlyContinue'
Write-Output "=== 1) geoserver logs (tail 30) ==="
docker logs geoserver --tail 30 2>&1 | ForEach-Object { "  $_" }

Write-Output ""
Write-Output "=== 2) data dir on host ==="
$dd = Join-Path (Get-Location).Path 'geoserver_data'
if (Test-Path $dd) {
    $items = Get-ChildItem $dd -EA SilentlyContinue
    Write-Output ("  entries: " + @($items).Count)
    foreach ($i in $items | Select-Object -First 15) { "  " + $i.Name }
} else { Write-Output "  MISSING $dd" }

Write-Output ""
Write-Output "=== 3) container env / user ==="
docker inspect geoserver --format "{{range .Config.Env}}{{println .}}{{end}}" 2>$null | Select-Object -First 20 | ForEach-Object { "  $_" }

Write-Output ""
Write-Output "=== 4) probe REST status codes ==="
foreach ($u in 'http://127.0.0.1:8081/geoserver/rest/about/version.xml','http://127.0.0.1:8081/geoserver/rest/workspaces.xml') {
    try {
        $r = Invoke-WebRequest $u -Headers @{Authorization='Basic ' + [Convert]::ToBase64String([Text.Encoding]::ASCII.GetBytes("admin:$env:MAG_GEOSERVER_PASSWORD"))} -UseBasicParsing -TimeoutSec 6 -ErrorAction Stop
        "  $u => HTTP " + [int]$r.StatusCode + " type=" + $r.Headers['Content-Type']
    } catch {
        $resp = $_.Exception.Response
        if ($resp) {
            "  $u => HTTP " + [int]$resp.StatusCode
            if ([int]$resp.StatusCode -eq 401) { "    WWW-Authenticate: " + $resp.Headers['WWW-Authenticate'] }
        } else { "  $u => ERR $($_.Exception.Message)" }
    }
}
