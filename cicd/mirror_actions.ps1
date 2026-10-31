# ============================================================================
# 离线 Actions 镜像（cicd/ 目录：CD 补充产物；CI workflow 本体在 .github/workflows/）
#
# 作用：把 workflow 依赖的 action 仓库从 github.com 镜像到本地 Gitea 的 actions
# 组织，然后将 Gitea 切到 DEFAULT_ACTIONS_URL=self —— 离线/弱网环境下 CI 不再
# 依赖 github.com 可达。
#
# 用法（仓库根目录，需先跑过 scripts/gitea_init.ps1）：
#   镜像四个常用 action（checkout/setup-java/setup-node/cache，取 v4 tag）：
#     powershell -File cicd/mirror_actions.ps1 -AdminPassword '<口令>'
#   镜像并直接切换 self 模式（写 .env 后重建 mag-gitea）：
#     powershell -File cicd/mirror_actions.ps1 -AdminPassword '<口令>' -SetSelf
#   追加其他 action（如 actions/upload-artifact）：
#     … -Actions checkout,upload-artifact
# 回退公网模式：从 .env 删掉 MAG_GITEA_ACTIONS_URL 行，up -d mag-gitea
# ============================================================================
param(
  [Parameter(Mandatory = $true)][string]$AdminPassword,
  [string]$AdminUser = "magadmin",
  [string]$GiteaUrl = "http://127.0.0.1:3300",
  [string[]]$Actions = @("checkout", "setup-java", "setup-node", "cache"),
  [switch]$SetSelf,
  [string]$ComposeFile = "script/docker/docker-compose.mag-stack.yml",
  [string]$EnvFile = "script/docker/.env"
)
$ErrorActionPreference = "Stop"

# --- 等待 Gitea 就绪 ---
$ready = $false
$deadline = (Get-Date).AddSeconds(60)
while (-not $ready -and (Get-Date) -lt $deadline) {
  try { $null = Invoke-RestMethod -Uri "$GiteaUrl/api/healthz" -TimeoutSec 3; $ready = $true }
  catch { Start-Sleep -Seconds 3 }
}
if (-not $ready) { throw "mag-gitea 未就绪，请先执行 scripts/gitea_init.ps1" }

$auth = "Basic " + [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes("${AdminUser}:${AdminPassword}"))
$headers = @{ Authorization = $auth }

# --- 建 actions 组织（已存在则跳过） ---
try {
  $null = Invoke-RestMethod -Method Post -Uri "$GiteaUrl/api/v1/orgs" -Headers $headers `
    -ContentType "application/json" -Body (@{ username = "actions" } | ConvertTo-Json)
  Write-Host "已创建组织 actions"
} catch { Write-Warning "组织 actions 已存在或创建失败，继续。" }

# --- 逐个镜像：gitea.com（Gitea 官方 action 镜像，内网可达）全量 mirror →
#     清理 refs/pull → push 到本地 Gitea ---
# 注：github.com 在内网通常不可达（2026-10-31 实测 443 被拒），gitea.com 维护了
# 同名官方镜像（https://gitea.com/actions/...），作为拉取源。
# （refs/pull/* 为 GitHub PR 只读引用，Gitea 拒收，push --mirror 前必须删除）
$encoded = [uri]::EscapeDataString($AdminPassword)
foreach ($name in $Actions) {
  Write-Host "镜像 actions/$name ..." -ForegroundColor Cyan
  # 先建空仓库：Gitea 组织默认禁止 push-to-create（403），必须先建再推
  try {
    $null = Invoke-RestMethod -Method Post -Uri "$GiteaUrl/api/v1/orgs/actions/repos" -Headers $headers `
      -ContentType "application/json" -Body (@{ name = $name; private = $true; auto_init = $false } | ConvertTo-Json)
    Write-Host "  已创建空仓库 actions/$name"
  } catch { Write-Warning "仓库 actions/$name 已存在或创建失败，继续。" }
  $tmp = Join-Path $env:TEMP "mag-mirror-$name"
  if (Test-Path $tmp) { Remove-Item -Recurse -Force $tmp }
  git clone --quiet --mirror "https://gitea.com/actions/$name.git" $tmp
  if ($LASTEXITCODE -ne 0) { throw "clone actions/$name 失败（检查 gitea.com 可达性）" }
  git -C $tmp for-each-ref --format="%(refname)" refs/pull |
    ForEach-Object { git -C $tmp update-ref -d $_ }
  git -C $tmp push --quiet --mirror "http://${AdminUser}:${encoded}@127.0.0.1:3300/actions/$name.git"
  if ($LASTEXITCODE -ne 0) { throw "push actions/$name 到本地 Gitea 失败" }
  Remove-Item -Recurse -Force $tmp
  Write-Host "  完成：$GiteaUrl/actions/$name"
}

# --- 可选：切换 self 模式 ---
# 无损回写：UTF-8 读写只替换/追加 URL 行（勿用 Set-Content -Encoding ASCII，
# 会把 .env 中文注释打码并丢行，gitea_init.ps1 曾因此毁坏 .env）
if ($SetSelf) {
  $content = [IO.File]::ReadAllText((Resolve-Path $EnvFile))
  if ([regex]::IsMatch($content, '(?m)^MAG_GITEA_ACTIONS_URL=')) {
    $content = [regex]::Replace($content, '(?m)^MAG_GITEA_ACTIONS_URL=.*$', 'MAG_GITEA_ACTIONS_URL=self', 'Multiline')
  } else {
    $content = $content.TrimEnd("`r", "`n") + "`n" + 'MAG_GITEA_ACTIONS_URL=self' + "`n"
  }
  [IO.File]::WriteAllText((Resolve-Path $EnvFile), $content, (New-Object System.Text.UTF8Encoding($false)))
  docker compose -f $ComposeFile --env-file $EnvFile --profile devops up -d mag-gitea
  if ($LASTEXITCODE -ne 0) { throw "mag-gitea 重建失败" }
  Write-Host "已切换 MAG_GITEA_ACTIONS_URL=self 并重建 mag-gitea。" -ForegroundColor Green
} else {
  Write-Host "镜像完成。切换离线模式请重跑本脚本加 -SetSelf。"
}
