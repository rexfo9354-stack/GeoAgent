$ErrorActionPreference = 'SilentlyContinue'
$root = (Get-Location).Path
Get-ChildItem -Path $root -Recurse -Include *.java,*.xml,*.js,*.ts,*.vue -EA SilentlyContinue |
    Where-Object { $_.FullName -notmatch 'node_modules|target|dist|\.git' } |
    Select-String -Pattern 'geoserver' -List |
    Select-Object -First 15 |
    ForEach-Object { $_.Path -replace [regex]::Escape($root + '\'), '' }