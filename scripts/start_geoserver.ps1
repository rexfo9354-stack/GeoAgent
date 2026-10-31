$ErrorActionPreference = 'Stop'
if (-not $env:MAG_GEOSERVER_PASSWORD) {
    $envFile = Join-Path $PSScriptRoot '..\script\docker\.env'
    if (Test-Path $envFile) {
        Get-Content $envFile -Encoding UTF8 | ForEach-Object {
            if ($_ -match '^\s*MAG_GEOSERVER_PASSWORD=(.*)$') { $env:MAG_GEOSERVER_PASSWORD = $Matches[1].Trim() }
        }
    }
}
if (-not $env:MAG_GEOSERVER_PASSWORD) { throw 'MAG_GEOSERVER_PASSWORD is not set (see script/docker/.env)' }
$ErrorActionPreference = 'SilentlyContinue'
$ROOT = (Get-Location).Path
$dataWin = Join-Path $ROOT 'geoserver_data'
New-Item -ItemType Directory -Force -Path $dataWin | Out-Null

Write-Output "=== [1/3] ensure image tag ==="
docker image inspect kartoza/geoserver:2.25.0 *> $null
if ($LASTEXITCODE -ne 0) {
    docker tag docker.1ms.run/kartoza/geoserver:2.25.0 kartoza/geoserver:2.25.0 2>&1 | Out-Null
}
Write-Output "  image kartoza/geoserver:2.25.0 present"

Write-Output ""
Write-Output "=== [2/3] container (8081 -> 8080, data_dir on E:) ==="
$st = docker inspect -f "{{.State.Status}}" geoserver 2>$null
if ($st -eq 'running') {
    Write-Output "  geoserver already running"
} elseif ($st) {
    docker start geoserver 2>&1 | ForEach-Object { "  start -> $_" }
} else {
    $cid = docker run -d --name geoserver --restart unless-stopped `
        -p 8081:8080 `
        -e GEOSERVER_ADMIN_USER=admin `
        -e GEOSERVER_ADMIN_PASSWORD=$env:MAG_GEOSERVER_PASSWORD `
        -e TZ=Asia/Shanghai `
        -v "$dataWin`:/opt/geoserver/data_dir" `
        kartoza/geoserver:2.25.0 2>&1
    Write-Output ("  container: " + (($cid | Out-String).Trim()))
}

Write-Output ""
Write-Output "=== [3/3] wait for web + OGC check ==="
$ok = $false
for ($i = 1; $i -le 40; $i++) {
    Start-Sleep 3
    try {
        $r = Invoke-WebRequest 'http://127.0.0.1:8081/geoserver/web/' -UseBasicParsing -TimeoutSec 4 -ErrorAction Stop
        if ([int]$r.StatusCode -eq 200) { $ok = $true; Write-Output ("  web UP @ {0}s" -f ($i * 3)); break }
    } catch {
        $resp = $_.Exception.Response
        if ($resp -and [int]$resp.StatusCode -eq 302) { $ok = $true; Write-Output ("  web UP(302) @ {0}s" -f ($i * 3)); break }
    }
}
if (-not $ok) { Write-Output "  WARN not up in 120s"; docker logs geoserver --tail 15 2>&1 | ForEach-Object { "    $_" } }
try {
    $r = Invoke-WebRequest 'http://127.0.0.1:8081/geoserver/wms?service=WMS&version=1.3.0&request=GetCapabilities' -UseBasicParsing -TimeoutSec 10 -ErrorAction Stop
    Write-Output ("  WMS capabilities HTTP {0} mag:coverage={1}" -f [int]$r.StatusCode, ([string]$r.Content).Contains('mag:coverage'))
} catch { Write-Output "  WMS ERR $($_.Exception.Message)" }
