$ErrorActionPreference = 'Stop'
$ROOT = (Get-Location).Path
$dataDir = Join-Path $ROOT 'geoserver_data'
$oldPass = 'geoserver123'
$newPass = $env:MAG_GEOSERVER_PASSWORD
if (-not $newPass) { throw 'MAG_GEOSERVER_PASSWORD is not set' }

Write-Output '=== [1/3] recreate geoserver on 127.0.0.1:8081 ==='
docker rm -f geoserver | Out-Null
docker run -d --name geoserver --restart unless-stopped `
  -p 127.0.0.1:8081:8080 `
  -e GEOSERVER_ADMIN_USER=admin -e GEOSERVER_ADMIN_PASSWORD=$newPass -e TZ=Asia/Shanghai `
  -v "${dataDir}:/opt/geoserver/data_dir" `
  docker.1ms.run/kartoza/geoserver:2.25.0 | Out-Null
$ok = $false
for ($i = 1; $i -le 30; $i++) {
    Start-Sleep 4
    try { $r = Invoke-WebRequest 'http://127.0.0.1:8081/geoserver/web/' -UseBasicParsing -TimeoutSec 3 -EA Stop; if ($r.StatusCode -eq 200) { $ok = $true; Write-Output ("  geoserver web ready @ {0}s" -f ($i * 4)); break } } catch { }
}
if (-not $ok) { throw 'geoserver not ready in 120s' }

Write-Output '=== [2/3] change admin password via REST self/password ==='
$basic = 'Basic ' + [Convert]::ToBase64String([Text.Encoding]::ASCII.GetBytes("admin:$oldPass"))
$xml = "<user><oldPassword>$oldPass</oldPassword><newPassword>$newPass</newPassword></user>"
try {
    $r = Invoke-WebRequest 'http://127.0.0.1:8081/geoserver/rest/security/self/password' -Method Put `
        -Headers @{ Authorization = $basic } -ContentType 'text/xml' -Body $xml -UseBasicParsing -TimeoutSec 15 -EA Stop
    Write-Output ("  REST PUT self/password => HTTP {0}" -f [int]$r.StatusCode)
} catch {
    Write-Output ("  REST PUT => " + $_.Exception.Message.Split([char]10)[0])
}

Write-Output '=== [3/3] verify: new creds 200, old creds 401 ==='
Start-Sleep 3
$newBasic = 'Basic ' + [Convert]::ToBase64String([Text.Encoding]::ASCII.GetBytes("admin:$newPass"))
try {
    $r = Invoke-WebRequest 'http://127.0.0.1:8081/geoserver/rest/about/version' -Headers @{ Authorization = $newBasic } -UseBasicParsing -TimeoutSec 15 -EA Stop
    Write-Output ("  new creds GET about/version => HTTP {0}" -f [int]$r.StatusCode)
} catch { Write-Output ("  new creds FAIL " + $_.Exception.Message.Split([char]10)[0]) }
try {
    $r = Invoke-WebRequest 'http://127.0.0.1:8081/geoserver/rest/about/version' -Headers @{ Authorization = $basic } -UseBasicParsing -TimeoutSec 15 -EA Stop
    Write-Output ("  old creds GET about/version => HTTP {0} (expected 401)" -f [int]$r.StatusCode)
} catch {
    $resp = $_.Exception.Response
    if ($resp) { Write-Output ("  old creds GET about/version => HTTP {0} (expected 401)" -f [int]$resp.StatusCode) } else { Write-Output ("  old creds FAIL " + $_.Exception.Message.Split([char]10)[0]) }
}
docker ps --filter name=geoserver --format '  {{.Names}} | {{.Ports}} | {{.Status}}'