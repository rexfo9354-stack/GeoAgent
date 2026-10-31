# Start/Stop mag-server (dev) on 127.0.0.1:8083
param([switch]$Stop)
$d = $PSScriptRoot; while (-not (Test-Path (Join-Path $d 'scripts\magenv.ps1'))) { $d = Split-Path $d -Parent }
. (Join-Path $d 'scripts\magenv.ps1'); Import-MagEnv
$ErrorActionPreference = 'Stop'
$backend = Split-Path $PSScriptRoot -Parent
$jar = Join-Path $backend 'mag-boot\target\mag-server.jar'
$pidFile = Join-Path $backend 'mag-server.pid'

if ($Stop) {
    if (Test-Path $pidFile) {
        $oldPid = Get-Content $pidFile
        Stop-Process -Id $oldPid -Force -ErrorAction SilentlyContinue
        Remove-Item $pidFile
        Write-Output 'mag-server stopped'
    } else {
        Write-Output 'no pid file'
    }
    return
}

$env:SPRING_DATASOURCE_URL = 'jdbc:mysql://127.0.0.1:3306/ry-vue?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true'
$env:SPRING_DATASOURCE_USERNAME = 'root'
$env:SPRING_DATASOURCE_PASSWORD = $env:MAG_DB_PASSWORD
$env:SPRING_DATA_REDIS_HOST = '127.0.0.1'
$env:SPRING_DATA_REDIS_PORT = '6379'
$env:SPRING_DATA_REDIS_PASSWORD = $env:MAG_REDIS_PASSWORD
$env:SPRING_DATA_REDIS_DATABASE = '8'

$proc = Start-Process -FilePath 'java' -ArgumentList '-Djava.awt.headless=true', '-jar', $jar -PassThru -WindowStyle Hidden
$proc.Id | Out-File -FilePath $pidFile
Write-Output ("mag-server started pid=" + $proc.Id + " port=8083")