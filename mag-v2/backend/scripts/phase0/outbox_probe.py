#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Outbox 实证：dispatch 落投递记录 -> worker 事务外投递 -> 状态推进可观察"""
import sys, time, subprocess
from pathlib import Path
_ROOT = next(p for p in Path(__file__).resolve().parents if (p / "scripts" / "magenv.py").exists())
sys.path.insert(0, str(_ROOT / "scripts"))
from magenv import require
DB_PASS = require("MAG_DB_PASSWORD")
sys.path.insert(0, str(Path(__file__).resolve().parent.parent))
from golden_diff import NEW, login_new  # noqa: E402
import e2e_mission as M  # noqa: E402

def run(cmd):
    return subprocess.run(cmd, capture_output=True, text=True, encoding="utf-8", errors="replace")

def sql(q):
    r = run(["docker", "exec", "ruoyi-mysql", "sh", "-c",
             'mysql -uroot -p' + DB_PASS + ' -N ry-vue -e "' + q + '" 2>/dev/null'])
    return r.stdout.strip()

ts = str(int(time.time()))
name = "E2E-OUTBOX-" + ts
code = "OUTBOX-" + ts
auth = login_new()
mid = M.create_mission(NEW, auth, "outbox", name, code)
if mid is None:
    print("PROBE_FAIL: cannot create mission"); sys.exit(1)
for act in ("approve", "publish", "dispatch"):
    st, raw = M.state(NEW, auth, mid, act)
    body = M.body_of(st, raw)
    print(act, "http=", st, "status=", (body.get("data") or {}).get("status"))

for i in range(6):
    time.sleep(2)
    rows = sql("SELECT status, retry_count, IFNULL(last_error,'-') FROM mission_dispatch_item WHERE mission_id=" + str(mid))
    print("t+%ds dispatch_item: %s" % (2 * (i + 1), rows if rows else "(no row yet)"))
    if rows and ("GATEWAY_ACCEPTED" in rows or "ACKED" in rows or "FAILED" in rows):
        break

print("---- mag-server worker/dispatch logs (3m) ----")
r = run(["docker", "logs", "mag-server", "--since", "3m"])
for line in (r.stdout + r.stderr).splitlines():
    if "ispatch" in line or "ateway mission" in line:
        print(line[-170:])
M.db_cleanup()
print("cleanup done, remaining rows:", sql("SELECT COUNT(*) FROM mission WHERE id=" + str(mid)))
