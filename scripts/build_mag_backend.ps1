# 构建 mag-v2 后端（Maven Wrapper）
# 产出：mag-server + mag-product-worker + mag-product-service + mag-telemetry-worker + mag-stream-service + mag-mission-service + mag-device-service + mag-spatial-service + mag-alarm-service
$ErrorActionPreference = "Stop"
$backend = Join-Path $PSScriptRoot "..\mag-v2\backend"
$jars = @(
    "mag-boot\target\mag-server.jar",
    "mag-product-worker\target\mag-product-worker.jar",
    "mag-product-service\target\mag-product-service.jar",
    "mag-telemetry-worker\target\mag-telemetry-worker.jar",
    "mag-stream-service\target\mag-stream-service.jar",
    "mag-mission-service\target\mag-mission-service.jar",
    "mag-device-service\target\mag-device-service.jar",
    "mag-spatial-service\target\mag-spatial-service.jar",
    "mag-alarm-service\target\mag-alarm-service.jar",
    "mag-agent-service\target\mag-agent-service.jar",
    "mag-mcp-server\target\mag-mcp-server.jar"
)

Get-CimInstance Win32_Process -Filter "Name='java.exe'" -ErrorAction SilentlyContinue | ForEach-Object {
    if ($_.CommandLine -and (
            $_.CommandLine -like "*mag-server.jar*" -or
            $_.CommandLine -like "*mag-product-worker.jar*" -or
            $_.CommandLine -like "*mag-product-service.jar*" -or
            $_.CommandLine -like "*mag-telemetry-worker.jar*" -or
            $_.CommandLine -like "*mag-stream-service.jar*" -or
            $_.CommandLine -like "*mag-mission-service.jar*" -or
            $_.CommandLine -like "*mag-device-service.jar*" -or
            $_.CommandLine -like "*mag-spatial-service.jar*" -or
            $_.CommandLine -like "*mag-alarm-service.jar*" -or
            $_.CommandLine -like "*mag-agent-service.jar*" -or
            $_.CommandLine -like "*mag-mcp-server.jar*")) {
        Write-Host "Stopping PID $($_.ProcessId) (mag jar lock)"
        Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue
    }
}
$any = $false
foreach ($p in $jars) { if (Test-Path (Join-Path $backend $p)) { $any = $true } }
if ($any) { Start-Sleep -Seconds 1 }

Push-Location $backend
try {
    if (-not (Get-Command java -ErrorAction SilentlyContinue)) {
        throw 'Java not found on PATH (need JDK 17+ for mag-v2)'
    }
    # JVM 默认堆=物理内存 1/4；宿主还跑着 30 个容器，run#172 实测编译 mag-boot 189 文件时
    # native malloc 失败(JVM OOM)。压到 1G 让它在资源紧张的宿主上活着编完。
    $env:MAVEN_OPTS = "-Xmx1024m -XX:MaxMetaspaceSize=384m"
    & .\mvnw.cmd -pl mag-boot,mag-product-worker,mag-product-service,mag-telemetry-worker,mag-stream-service,mag-mission-service,mag-device-service,mag-spatial-service,mag-alarm-service,mag-agent-service,mag-mcp-server -am package "-Dmaven.test.skip=true" @args
    foreach ($p in $jars) {
        $full = Join-Path $backend $p
        if (Test-Path $full) { Write-Host "OK: $full" }
    }
} finally {
    Pop-Location
}
