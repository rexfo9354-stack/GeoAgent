# Golden API diff wrapper: record old(8080) -> replay new(8083) -> compare
# Requires: old stack (ruoyi-server) + new stack (mag-server) both running.
$ErrorActionPreference = 'Stop'
$here = Split-Path $PSScriptRoot -Parent
$py = Join-Path $here 'scripts\golden_diff.py'
$dir = Join-Path $here 'golden'
if (-not (Test-Path $dir)) { New-Item -ItemType Directory -Path $dir | Out-Null }
python $py
if ($LASTEXITCODE -ne 0) {
    Write-Output 'GOLDEN_DIFF_FAILED'
    exit 1
}
Write-Output 'GOLDEN_DIFF_OK'