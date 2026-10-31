# final_verify2.ps1
$d = $PSScriptRoot; while (-not (Test-Path (Join-Path $d 'scripts\magenv.ps1'))) { $d = Split-Path $d -Parent }
. (Join-Path $d 'scripts\magenv.ps1'); Import-MagEnv
$ErrorActionPreference = 'SilentlyContinue'

Write-Output "=== A) 9 ports TCP probe ==="
foreach ($p in 18831,3306,6379,8000,9090,8090,8083,8092,5199) {
    $t = New-Object Net.Sockets.TcpClient
    try { $t.Connect('127.0.0.1', $p); $s = 'UP' } catch { $s = '--' } finally { $t.Close() }
    Write-Output ("  {0} => {1}" -f $p, $s)
}

Write-Output ""
Write-Output "=== B) HTTP probes ==="
function Probe($name, $url) {
    try {
        $r = Invoke-WebRequest $url -UseBasicParsing -TimeoutSec 6 -ErrorAction Stop
        Write-Output ("  [{0}] {1} => HTTP {2} len={3}" -f $name, $url, [int]$r.StatusCode, $r.RawContentLength)
    } catch {
        $resp = $_.Exception.Response
        if ($resp -ne $null) {
            Write-Output ("  [{0}] {1} => HTTP {2} (alive, may need auth)" -f $name, $url, [int]$resp.StatusCode)
        } else {
            Write-Output ("  [{0}] {1} => ERR {2}" -f $name, $url, $_.Exception.Message)
        }
    }
}
Probe "gateway" "http://127.0.0.1:8000/api/gateway/health"
Probe "goman"   "http://127.0.0.1:8090/"
Probe "mag-svr" "http://127.0.0.1:8083/actuator/health"
Probe "frontend" "http://127.0.0.1:8092/"
Probe "vue"     "http://127.0.0.1:5199/"

Write-Output ""
Write-Output "=== C) container states ==="
docker ps -a --filter "name=mqtt-broker" --filter "name=ruoyi-mysql" --filter "name=ruoyi-redis" --filter "name=mag-postgis" --filter "name=geoserver" --filter "name=mag-server" --filter "name=mag-front" --filter "name=device-gateway" --format "  {{.Names}} | {{.Status}}"

Write-Output ""
Write-Output "=== D) P0-A telemetry rows ==="
$sql = 'SELECT COUNT(*) FROM `ry-vue`.`sys_device_telemetry`;'
docker exec ruoyi-mysql mysql -uroot "-p$env:MAG_DB_PASSWORD" -N -e $sql 2>$null

Write-Output ""
Write-Output "=== E) vue vite log tail (5199 down?) ==="
Get-Content "E:\项目\地磁\logs\vue5199.out.log" -Tail 8
Get-Content "E:\项目\地磁\logs\vue5199.err.log" -Tail 4
