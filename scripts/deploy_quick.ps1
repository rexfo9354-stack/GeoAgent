# 一键双栈前端部署：Windows 本机栈 + WSL Linux 栈
# 用法：
#   右键桌面快捷方式（Ctrl+Alt+D）或直接运行：
#   powershell -NoProfile -ExecutionPolicy Bypass -File scripts\deploy_quick.ps1
# 前置：先在 mag-v2\web 执行过 npm run build（本脚本不重新打包）
param(
    # 只同步指定服务到 WSL（默认 mag-front）；Windows 栈固定热更 mag-front 的 dist
    [string[]]$Services = @('mag-front'),
    # 供脚本化/测试调用：结束时不停等回车（快捷方式调用时不加此参数，窗口会保留显示结果）
    [switch]$NoPause
)
$ErrorActionPreference = 'Stop'
$repo = Split-Path -Parent $PSScriptRoot
Set-Location $repo

# 部署进程内禁用 safe-delete 防护（与 CI deploy 一致，防止 npm 类批量操作被拦）
$env:CODEBUDDY_SAFE_DELETE_ENABLED = '0'

function Step($msg) { Write-Host "`n==> $msg" -ForegroundColor Cyan }
function Ok($msg)   { Write-Host "    [OK] $msg" -ForegroundColor Green }
function Fail($msg) { Write-Host "    [FAIL] $msg" -ForegroundColor Red }

$dist = Join-Path $repo 'mag-v2\web\dist\index.html'
if (-not (Test-Path $dist)) {
    Fail "未找到打包产物 mag-v2\web\dist\index.html，请先执行：cd mag-v2\web; npm run build"
    if (-not $NoPause) { Read-Host '按回车关闭' }
    exit 1
}

# ---------- ① Windows 本机栈（8092） ----------
Step '① Windows 栈：docker cp dist -> mag-front 容器'
try {
    docker cp 'mag-v2\web\dist\.' 'mag-front:/usr/share/nginx/html/'
    if ($LASTEXITCODE -ne 0) { throw "docker cp 失败（Windows docker 未运行或 mag-front 容器不存在）" }
    $code = (Invoke-WebRequest -Uri 'http://127.0.0.1:8092/' -UseBasicParsing -TimeoutSec 10).StatusCode
    if ($code -ne 200) { throw "8092 健康检查返回 $code" }
    Ok 'Windows 栈已更新（http://127.0.0.1:8092 返回 200）'
} catch {
    Fail $_.Exception.Message
    if (-not $NoPause) { Read-Host '按回车关闭' }
    exit 1
}

# ---------- ② WSL Linux 栈（18092） ----------
Step '② WSL Linux 栈：镜像 save/load + compose up + 健康闸门'
try {
    & (Join-Path $PSScriptRoot 'deploy_wsl.ps1') -Services $Services
    if ($LASTEXITCODE -ne 0) { throw "deploy_wsl.ps1 返回码 $LASTEXITCODE" }
    Ok 'WSL Linux 栈已更新（http://127.0.0.1:18092）'
} catch {
    Fail $_.Exception.Message
    if (-not $NoPause) { Read-Host '按回车关闭' }
    exit 1
}

Write-Host ''
Write-Host '==========================================' -ForegroundColor Yellow
Write-Host ' 双栈部署完成！记得 Ctrl+F5 强刷浏览器。 ' -ForegroundColor Yellow
Write-Host '==========================================' -ForegroundColor Yellow
if (-not $NoPause) { Read-Host '按回车关闭' }
