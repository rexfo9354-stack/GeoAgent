# quick_probe.ps1 - map current architecture against GeoServer feasibility
$ErrorActionPreference = 'SilentlyContinue'

Write-Output "=== 1) ports in use (conflict check 8080/8081/8082/8090/8084/8888/9000/9001) ==="
foreach ($p in 8080,8081,8082,8090,8084,8888,9000,9001) {
    $t = New-Object Net.Sockets.TcpClient
    try { $t.Connect('127.0.0.1',$p); $ok='INUSE' } catch { $ok='FREE' } finally { $t.Close() }
    Write-Output ("  {0} => {1}" -f $p, $ok)
}

Write-Output ""
Write-Output "=== 2) containers ==="
docker ps -a --format "  {{.Names}} | {{.Status}}"

Write-Output ""
Write-Output "=== 3) resources ==="
Get-CimInstance Win32_ComputerSystem | ForEach-Object { "  RAM: {0:N1}GB" -f ($_.TotalPhysicalMemory/1GB) }
$os = Get-CimInstance Win32_OperatingSystem
"  FreeMem: {0:N1}GB" -f ($os.FreePhysicalMemory/1MB)
Get-PSDrive C,D,E | ForEach-Object { "  {0}: free {1:N1}GB" -f $_.Name, ($_.Free/1GB) }

Write-Output ""
Write-Output "=== 4) gateway config (map serving) ==="
Get-Content 'E:\项目\地磁\device-gateway\manifest\config\config.yaml' -EA SilentlyContinue | Select-Object -First 80 | Out-String

Write-Output ""
Write-Output "=== 5) Java health ==="
$cred = [Convert]::ToBase64String([Text.Encoding]::ASCII.GetBytes('ruoyi:123456'))
try { $r=Invoke-WebRequest 'http://127.0.0.1:8080/actuator/health' -Headers @{Authorization="Basic $cred"} -UseBasicParsing -TimeoutSec 4 -ErrorAction Stop; $r.Content } catch { $resp=$_.Exception.Response; if($resp){ "HTTP $([int]$resp.StatusCode)"} else {"ERR"} }