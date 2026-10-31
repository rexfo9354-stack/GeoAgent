# 阶段0补充：按目录路径推导修正 package 行 + 补漏 import 重定向
$ErrorActionPreference = 'Stop'
$backend = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
$targets = @('mag-module-device','mag-module-mission','mag-module-product','mag-module-spatial','mag-module-stream','mag-infra')
$fixed = 0
foreach ($mod in $targets) {
  $dir = Join-Path $backend $mod
  if (-not (Test-Path $dir)) { continue }
  Get-ChildItem $dir -Recurse -Filter *.java | ForEach-Object {
    $rel = $_.FullName.Substring($_.FullName.IndexOf('src\main\java') + 'src\main\java\'.Length)
    $pkg = ($rel.Split('\')[0..($rel.Split('\').Length-2)]) -join '.'
    if ($pkg -eq 'java') { continue }
    $t = Get-Content $_.FullName -Raw -Encoding UTF8
    $new = [regex]::Replace($t, '(?m)^package [^;]+;', "package $pkg;")
    if ($new -ne $t) {
      [System.IO.File]::WriteAllText($_.FullName, $new, (New-Object System.Text.UTF8Encoding($false)))
      $fixed++
    }
  }
}
Write-Host "package lines fixed: $fixed"

# 补漏：MagTransferJob / MagTransferJobMapper 引用重定向（应该已由 move 脚本覆盖，这里兜底）
# MagOperatorContext 从 biz.security 迁至 mag-security 的 org.mag.security（stamp 方法由各域自行实现）
$all = Get-ChildItem $backend -Recurse -Filter *.java | Where-Object { $_.FullName -match 'src\\main\\java' }
$n = 0
foreach ($f in $all) {
  $t = Get-Content $f.FullName -Raw -Encoding UTF8
  $o = $t
  $t = $t -replace 'org\.mag\.domain\.entity\.MagTransferJob\b', 'org.mag.stream.domain.entity.MagTransferJob'
  $t = $t -replace 'org\.mag\.domain\.mapper\.MagTransferJobMapper\b', 'org.mag.stream.domain.mapper.MagTransferJobMapper'
  $t = $t -replace 'org\.mag\.biz\.security\.MagOperatorContext\b', 'org.mag.security.MagOperatorContext'
  if ($t -ne $o) { [System.IO.File]::WriteAllText($f.FullName, $t, (New-Object System.Text.UTF8Encoding($false))); $n++ }
}
Write-Host "import fixes: $n"
