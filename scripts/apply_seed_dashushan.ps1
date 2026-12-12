# 大蜀山作业区种子：按领域库分别灌入
$ErrorActionPreference = 'Continue'
$Root = Split-Path -Parent $PSScriptRoot
$EnvFile = Join-Path $Root 'script\docker\.env'
$Dir = Join-Path $Root 'sql\_bootstrap'

function Read-EnvVal([string]$key) {
  foreach ($line in Get-Content $EnvFile) {
    if ($line -match ("^\s*" + [regex]::Escape($key) + "=(.*)$")) {
      return $Matches[1].Trim().Trim('"').Trim("'")
    }
  }
  return $null
}

function Test-Mysql([string]$User, [string]$Pass) {
  if ([string]::IsNullOrWhiteSpace($Pass)) { return $false }
  $null = docker exec -e ("MYSQL_PWD={0}" -f $Pass) $script:cid mysql "-u$User" -e "SELECT 1" 2>&1
  return ($LASTEXITCODE -eq 0)
}

function Invoke-MysqlFile([string]$User, [string]$Pass, [string]$SqlPath) {
  $name = Split-Path $SqlPath -Leaf
  docker cp $SqlPath "$($script:cid):/tmp/$name" | Out-Null
  $out = docker exec -e ("MYSQL_PWD={0}" -f $Pass) $script:cid mysql --default-character-set=utf8mb4 "-u$User" -e "source /tmp/$name" 2>&1
  $code = $LASTEXITCODE
  if ($out) { $out | ForEach-Object { Write-Host $_ } }
  return [int]$code
}

if (-not (Test-Path $EnvFile)) { throw "missing $EnvFile" }
$script:cid = (docker ps --format '{{.Names}}' | Where-Object { $_ -match 'mysql' } | Select-Object -First 1)
if (-not $script:cid) { throw 'ruoyi-mysql container not found' }

$spatialUser = Read-EnvVal 'MAG_SPATIAL_USER'; if (-not $spatialUser) { $spatialUser = 'mag_spatial_w' }
$spatialPass = Read-EnvVal 'MAG_SPATIAL_PASSWORD'
$identityUser = Read-EnvVal 'MAG_IDENTITY_USER'; if (-not $identityUser) { $identityUser = 'mag_identity_w' }
$identityPass = Read-EnvVal 'MAG_IDENTITY_PASSWORD'
$deviceUser = Read-EnvVal 'MAG_DEVICE_USER'; if (-not $deviceUser) { $deviceUser = 'mag_device_w' }
$devicePass = Read-EnvVal 'MAG_DEVICE_PASSWORD'
$missionUser = Read-EnvVal 'MAG_MISSION_USER'; if (-not $missionUser) { $missionUser = 'mag_mission_w' }
$missionPass = Read-EnvVal 'MAG_MISSION_PASSWORD'
$migratorPass = Read-EnvVal 'MAG_MIGRATOR_PASSWORD'
$rootPass = Read-EnvVal 'MAG_DB_PASSWORD'

Write-Host '--- probe ---'
$okSpatial = Test-Mysql $spatialUser $spatialPass
$okIdentity = Test-Mysql $identityUser $identityPass
$okDevice = Test-Mysql $deviceUser $devicePass
$okMission = Test-Mysql $missionUser $missionPass
$okMigrator = Test-Mysql 'mag_migrator' $migratorPass
$okRoot = Test-Mysql 'root' $rootPass
Write-Host ("spatial={0} identity={1} device={2} mission={3} migrator={4} root={5}" -f $okSpatial,$okIdentity,$okDevice,$okMission,$okMigrator,$okRoot)

# 阶段0 后表已分库：始终按领域账号分文件灌入（seed_dashushan.sql 仅作 ry-vue 单体兼容参考）
if (-not $okSpatial) { throw 'mag_spatial_w unavailable' }
Write-Host ("apply spatial as {0}" -f $spatialUser)
$rc = Invoke-MysqlFile $spatialUser $spatialPass (Join-Path $Dir 'seed_dashushan_spatial.sql')
if ($rc -ne 0) { throw 'spatial seed failed' }

if ($okIdentity) {
  Write-Host ("apply project as {0}" -f $identityUser)
  $rc = Invoke-MysqlFile $identityUser $identityPass (Join-Path $Dir 'seed_dashushan_project.sql')
  if ($rc -ne 0) { Write-Warning 'project seed failed' }
} elseif ($okMigrator) {
  Write-Host 'apply project as mag_migrator'
  Invoke-MysqlFile 'mag_migrator' $migratorPass (Join-Path $Dir 'seed_dashushan_project.sql') | Out-Null
} else { Write-Warning 'skip project' }

if ($okDevice) {
  Write-Host ("apply device as {0}" -f $deviceUser)
  $rc = Invoke-MysqlFile $deviceUser $devicePass (Join-Path $Dir 'seed_dashushan_device.sql')
  if ($rc -ne 0) { Write-Warning 'device seed failed' }
} else { Write-Warning 'skip device' }

if ($okMission) {
  Write-Host ("apply mission as {0}" -f $missionUser)
  $rc = Invoke-MysqlFile $missionUser $missionPass (Join-Path $Dir 'seed_dashushan_mission.sql')
  if ($rc -ne 0) { Write-Warning 'mission seed failed' }
} else { Write-Warning 'skip mission' }

Write-Host '--- verify spatial ---'
if ($okSpatial) {
  docker exec -e ("MYSQL_PWD={0}" -f $spatialPass) $script:cid mysql --default-character-set=utf8mb4 "-u$spatialUser" -N -e "SELECT id, obj_type, name, code FROM mag_spatial.spatial_object WHERE project_id=7 ORDER BY id;"
}
Write-Host 'DONE'
