$ErrorActionPreference = 'SilentlyContinue'
$ROOT = (Get-Location).Path
$dataWin = Join-Path $ROOT 'geoserver_data'
New-Item -ItemType Directory -Force -Path $dataWin | Out-Null

Write-Output "=== [1/4] copy current data_dir out of container ==="
docker cp "geoserver:/opt/geoserver/data_dir/." "$dataWin" 2>&1 | ForEach-Object { "  $_" }
Write-Output ("  host entries: " + @(Get-ChildItem $dataWin -Force).Count)
Get-ChildItem $dataWin -Force | Select-Object -First 20 | ForEach-Object { "    " + $_.Name }

Write-Output ""
Write-Output "=== [2/4] recreate container with correct data-dir mount ==="
docker rm -f geoserver 2>&1 | Out-Null
$cid = docker run -d --name geoserver --restart unless-stopped `
    -p 8081:8080 `
    -e GEOSERVER_ADMIN_USER=admin `
        -e GEOSERVER_ADMIN_PASSWORD=$env:MAG_GEOSERVER_PASSWORD `
    -e TZ=Asia/Shanghai `
    -v "$dataWin`:/opt/geoserver/data_dir" `
    kartoza/geoserver:2.25.0 2>&1
Write-Output ("  new cid: " + (($cid | Out-String).Trim()))

Write-Output ""
Write-Output "=== [3/4] wait for web ==="
$ok = $false
for ($i = 1; $i -le 40; $i++) {
    Start-Sleep 3
    try {
        $r = Invoke-WebRequest 'http://127.0.0.1:8081/geoserver/web/' -UseBasicParsing -TimeoutSec 4 -ErrorAction Stop
        if ([int]$r.StatusCode -eq 200) { $ok = $true; Write-Output ("  up @ {0}s" -f ($i*3)); break }
    } catch {
        $resp = $_.Exception.Response
        if ($resp -and [int]$resp.StatusCode -eq 302) { $ok = $true; Write-Output ("  up(302) @ {0}s" -f ($i*3)); break }
    }
}
if (-not $ok) { Write-Output "  WARN not up in 120s" ; docker logs geoserver --tail 15 2>&1 | ForEach-Object { "    $_" } }

Write-Output ""
Write-Output "=== [4/4] auth + layers check ==="
$hdr = @{ Authorization = 'Basic ' + [Convert]::ToBase64String([Text.Encoding]::ASCII.GetBytes("admin:$env:MAG_GEOSERVER_PASSWORD")) }
try {
    $r = Invoke-WebRequest 'http://127.0.0.1:8081/geoserver/rest/about/version.xml' -Headers $hdr -UseBasicParsing -TimeoutSec 6 -ErrorAction Stop
    Write-Output ("  REST auth: HTTP " + [int]$r.StatusCode)
} catch { Write-Output ("  REST auth ERR: " + $_.Exception.Message) }
