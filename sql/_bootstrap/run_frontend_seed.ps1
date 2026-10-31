# 将原型 Mock 业务数据写入 MySQL（供 Java /mag/* 接口与 Vue 嵌入页读取）
# 用法: .\sql\run_frontend_seed.ps1 [-Host 127.0.0.1] [-Port 3306] [-User root] [-Password xxx] [-Database ry_vue]
param(
  [string]$DbHost = "127.0.0.1",
  [int]$Port = 3306,
  [string]$User = "root",
  [string]$Password = "",
  [string]$Database = "ry_vue"
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
$files = @(
  "_bootstrap\schema.sql",
  "_bootstrap\schema_v2.sql",
  "_bootstrap\seed.sql",
  "_bootstrap\seed_v3.sql",
  "_bootstrap\seed_v6_pages.sql",
  "_bootstrap\fix-mag-data.sql"
)

$mysql = Get-Command mysql -ErrorAction SilentlyContinue
if (-not $mysql) {
  Write-Error "未找到 mysql 客户端，请先安装 MySQL 并加入 PATH"
}

$auth = if ($Password) { "-p$Password" } else { "" }
foreach ($f in $files) {
  $path = Join-Path $root "sql\$f"
  if (-not (Test-Path $path)) {
    Write-Warning "跳过缺失文件: $path"
    continue
  }
  Write-Host ">>> $f"
  & mysql -h $DbHost -P $Port -u $User $auth $Database -e "source $($path -replace '\\','/')"
  if ($LASTEXITCODE -ne 0) { throw "执行失败: $f" }
}

Write-Host "完成。重启 ruoyi-admin 后，登录 plus-ui 访问 /pp/* 页面应走 /dev-api/mag/bootstrap 与各页 bootstrap。"
