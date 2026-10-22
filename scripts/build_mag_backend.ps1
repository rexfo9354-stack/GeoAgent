# 构建 mag-v2 后端（无需全局安装 mvn，使用 Maven Wrapper）
$ErrorActionPreference = "Stop"
$backend = Join-Path $PSScriptRoot "..\mag-v2\backend"
$jarPath = Join-Path $backend "mag-boot\target\mag-server.jar"

# 释放被本机 java -jar mag-server.jar 占用的 target（否则 repackage/clean 会失败）
Get-CimInstance Win32_Process -Filter "Name='java.exe'" -ErrorAction SilentlyContinue | ForEach-Object {
    if ($_.CommandLine -and $_.CommandLine -like "*mag-server.jar*") {
        Write-Host "Stopping PID $($_.ProcessId) (mag-server.jar lock)"
        Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue
    }
}
if (Test-Path $jarPath) { Start-Sleep -Seconds 1 }

Push-Location $backend
try {
    if (-not (Get-Command java -ErrorAction SilentlyContinue)) {
        throw 'Java not found on PATH (need JDK 17+ for mag-v2)'
    }
    & .\mvnw.cmd -pl mag-boot -am package -DskipTests @args
    $jar = Join-Path $backend "mag-boot\target\mag-server.jar"
    if (Test-Path $jar) {
        Write-Host "OK: $jar"
    }
} finally {
    Pop-Location
}
