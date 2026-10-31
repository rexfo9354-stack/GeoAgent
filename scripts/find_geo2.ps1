$ErrorActionPreference = 'SilentlyContinue'
$root = (Get-Location).Path
Get-ChildItem -Path $root -Recurse -EA SilentlyContinue |
    Where-Object { $_.Name -match 'geoserver' } |
    Select-Object -First 15 |
    ForEach-Object { $_.FullName -replace [regex]::Escape($root + '\'), '' }