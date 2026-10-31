# mag-stack single-track bootstrap
# Usage: powershell -File scripts/stack_up.ps1 [-BuildUi] [-NoBuild]
param(
    [switch]$Legacy,
    [switch]$DualTrack,
    [switch]$BuildUi,
    [switch]$NoBuild
)

$ErrorActionPreference = 'Stop'
$ROOT = if ($PSScriptRoot) { Split-Path -Parent $PSScriptRoot } else { (Get-Location).Path }
Set-Location $ROOT

$compose = Join-Path $ROOT 'script\docker\docker-compose.mag-stack.yml'
if (-not (Test-Path $compose)) { throw "missing compose: $compose" }

if ($Legacy -or $DualTrack) {
    Write-Output 'WARN: -Legacy/-DualTrack ignored (ruoyi-server/mag-proxy removed from compose).'
}

$v2jar = Join-Path $ROOT 'mag-v2\backend\mag-boot\target\mag-server.jar'
$deviceJar = Join-Path $ROOT 'mag-v2\backend\mag-device-service\target\mag-device-service.jar'
$spatialJar = Join-Path $ROOT 'mag-v2\backend\mag-spatial-service\target\mag-spatial-service.jar'
$alarmJar = Join-Path $ROOT 'mag-v2\backend\mag-alarm-service\target\mag-alarm-service.jar'
$productSvcJar = Join-Path $ROOT 'mag-v2\backend\mag-product-service\target\mag-product-service.jar'
$streamSvcJar = Join-Path $ROOT 'mag-v2\backend\mag-stream-service\target\mag-stream-service.jar'
if (-not (Test-Path $v2jar) -or -not (Test-Path $deviceJar) -or -not (Test-Path $spatialJar) -or -not (Test-Path $alarmJar) -or -not (Test-Path $productSvcJar) -or -not (Test-Path $streamSvcJar)) {
    Write-Output 'WARN: mag-server or a domain service jar is missing - run scripts/build_mag_backend.ps1'
}

$magWebDir = Join-Path $ROOT 'mag-v2\web'
$magDist = Join-Path $magWebDir 'dist\index.html'
if ($BuildUi -or (-not (Test-Path $magDist))) {
    $vueTsc = Join-Path $magWebDir 'node_modules\.bin\vue-tsc.cmd'
    $vite = Join-Path $magWebDir 'node_modules\.bin\vite.cmd'
    if (Test-Path $vite) {
        Write-Output '=== build mag-web -> mag-front dist ==='
        Push-Location $magWebDir
        try {
            if (-not (Test-Path (Join-Path $magWebDir 'node_modules'))) {
                $npm = Get-Command npm -ErrorAction SilentlyContinue
                if ($npm) { npm ci 2>&1 | ForEach-Object { $_ } }
            }
            if (Test-Path $vueTsc) { & $vueTsc --noEmit }
            & $vite build
        } finally { Pop-Location }
    } else {
        Write-Output 'WARN: mag-web vite missing - run npm ci in mag-v2/web'
    }
}

$composeArgs = @('compose', '-f', $compose, 'up', '-d')
if (-not $NoBuild) { $composeArgs += '--build' }
Write-Output ('=== docker ' + ($composeArgs -join ' ') + ' ===')
& docker @composeArgs
if ($LASTEXITCODE -ne 0) { throw "docker compose up failed ($LASTEXITCODE)" }

Write-Output ''
Write-Output '=== stack status ==='
docker compose -f $compose ps

Write-Output ''
Write-Output 'Entry http://127.0.0.1:8092  API :8083  gateway :8000  MQTT :18831'
