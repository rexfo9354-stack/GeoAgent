$ErrorActionPreference = 'SilentlyContinue'
Write-Output "=== 1) E:\DockerData tree ==="
Get-ChildItem "E:\DockerData" -Recurse -Depth 4 | ForEach-Object {
    if ($_.PSIsContainer) {
        "  [DIR]  " + $_.FullName
    } else {
        "  " + $_.FullName + " [" + [math]::Round($_.Length/1GB,2) + "GB]"
    }
}

Write-Output ""
Write-Output "=== 2) drive free ==="
Get-PSDrive C,D,E | ForEach-Object { "  " + $_.Name + ": free " + [math]::Round($_.Free/1GB,1) + "GB" }
