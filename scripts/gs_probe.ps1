$ErrorActionPreference = 'SilentlyContinue'
Write-Output "=== 4) processes: jetty/geoserver/war ==="
Get-Process | Where-Object { $_.ProcessName -match 'geoserver|jetty' } | ForEach-Object {
    "  " + $_.ProcessName + " PID=" + $_.Id
}

Write-Output ""
Write-Output "=== 5) docker info root dir + data vhdx ==="
docker info --format "{{.DockerRootDir}}" 2>$null
$vhdx = Get-ChildItem "$env:LOCALAPPDATA\Docker\wsl" -Recurse -Filter "*.vhdx" -EA SilentlyContinue
foreach ($v in $vhdx) {
    "  " + $v.FullName + " [" + [math]::Round($v.Length/1GB,2) + "GB]"
}
$vhdx2 = Get-ChildItem "$env:USERPROFILE" -Recurse -Depth 4 -Filter "ext4.vhdx" -EA SilentlyContinue
foreach ($v in $vhdx2) {
    "  " + $v.FullName + " [" + [math]::Round($v.Length/1GB,2) + "GB]"
}

Write-Output ""
Write-Output "=== 6) docker disk usage ==="
docker system df 2>$null | ForEach-Object { "  " + $_ }

Write-Output ""
Write-Output "=== 7) disk free ==="
Get-PSDrive C,D,E | ForEach-Object { "  " + $_.Name + ": free " + [math]::Round($_.Free/1GB,1) + "GB" }

Write-Output ""
Write-Output "=== 8) ports: geoserver candidates ==="
foreach ($p in 8081,8082,8084,8085,8087,8088,8888,9000,9001) {
    $t = New-Object Net.Sockets.TcpClient
    try { $t.Connect('127.0.0.1',$p); $s='INUSE' } catch { $s='FREE' } finally { $t.Close() }
    "  " + $p + " => " + $s
}