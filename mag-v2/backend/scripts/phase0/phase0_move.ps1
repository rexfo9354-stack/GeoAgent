# mag-stack 阶段0 · 模块化搬迁脚本（边界立住，仍一个 mag-server）
# 见 mag-v2/docs/PHASE0_NOTES.md。可重复执行（幂等）。
$ErrorActionPreference = 'Stop'
$backend = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)

# className -> @{module=..; pkg=..; src=..} ; src: biz|stream|infra
$moves = @{
  # ---- device ----
  'MagDevice'                 = @{module='mag-module-device'; pkg='org.mag.device.entity'; src='biz'}
  'MagDeviceCert'             = @{module='mag-module-device'; pkg='org.mag.device.entity'; src='biz'}
  'MagDeviceGroup'            = @{module='mag-module-device'; pkg='org.mag.device.entity'; src='biz'}
  'MagGwConnection'           = @{module='mag-module-device'; pkg='org.mag.device.entity'; src='biz'}
  'MagDeviceMapper'           = @{module='mag-module-device'; pkg='org.mag.device.mapper'; src='biz'}
  'MagDeviceCertMapper'       = @{module='mag-module-device'; pkg='org.mag.device.mapper'; src='biz'}
  'MagDeviceGroupMapper'      = @{module='mag-module-device'; pkg='org.mag.device.mapper'; src='biz'}
  'MagGwConnectionMapper'     = @{module='mag-module-device'; pkg='org.mag.device.mapper'; src='biz'}
  'MagDeviceService'          = @{module='mag-module-device'; pkg='org.mag.device.service'; src='biz'}
  'MagDeviceGroupService'     = @{module='mag-module-device'; pkg='org.mag.device.service'; src='biz'}
  'MagDeviceController'       = @{module='mag-module-device'; pkg='org.mag.device.controller'; src='biz'}
  'MagDeviceGroupController'  = @{module='mag-module-device'; pkg='org.mag.device.controller'; src='biz'}
  'MagCertController'         = @{module='mag-module-device'; pkg='org.mag.device.controller'; src='biz'}
  'MagGwController'           = @{module='mag-module-device'; pkg='org.mag.device.controller'; src='biz'}
  # ---- mission ----
  'MagMission'                = @{module='mag-module-mission'; pkg='org.mag.mission.entity'; src='biz'}
  'MagMissionPlan'            = @{module='mag-module-mission'; pkg='org.mag.mission.entity'; src='biz'}
  'MagMissionReview'          = @{module='mag-module-mission'; pkg='org.mag.mission.entity'; src='biz'}
  'MagMissionTransitionRequest'=@{module='mag-module-mission'; pkg='org.mag.mission.entity'; src='biz'}
  'MagMissionMapper'          = @{module='mag-module-mission'; pkg='org.mag.mission.mapper'; src='biz'}
  'MagMissionPlanMapper'      = @{module='mag-module-mission'; pkg='org.mag.mission.mapper'; src='biz'}
  'MagMissionReviewMapper'    = @{module='mag-module-mission'; pkg='org.mag.mission.mapper'; src='biz'}
  'MagMissionService'         = @{module='mag-module-mission'; pkg='org.mag.mission.service'; src='biz'}
  'MagMissionStateService'    = @{module='mag-module-mission'; pkg='org.mag.mission.service'; src='biz'}
  'MagMissionController'      = @{module='mag-module-mission'; pkg='org.mag.mission.controller'; src='biz'}
  'MagPlanController'         = @{module='mag-module-mission'; pkg='org.mag.mission.controller'; src='biz'}
  'MagMissionValidateRouteRequest'=@{module='mag-module-mission'; pkg='org.mag.mission.vo'; src='biz'}
  'MagPlanValidateVo'         = @{module='mag-module-mission'; pkg='org.mag.mission.vo'; src='biz'}
  'MagGatewayMissionClient'   = @{module='mag-module-mission'; pkg='org.mag.mission.infra'; src='biz'}
  # ---- product ----
  'MagProdJob'                = @{module='mag-module-product'; pkg='org.mag.product.entity'; src='biz'}
  'MagProdNode'               = @{module='mag-module-product'; pkg='org.mag.product.entity'; src='biz'}
  'MagMapProduct'             = @{module='mag-module-product'; pkg='org.mag.product.entity'; src='biz'}
  'MagDataSource'             = @{module='mag-module-product'; pkg='org.mag.product.entity'; src='biz'}
  'MagCalibCoeff'             = @{module='mag-module-product'; pkg='org.mag.product.entity'; src='biz'}
  'MagProdJobMapper'          = @{module='mag-module-product'; pkg='org.mag.product.mapper'; src='biz'}
  'MagProdNodeMapper'         = @{module='mag-module-product'; pkg='org.mag.product.mapper'; src='biz'}
  'MagMapProductMapper'       = @{module='mag-module-product'; pkg='org.mag.product.mapper'; src='biz'}
  'MagDataSourceMapper'       = @{module='mag-module-product'; pkg='org.mag.product.mapper'; src='biz'}
  'MagCalibCoeffMapper'       = @{module='mag-module-product'; pkg='org.mag.product.mapper'; src='biz'}
  'MagProdJobActionService'   = @{module='mag-module-product'; pkg='org.mag.product.service'; src='biz'}
  'MagMapProdService'         = @{module='mag-module-product'; pkg='org.mag.product.service'; src='biz'}
  'MagMapProdStateService'    = @{module='mag-module-product'; pkg='org.mag.product.service'; src='biz'}
  'MagDataSourceService'      = @{module='mag-module-product'; pkg='org.mag.product.service'; src='biz'}
  'MagProdController'         = @{module='mag-module-product'; pkg='org.mag.product.controller'; src='biz'}
  'MagProdJobController'      = @{module='mag-module-product'; pkg='org.mag.product.controller'; src='biz'}
  'MagMapProdController'      = @{module='mag-module-product'; pkg='org.mag.product.controller'; src='biz'}
  'MagDataSourceController'   = @{module='mag-module-product'; pkg='org.mag.product.controller'; src='biz'}
  'MagCalibController'        = @{module='mag-module-product'; pkg='org.mag.product.controller'; src='biz'}
  'MagAlgoController'         = @{module='mag-module-product'; pkg='org.mag.product.controller'; src='biz'}
  'MagDataController'         = @{module='mag-module-product'; pkg='org.mag.product.controller'; src='biz'}
  # ---- spatial ----
  'MagSpatialObject'          = @{module='mag-module-spatial'; pkg='org.mag.spatial.entity'; src='biz'}
  'MagSpatialObjectAudit'     = @{module='mag-module-spatial'; pkg='org.mag.spatial.entity'; src='biz'}
  'MagNavResult'              = @{module='mag-module-spatial'; pkg='org.mag.spatial.entity'; src='biz'}
  'MagCoverageCell'           = @{module='mag-module-spatial'; pkg='org.mag.spatial.entity'; src='biz'}
  'MagGisTypeDict'            = @{module='mag-module-spatial'; pkg='org.mag.spatial.entity'; src='biz'}
  'MagSpatialObjectMapper'    = @{module='mag-module-spatial'; pkg='org.mag.spatial.mapper'; src='biz'}
  'MagSpatialObjectAuditMapper'=@{module='mag-module-spatial'; pkg='org.mag.spatial.mapper'; src='biz'}
  'MagNavResultMapper'        = @{module='mag-module-spatial'; pkg='org.mag.spatial.mapper'; src='biz'}
  'MagCoverageCellMapper'     = @{module='mag-module-spatial'; pkg='org.mag.spatial.mapper'; src='biz'}
  'MagGisTypeDictMapper'      = @{module='mag-module-spatial'; pkg='org.mag.spatial.mapper'; src='biz'}
  'MagSysDictSyncMapper'      = @{module='mag-module-spatial'; pkg='org.mag.spatial.mapper'; src='biz'}
  'MagSpatialService'         = @{module='mag-module-spatial'; pkg='org.mag.spatial.service'; src='biz'}
  'MagSpatialConflictService' = @{module='mag-module-spatial'; pkg='org.mag.spatial.service'; src='biz'}
  'MagNavService'             = @{module='mag-module-spatial'; pkg='org.mag.spatial.service'; src='biz'}
  'MagCoverageService'        = @{module='mag-module-spatial'; pkg='org.mag.spatial.service'; src='biz'}
  'MagGisTreeService'         = @{module='mag-module-spatial'; pkg='org.mag.spatial.service'; src='biz'}
  'MagGisTypeCatalogService'  = @{module='mag-module-spatial'; pkg='org.mag.spatial.service'; src='biz'}
  'MagGisTypeDictSyncService' = @{module='mag-module-spatial'; pkg='org.mag.spatial.service'; src='biz'}
  'MagSpatialController'      = @{module='mag-module-spatial'; pkg='org.mag.spatial.controller'; src='biz'}
  'MagCoverageController'     = @{module='mag-module-spatial'; pkg='org.mag.spatial.controller'; src='biz'}
  'MagNavController'          = @{module='mag-module-spatial'; pkg='org.mag.spatial.controller'; src='biz'}
  'MagGisController'          = @{module='mag-module-spatial'; pkg='org.mag.spatial.controller'; src='biz'}
  'MagPostgisConfiguration'   = @{module='mag-module-spatial'; pkg='org.mag.spatial.infra'; src='biz'}
  'MagPostgisSpatialService'  = @{module='mag-module-spatial'; pkg='org.mag.spatial.infra'; src='biz'}
  'MagPostgisSyncService'     = @{module='mag-module-spatial'; pkg='org.mag.spatial.infra'; src='biz'}
  'MagGeoServerReloadService' = @{module='mag-module-spatial'; pkg='org.mag.spatial.infra'; src='biz'}
  'MagGisBootstrapVo'         = @{module='mag-module-spatial'; pkg='org.mag.spatial.vo'; src='biz'}
  'MagGisTypeCatalogVo'       = @{module='mag-module-spatial'; pkg='org.mag.spatial.vo'; src='biz'}
  'MagSpatialConflictItemVo'  = @{module='mag-module-spatial'; pkg='org.mag.spatial.vo'; src='biz'}
  'MagSpatialConflictRequest' = @{module='mag-module-spatial'; pkg='org.mag.spatial.vo'; src='biz'}
  'MagSpatialConflictVo'      = @{module='mag-module-spatial'; pkg='org.mag.spatial.vo'; src='biz'}
  # ---- stream/(telemetry) 自有 domain 挪进模块内包 ----
  'SysDeviceTelemetry'        = @{module='mag-module-stream'; pkg='org.mag.stream.domain.entity'; src='stream'}
  'SysDeviceTelemetryMapper'  = @{module='mag-module-stream'; pkg='org.mag.stream.domain.mapper'; src='stream'}
  # transfer_job 实体迁回遥测域（stream 模块）
  'MagTransferJob'            = @{module='mag-module-stream'; pkg='org.mag.stream.domain.entity'; src='biz'}
  'MagTransferJobMapper'      = @{module='mag-module-stream'; pkg='org.mag.stream.domain.mapper'; src='biz'}
  'MagTransferController'     = @{module='mag-module-stream'; pkg='org.mag.stream.controller'; src='biz'}
  # ---- 共享只读分页查询 → mag-infra（技术设施） ----
  'MagPageMapper'             = @{module='mag-infra'; pkg='org.mag.framework.mybatis.mapper'; src='biz'}
}

# 找源文件
function Find-Source($className, $srcKind) {
  $roots = @()
  if ($srcKind -eq 'biz')    { $roots += Join-Path $backend 'mag-module-biz\src' }
  if ($srcKind -eq 'stream') { $roots += Join-Path $backend 'mag-module-stream\src' }
  if ($srcKind -eq 'infra')  { $roots += Join-Path $backend 'mag-infra\src' }
  foreach ($r in $roots) {
    $hit = Get-ChildItem $r -Recurse -Filter "$className.java" -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($hit) { return $hit }
  }
  return $null
}

$moved = 0; $missing = @()
foreach ($name in $moves.Keys) {
  $m = $moves[$name]
  $srcFile = Find-Source $name $m.src
  if (-not $srcFile) { $missing += $name; continue }
  $rel = $m.pkg -replace '\.', '\'
  $destDir = Join-Path $backend ($m.module + '\src\main\java\' + $rel)
  New-Item -ItemType Directory -Force -Path $destDir | Out-Null
  $dest = Join-Path $destDir ($name + '.java')
  $content = Get-Content $srcFile.FullName -Raw -Encoding UTF8
  # 重写 package 行（保留其他内容不变）
  $content = $content -replace '(?m)^package [^;]+;', "package $($m.pkg);"
  [System.IO.File]::WriteAllText($dest, $content, (New-Object System.Text.UTF8Encoding($false)))
  Remove-Item $srcFile.FullName -Force
  $moved++
}
Write-Host "moved=$moved missing=$($missing -join ',')"

# 全库 import/FQN 重定向：org.mag.domain.(entity|mapper|vo).<移动的类> / org.mag.biz.(service|controller|infra).<移动的类>
$allFiles = Get-ChildItem (Join-Path $backend '.') -Recurse -Filter *.java | Where-Object { $_.FullName -match 'src\\main\\java' }
$entitySet  = ($moves.GetEnumerator() | Where-Object { $_.Value.pkg -match '\.entity$' } | ForEach-Object { $_.Key }) -join '|'
$mapperSet  = ($moves.GetEnumerator() | Where-Object { $_.Value.pkg -match '\.mapper$' } | ForEach-Object { $_.Key }) -join '|'
$voSet      = ($moves.GetEnumerator() | Where-Object { $_.Value.pkg -match '\.vo$' }    | ForEach-Object { $_.Key }) -join '|'
$serviceSet = ($moves.GetEnumerator() | Where-Object { $_.Value.pkg -match '\.(service|infra)$' -and $_.Key -ne 'MagPageMapper' } | ForEach-Object { $_.Key }) -join '|'
$ctlSet     = ($moves.GetEnumerator() | Where-Object { $_.Value.pkg -match '\.controller$' } | ForEach-Object { $_.Key }) -join '|'
$pairs = @(
  @{ pat = "org\.mag\.domain\.entity\.($entitySet)\b";            rep = { param($x) $moves[$x.Groups[1].Value].pkg + '.' + $x.Groups[1].Value } },
  @{ pat = "org\.mag\.domain\.mapper\.($mapperSet)\b";            rep = { param($x) $moves[$x.Groups[1].Value].pkg + '.' + $x.Groups[1].Value } },
  @{ pat = "org\.mag\.domain\.vo\.($voSet)\b";                    rep = { param($x) $moves[$x.Groups[1].Value].pkg + '.' + $x.Groups[1].Value } },
  @{ pat = "org\.mag\.biz\.service\.($serviceSet)\b";             rep = { param($x) $moves[$x.Groups[1].Value].pkg + '.' + $x.Groups[1].Value } },
  @{ pat = "org\.mag\.biz\.infra\.($serviceSet)\b";               rep = { param($x) $moves[$x.Groups[1].Value].pkg + '.' + $x.Groups[1].Value } },
  @{ pat = "org\.mag\.biz\.controller\.($ctlSet)\b";              rep = { param($x) $moves[$x.Groups[1].Value].pkg + '.' + $x.Groups[1].Value } }
)
$changed = 0
foreach ($f in $allFiles) {
  $t = Get-Content $f.FullName -Raw -Encoding UTF8
  $orig = $t
  foreach ($p in $pairs) {
    $t = [regex]::Replace($t, $p.pat, $p.rep)
  }
  if ($t -ne $orig) {
    [System.IO.File]::WriteAllText($f.FullName, $t, (New-Object System.Text.UTF8Encoding($false)))
    $changed++
  }
}
Write-Host "imports rewritten in $changed files"
