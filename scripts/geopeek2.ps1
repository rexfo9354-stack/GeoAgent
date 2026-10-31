$ErrorActionPreference = 'SilentlyContinue'
$u = 'http://127.0.0.1:8080/geoserver/'
$cli = New-Object System.Net.WebClient
try {
    $s = $cli.DownloadString($u)
    Write-Output $s.Substring(0,200)
} catch {
    Write-Output 'ERR'
} finally {
    $cli.Dispose()
}