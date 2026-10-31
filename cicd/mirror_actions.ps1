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

# --- 逐个镜像：github 全量 mirror → 清理 refs/pull → push 到本地 Gitea ---
# （refs/pull/* 为 GitHub PR 只读引用，Gitea 拒收，push --mirror 前必须删除）
$encoded = [uri]::EscapeDataString($AdminPassword)
foreach ($name in $Actions) {
  Write-Host "镜像 actions/$name ..." -ForegroundColor Cyan
  $tmp = Join-Path $env:TEMP "mag-mirror-$name"
  if (Test-Path $tmp) { Remove-Item -Recurse -Force $tmp }
  git clone --quiet --mirror "https://github.com/actions/$name.git" $tmp
  if ($LASTEXITCODE -ne 0) { throw "clone actions/$name 失败（检查 github.com 可达性）" }
  git -C $tmp for-each-ref --format="%(refname)" refs/pull |
    ForEach-Object { git -C $tmp update-ref -d $_ }
  git -C $tmp push --quiet --mirror "http://${AdminUser}:${encoded}@127.0.0.1:3300/actions/$name.git"
  if ($LASTEXITCODE -ne 0) { throw "push actions/$name 到本地 Gitea 失败" }
  Remove-Item -Recurse -Force $tmp
  Write-Host "  完成：$GiteaUrl/actions/$name"
}

# --- 可选：切换 self 模式 ---
if ($SetSelf) {
  $lines = @(Get-Content $EnvFile | Where-Object { $_ -notmatch '^MAG_GITEA_ACTIONS_URL=' })
  $lines += "MAG_GITEA_ACTIONS_URL=self"
  Set-Content -Path $EnvFile -Value $lines -Encoding ASCII
  docker compose -f $ComposeFile --env-file $EnvFile --profile devops up -d mag-gitea
  if ($LASTEXITCODE -ne 0) { throw "mag-gitea 重建失败" }
  Write-Host "已切换 MAG_GITEA_ACTIONS_URL=self 并重建 mag-gitea。" -ForegroundColor Green
} else {
  Write-Host "镜像完成。切换离线模式请重跑本脚本加 -SetSelf。"
}
