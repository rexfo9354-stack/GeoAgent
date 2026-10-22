# stack_health.ps1 - deterministic health assertion for the mag-stack single-track runtime.
# Single source of truth for "is the platform actually healthy". Exit 0 = all green, 1 = any fail.
# Checks: containers -> ports -> HTTP endpoints -> data face (ry-vue integrity).
# Usage: powershell -File scripts/stack_health.ps1
$ErrorActionPreference = 'SilentlyContinue'
$fail = @()
$pass = @()

function Assert($name, [bool]$cond, $detail) {
    if ($cond) { $script:pass += $name } else { $script:fail += ("{0} :: {1}" -f $name, $detail) }
}

function ProbePort($port) {
    $t = New-Object Net.Sockets.TcpClient
    try { $t.Connect('127.0.0.1', $port); $t.Close(); return $true } catch { $t.Close(); return $false }
}

# PS5.1 Invoke-WebRequest sometimes returns .Content as byte[] (e.g. actuator+json) -> normalize to string.
function GetBody($url, $timeoutSec = 8) {
    $r = Invoke-WebRequest $url -UseBasicParsing -TimeoutSec $timeoutSec
    if ($r.Content -is [byte[]]) { return [System.Text.Encoding]::UTF8.GetString($r.Content) }
    return [string]$r.Content
}

Write-Output '=== [1/6] containers ==='
$want = @('ruoyi-mysql','ruoyi-redis','mqtt-broker','mag-postgis','geoserver','mag-server','mag-front','device-gateway')
foreach ($c in $want) {
    $st = docker inspect -f '{{.State.Status}}' $c 2>$null
    Assert "container:$c" ($st -eq 'running') "status=$st"
}

Write-Output '=== [2/6] ports ==='
foreach ($p in 3306,6379,18831,8081,5433,8000,9090,8083,8092) {
    Assert "port:$p" (ProbePort $p) 'not listening'
}

Write-Output '=== [3/6] HTTP endpoints ==='
try {
    $h = GetBody 'http://127.0.0.1:8083/actuator/health'
    Assert 'http:8083-health' ([bool]($h -match '"status"\s*:\s*"UP"')) "body=$h"
} catch { Assert 'http:8083-health' $false $_.Exception.Message }
try {
    $g = GetBody 'http://127.0.0.1:8000/api/gateway/health'
    Assert 'http:8000-gateway' ([bool](($g -match '"ok"\s*:\s*true') -and ($g -match '"mqtt".*"ok"\s*:\s*true'))) "body=$($g.Substring(0,[Math]::Min(80,$g.Length)))"
} catch { Assert 'http:8000-gateway' $false $_.Exception.Message }
try {
    $f = GetBody 'http://127.0.0.1:8092/'
    $entry = [regex]::Match($f, 'src="(/assets/[^"]+)"').Groups[1].Value
    Assert 'http:8092-front' ([bool](($entry -match '^/assets/') -and (-not $f.Contains('/src/main.ts')))) "entry=$entry"
} catch { Assert 'http:8092-front' $false $_.Exception.Message }
try {
    $geo = GetBody 'http://127.0.0.1:8081/geoserver/web/'
    Assert 'http:8081-geoserver' ([bool]($geo -match '<!DOCTYPE')) 'not 200 xhtml'
} catch { Assert 'http:8081-geoserver' $false $_.Exception.Message }

Write-Output '=== [4/6] data face (ry-vue) ==='
$tables = docker exec ruoyi-mysql mysql -uroot -pMagDB@2026 -D ry-vue -N -e "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='ry-vue'" 2>$null
Assert 'data:ry-vue-tables>=141' ([int]$tables -ge 141) "tables=$tables"
foreach ($tbl in 'sys_user','device','mission') {
    $n = docker exec ruoyi-mysql mysql -uroot -pMagDB@2026 -D ry-vue -N -e "SELECT COUNT(*) FROM $tbl" 2>$null
    Assert "data:$tbl>0" ([int]$n -gt 0) "rows=$n"
}

Write-Output '=== [5/6] geoserver layers ==='
try {
    $wms = GetBody 'http://127.0.0.1:8081/geoserver/wms?service=WMS&version=1.3.0&request=GetCapabilities' 10
    Assert 'gs:coverage-layer' ([bool]($wms -match 'mag:coverage')) 'missing mag:coverage'
    Assert 'gs:spatial-layer'  ([bool]($wms -match 'mag:spatial'))  'missing mag:spatial'
} catch { Assert 'gs:layers' $false $_.Exception.Message }

Write-Output '=== [6/6] summary ==='
Write-Output ("PASS={0}  FAIL={1}" -f $pass.Count, $fail.Count)
if ($fail.Count -gt 0) {
    $fail | ForEach-Object { Write-Output ("  FAIL  {0}" -f $_) }
    Write-Output 'RESULT: FAIL'
    exit 1
}
Write-Output 'RESULT: ALL GREEN'
exit 0