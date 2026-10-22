# Fix sys_menu Chinese garbled text. Run in PowerShell:
#   cd "E:\项目\地磁\sql"
#   .\fix-encoding.ps1

param(
    [string]$DbHost = "127.0.0.1",
    [int]$Port = 3306,
    [string]$User = "root",
    [string]$Password = "root",
    [string]$Database = "ry-vue"
)

$ErrorActionPreference = "Stop"
$scriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$sqlFile = Join-Path $scriptDir "fix-encoding.sql"

$candidates = @(
    (Get-Command mysql -ErrorAction SilentlyContinue | Select-Object -ExpandProperty Source),
    "C:\Program Files\MySQL\MySQL Server 8.4\bin\mysql.exe",
    "C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe",
    "C:\Program Files\MySQL\MySQL Server 5.7\bin\mysql.exe",
    "C:\xampp\mysql\bin\mysql.exe",
    "C:\phpstudy_pro\Extensions\MySQL8.0.12\bin\mysql.exe"
) | Where-Object { $_ -and (Test-Path $_) } | Select-Object -Unique

if (-not $candidates.Count) {
    Write-Host "mysql.exe not found. Run manually:" -ForegroundColor Yellow
    Write-Host ('mysql --default-character-set=utf8mb4 -u {0} -p {1} -e "source {2}"' -f $User, $Database, $sqlFile) -ForegroundColor Cyan
    exit 1
}

$mysql = $candidates[0]
Write-Host "Using: $mysql" -ForegroundColor Green

$sql = Get-Content -Path $sqlFile -Encoding UTF8 -Raw
$sql | & $mysql "--default-character-set=utf8mb4" "-h" $DbHost "-P" "$Port" "-u" $User "-p$Password" $Database

if ($LASTEXITCODE -ne 0) {
    Write-Host "Failed. Check MySQL password and service." -ForegroundColor Red
    exit $LASTEXITCODE
}

Write-Host "Done. Log out and log in again at http://localhost:81" -ForegroundColor Green
