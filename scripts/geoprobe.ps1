$ErrorActionPreference = 'SilentlyContinue'
$root = (Get-Location).Path
# check /geoserver on 8080 (RuoYi)
try {
    $r = Invoke-WebRequest 'http://127.0.0.1:8080/geoserver/' -UseBasicParsing -TimeoutSec 3 -ErrorAction Stop
    Write-Output ('8080/geoserver => HTTP ' + [int]$r.StatusCode)
} catch {
    $e = $_.Exception.Response
    if ($e) { Write-Output ('8080/geoserver => HTTP ' + [int]$e.StatusCode) } else { Write-Output '8080/geoserver => NO' }
}
# check 8081 (common GeoServer)
foreach ($p in 8081,8082,8084,8888,9000) {
    $t = New-Object Net.Sockets.TcpClient
    try { $t.Connect('127.0.0.1',$p); $s='UP' } catch { $s='FREE' } finally { $t.Close() }
    Write-Output ("$p => $s")
}
# find files with geoserver
Get-ChildItem -Path $root -Recurse -EA SilentlyContinue -Filter '*geoserver*' | Select-Object -First 10 | ForEach-Object { $_.FullName -replace [regex]::Escape($root+'\'), '' }
# search code refs
Get-ChildItem -Path $root -Recurse -Include *.java,*.xml,*.yml,*.yaml,*.js,*.ts,*.vue -EA SilentlyContinue | Where-Object { $_.FullName -notmatch 'node_modules|target|dist|\.git' } | Select-String -Pattern 'geoserver' -List | Select-Object -First 8 | ForEach-Object { $_.Path -replace [regex]::Escape($root+'\'), '' }