# ============================================================================
# 私有镜像仓库保留策略（mag-registry，registry:2.8 无内建策略，本脚本补齐）
#
# 规则（每个仓库独立计算）：
#   - 保护 tag（默认 latest/local/dev/prod）永不删除
#   - 发布 tag（v1.2.3 / 1.2.3 前缀）默认全保留；-KeepReleases N 只留最近 N 个
#   - 迭代 tag（sha-*、pr-* 等其余）按镜像构建时间留最近 -Keep 个（默认 10）
#   - 同 digest 被保留 tag 引用时不删（避免 v0.2.0 与 sha-abc 同镜像时误伤）
#   - -Gc：清理后停容器跑离线垃圾回收，真正释放磁盘（约 10-30s 停机窗口）
#
# 用法（仓库根目录）：
#   手动清理并回收磁盘：powershell -File scripts/registry_retention.ps1 -Gc
#   只清理不回收（不停止服务）：powershell -File scripts/registry_retention.ps1
#   注册每日 03:30 自动任务：powershell -File scripts/registry_retention.ps1 -InstallTask
#   查看会删什么（不删）：-Keep 3 -KeepReleases 5 试参数看输出
# ============================================================================
param(
  [string]$RegistryUrl = "http://127.0.0.1:5000",
  [string[]]$Repositories = @(),          # 空 = 全部仓库
  [int]$Keep = 10,                         # 迭代 tag（sha-*/pr-*）保留数
  [int]$KeepReleases = 0,                  # v* 发布 tag 保留数；0 = 全保留
  [string[]]$Preserve = @("latest", "local", "dev", "prod"),
  [switch]$Gc,                             # 清理后执行离线 GC
  [switch]$InstallTask,                    # 注册每日 03:30 计划任务
  [string]$RegistryContainer = "mag-registry",
  [string]$RegistryVolume = "mag-stack_mag-registry-data",
  [string]$RegistryImage = "registry:2.8.3"
)
$ErrorActionPreference = "Stop"

# 同一 Accept 集用于 manifest 读取与 DELETE（registry:2.8 删除时要求匹配媒体类型）
$Accept = "application/vnd.docker.distribution.manifest.v2+json," `
  + "application/vnd.oci.image.manifest.v1+json," `
  + "application/vnd.docker.distribution.manifest.list.v2+json," `
  + "application/vnd.oci.image.index.v1+json"

function Get-TagInfo([string]$Repo, [string]$Tag) {
  # manifest → config blob → created；list/index 取首个子 manifest
  $m = Invoke-WebRequest -Uri "$RegistryUrl/v2/$Repo/manifests/$Tag" -Headers @{ Accept = $Accept } -UseBasicParsing
  $digest = $m.Headers["Docker-Content-Digest"]
  $man = $m.Content | ConvertFrom-Json
  if ($man.manifests) {
    $child = $man.manifests[0].digest
    $m2 = Invoke-WebRequest -Uri "$RegistryUrl/v2/$Repo/manifests/$child" -Headers @{ Accept = $Accept } -UseBasicParsing
    $man = $m2.Content | ConvertFrom-Json
  }
  $created = [datetime]::MinValue
  if ($man.config -and $man.config.digest) {
    $cfg = Invoke-RestMethod -Uri "$RegistryUrl/v2/$Repo/blobs/$($man.config.digest)"
    $created = [datetime]$cfg.created
  }
  [pscustomobject]@{ tag = $Tag; created = $created; digest = $digest }
}

$repos = if ($Repositories) { $Repositories }
else { (Invoke-RestMethod -Uri "$RegistryUrl/v2/_catalog?n=1000").repositories }
if (-not $repos) { Write-Host "registry 无仓库，结束。"; return }

$deletedCount = 0
foreach ($repo in $repos) {
  $tags = (Invoke-RestMethod -Uri "$RegistryUrl/v2/$Repo/tags/list?n=1000").tags
  if (-not $tags) { continue }

  $items = @()
  foreach ($t in $tags) {
    if ($Preserve -contains $t) { continue }
    $items += Get-TagInfo $repo $t
  }

  $isRelease = '^v?\d+\.\d+\.\d+'
  $releases = @($items | Where-Object { $_.tag -match $isRelease })
  $iters = @($items | Where-Object { $_.tag -notmatch $isRelease })
  $keepIter = @($iters | Sort-Object created -Descending | Select-Object -First $Keep)
  $keepRel = if ($KeepReleases -gt 0) { @($releases | Sort-Object created -Descending | Select-Object -First $KeepReleases) } else { $releases }

  # digest 保护：被保留 tag 引用的 manifest 不删（同镜像双 tag 场景）
  $keepTags = @($keepIter | ForEach-Object tag) + @($keepRel | ForEach-Object tag) + $Preserve
  $keepDigests = @($items | Where-Object { $keepTags -contains $_.tag } | ForEach-Object digest | Select-Object -Unique)
  $drop = @($items | Where-Object {
      $keepTags -notcontains $_.tag -and $keepDigests -notcontains $_.digest
    } | Sort-Object digest -Unique)

  Write-Host ""
  Write-Host "仓库 $repo：共 $($tags.Count) tag，保留 $($keepTags.Count)，清理 $($drop.Count)"
  if ($drop.Count -gt 0) {
    $drop | ForEach-Object {
      try {
        Invoke-WebRequest -Method Delete -Uri "$RegistryUrl/v2/$repo/manifests/$($_.digest)" `
          -Headers @{ Accept = $Accept } -UseBasicParsing | Out-Null
        Write-Host "  删除 $($_.tag)  [$($_.digest.Substring(0, 19))...]"
        $script:deletedCount++
      } catch { Write-Warning "  删除失败 $($_.tag)：$($_.Exception.Message)" }
    }
  }
}

Write-Host ""
if ($deletedCount -gt 0 -and $Gc) {
  Write-Host "离线垃圾回收（$RegistryContainer 停机 10-30s）..."
  docker stop $RegistryContainer | Out-Null
  if ($LASTEXITCODE -ne 0) { docker start $RegistryContainer; throw "registry 停止失败" }
  docker run --rm -v "${RegistryVolume}:/var/lib/registry" $RegistryImage `
    garbage-collect /etc/docker/registry/config.yml
  if ($LASTEXITCODE -ne 0) { Write-Warning "GC 返回非零，检查输出" }
  docker start $RegistryContainer | Out-Null
  Write-Host "GC 完成，registry 已重启。共删除 $deletedCount 个 tag。"
} elseif ($deletedCount -gt 0) {
  Write-Host "已标记删除 $deletedCount 个 tag（磁盘未回收）。加 -Gc 执行垃圾回收。"
} else {
  Write-Host "无可清理项。"
}

if ($InstallTask) {
  $cmd = "powershell.exe -NoProfile -ExecutionPolicy Bypass -File `"$PSCommandPath`" -Keep $Keep -KeepReleases $KeepReleases -Gc"
  schtasks /Create /F /TN "MAG-Registry-Retention" /SC DAILY /ST 03:30 /TR $cmd | Out-Null
  if ($LASTEXITCODE -eq 0) { Write-Host "已注册计划任务 MAG-Registry-Retention（每日 03:30：清理 + GC）" }
  else { Write-Warning "计划任务注册失败，请手动执行：$cmd" }
}
