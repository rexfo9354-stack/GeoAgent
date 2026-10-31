# ============================================================================
# Gitea 初始化（DevOps 栈首次部署一次执行；幂等，重复执行只补缺）
#
# 做五件事：
#   1) 启动 mag-gitea / mag-registry / mag-registry-ui（--profile devops）
#   2) 用 CLI 创建管理员（compose 已关注册、锁安装向导，无 Web 向导）
#   3) 建组织 + 私有仓库（默认 mag/mag-stack）
#   4) 取 Actions Runner 注册令牌，回写 script/docker/.env 的
#      MAG_GITEA_RUNNER_TOKEN，再拉起 mag-gitea-runner
#   5) 打印 git remote 推送指引
#
# 用法（仓库根目录）：
#   powershell -ExecutionPolicy Bypass -File scripts\gitea_init.ps1 -AdminPassword '<强口令>'
# 可选：-AdminUser magadmin -OrgName mag -RepoName mag-stack
# ============================================================================
param(
  [Parameter(Mandatory = $true)][string]$AdminPassword,
  [string]$AdminUser = "magadmin",
  [string]$AdminEmail = "magadmin@mag.local",
  [string]$OrgName = "mag",
  [string]$RepoName = "mag-stack",
  [string]$GiteaUrl = "http://127.0.0.1:3300",
  [string]$ComposeFile = "script/docker/docker-compose.mag-stack.yml",
  [string]$EnvFile = "script/docker/.env"
)
$ErrorActionPreference = "Stop"

Write-Host "[1/5] 启动 Gitea + 镜像仓库（devops profile）..." -ForegroundColor Cyan
docker compose -f $ComposeFile --env-file $EnvFile --profile devops up -d mag-gitea mag-registry mag-registry-ui
if ($LASTEXITCODE -ne 0) { throw "compose up 失败（检查 .env 是否缺失必填变量）" }

Write-Host "[2/5] 等待 Gitea 就绪..." -ForegroundColor Cyan
$ready = $false
$deadline = (Get-Date).AddSeconds(120)
while (-not $ready -and (Get-Date) -lt $deadline) {
  try {
    $null = Invoke-RestMethod -Uri "$GiteaUrl/api/healthz" -TimeoutSec 3
    $ready = $true
  } catch { Start-Sleep -Seconds 3 }
}
if (-not $ready) { throw "mag-gitea 120 秒内未就绪，请查 docker logs mag-gitea" }

Write-Host "[2/5] 创建管理员 $AdminUser（已存在则跳过）..." -ForegroundColor Cyan
# --config 显式指向容器内 app.ini（容器模式 CLI 默认找不到配置会报 MustInstalled）
docker exec -u git mag-gitea gitea admin user create --config /data/gitea/conf/app.ini --admin --username $AdminUser `
  --password $AdminPassword --email $AdminEmail --must-change-password=false
if ($LASTEXITCODE -ne 0) { Write-Warning "管理员创建返回非零（多半是已存在），继续。" }

# 带 Basic Auth 的 Gitea API 调用
function Invoke-GiteaApi([string]$Method, [string]$Path, $Body = $null) {
  $auth = "Basic " + [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes("${AdminUser}:${AdminPassword}"))
  $headers = @{ Authorization = $auth }
  if ($Body) {
    Invoke-RestMethod -Method $Method -Uri "$GiteaUrl/api/v1$Path" -Headers $headers `
      -ContentType "application/json" -Body ($Body | ConvertTo-Json)
  } else {
    Invoke-RestMethod -Method $Method -Uri "$GiteaUrl/api/v1$Path" -Headers $headers
  }
}

Write-Host "[3/5] 建组织 $OrgName 与私有仓库 $RepoName（已存在则跳过）..." -ForegroundColor Cyan
try { $null = Invoke-GiteaApi Post "/orgs" @{ username = $OrgName } } catch { Write-Warning "组织已存在或创建失败：$($_.Exception.Message)" }
try { $null = Invoke-GiteaApi Post "/orgs/$OrgName/repos" @{ name = $RepoName; private = $true; auto_init = $false } }
catch { Write-Warning "仓库已存在或创建失败：$($_.Exception.Message)" }

Write-Host "[4/5] 获取 Runner 注册令牌并回写 $EnvFile ..." -ForegroundColor Cyan
$tok = Invoke-GiteaApi Post "/repos/$OrgName/$RepoName/actions/runners/registration-token"
if (-not $tok.token) { throw "未取到 registration-token（检查管理员口令）" }
# 无损回写：UTF-8 读写只替换/追加 token 行（此前 Set-Content -Encoding ASCII 曾把
# 中文注释打码并丢失行，勿改回）
$content = [IO.File]::ReadAllText((Resolve-Path $EnvFile))
$newLine = "MAG_GITEA_RUNNER_TOKEN=$($tok.token)"
if ([regex]::IsMatch($content, '(?m)^MAG_GITEA_RUNNER_TOKEN=')) {
  $content = [regex]::Replace($content, '(?m)^MAG_GITEA_RUNNER_TOKEN=.*$', $newLine, 'Multiline')
} else {
  $content = $content.TrimEnd("`r", "`n") + "`n" + $newLine + "`n"
}
[IO.File]::WriteAllText((Resolve-Path $EnvFile), $content, (New-Object System.Text.UTF8Encoding($false)))

docker compose -f $ComposeFile --env-file $EnvFile --profile devops up -d mag-gitea-runner
if ($LASTEXITCODE -ne 0) { throw "mag-gitea-runner 启动失败" }

Write-Host "[5/5] 完成。推送本地仓库：" -ForegroundColor Green
Write-Host @"
  git remote set-url origin $GiteaUrl/$OrgName/$RepoName.git
  git push -u origin <当前分支>          # 凭据：$AdminUser / <你设置的口令>

后续：
  - CI 见 .github/workflows/ci.yml（Gitea Actions 兼容；后端 job 建议 runs-on: java，
    并在 job env 加 GITHUB_SERVER_URL: http://mag-gitea:3000 以适配容器内 checkout）
  - 镜像推送目标：$GiteaUrl 同机 registry http://127.0.0.1:5000
    （部署侧 MAG_IMAGE_PREFIX=127.0.0.1:5000/mag-stack + MAG_SERVER_TAG 切版本即回滚）
  - 镜像保留策略：powershell -File scripts/registry_retention.ps1 -InstallTask
  - Registry 查看页：http://127.0.0.1:5001
"@