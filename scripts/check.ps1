# check.ps1 - verify script file encoding vs Test-Path behavior
$ErrorActionPreference = 'SilentlyContinue'

# Drive-relative, no literal CJK in this script
$root = (Get-Location).Path
Write-Output ("  cwd = {0}" -f $root)

$paths = @(
    (Join-Path $root 'device-gateway\main.exe'),
    (Join-Path $root 'GoManege\gomanege.exe'),
    (Join-Path $root 'RuoYi-Vue-Plus\script\docker\mag-proxy\dist\mag-proxy.exe')
)
foreach ($p in $paths) {
    $ok = Test-Path $p
    Write-Output ("  Test-Path {0} = {1}" -f (Split-Path $p -Leaf), $ok)
}

# enumerate via wildcard to bypass encoding entirely
$glob = Join-Path $root '*'
Get-ChildItem -Path (Join-Path $root 'device-gateway') -Filter 'main.exe' -EA SilentlyContinue |
    ForEach-Object { Write-Output ("  FOUND via GCI: {0}" -f $_.FullName) }
Get-ChildItem -Path (Join-Path $root 'GoManege') -Filter 'gomanege.exe' -EA SilentlyContinue |
    ForEach-Object { Write-Output ("  FOUND via GCI: {0}" -f $_.FullName) }