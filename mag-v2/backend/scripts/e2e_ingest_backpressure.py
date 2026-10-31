#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""R3 ingest 背压/隔离验收：

  1. 基线：空闲态 CRUD（/mag/mission/list）延迟分布
  2. 加压：N 线程持续 POST /mag/stream/ingest（合法密钥，多消息/请求）
  3. 对比：加压期间 CRUD P99 无明显退化、ingest 无 5xx/断连
  4. 落地：ingestPersisted / dbRows 增长（异步批量，最终一致）
  5. 自检：/mag/monitor/trace/send 的 message 层 ok=true（验证 ingestAndAwait 写后可读）

用法：python e2e_ingest_backpressure.py
环境：MAG_E2E_BASE / LOAD_SEC / LOAD_THREADS / MSG_PER_REQ
"""
import json
import os
import subprocess
import sys
import threading
import time
import urllib.error
import urllib.request
from pathlib import Path
_ROOT = next(p for p in Path(__file__).resolve().parents if (p / "scripts" / "magenv.py").exists())
sys.path.insert(0, str(_ROOT / "scripts"))
from magenv import require

sys.stdout.reconfigure(encoding="utf-8")

BASE = os.environ.get("MAG_E2E_BASE", "http://127.0.0.1:8083")
KEY = require("MAG_GW_INGEST_KEY")
DB_PASS = require("MAG_DB_PASSWORD")
LOAD_SEC = float(os.environ.get("LOAD_SEC", "4"))
LOAD_THREADS = int(os.environ.get("LOAD_THREADS", "6"))
MSG_PER_REQ = int(os.environ.get("MSG_PER_REQ", "10"))
CRUD_PATH = "/mag/mission/list?pageNum=1&pageSize=5"
TS = time.strftime("%Y%m%d%H%M%S")
DEV = f"R3-BP-{TS}"

FAILS = []
CHECKS = []


def check(name, ok, detail=""):
    print(f"[r3] {'OK' if ok else 'FAIL'} {name}" + (f" :: {detail}" if detail else ""))
    CHECKS.append(name)
    if not ok:
        FAILS.append(f"{name}: {detail}")


def http(method, path, headers=None, body=None, timeout=15):
    req = urllib.request.Request(
        BASE + path, method=method,
        data=body.encode("utf-8") if body is not None else None,
        headers=dict(headers or {}),
    )
    try:
        with urllib.request.urlopen(req, timeout=timeout) as r:
            return r.status, r.read().decode("utf-8")
    except urllib.error.HTTPError as e:
        return e.code, e.read().decode("utf-8")
    except Exception as e:  # noqa: BLE001
        return -1, str(e)


def login(user="admin", pwd="admin123"):
    st, raw = http("POST", "/auth/login", {"Content-Type": "application/json"},
                   json.dumps({"username": user, "password": pwd}))
    if st != 200:
        raise SystemExit(f"login {user} failed: {st} {raw[:200]}")
    return {"Authorization": json.loads(raw)["data"]["access_token"]}


def metrics(auth=None):
    _, raw = http("GET", "/mag/monitor/metrics", auth)
    try:
        return json.loads(raw).get("data") or {}
    except Exception:  # noqa: BLE001
        return {}


def db_count(sql):
    cmd = f'docker exec ruoyi-mysql mysql -uroot -p{DB_PASS} -D ry-vue -N -e "%s"' % sql.replace('"', '\\"')
    try:
        r = subprocess.run(cmd, shell=True, capture_output=True, text=True, timeout=30)
        return int((r.stdout or "0").strip() or 0)
    except Exception:  # noqa: BLE001
        return -1


def pctl(xs, p):
    if not xs:
        return 0.0
    s = sorted(xs)
    return s[min(len(s) - 1, int(round(p / 100.0 * (len(s) - 1))))]


def crud_latency(auth, samples, stop=None):
    out = []
    for _ in range(samples):
        if stop is not None and stop.is_set():
            break
        t0 = time.perf_counter()
        st, _ = http("GET", CRUD_PATH, auth)
        out.append((time.perf_counter() - t0) * 1000.0)
        if st != 200:
            break
    return out


def main():
    st, _ = http("GET", "/actuator/health")
    check("8083 healthy", st == 200, f"st={st}")
    auth = login()

    base_lat = crud_latency(auth, 30)
    print(f"[r3] baseline CRUD n={len(base_lat)} p50={pctl(base_lat, 50):.1f}ms p99={pctl(base_lat, 99):.1f}ms")

    m0 = metrics(auth)
    rows0 = db_count("SELECT COUNT(*) FROM sys_device_telemetry")

    stop = threading.Event()
    counters = {"ok": 0, "overload": 0, "bad": 0}

    def loader():
        while not stop.is_set():
            msgs = [{"deviceId": DEV, "pointCode": "mag-bx", "value": 45000 + i,
                     "timestamp": int(time.time() * 1000), "quality": "GOOD", "type": "telemetry"}
                    for i in range(MSG_PER_REQ)]
            st, raw = http("POST", "/mag/stream/ingest",
                           {"Content-Type": "application/json", "X-Mag-Gateway-Key": KEY},
                           json.dumps({"deviceId": DEV, "messages": msgs}))
            try:
                code = json.loads(raw).get("code")
            except Exception:  # noqa: BLE001
                code = None
            if st == 200 and code == 200:
                counters["ok"] += 1
            elif st == 200 and "overload" in str(raw):
                counters["overload"] += 1
            else:
                counters["err"] = counters.get("err", 0) + 1

    threads = [threading.Thread(target=loader, daemon=True) for _ in range(LOAD_THREADS)]
    for t in threads:
        t.start()
    load_lat = []
    deadline = time.time() + LOAD_SEC
    while time.time() < deadline:
        load_lat += crud_latency(auth, 1)
    stop.set()
    for t in threads:
        t.join(timeout=5)

    err = counters.get("err", 0)
    print(f"[r3] load: ok={counters['ok']} overload={counters['overload']} err={err} "
          f"rows_offered={counters['ok'] * MSG_PER_REQ}")
    print(f"[r3] under-load CRUD n={len(load_lat)} p50={pctl(load_lat, 50):.1f}ms p99={pctl(load_lat, 99):.1f}ms")

    check("ingest 无 5xx/断连", err == 0, f"err={err}")
    check("ingest 有成功写入", counters["ok"] > 0, f"ok={counters['ok']}")
    bp99, lp99 = pctl(base_lat, 99), pctl(load_lat, 99)
    check("加压下 CRUD P99 无数量级退化", lp99 <= max(300.0, bp99 * 5.0),
          f"base_p99={bp99:.1f}ms load_p99={lp99:.1f}ms limit={max(300.0, bp99 * 5.0):.0f}ms")

    # 最终一致：等待落库增长（≤4s）
    m0p = int(m0.get("ingestPersisted") or 0)
    persisted_delta = 0
    rows1 = rows0
    for _ in range(20):
        time.sleep(0.2)
        m1 = metrics(auth)
        persisted_delta = int(m1.get("ingestPersisted") or 0) - m0p
        rows1 = db_count("SELECT COUNT(*) FROM sys_device_telemetry")
        if persisted_delta >= max(1, counters["ok"] * MSG_PER_REQ // 2) and rows1 > rows0:
            break
    m1 = metrics(auth)
    print(f"[r3] metrics: received->{m1.get('ingestReceived')} persisted->{m1.get('ingestPersisted')} "
          f"dropped={m1.get('ingestDropped')} batches={m1.get('ingestBatches')} "
          f"queueDepth={m1.get('ingestQueueDepth')} dbRows {rows0}->{rows1}")
    check("ingestPersisted 增长", persisted_delta > 0, f"delta={persisted_delta}")
    check("dbRows 增长（最终一致）", rows1 > rows0, f"dbRows {rows0}->{rows1}")

    # trace/send：同步自检（ingestAndAwait）
    st, raw = http("POST", "/mag/monitor/trace/send",
                   {"Content-Type": "application/json", **auth},
                   json.dumps({"deviceId": DEV, "pointCode": "mag-bx", "value": 45000}))
    layers = []
    try:
        layers = json.loads(raw).get("data", {}).get("layers") or []
    except Exception:  # noqa: BLE001
        pass
    msg_layer = next((l for l in layers if l.get("layer") == "message"), None)
    check("trace/send message 层写后可读", bool(msg_layer and msg_layer.get("ok")),
          f"layer={json.dumps(msg_layer, ensure_ascii=False) if msg_layer else None}")

    db_count("DELETE FROM sys_device_telemetry WHERE device_id LIKE 'R3-BP-%'")

    print(f"\n[r3] RESULT: {'ALL PASS' if not FAILS else 'FAIL'} ({len(CHECKS)} checks)")
    for f in FAILS:
        print("  - " + f)
    return 0 if not FAILS else 1


if __name__ == "__main__":
    raise SystemExit(main())
