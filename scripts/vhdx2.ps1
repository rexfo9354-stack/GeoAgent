$ErrorActionPreference = 'SilentlyContinue'
Write-Output "=== 1) Docker Desktop settings.json ==="
$settings = "$env:APPDATA\Docker\settings-store.json"
if (-not (Test-Path $settings)) { $settings = "$env:APPDATA\Docker\settings.json" }
if (Test-Path $settings) {
    "  path: $settings"
    Get-Content $settings | ForEach-Object {
        if ($_ -match 'disk|vhdx|dataFolder|resource') { "  " + $_.Trim() }
    }
} else {
    "  settings not found under APPDATA"
    Get-ChildItem "$env:APPDATA\Docker" -EA SilentlyContinue | ForEach-Object { "  " + $_.Name }
}

Write-Output ""
Write-Output "=== 2) direct path checks ==="
$paths = @(
    "$env:LOCALAPPDATA\Docker\wsl\data\ext4.vhdx",
    "$env:LOCALAPPDATA\Docker\wsl\wsl\data\ext4.vhdx",
    "$env:LOCALAPPDATA\Docker\wsl\wsl\DockerDesktopWSL\docker-desktop-data\ext4.vhdx",
    "$env:LOCALAPPDATA\Packages\CanonicalGroupLimited.Ubuntu*\LocalState\ext4.vhdx"
)
foreach ($p in $paths) {
    $items = Get-Item $p -EA SilentlyContinue
    if ($items) {
        foreach ($i in $items) { "  " + $i.FullName + " [" + [math]::Round($i.Length/1GB,2) + "GB]" }
    } else {
        "  missing: $p"
    }
}

Write-Output ""
Write-Output "=== 3) locate any *.vhdx under LOCALAPPDATA\Docker (top 5) ==="
Get-ChildItem "$env:LOCALAPPDATA\Docker" -Recurse -Filter "*.vhdx" -EA SilentlyContinue | Select-Object -First 5 | ForEach-Object {
    "  " + $_.FullName + " [" + [math]::Round($_.Length/1GB,2) + "GB]"
}
