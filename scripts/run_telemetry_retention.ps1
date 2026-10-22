# sys_device_telemetry retention (schedule daily 03:00)
# Usage: powershell -File scripts/run_telemetry_retention.ps1
$ErrorActionPreference = 'Stop'
$ROOT = if ($PSScriptRoot) { Split-Path -Parent $PSScriptRoot } else { (Get-Location).Path }
$sql = Join-Path $ROOT 'sql\cleanup\sys_device_telemetry_retention.sql'
if (-not (Test-Path $sql)) { throw "missing $sql" }

$container = 'ruoyi-mysql'
$pass = 'MagDB@2026'
$sqlText = Get-Content -LiteralPath $sql -Raw -Encoding UTF8
cmd /c "docker exec -i $container mysql --default-character-set=utf8mb4 -uroot -p$pass ry-vue < `"$sql`""
if ($LASTEXITCODE -ne 0) { throw "retention sql failed ($LASTEXITCODE)" }
Write-Output "OK: telemetry retention applied ($(Get-Date -Format o))"
