# Loads script/docker/.env into the process environment. Existing variables win.
# Usage in a script under the repo tree:
#   $d = $PSScriptRoot; while (-not (Test-Path (Join-Path $d 'scripts\magenv.ps1'))) { $d = Split-Path $d -Parent }
#   . (Join-Path $d 'scripts\magenv.ps1'); Import-MagEnv
# Then read $env:MAG_DB_PASSWORD etc. There are no literal fallbacks: a missing value must fail.
$script:MagEnvRepoRoot = Split-Path $PSScriptRoot -Parent

function Import-MagEnv {
    $file = Join-Path $script:MagEnvRepoRoot 'script\docker\.env'
    if (-not (Test-Path $file)) { throw "missing $file (copy script/docker/.env.example and fill it in)" }
    Get-Content $file -Encoding UTF8 | ForEach-Object {
        if ($_ -match '^\s*([A-Za-z_][A-Za-z0-9_]*)=(.*)$' -and
            -not [Environment]::GetEnvironmentVariable($Matches[1], 'Process')) {
            [Environment]::SetEnvironmentVariable($Matches[1], $Matches[2].Trim(), 'Process')
        }
    }
}

function Require-MagEnv([string[]]$Names) {
    foreach ($n in $Names) {
        if (-not [Environment]::GetEnvironmentVariable($n, 'Process')) { throw "$n is not set (see script/docker/.env)" }
    }
}
