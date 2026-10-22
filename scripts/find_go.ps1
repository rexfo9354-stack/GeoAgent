$ErrorActionPreference = 'SilentlyContinue'
Write-Output "=== go toolchain locations ==="
$cands = @(
    'C:\Program Files\Go\bin\go.exe',
    'C:\Go\bin\go.exe',
    'D:\Go\bin\go.exe',
    'E:\Go\bin\go.exe',
    "$env:USERPROFILE\go\bin\go.exe",
    "$env:LOCALAPPDATA\Programs\Go\bin\go.exe",
    'D:\UE_Temp\opencode\go\bin\go.exe',
    'E:\UE_Temp\opencode\go\bin\go.exe'
)
foreach ($c in $cands) {
    if (Test-Path $c) { "  FOUND: $c" } else { "  no   : $c" }
}
Write-Output ""
Write-Output "=== search go.exe (depth-limited) ==="
foreach ($base in 'C:\', 'D:\', 'E:\') {
    Get-ChildItem -Path $base -Filter 'go.exe' -Recurse -Depth 3 -EA SilentlyContinue | Select-Object -First 3 | ForEach-Object {
        "  " + $_.FullName
    }
}
Write-Output ""
Write-Output "=== device-gateway build env (existing PATH hints) ==="
$envPath = [Environment]::GetEnvironmentVariable('PATH', 'User')
$envPath -split ';' | Where-Object { $_ -match 'go' } | ForEach-Object { "  " + $_ }
