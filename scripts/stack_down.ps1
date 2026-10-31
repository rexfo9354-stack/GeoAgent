# 停止 mag-stack（不删数据卷）
#   -Legacy 同时停止已废弃的旧栈服务（ruoyi-server :8080 / mag-proxy :81，profile=legacy）
param([switch]$Legacy, [switch]$DualTrack)

$ErrorActionPreference = 'Stop'
$ROOT = if ($PSScriptRoot) { Split-Path -Parent $PSScriptRoot } else { Get-Location }.Path
$compose = Join-Path $ROOT 'script\docker\docker-compose.mag-stack.yml'

$args = @('compose', '-f', $compose, 'down')
if ($Legacy -or $DualTrack) { $args += '--profile'; $args += 'legacy' }
& docker @args
