# start_all.ps1 - full stack bootstrap (order: docker engine -> containers -> mag-server -> local services -> static frontend)
$ErrorActionPreference = 'SilentlyContinue'
$ROOT = (Get-Location).Path
$log = Join-Path $ROOT 'logs'
New-Item -ItemType Directory -Force -Path $log | Out-Null

function ProbePort($p) {
    $t = New-Object Net.Sockets.TcpClient
    try { $t.Connect('127.0.0.1', $p); $t.Close(); return $true } catch { $t.Close(); return $false }
}

Write-Output "=== [1/7] Docker Desktop engine ==="
$dd = 'C:\Program Files\Docker\Docker\Docker Desktop.exe'
if (Test-Path $dd) {
    Start-Process $dd
    $ok = $false
    for ($i = 1; $i -le 30; $i++) {
        Start-Sleep 3
        docker version --format "{{.Server.Version}}" 2>$null | Out-Null
        if ($LASTEXITCODE -eq 0) { $ok = $true; Write-Output ("  daemon ready @ {0}s" -f ($i * 3)); break }
    }
    if (-not $ok) { Write-Output "  FAIL: daemon not ready in 90s" }
} else {
    Write-Output "  MISSING Docker Desktop exe"
}

Write-Output ""
Write-Output "=== [2/7] mag-stack (docker compose 单栈: mysql/redis/mqtt/postgis/geoserver/mag-server/mag-front/gateway) ==="
$gsData = Join-Path $ROOT 'geoserver_data'
New-Item -ItemType Directory -Force -Path $gsData | Out-Null
# 清理宿主残余进程（旧 mag-proxy / device-gateway）
Get-Process -Name 'mag-proxy' -EA SilentlyContinue | Stop-Process -Force -EA SilentlyContinue
$stackUp = Join-Path $ROOT 'scripts\stack_up.ps1'
if (-not (Test-Path $stackUp)) { throw "missing $stackUp" }
$dual = ($env:MAG_STACK_DUAL -eq '1')
if ($dual) {
    powershell -NoProfile -ExecutionPolicy Bypass -File $stackUp -Legacy -BuildUi
} else {
    powershell -NoProfile -ExecutionPolicy Bypass -File $stackUp -BuildUi
}
Start-Sleep 6
foreach ($p in 3306,6379,18831,8081,5433,8083,8092,8000) {
    Write-Output ("  probe {0} => {1}" -f $p, $(if (ProbePort $p) { 'UP' } else { '--' }))
}
Write-Output ""
Write-Output "=== [2b/7] MySQL -> PostGIS -> GeoServer sync ==="
$syncScript = Join-Path $ROOT 'scripts\gs_sync_all.ps1'
if ((Test-Path $syncScript) -and (ProbePort 3306) -and (ProbePort 8081)) {
    try {
        powershell -NoProfile -ExecutionPolicy Bypass -File $syncScript 2>&1 | ForEach-Object { "  $_" }
    } catch { Write-Output "  sync WARN: $_" }
} else { Write-Output "  skip sync (deps not ready)" }

Write-Output ""
Write-Output "=== [3/7] mag-server / mag-front — 已由 [2/7] compose 纳管 ==="
$ok = $false
for ($i = 1; $i -le 24; $i++) {
    Start-Sleep 5
    if (ProbePort 8083) { $ok = $true; Write-Output ("  mag-server 8083 UP @ {0}s" -f ($i * 5)); break }
    if ($i % 6 -eq 0) { Write-Output "  ...$($i*5)s starting" }
}
if (-not $ok) { Write-Output "  WARN: 8083 not up in 120s (may be slow cold start)" }

Write-Output ""
Write-Output "=== [4/7] local services (GoManege 运维面板，可选宿主) ==="

# 面板的 Gitea token 来自 script/docker/.env（该文件被 gitignore），
# config.yaml 里保持留空。这里注入到当前进程环境，Start-Process 会继承。
$envFile = Join-Path $ROOT 'script\docker\.env'
if (Test-Path $envFile) {
    Get-Content $envFile -Encoding UTF8 | ForEach-Object {
        if ($_ -match '^\s*MAG_GITEA_TOKEN\s*=\s*(.+?)\s*$') { $env:MAG_GITEA_TOKEN = $Matches[1] }
    }
}
if ($env:MAG_GITEA_TOKEN) {
    Write-Output "  MAG_GITEA_TOKEN loaded from script/docker/.env"
} else {
    Write-Output "  WARN: MAG_GITEA_TOKEN 未设置。面板 /cicd 页将无法拉取 Actions（部署历史仍可用）。"
}

$svcs = @(
    @{ n = 'gomanege';  exe = Join-Path $ROOT 'GoManege\gomanege.exe';    wd = Join-Path $ROOT 'GoManege';       out = "$log\goman.out.log";       err = "$log\goman.err.log" }
)
function Running($name) {
    return (@(Get-Process -Name $name -EA SilentlyContinue).Count -gt 0)
}

foreach ($s in $svcs) {
    $exe = $s['exe']; $wd = $s['wd']; $out = $s['out']; $err = $s['err']; $n = $s['n']
    if (-not (Test-Path $exe)) { Write-Output "  MISSING $n : $exe"; continue }
    $procName = [IO.Path]::GetFileNameWithoutExtension($exe)
    if (Running $procName) { Write-Output "  $n already running, skip"; continue }
    $p = Start-Process -FilePath $exe -WorkingDirectory $wd -WindowStyle Hidden `
        -RedirectStandardOutput $out -RedirectStandardError $err -PassThru
    Write-Output "  $n PID=$($p.Id)"
}
Start-Sleep 8
foreach ($p in 8000,9090,8090) {
    Write-Output ("  probe {0} => {1}" -f $p, $(if (ProbePort $p) { 'UP' } else { '--' }))
}

Write-Output ""
Write-Output "=== [5/7] mag-proxy (:81) — 已废弃，compose profile=legacy 才起 ==="
Write-Output "  (默认单栈入口为 mag-front :8092；见 script/docker/docker-compose.mag-stack.yml)"

Write-Output ""
Write-Output "=== [6/7] mag-front — compose 容器 (:8092) ==="
Write-Output "  (dist 由 stack_up -BuildUi 构建)"

Write-Output ""
Write-Output "=== [7/7] VERIFY :8092 identity (must be built /assets entry, no main.ts) ==="
try {
    $r = Invoke-WebRequest 'http://127.0.0.1:8092/' -UseBasicParsing -TimeoutSec 8 -ErrorAction Stop
    $entry = [regex]::Match($r.Content, 'src="(/assets/[^"]+)"').Groups[1].Value
    $leak = $r.Content.Contains('/src/main.ts')
    Write-Output ("  :8092 HTTP {0} len={1} entry={2} mainTsLeak={3}" -f [int]$r.StatusCode, $r.RawContentLength, $entry, $leak)
    if ($entry -match '^/assets/' -and -not $leak) { Write-Output "  IDENTITY OK: production static frontend (nginx)" }
    else { Write-Output "  IDENTITY FAIL: expected built /assets entry" }
} catch { Write-Output "  :8092 ERR $($_.Exception.Message)" }

Write-Output ""
Write-Output "=== FINAL port sweep ==="
foreach ($p in 18831,3306,6379,8081,8000,9090,8090,8083,8092,5199) {
    Write-Output ("  {0} => {1}" -f $p, $(if (ProbePort $p) { 'UP' } else { '--' }))
}
Write-Output ""
Write-Output "=== GeoServer OGC check (:8081) ==="
try {
    $r = Invoke-WebRequest 'http://127.0.0.1:8081/geoserver/wms?service=WMS&version=1.3.0&request=GetCapabilities' -UseBasicParsing -TimeoutSec 10 -ErrorAction Stop
    $c = [string]$r.Content
    Write-Output ("  WMS :8081 coverage={0} spatial={1} track={2}" -f $c.Contains('mag:coverage'), $c.Contains('mag:spatial'), $c.Contains('mag:track'))
} catch { Write-Output "  WMS ERR $($_.Exception.Message)" }
try {
    $r2 = Invoke-WebRequest 'http://127.0.0.1:8092/geoserver/wms?service=WMS&version=1.3.0&request=GetCapabilities' -UseBasicParsing -TimeoutSec 10 -ErrorAction Stop
    Write-Output ("  WMS :8092 proxy OK len={0}" -f $r2.RawContentLength)
} catch { Write-Output "  WMS :8092 proxy ERR $($_.Exception.Message)" }

Write-Output ""
Write-Output "=== [8/8] deterministic health assertion (scripts/stack_health.ps1) ==="
$healthScript = Join-Path $ROOT 'scripts\stack_health.ps1'
if (Test-Path $healthScript) { powershell -NoProfile -ExecutionPolicy Bypass -File $healthScript }
else { Write-Output "  MISSING $healthScript" }