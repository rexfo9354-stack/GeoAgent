$d = $PSScriptRoot; while (-not (Test-Path (Join-Path $d 'scripts\magenv.ps1'))) { $d = Split-Path $d -Parent }
. (Join-Path $d 'scripts\magenv.ps1'); Import-MagEnv
$ErrorActionPreference = 'Stop'
$ROOT = (Get-Location).Path
$jar = Join-Path $ROOT 'RuoYi-Vue-Plus\ruoyi-admin\target\ruoyi-admin.jar'
if (-not (Test-Path $jar)) { throw "jar missing: $jar" }
docker rm -f ruoyi-server | Out-Null
$url = 'jdbc:mysql://host.docker.internal:3306/ry-vue?useUnicode=true&characterEncoding=UTF-8&connectionCollation=utf8mb4_unicode_ci&zeroDateTimeBehavior=convertToNull&useSSL=true&serverTimezone=GMT%2B8&autoReconnect=true&rewriteBatchedStatements=true&allowPublicKeyRetrieval=true&nullCatalogMeansCurrent=true'
docker run -d --name ruoyi-server --restart unless-stopped `
  -p 127.0.0.1:8080:8080 `
  --add-host localhost:host-gateway `
  -w /app `
  -e 'SPRING_DATA_REDIS_HOST=host.docker.internal' `
  -e "SPRING_DATA_REDIS_PASSWORD=$env:MAG_REDIS_PASSWORD" `
  -e "SPRING_DATASOURCE_DYNAMIC_DATASOURCE_MASTER_URL=$url" `
  -e 'SPRING_DATASOURCE_DYNAMIC_DATASOURCE_MASTER_USERNAME=root' `
  -e "SPRING_DATASOURCE_DYNAMIC_DATASOURCE_MASTER_PASSWORD=$env:MAG_DB_PASSWORD" `
  -e 'TZ=Asia/Shanghai' `
  -v "${jar}:/app/ruoyi-admin.jar" `
  eclipse-temurin:21 java -jar /app/ruoyi-admin.jar --spring.profiles.active=dev
Start-Sleep 5
docker ps --filter name=ruoyi-server --format '  {{.Names}} | {{.Ports}} | {{.Status}}'