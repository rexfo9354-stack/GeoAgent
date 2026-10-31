# Phase 0 DB account apply.
# Replaces @@MAG_*_PASSWORD@@ placeholders in db_accounts.sql with values from the local
# script/docker/.env (not tracked by git), then runs the SQL in the ruoyi-mysql container.
# Usage (repo root): powershell -ExecutionPolicy Bypass -File sql\phase0\apply_db_accounts.ps1
$ErrorActionPreference = 'Stop'
$root      = Split-Path (Split-Path $PSScriptRoot -Parent) -Parent
$envFile   = Join-Path $root 'script\docker\.env'
$sqlFile   = Join-Path $PSScriptRoot 'db_accounts.sql'
$tmpDir    = 'D:\UE_Temp\opencode'
$container = 'ruoyi-mysql'

if (-not (Test-Path $envFile)) { throw "missing $envFile (copy script/docker/.env.example and fill strong secrets)" }

$vals = @{}
Get-Content $envFile -Encoding UTF8 | ForEach-Object {
    if ($_ -match '^\s*([A-Za-z_][A-Za-z0-9_]*)=(.*)$') { $vals[$Matches[1]] = $Matches[2].Trim() }
}

$sql = Get-Content $sqlFile -Raw -Encoding UTF8
$names = [regex]::Matches($sql, '@@(MAG_[A-Z_]+_PASSWORD)@@') | ForEach-Object { $_.Groups[1].Value } | Sort-Object -Unique
foreach ($name in $names) {
    if (-not $vals.ContainsKey($name) -or [string]::IsNullOrWhiteSpace($vals[$name])) { throw "$name is not set in .env" }
    if ($vals[$name] -match "['\\\s]") { throw "$name contains a forbidden character (quote, backslash or whitespace)" }
    $sql = $sql.Replace('@@' + $name + '@@', $vals[$name])
}

$rootPw = $vals['MAG_DB_PASSWORD']
if (-not $rootPw) { throw 'MAG_DB_PASSWORD is not set in .env' }

New-Item -ItemType Directory -Force -Path $tmpDir | Out-Null
$tmp = Join-Path $tmpDir ('db_accounts_' + [guid]::NewGuid().ToString('N') + '.sql')
try {
    [System.IO.File]::WriteAllText($tmp, $sql, (New-Object System.Text.UTF8Encoding($false)))
    docker cp $tmp ($container + ':/tmp/db_accounts.sql') | Out-Null
    docker exec $container sh -c ("mysql -uroot -p'" + $rootPw + "' < /tmp/db_accounts.sql 2>/dev/null; rc=`$?; rm -f /tmp/db_accounts.sql; exit `$rc")
    if ($LASTEXITCODE -ne 0) { throw "account apply failed (exit $LASTEXITCODE)" }
    Write-Output ("DB_ACCOUNTS_APPLIED placeholders=" + $names.Count)
} finally {
    Remove-Item $tmp -ErrorAction SilentlyContinue
}
