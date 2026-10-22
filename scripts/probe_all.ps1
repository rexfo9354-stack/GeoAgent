# probe_all.ps1 - snapshot current full-stack state
$ErrorActionPreference = 'SilentlyContinue'

Write-Output "=== A) 9 ports TCP ==="
foreach ($p in 1883,3306,6379,8000,9090,8090,8080,81,5173) {
    $t = New-Object Net.Sockets.TcpClient
    try { $t.Connect('127.0.0.1', $p); $s = 'UP' } catch { $s = '--' } finally { $t.Close() }
    Write-Output ("  {0} => {1}" -f $p, $s)
}

Write-Output ""
Write-Output "=== B) containers ==="
docker ps -a --filter "name=ruoyi" --filter "name=mqtt-broker" --format "  {{.Names}} | {{.Status}}"
docker ps -a --filter "name=ruoyi-server" --format "  {{.Names}} | {{.Status}}"

Write-Output ""
Write-Output "=== C) local processes ==="
$procs = 'main','gomanege','mag-proxy','node','java'
Get-Process -EA SilentlyContinue | Where-Object { $_.ProcessName -match 'main|gomanege|mag-proxy' } | ForEach-Object { "  $($_.ProcessName) PID=$($_.Id)" }

Write-Output ""
Write-Output "=== D) docker daemon ==="
docker version --format "  server: {{.Server.Version}}" 2>&1 | Select-Object -First 1