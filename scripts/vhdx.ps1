$ErrorActionPreference = 'SilentlyContinue'
Write-Output "=== 1) wsl distros ==="
wsl.exe -l -v 2>&1 | Out-String | ForEach-Object { $_ -replace "`0", "" }

Write-Output "=== 2) find ext4.vhdx anywhere likely ==="
$roots = @(
    "$env:LOCALAPPDATA\Docker",
    "$env:LOCALAPPDATA\Packages",
    "$env:LOCALAPPDATA\wsl",
    "$env:USERPROFILE\AppData\Local\Packages",
    "D:\Docker",
    "E:\Docker"
)
foreach ($r in $roots) {
    if (Test-Path $r) {
        Get-ChildItem -Path $r -Recurse -Depth 6 -Filter "ext4.vhdx" -EA SilentlyContinue | ForEach-Object {
            "  " + $_.FullName + " [" + [math]::Round($_.Length/1GB,2) + "GB] modified=" + $_.LastWriteTime
        }
    } else {
        "  (missing) $r"
    }
}

Write-Output ""
Write-Output "=== 3) wsl --list --verbose (raw) ==="
$out = wsl.exe --list --verbose 2>&1
foreach ($o in $out) { "  " + ($o -replace "`0", "") }