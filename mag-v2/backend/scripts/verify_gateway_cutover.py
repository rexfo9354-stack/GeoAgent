# -*- coding: utf-8 -*-
"""gateway 回传 URL 迁 8083 —— v2 接收面验证 + 数据落地核查 + 残留清理。

验证对象（匿名入口，网关密钥 X-Mag-Gateway-Key = MAG_GW_INGEST_KEY，见 script/docker/.env）：
  1. /mag/stream/ingest            非法密钥拒绝、合法密钥逐条落库 sys_device_telemetry
  2. /mag/stream/transfer/progress 未知 SN 拒绝；合法 SN 落库 transfer_job（device_id FK 解析）
  3. /mag/stream/mission/reply     既有 mission code + status=1（空转不迁移状态）→ 200
对照：旧 8080 同路径仅记录可达性（不判定，旧部署无这些端点）。

用法：python verify_gateway_cutover.py
"""
import json
import os
import subprocess
import sys
import time
import urllib.request
from pathlib import Path
_ROOT = next(p for p in Path(__file__).resolve().parents if (p / "scripts" / "magenv.py").exists())
sys.path.insert(0, str(_ROOT / "scripts"))
from magenv import require

sys.stdout.reconfigure(encoding="utf-8")

BASE = "http://127.0.0.1:8083"
DEVICE = os.environ.get("MAG_DEVICE_BASE", "http://127.0.0.1:8093")
KEY = require("MAG_GW_INGEST_KEY")
DB_PASS = require("MAG_DB_PASSWORD")
TS = time.strftime("%Y%m%d%H%M%S")
DEV = f"E2E-GW-{TS}"
JOB = f"E2E-GW-{TS}"

PASS, FAIL = 0, 0


def call(method, path, body=None, key=None, token=None, base=BASE, timeout=10):
    url = base + path
    data = json.dumps(body).encode() if body is not None else None
    req = urllib.request.Request(url, data=data, method=method)
    req.add_header("Content-Type", "application/json")
    if key is not None:
        req.add_header("X-Mag-Gateway-Key", key)
    if token:
        req.add_header("Authorization", token)
    try:
        with urllib.request.urlopen(req, timeout=timeout) as r:
            return r.status, json.loads(r.read().decode())
    except urllib.error.HTTPError as e:
        try:
            return e.code, json.loads(e.read().decode())
        except Exception:
            return e.code, {}
    except Exception as e:
        return -1, {"msg": str(e)}


def db_exec(sql):
    cmd = (
        f"docker exec ruoyi-mysql mysql -uroot -p{DB_PASS} -D ry-vue -N -e \"%s\""
        % sql.replace('"', '\\"')
    )
    try:
        r = subprocess.run(cmd, shell=True, capture_output=True, text=True, timeout=30)
        return r.returncode, r.stdout.strip()
    except Exception as e:
        return -1, str(e)


def db_count(sql):
    rc, out = db_exec(sql)
    try:
        return int(out or 0)
    except Exception:
        return -1


def check(name, cond, detail=""):
    global PASS, FAIL
    if cond:
        PASS += 1
    else:
        FAIL += 1
    print(f"[{'PASS' if cond else 'FAIL'}] {name} {detail}".rstrip())


def login(base=BASE):
    code, body = call("POST", "/auth/login", {"username": "admin", "password": "admin123"}, base=base)
    return body.get("data", {}).get("access_token") if code == 200 else None


def main():
    code, _ = call("GET", "/actuator/health")
    if code != 200:
        print(f"FATAL 8083 not healthy (code={code})")
        sys.exit(2)

    token = login()
    if not token:
        print("FATAL login failed")
        sys.exit(2)

    # 0) 前置数据：建 device（transfer FK 依赖）与 mission（reply 依赖）
    code, body = call("POST", "/mag/device", {"sn": DEV, "model": "e2e-gw", "onlineStatus": "REGISTERED"}, token=token, base=DEVICE)
    check("前置：device 创建", code == 200, f"code={code} body={json.dumps(body, ensure_ascii=False)[:80]}")
    device_id = body.get("data", {}).get("id") if code == 200 else None

    code, body = call("POST", "/mag/mission", {"missionType": "mapping", "name": "E2E-GW-cutover", "code": DEV, "projectId": 1}, token=token)
    check("前置：mission 创建", code == 200, f"code={code} body={json.dumps(body, ensure_ascii=False)[:80]}")
    mission_code = DEV

    # 1) ingest：非法密钥
    bad = {"deviceId": DEV, "messages": [{"deviceId": DEV, "pointCode": "mag-bx", "value": 12000, "timestamp": int(time.time() * 1000)}]}
    code, body = call("POST", "/mag/stream/ingest", bad, key="wrong-key")
    check("ingest 非法密钥被拒", code == 200 and str(body.get("code")) == "500" and "invalid gateway key" in str(body.get("msg")),
          f"body={json.dumps(body, ensure_ascii=False)[:80]}")

    # 2) ingest：合法密钥 + 落库
    ok = {"deviceId": DEV, "messages": [{"deviceId": DEV, "pointCode": "mag-bx", "pointName": "地磁X", "value": 12000, "timestamp": int(time.time() * 1000), "quality": "GOOD", "type": "magnetic", "unit": "nT"}]}
    code, body = call("POST", "/mag/stream/ingest", ok, key=KEY)
    check("ingest 合法密钥 200", code == 200 and body.get("code") in (200, "200"), f"body={json.dumps(body, ensure_ascii=False)[:80]}")
    # R3：ingest 改为异步批量落库（独立线程池），落库为最终一致 → 轮询等待（≤3s）
    n = 0
    for _ in range(30):
        n = db_count(f"SELECT COUNT(*) FROM sys_device_telemetry WHERE device_id='{DEV}'")
        if n >= 1:
            break
        time.sleep(0.1)
    check("ingest 落库 ≥1 行", n >= 1, f"rows={n}")

    # 3) transfer/progress：未知 SN 拒绝（schema 补强防护）
    gap = {"jobCode": JOB, "deviceId": "NO-SUCH-SN", "transferType": "chunk", "progress": 0, "totalChunks": 1, "doneChunks": 0}
    code, body = call("POST", "/mag/stream/transfer/progress", gap, key=KEY)
    check("transfer 未知 SN 拒绝", code == 200 and str(body.get("code")) == "500" and "device not found" in str(body.get("msg")),
          f"body={json.dumps(body, ensure_ascii=False)[:80]}")

    # 3b) transfer/progress：合法 SN 落库（device_id FK 解析）
    tp = {"jobCode": JOB, "deviceId": DEV, "transferType": "chunk", "progress": 0, "totalChunks": 1, "doneChunks": 0}
    code, body = call("POST", "/mag/stream/transfer/progress", tp, key=KEY)
    check("transfer 合法 SN 200", code == 200 and body.get("code") in (200, "200"), f"body={json.dumps(body, ensure_ascii=False)[:80]}")
    n = db_count(f"SELECT COUNT(*) FROM transfer_job WHERE job_code='{JOB}'")
    check("transfer_job 落库 1 行", n == 1, f"rows={n}")
    if device_id:
        n = db_count(f"SELECT COUNT(*) FROM transfer_job WHERE job_code='{JOB}' AND device_id={device_id}")
        check("transfer_job.device_id = 解析出的 device.id", n == 1, f"device_id={device_id} rows={n}")

    # 4) mission/reply：既有 mission code + status=1（空转）
    code, body = call("POST", "/mag/stream/mission/reply", {"missionId": mission_code, "status": 1, "deviceId": DEV}, key=KEY)
    check("mission/reply 200（空转）", code == 200 and body.get("code") in (200, "200"), f"body={json.dumps(body, ensure_ascii=False)[:80]}")

    # 5) 对照：旧 8080 同路径（不判定，仅记录）
    for p in ("/mag/stream/ingest", "/mag/stream/mission/reply", "/mag/stream/transfer/progress"):
        code, body = call("POST", p, {}, key=KEY, base="http://127.0.0.1:8080")
        print(f"[INFO] old8080 {p} -> body={json.dumps(body, ensure_ascii=False)[:60]}")

    # 6) 残留清理
    db_exec(f"DELETE FROM transfer_job WHERE job_code='{JOB}'")
    db_exec("DELETE FROM sys_device_telemetry WHERE device_id LIKE 'E2E-GW-%'")
    if device_id:
        call("DELETE", f"/mag/device/{device_id}", token=token, base=DEVICE)
    rc, out = db_exec(f"SELECT id FROM mission WHERE code='{mission_code}' LIMIT 1")
    if rc == 0 and out.strip():
        call("DELETE", f"/mag/mission/{out.strip()}", token=token)
    remain = (
        db_count(f"SELECT COUNT(*) FROM sys_device_telemetry WHERE device_id LIKE 'E2E-GW-%'")
        + db_count(f"SELECT COUNT(*) FROM transfer_job WHERE job_code LIKE 'E2E-GW-%'")
        + db_count("SELECT COUNT(*) FROM device WHERE sn LIKE 'E2E-GW-%'")
        + db_count("SELECT COUNT(*) FROM mission WHERE code LIKE 'E2E-GW-%'")
    )
    check("残留清理 = 0", remain == 0, f"remain={remain}")

    print(f"\n===== RESULT: {PASS} PASS / {FAIL} FAIL =====")
    sys.exit(0 if FAIL == 0 else 1)


if __name__ == "__main__":
    main()