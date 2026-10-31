# stack_health.ps1 - deterministic health assertion for the mag-stack single-track runtime.
# Single source of truth for "is the platform actually healthy". Exit 0 = all green, 1 = any fail.
# Checks: containers -> ports -> HTTP endpoints -> data face (ry-vue integrity).
# Usage: powershell -File scripts/stack_health.ps1
$d = $PSScriptRoot; while (-not (Test-Path (Join-Path $d 'scripts\magenv.ps1'))) { $d = Split-Path $d -Parent }
. (Join-Path $d 'scripts\magenv.ps1'); Import-MagEnv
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
$want = @('ruoyi-mysql','ruoyi-redis','mqtt-broker','mag-postgis','mag-knowledge-db','geoserver','mag-server','mag-front','device-gateway')
foreach ($c in $want) {
    $st = docker inspect -f '{{.State.Status}}' $c 2>$null
    Assert "container:$c" ($st -eq 'running') "status=$st"
}

Write-Output '=== [2/7] ports ==='
foreach ($p in 3306,6379,18831,8081,5433,5434,8000,9090,8083,8088,8089,8092) {
    Assert "port:$p" (ProbePort $p) 'not listening'
}
# 阶段4：HTTPS 可选端口（镜像未重建时仅 warn 记 fail）
Assert 'port:8443' (ProbePort 8443) 'HTTPS not listening (rebuild mag-front)'

Write-Output '=== [3/7] HTTP endpoints ==='
try {
    $h = GetBody 'http://127.0.0.1:8083/actuator/health'
    Assert 'http:8083-health' ([bool]($h -match '"status"\s*:\s*"UP"')) "body=$h"
} catch { Assert 'http:8083-health' $false $_.Exception.Message }
# 阶段1/2：agent-service :8088 与 knowledge-service :8089（/actuator/** 免密钥）
try {
    $a = GetBody 'http://127.0.0.1:8088/actuator/health'
    Assert 'http:8088-agent-health' ([bool]($a -match '"status"\s*:\s*"UP"')) "body=$a"
} catch { Assert 'http:8088-agent-health' $false $_.Exception.Message }
try {
    $k = GetBody 'http://127.0.0.1:8089/actuator/health'
    Assert 'http:8089-knowledge-health' ([bool]($k -match '"status"\s*:\s*"UP"')) "body=$k"
} catch { Assert 'http:8089-knowledge-health' $false $_.Exception.Message }
try {
    $g = GetBody 'http://127.0.0.1:8000/api/gateway/health'
    Assert 'http:8000-gateway' ([bool](($g -match '"ok"\s*:\s*true') -and ($g -match '"mqtt".*"ok"\s*:\s*true'))) "body=$($g.Substring(0,[Math]::Min(80,$g.Length)))"
} catch { Assert 'http:8000-gateway' $false $_.Exception.Message }
try {
    if ($env:MAG_FORCE_HTTPS -eq '1') {
        # 强制 HTTPS 模式：:80 不再出业务面，全部 301 到 https
        $r301 = curl.exe -s -o NUL -w '%{http_code} %{redirect_url}' 'http://127.0.0.1:8092/pp/' 2>$null
        Assert 'http:8092-redirect-https' ([bool]($r301 -match '^301 https://')) "got=$r301"
    } else {
        $f = GetBody 'http://127.0.0.1:8092/'
        $entry = [regex]::Match($f, 'src="(/assets/[^"]+)"').Groups[1].Value
        Assert 'http:8092-front' ([bool](($entry -match '^/assets/') -and (-not $f.Contains('/src/main.ts')))) "entry=$entry"
    }
} catch { Assert 'http:8092-front' $false $_.Exception.Message }
try {
    $geo = GetBody 'http://127.0.0.1:8081/geoserver/web/'
    Assert 'http:8081-geoserver' ([bool]($geo -match '<!DOCTYPE')) 'not 200 xhtml'
} catch { Assert 'http:8081-geoserver' $false $_.Exception.Message }
# 阶段4：model-gateway :8091（/actuator 免密钥；业务口 fail-closed 抽查 + 带密钥可达）
try {
    $m = GetBody 'http://127.0.0.1:8091/actuator/health'
    Assert 'http:8091-model-gateway-health' ([bool]($m -match '"status"\s*:\s*"UP"')) "body=$m"
} catch { Assert 'http:8091-model-gateway-health' $false $_.Exception.Message }
try {
    $noKey = curl.exe -s -o NUL -w '%{http_code}' 'http://127.0.0.1:8091/model/v1/usage' 2>$null
    Assert 'http:8091-fail-closed' ($noKey -eq '401') "got=$noKey"
} catch { Assert 'http:8091-fail-closed' $false $_.Exception.Message }
try {
    $withKey = curl.exe -s -o NUL -w '%{http_code}' -H "X-Mag-Model-Key: $env:MAG_MODEL_KEY" 'http://127.0.0.1:8091/model/v1/providers' 2>$null
    Assert 'http:8091-providers-with-key' ($withKey -eq '200') "got=$withKey"
} catch { Assert 'http:8091-providers-with-key' $false $_.Exception.Message }

Write-Output '=== [3b/7] HTTPS + X-Mag-Trace (phase4) ==='
try {
    $hi = curl.exe -skI 'https://127.0.0.1:8443/' 2>$null | Out-String
    Assert 'https:8443-front' ($hi -match 'HTTP/\S+\s+200') "hdr=$($hi.Substring(0,[Math]::Min(80,$hi.Length)))"
    Assert 'https:x-mag-trace' ($hi -match '(?i)X-Mag-Trace:') 'missing X-Mag-Trace on HTTPS response'
} catch { Assert 'https:8443-front' $false $_.Exception.Message }
try {
    $tr = 'stackhealth' + [guid]::NewGuid().ToString('N').Substring(0, 12)
    $sr = Invoke-WebRequest 'http://127.0.0.1:8083/actuator/health' -Headers @{ 'X-Mag-Trace' = $tr } -UseBasicParsing -TimeoutSec 8
    $echo = $sr.Headers['X-Mag-Trace']; if (-not $echo) { $echo = $sr.Headers['x-mag-trace'] }
    Assert 'trace:server-echo' ($echo -eq $tr) "echo=$echo"
} catch { Assert 'trace:server-echo' $false $_.Exception.Message }

Write-Output '=== [4/7] data face (ry-vue) ==='
$tables = docker exec ruoyi-mysql mysql -uroot "-p$env:MAG_DB_PASSWORD" -D ry-vue -N -e "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='ry-vue'" 2>$null
Assert 'data:ry-vue-tables>=141' ([int]$tables -ge 141) "tables=$tables"
foreach ($tbl in 'sys_user','device','mission') {
    $n = docker exec ruoyi-mysql mysql -uroot "-p$env:MAG_DB_PASSWORD" -D ry-vue -N -e "SELECT COUNT(*) FROM $tbl" 2>$null
    Assert "data:$tbl>0" ([int]$n -gt 0) "rows=$n"
}

Write-Output '=== [5/7] geoserver layers ==='
try {
    $wms = GetBody 'http://127.0.0.1:8081/geoserver/wms?service=WMS&version=1.3.0&request=GetCapabilities' 10
    Assert 'gs:coverage-layer' ([bool]($wms -match 'mag:coverage')) 'missing mag:coverage'
    Assert 'gs:spatial-layer'  ([bool]($wms -match 'mag:spatial'))  'missing mag:spatial'
} catch { Assert 'gs:layers' $false $_.Exception.Message }

Write-Output '=== [6/7] summary ==='
Write-Output ("PASS={0}  FAIL={1}" -f $pass.Count, $fail.Count)
if ($fail.Count -gt 0) {
    $fail | ForEach-Object { Write-Output ("  FAIL  {0}" -f $_) }
    Write-Output 'RESULT: FAIL'
    exit 1
}
Write-Output 'RESULT: ALL GREEN'
exit 0