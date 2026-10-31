$ErrorActionPreference = 'SilentlyContinue'
Write-Output "=== 1) settings-store.json (disk related keys) ==="
$settings = "$env:APPDATA\Docker\settings-store.json"
Get-Content $settings -Raw | ForEach-Object {
    $j = $_ | ConvertFrom-Json
    $j.PSObject.Properties | Where-Object {
        $_.Name -match 'disk|vhdx|data|resource|memory|cpu|wsl|location|Path'
    } | ForEach-Object {
        "  " + $_.Name + " = " + ($_.Value | Out-String).Trim()
    }
}

Write-Output ""
Write-Output "=== 2) whole file size / backup ==="
Get-Item $settings | ForEach-Object { "  " + $_.FullName + " " + $_.Length + " bytes" }

Write-Output ""
Write-Output "=== 3) search *.vhdx under C:\Users\Admin\AppData\Local (top 8) ==="
Get-ChildItem "$env:LOCALAPPDATA" -Recurse -Depth 4 -Filter "*.vhdx" -EA SilentlyContinue | Select-Object -First 8 | ForEach-Object {
    "  " + $_.FullName + " [" + [math]::Round($_.Length/1GB,2) + "GB]"
}

Write-Output ""
Write-Output "=== 4) search *.vhdx under ProgramData + user profile (depth 5) ==="
$targets = @("$env:ProgramData", "$env:USERPROFILE")
foreach ($t in $targets) {
    Get-ChildItem $t -Recurse -Depth 5 -Filter "*.vhdx" -EA SilentlyContinue | Select-Object -First 5 | ForEach-Object {
        "  " + $_.FullName + " [" + [math]::Round($_.Length/1GB,2) + "GB]"
    }
}
