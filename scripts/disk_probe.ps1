$ErrorActionPreference = 'SilentlyContinue'

Write-Output "=== 1) WSL vhdx locations + size (docker data disk) ==="
$dirs = @(
    "$env:LOCALAPPDATA\Docker\wsl",
    "$env:LOCALAPPDATA\Docker",
    "$env:LOCALAPPDATA\Packages",
    "$env:USERPROFILE"
)
$seen = @{}
foreach ($d in $dirs) {
    if (Test-Path $d) {
        Get-ChildItem -Path $d -Recurse -Depth 5 -Filter "*.vhdx" -EA SilentlyContinue | ForEach-Object {
            if (-not $seen.ContainsKey($_.FullName)) {
                $seen[$_.FullName] = $true
                "  " + $_.FullName + "  [" + [math]::Round($_.Length/1GB,2) + "GB]"
            }
        }
    }
}

Write-Output ""
Write-Output "=== 2) docker data root actual ==="
docker info --format "{{.DockerRootDir}} | storage={{.Driver}} | 2>$null"
$df = docker system df -v 2>$null | Select-String "Root Dir|Docker Root"
if ($df) { $df | ForEach-Object { "  " + $_ } }

Write-Output ""
Write-Output "=== 3) free space per drive ==="
Get-PSDrive C,D,E | ForEach-Object {
    $freeGB = [math]::Round($_.Free/1GB,1)
    $usedGB = [math]::Round($_.Used/1GB,1)
    "  " + $_.Name + ": free " + $freeGB + "GB / used " + $usedGB + "GB"
}

Write-Output ""
Write-Output "=== 4) existing images (list) ==="
docker images --format "  {{.Repository}}:{{.Tag}}  {{.Size}}" 2>$null | Select-Object -First 30

Write-Output ""
Write-Output "=== 5) geoserver image already pulled? ==="
$gs = docker images --format "{{.Repository}}:{{.Tag}}" 2>$null | Where-Object { $_ -match "geo" }
if ($gs) { $gs | ForEach-Object { "  FOUND: " + $_ } } else { "  none" }