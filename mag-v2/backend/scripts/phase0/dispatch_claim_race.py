#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Outbox 认领互斥实证：N 个并发会话对同一条 PENDING 记录做 CAS 认领，断言恰好 1 个胜出。"""
import subprocess
import sys
import threading
from pathlib import Path
_ROOT = next(p for p in Path(__file__).resolve().parents if (p / "scripts" / "magenv.py").exists())
sys.path.insert(0, str(_ROOT / "scripts"))
from magenv import require

DB_PASS = require("MAG_DB_PASSWORD")
MYSQL = ["docker", "exec", "ruoyi-mysql", "mysql", "-uroot", "-p" + DB_PASS, "-N", "ry-vue"]
CMD_ID = "cmd-cas-race"
N = 8


def q(sql):
    r = subprocess.run(MYSQL + ["-e", sql], capture_output=True, text=True, encoding="utf-8", errors="replace")
    return r.stdout.strip()


def main():
    q(f"DELETE FROM mission_dispatch_item WHERE command_id='{CMD_ID}'")
    q(f"INSERT INTO mission_dispatch_item (command_id, mission_id, mission_code, expire_at, status, retry_count,"
      f" next_attempt_at, created_at, updated_at) VALUES ('{CMD_ID}', 1002, 'CAS-RACE', NOW(3)+INTERVAL 1 HOUR,"
      f" 'PENDING', 0, NOW(3)-INTERVAL 1 SECOND, NOW(3), NOW(3))")
    row = q(f"SELECT id, DATE_FORMAT(next_attempt_at,'%Y-%m-%d %H:%i:%s.%f') FROM mission_dispatch_item"
            f" WHERE command_id='{CMD_ID}'").split("\t")
    item_id, observed = row[0], row[1]

    results = []
    lock = threading.Lock()

    def claim():
        sql = (f"UPDATE mission_dispatch_item SET next_attempt_at=NOW(3)+INTERVAL 30 SECOND"
               f" WHERE id={item_id} AND status='PENDING' AND next_attempt_at='{observed}';"
               f" SELECT ROW_COUNT();")
        rc = q(sql).splitlines()[-1]
        with lock:
            results.append(rc)

    threads = [threading.Thread(target=claim) for _ in range(N)]
    for t in threads:
        t.start()
    for t in threads:
        t.join()

    winners = results.count("1")
    print("claim results:", sorted(results))
    print("RACE_OK" if winners == 1 else f"RACE_FAIL winners={winners}")
    q(f"DELETE FROM mission_dispatch_item WHERE command_id='{CMD_ID}'")


if __name__ == "__main__":
    main()
