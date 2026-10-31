$ErrorActionPreference = 'SilentlyContinue'
$ROOT = (Get-Location).Path
$log = Join-Path $ROOT 'logs'

Write-Output '=== [1/3] recreate mqtt-broker (127.0.0.1:18831) ==='
docker rm -f mqtt-broker 2>&1 | Out-Null
$cid = docker run -d --name mqtt-broker --restart unless-stopped `
    -p 127.0.0.1:18831:1883 -p 127.0.0.1:19001:9001 `
    -v mqtt-data:/mosquitto/data -v mqtt-log:/mosquitto/log `
    -v "$ROOT\scripts\mosquitto\mosquitto.conf:/mosquitto/config/mosquitto.conf:ro" `
    eclipse-mosquitto:2 2>&1
Write-Output ("  cid: " + (($cid | Out-String).Trim()))
Start-Sleep 3
docker ps --filter name=mqtt-broker --format "  {{.Names}} | {{.Ports}} | {{.Status}}" | ForEach-Object { $_ }

Write-Output ''
Write-Output '=== [2/3] update gateway config broker -> 18831 ==='
$cfg = Join-Path $ROOT 'device-gateway\manifest\config\config.yaml'
$txt = Get-Content $cfg -Raw -Encoding UTF8
$txt = $txt.Replace('tcp://127.0.0.1:1883', 'tcp://127.0.0.1:18831')
Set-Content -Path $cfg -Value $txt -Encoding UTF8 -NoNewline
Select-String -Path $cfg -Pattern 'broker' | ForEach-Object { "  " + $_.Line.Trim() }

Write-Output ''
Write-Output '=== [3/3] restart device-gateway ==='
Get-Process -Name 'main' -EA SilentlyContinue | Stop-Process -Force -EA SilentlyContinue
Start-Sleep 2
$exe = Join-Path $ROOT 'device-gateway\main.exe'
$p = Start-Process -FilePath $exe -WorkingDirectory (Join-Path $ROOT 'device-gateway') `
    -WindowStyle Hidden -RedirectStandardOutput "$log\gateway.now.out.log" -RedirectStandardError "$log\gateway.now.err.log" -PassThru
Write-Output ("  gateway PID=" + $p.Id)
Start-Sleep 8
Write-Output '  --- gateway out log tail ---'
Get-Content "$log\gateway.now.out.log" -Tail 8 | ForEach-Object { "  $_" }