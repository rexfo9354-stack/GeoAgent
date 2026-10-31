# 一键修复中文乱码：菜单 + 业务数据 + 表注释
# 用法: .\fix-encoding-docker.ps1
# 注意: 勿用 PowerShell 管道导入 SQL，必须用 docker cp + source

$d = $PSScriptRoot; while (-not (Test-Path (Join-Path $d 'scripts\magenv.ps1'))) { $d = Split-Path $d -Parent }
. (Join-Path $d 'scripts\magenv.ps1'); Import-MagEnv
$ErrorActionPreference = "Stop"
$scriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$container = "ruoyi-mysql"

if (-not (docker ps --format "{{.Names}}" | Select-String -SimpleMatch $container)) {
    Write-Host "Container '$container' is not running." -ForegroundColor Red
    exit 1
}

$scripts = @(
    "fix-encoding.sql",
    "fix-mag-data.sql",
    "fix-schema-comments.sql",
    "sync-prototype-menus.sql"
)

foreach ($name in $scripts) {
    $local = Join-Path $scriptDir $name
    if (-not (Test-Path $local)) {
        Write-Host "Skip missing: $name" -ForegroundColor Yellow
        continue
    }
    Write-Host "Applying $name ..." -ForegroundColor Cyan
    docker cp $local "${container}:/tmp/$name"
    docker exec $container mysql --default-character-set=utf8mb4 -uroot "-p$env:MAG_DB_PASSWORD" ry-vue -e "source /tmp/$name"
}

Write-Host "All encoding fixes applied. Re-login at http://localhost:81 and hard-refresh inner pages (Ctrl+F5)." -ForegroundColor Green
