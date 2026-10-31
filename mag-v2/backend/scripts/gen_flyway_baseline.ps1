### Flyway 基线再生成:现场 mysqldump --no-data → V1__baseline_schema.sql(byte-exact,免 GBK 文本管道)
###
# 用法(库结构演进被人工干预后刷基线前,先和团队确认):
#   powershell -File backend/scripts/gen_flyway_baseline.ps1
# 输出:mag-infra/src/main/resources/db/migration/V1__baseline_schema.sql(覆盖前 stash 旧文件 .bak)
param(
    [string]$Container = 'ruoyi-mysql',
    [string]$Db = 'ry-vue',
    [string]$User = 'root',
    [string]$Password = ''
)
$d = $PSScriptRoot; while (-not (Test-Path (Join-Path $d 'scripts\magenv.ps1'))) { $d = Split-Path $d -Parent }
. (Join-Path $d 'scripts\magenv.ps1'); Import-MagEnv
$ErrorActionPreference = 'Stop'
Set-Location (Join-Path $PSScriptRoot '..\..\..')
$dest = 'mag-v2\backend\mag-infra\src\main\resources\db\migration\V1__baseline_schema.sql'
if (-not $Password) { $Password = $env:MAG_DB_PASSWORD }
if (-not $Password) { throw 'MAG_DB_PASSWORD is not set (see script/docker/.env)' }

docker exec $Container sh -c "mysqldump -uroot -p'$Password' --no-data --no-tablespaces --routines --triggers --set-gtid-purged=OFF --skip-comments --default-character-set=utf8mb4 --ignore-table=${Db}.flyway_schema_history $Db > /tmp/mag_flyway_v1.sql"
if ($LASTEXITCODE -ne 0) { throw 'mysqldump(基线)失败' }
docker cp "${Container}:/tmp/mag_flyway_v1.sql" "$env:TEMP\mag_flyway_v1.sql"
docker exec $Container rm -f /tmp/mag_flyway_v1.sql
if ($LASTEXITCODE -ne 0) { throw 'docker cp 失败' }

python -c "
import io, os, re, shutil
raw = io.open(os.path.join(os.environ['TEMP'], 'mag_flyway_v1.sql'), encoding='utf-8').read()
raw = re.sub(r'DEFINER=\`[^\`]+\`@\`[^\`]+\` ', '', raw)
header = '-- Flyway 基线:ry-vue 全量结构(%d 表,快照导出;无 routines/triggers/views)\n' % raw.count('CREATE TABLE')
header += '-- 说明:仅 schema;业务数据由 bootstrap 快照恢复分离灌入(mysqldump --no-create-info)\n'
header += '-- 生成:mag-v2/backend/scripts/gen_flyway_baseline.ps1(现场 mysqldump --no-data)\n\n'
dest = 'mag-v2/backend/mag-infra/src/main/resources/db/migration/V1__baseline_schema.sql'
if os.path.exists(dest): shutil.copyfile(dest, dest + '.bak')
io.open(dest, 'w', encoding='utf-8', newline='\n').write(header + raw)
print('tables:', raw.count('CREATE TABLE'), '| size:', len(raw))
"
if ($LASTEXITCODE -ne 0) { throw '基线清洗失败' }
Write-Host "VM 基线已刷新:$dest(旧文件 .bak 备份)" -ForegroundColor Green
