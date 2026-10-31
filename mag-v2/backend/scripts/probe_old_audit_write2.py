#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
探针 v2：验证 general_log 真的在收（probe v1 未验证），再看旧面 POST 后
spatial_object_audit 的 INSERT 是否出现。完成后截断日志、关 log、删牺牲行。

用法：python probe_old_audit_write2.py
"""
import json
import subprocess
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
import golden_diff as g  # noqa: E402

_ROOT = next(p for p in Path(__file__).resolve().parents if (p / "scripts" / "magenv.py").exists())
sys.path.insert(0, str(_ROOT / "scripts"))
from magenv import require

DB_PASS = require("MAG_DB_PASSWORD")
NAME = "E2E-GIS-LOGPROBE2"


def mysql_raw(args):
    return subprocess.run(["docker", "exec", "ruoyi-mysql", "mysql",
                           "-uroot", "-p" + DB_PASS] + args,
                          capture_output=True, text=True, timeout=30)


def q(sql):
    r = mysql_raw(["-D", "ry-vue", "-N", "-e", sql])
    if r.returncode != 0:
        raise RuntimeError(r.stderr[:400])
    return [ln for ln in r.stdout.splitlines() if ln.strip()]


def main():
    # 清残留
    q(f"DELETE FROM spatial_object_audit WHERE obj_id IN "
      f"(SELECT id FROM (SELECT id FROM spatial_object WHERE name='{NAME}') t)")
    q(f"DELETE FROM spatial_object WHERE name='{NAME}'")

    # 开 log 并截断（验证用）
    r = mysql_raw(["-e", "SET GLOBAL log_output='TABLE'; SET GLOBAL general_log=1; "
                          "TRUNCATE mysql.general_log;"])
    print(f"[probe] set log rc={r.returncode} {r.stderr.strip()[:200]}")

    try:
        auth = g.login_old()  # 会话期的 mysql 查询也会进 log，验证生效
        body = json.dumps({"objType": "restricted_zone", "projectId": 1,
                           "name": NAME, "description": "probe",
                           "geometry": json.dumps(
                               {"type": "Point",
                                "coordinates": [121.5, 31.25]})})
        st, raw = g.http("POST", g.OLD + "/mag/spatial", auth, body)
        print(f"[probe] old POST -> {st}")
        try:
            rid = json.loads(raw)["data"]["id"]
        except Exception:
            rid = None
        print(f"[probe] sacrificial id = {rid}")

        # 1. log 是否在收
        total = q("SELECT COUNT(*) FROM mysql.general_log")[0]
        print(f"[probe] general_log rows captured = {total}")
        # 2. 与 spatial_object 相关的全部语句
        rows = q("SELECT LEFT(CONVERT(argument USING utf8mb4),160) "
                 "FROM mysql.general_log "
                 "WHERE argument LIKE '%spatial_object%' "
                 "ORDER BY event_time")
        print(f"[probe] spatial_object* statements: {len(rows)}")
        for s in rows[:40]:
            print(f"   | {s}")
        # 3. 所有 INSERT
        ins = q("SELECT LEFT(CONVERT(argument USING utf8mb4),160) "
                "FROM mysql.general_log WHERE argument LIKE 'INSERT%' "
                "ORDER BY event_time")
        print(f"[probe] all INSERTs: {len(ins)}")
        for s in ins[:40]:
            print(f"   + {s}")
    finally:
        mysql_raw(["-e", "SET GLOBAL general_log=0; TRUNCATE mysql.general_log;"])
        q(f"DELETE FROM spatial_object_audit WHERE obj_id IN "
          f"(SELECT id FROM (SELECT id FROM spatial_object WHERE name='{NAME}') t)")
        q(f"DELETE FROM spatial_object WHERE name='{NAME}'")
        sp = q("SELECT COUNT(*) FROM spatial_object")[0]
        au = q("SELECT COUNT(*) FROM spatial_object_audit")[0]
        print(f"[probe] restored: spatial={sp} audit={au} (expect 15 / 0)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
