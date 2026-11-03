# 一键双栈前端部署：Windows 本机栈 + WSL Linux 栈
# 用法：
#   npm run build:deploy            # 打包 → 双栈部署（先 build，本脚本被 npm 调用）
#   npm run build:deploy -- git     # 同上，部署成功后自动 git 提交 + 推送（触发 CI/CD）
#   powershell -NoProfile -ExecutionPolicy Bypass -File scripts\deploy_quick.ps1 [-GitMode]
#   右键桌面快捷方式（Ctrl+Alt+D）
#
# 部署方式：
#   ① Windows 栈：docker cp dist -> mag-front 容器（热更）
#   ② WSL Linux 栈：dist 外置热发布 —— pack_front.sh --skip-build --local-dir
#      /opt/mag-stack/frontend/dist + wsl_linux_prod.sh 带 MAG_FRONT_DIST_DIR
#      重建 mag-front（保证只读挂载始终存在，根治"镜像同步抹掉挂载"问题）
#      多服务同步时回落 deploy_wsl.ps1（镜像 save/load）
#   ③ -GitMode/npm -- git：提交全部已修改跟踪文件 + mag-v2/web 新文件并推送，
#      main 推送触发 Gitea CI/CD（三闸门 + deploy 双栈 CD）
param(
    # 位置参数：'git' = 部署成功后自动 git 提交并推送
    [Parameter(Position = 0)][string]$Mode = '',
    # 只同步指定服务；默认 mag-front 走 dist 外置快速路径
    [string[]]$Services = @('mag-front'),
    # 供脚本化/测试调用：结束时不停等回车（快捷方式调用时不加此参数，窗口会保留显示结果）
    [switch]$NoPause
)
$ErrorActionPreference = 'Stop'
$repo = Split-Path -Parent $PSScriptRoot
Set-Location $repo
$DoGit = ($Mode -eq 'git')

# 部署进程内禁用 safe-delete 防护（与 CI deploy 一致，防止 npm 类批量操作被拦）
$env:CODEBUDDY_SAFE_DELETE_ENABLED = '0'

function Step($msg) { Write-Host "`n==> $msg" -ForegroundColor Cyan }
function Ok($msg)   { Write-Host "    [OK] $msg" -ForegroundColor Green }
function Fail($msg) { Write-Host "    [FAIL] $msg" -ForegroundColor Red }

# Windows 路径 → WSL 路径（E:\a\b → /mnt/e/a/b）
function Convert-ToWslPath([string]$p) {
    $full = (Resolve-Path $p).ProviderPath.TrimEnd('\')
    $drive = $full.Substring(0, 1).ToLowerInvariant()
    $rest = $full.Substring(3) -replace '\\', '/'
    if ($rest) { return "/mnt/$drive/$rest" } else { return "/mnt/$drive" }
}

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
$frontOnly = (@($Services).Count -eq 1 -and $Services[0] -eq 'mag-front')
try {
    if ($frontOnly) {
        Step '② WSL Linux 栈：dist 外置热发布（pack_front --skip-build + 带 override 重建 mag-front）'
        $wslRepo = Convert-ToWslPath $repo
        $distDir = '/opt/mag-stack/frontend/dist'
        # a) 传包：校验 → 清空旧 chunk → 解压 → 入口一致性回读（复用 pack_front 全部防呆）
        wsl -d Ubuntu -u root -- bash -lc "cd '$wslRepo' && bash scripts/pack_front.sh --skip-build --local-dir '$distDir'"
        if ($LASTEXITCODE -ne 0) { throw "pack_front.sh 失败（返回码 $LASTEXITCODE）" }
        # b) 重建 mag-front 时始终叠加 front-dist override，挂载不再被抹掉
        wsl -d Ubuntu -u root -- bash -lc "cd '$wslRepo' && MAG_FRONT_DIST_DIR='$distDir' bash scripts/wsl_linux_prod.sh"
        if ($LASTEXITCODE -ne 0) { throw "wsl_linux_prod.sh 失败（返回码 $LASTEXITCODE）" }
        $code = (Invoke-WebRequest -Uri 'http://127.0.0.1:18092/' -UseBasicParsing -TimeoutSec 10).StatusCode
        if ($code -ne 200) { throw "18092 健康检查返回 $code" }
        Ok 'WSL Linux 栈已更新（http://127.0.0.1:18092 返回 200，dist 外置挂载生效）'
    } else {
        Step '② WSL Linux 栈：镜像 save/load + compose up + 健康闸门'
        & (Join-Path $PSScriptRoot 'deploy_wsl.ps1') -Services $Services
        if ($LASTEXITCODE -ne 0) { throw "deploy_wsl.ps1 返回码 $LASTEXITCODE" }
        Ok 'WSL Linux 栈已更新（http://127.0.0.1:18092）'
    }
} catch {
    Fail $_.Exception.Message
    if (-not $NoPause) { Read-Host '按回车关闭' }
    exit 1
}

# ---------- ③ 可选：git 提交 + 推送（触发 CI/CD） ----------
if ($DoGit) {
    Step '③ Git：提交变更并推送'
    git add -u 2>$null
    git add mag-v2/web 2>$null
    $staged = @(git diff --cached --name-only) | Where-Object { $_ }
    if (-not $staged) {
        Write-Host '    无变更可提交（工作区干净），跳过 git 步骤' -ForegroundColor Yellow
    } else {
        $entry = ''
        try { $entry = (Select-String -Path $dist -Pattern 'assets/[^"]+\.js').Matches[0].Value } catch { }
        $ts = Get-Date -Format 'yyyy-MM-dd HH:mm'
        $msg = "chore(front): build:deploy 自动提交 $ts"
        if ($entry) { $msg += " · 入口 $entry" }
        git commit -m $msg
        if ($LASTEXITCODE -ne 0) {
            Fail "git commit 失败"
            if (-not $NoPause) { Read-Host '按回车关闭' }
            exit 1
        }
        $branch = (git rev-parse --abbrev-ref HEAD).Trim()
        git push origin $branch
        if ($LASTEXITCODE -ne 0) {
            Fail "git push origin $branch 失败（部署已完成，可手工重推）"
            if (-not $NoPause) { Read-Host '按回车关闭' }
            exit 1
        }
        Ok "已推送 $branch（$($staged.Count) 个文件）"
        if ($branch -eq 'main') {
            Ok 'main 推送已触发 Gitea CI/CD：三闸门 → deploy 双栈 CD（面板 /cicd 可跟踪）'
        } else {
            Write-Host '    注意：仅 main / v* tag 推送会触发 CI/CD' -ForegroundColor Yellow
        }
    }
}

Write-Host ''
Write-Host '==========================================' -ForegroundColor Yellow
Write-Host ' 双栈部署完成！记得 Ctrl+F5 强刷浏览器。 ' -ForegroundColor Yellow
Write-Host '==========================================' -ForegroundColor Yellow
if (-not $NoPause) { Read-Host '按回车关闭' }
