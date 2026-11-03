# Loads script/docker/.env into the process environment. Existing variables win.
# Usage in a script under the repo tree:
#   $d = $PSScriptRoot; while (-not (Test-Path (Join-Path $d 'scripts\magenv.ps1'))) { $d = Split-Path $d -Parent }
#   . (Join-Path $d 'scripts\magenv.ps1'); Import-MagEnv
# Then read $env:MAG_DB_PASSWORD etc. There are no literal fallbacks: a missing value must fail.
$script:MagEnvRepoRoot = Split-Path $PSScriptRoot -Parent

function Import-MagEnv {
    # 优先用显式的 MAG_ENV_FILE：CI 的部署位是 C:\ProgramData\mag-act-runner\env\mag-stack.env
    # （ci.yml job env）。干净 checkout 里没有 script/docker/.env（.gitignore:50），只认后者的
    # 脚本在 CI 上必然 throw，run#66 就是这样让部署前快照 fail-closed 中止的。
    $file = if ($env:MAG_ENV_FILE) { $env:MAG_ENV_FILE } else { Join-Path $script:MagEnvRepoRoot 'script\docker\.env' }
    if (-not (Test-Path $file)) {
        throw "missing $file (set MAG_ENV_FILE, or copy script/docker/.env.example to script/docker/.env and fill it in)"
    }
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
