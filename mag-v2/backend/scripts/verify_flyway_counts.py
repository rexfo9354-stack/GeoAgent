# -*- coding: utf-8 -*-
# verify_flyway_counts.py — Flyway 新库闭环后的数据一致性对账
# 用途:演练位(嵌套 Docker,DOCKER_HOST=tcp://127.0.0.1:2378)空库 MIGRATE + data-only 重放后,
#      与本机 ry-vue 逐表 COUNT(*) 对账;预期 diff=0(141 业务表中所有非空表行数一致)。
#      表清单动态取 information_schema,排除 flyway_schema_history。
# 运行:python verify_flyway_counts.py(两边 daemon 各需有名为 ruoyi-mysql 的容器)
import io, shutil, subprocess
from pathlib import Path
import sys
_ROOT = next(p for p in Path(__file__).resolve().parents if (p / "scripts" / "magenv.py").exists())
sys.path.insert(0, str(_ROOT / "scripts"))
from magenv import require
DB_PASS = require("MAG_DB_PASSWORD")
DOCKER = shutil.which('docker') or r'C:\Program Files\Docker\Docker\resources\bin\docker.exe'

LOCAL_DH = [DOCKER]
TGT_DH  = [DOCKER, '-H', 'tcp://127.0.0.1:2378']
TMPQ = r'D:\UE_Temp\opencode\cnt.sql'
TMPO = r'D:\UE_Temp\opencode\cnt.sql.out'

gen_sql = ("SELECT CONCAT('SELECT ''', t.table_name, ''' name, COUNT(*) c FROM `ry-vue`.`', t.table_name, '` "
           "HAVING c > 0;') FROM information_schema.TABLES t WHERE t.table_schema='ry-vue' AND t.table_name <> 'flyway_schema_history';\n")
_io = io.open(TMPQ, 'w', encoding='ascii'); _io.write(gen_sql); _io.close()

def mysql_out(dh, qfile_in_container):
    subprocess.run(dh + ['cp', TMPQ, 'ruoyi-mysql:/tmp/gen.sql'], capture_output=True)
    r = subprocess.run(dh + ['exec', 'ruoyi-mysql', 'sh', '-c',
        f"mysql -uroot -p{DB_PASS} --skip-column-names < /tmp/gen.sql > /tmp/big.sql 2>/dev/null; "
        f"mysql -uroot -p{DB_PASS} --default-character-set=utf8mb4 --skip-column-names < /tmp/big.sql > /tmp/big.out 2>/dev/null; "
        "cp /tmp/big.out /tmp/final.out; rm -f /tmp/gen.sql /tmp/big.sql /tmp/big.out"], capture_output=True)
    if r.returncode != 0: print('exec failed', r.stderr[:200])
    subprocess.run(dh + ['cp', 'ruoyi-mysql:/tmp/final.out', TMPO], capture_output=True)
    lines = open(TMPO, 'rb').read().decode('utf-8', errors='replace').splitlines()
    subprocess.run(dh + ['exec', 'ruoyi-mysql', 'sh', '-c', 'rm -f /tmp/final.out'], capture_output=True)
    return sorted(lines)

local_rows = mysql_out(LOCAL_DH, 'gen.sql')
fresh_rows = mysql_out(TGT_DH,  'gen.sql')
print('local non-empty tables:', len(local_rows), '| fresh non-empty tables:', len(fresh_rows))
diff = [l for l in local_rows if l not in fresh_rows] + [l for l in fresh_rows if l not in local_rows]
print('diff lines:', len(diff))
o = io.open(r'D:\UE_Temp\opencode\cnt_diff.txt', 'w', encoding='utf-8')
for l in diff: o.write(l + '\n')
o.close()
print('sample local:', local_rows[:3])
