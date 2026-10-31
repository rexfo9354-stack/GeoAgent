#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""探针：旧面写空间对象后直查 MySQL 审计表，判定旧部署 jar 是否执行 writeSpatialAudit。"""
import json
import subprocess
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
from golden_diff import OLD, http, login_old  # noqa: E402

_ROOT = next(p for p in Path(__file__).resolve().parents if (p / "scripts" / "magenv.py").exists())
sys.path.insert(0, str(_ROOT / "scripts"))
from magenv import require

DB_PASS = require("MAG_DB_PASSWORD")


def mysql(sql):
    r = subprocess.run(
        ["docker", "exec", "ruoyi-mysql", "mysql", "-uroot", "-p" + DB_PASS,
         "-D", "ry-vue", "-N", "-e", sql],
        capture_output=True, text=True, timeout=30,
    )
    if r.returncode != 0:
        raise RuntimeError(f"mysql: {r.stderr[:300]}")
    return r.stdout.strip()


auth = login_old()
geom = json.dumps({"type": "Polygon", "coordinates": [
    [[121.470, 31.230], [121.471, 31.230], [121.471, 31.231],
     [121.470, 31.231], [121.470, 31.230]]]})
body = json.dumps({"objType": "test_area", "projectId": 1,
                   "name": "probe-old-audit", "geometry": geom})
status, raw = http("POST", OLD + "/mag/spatial", auth, body)
pid = (json.loads(raw).get("data") or {}).get("id")
print(f"post status={status} id={pid}")
if not pid:
    sys.exit(1)

# PUT 一条也写审计
put = json.dumps({"id": pid, "objType": "test_area", "projectId": 1,
                  "name": "probe-old-audit-2"})
status2, raw2 = http("PUT", OLD + "/mag/spatial", auth, put)
print(f"put status={status2} code={json.loads(raw2).get('code')}")

time.sleep(0.5)
sql_rows = mysql(f"SELECT action, version FROM spatial_object_audit WHERE obj_id = {pid}")
print(f"sql_count={len(sql_rows.splitlines())} rows={sql_rows!r}")

status3, raw3 = http("GET", OLD + f"/mag/spatial/{pid}/audits", auth)
data3 = json.loads(raw3).get("data") or []
print(f"old_get_n={len(data3)}")

# 还原
mysql(f"DELETE FROM spatial_object_audit WHERE obj_id = {pid}")
mysql(f"DELETE FROM spatial_object WHERE id = {pid}")
after = mysql("SELECT COUNT(*) FROM spatial_object")
audits = mysql("SELECT COUNT(*) FROM spatial_object_audit")
print(f"cleaned id={pid} spatial={after} audits={audits}")
