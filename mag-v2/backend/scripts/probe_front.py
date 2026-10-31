#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
8092 前端系统全量接口探测：经 mag-front(/dev-api->8080) 链路逐个探测前端会调用的
全部 GET 面（框架域 + /mag/* 业务域 + GeoServer 瓦片），按响应分类可用性；
对旧侧 404 的路径再直探 v2(8083)（v2 Sa-Token 登录），产出 nginx 分流修复候选集。

分类口径：
- OK            HTTP 200 且 R 信封 code=200
- MISSING       404（无路由或实体不存在；list/bootstrap 面视为无路由）
- METHOD        405（对 GET-to-POST 探测 = 路由存在；真 GET 面 = 异常）
- AUTH_FAIL     401
- SERVER_ERR    500（裸参数面 500 = 路由存在但缺参）
- PARAM         400（路由存在但参数格式问题）
- NOT_PROXIED   返回 HTML（nginx try_files 落 index.html = 该路径未代理）
用法：python probe_front.py   （需 8080/8083/8092 均在跑；输出 probe_front_report.json）
"""
import json
import subprocess
import sys
import urllib.error
import urllib.request
from pathlib import Path
_ROOT = next(p for p in Path(__file__).resolve().parents if (p / "scripts" / "magenv.py").exists())
sys.path.insert(0, str(_ROOT / "scripts"))
from magenv import require

sys.stdout.reconfigure(encoding="utf-8")

FRONT = "http://127.0.0.1:8092"
OLD = "http://127.0.0.1:8080"
NEW = "http://127.0.0.1:8083"
GEO = "http://127.0.0.1:8081"
REDIS_CONTAINER = "ruoyi-redis"
REDIS_PASS = require("MAG_REDIS_PASSWORD")
CLIENT_ID = "e5cd7e4891bf95d1d19206ce24a7b32e"
REPORT = Path(__file__).with_name("probe_front_report.json")

# nginx front.conf 分流到 :8083 的 v2 路径（与 dist/pp/v2-bridge.js 保持一致）；
# 这些路径在浏览器里由 v2-bridge 换成 v2 Sa-Token，探测时同样换 v2 token 以拟真。
V2_PREFIXES = ["/mag/dashboard/", "/mag/monitor/telemetry/"]
V2_EXACT = {
    "/mag/infra/status", "/mag/infra/geoserver/sync", "/mag/gis/tree",
    "/mag/gis/types/sync-dict", "/mag/spatial/export",
    "/mag/spatial/conflict-check", "/mag/monitor/positions",
    "/mag/monitor/trace/send", "/mag/gateway/live/summary",
}


def is_v2(path):
    import re
    p = path.split("?", 1)[0]
    if any(p.startswith(x) for x in V2_PREFIXES):
        return True
    if p in V2_EXACT:
        return True
    return bool(re.match(r"^/mag/alarm/[^/]+/(ack|assign)$", p))

# ---- 前端会调用的端点面（来源：plus-ui src/api/** + dist /pp/*.js 字面提取） ----
# GET 读面（带鉴权）
GET_PROBES = [
    # 框架域（Vue 壳页面：system/monitor/tool/demo/workflow/resource）
    "/system/user/getInfo",
    "/system/menu/getRouters",
    "/system/user/list?pageNum=1&pageSize=10",
    "/system/role/list?pageNum=1&pageSize=10",
    "/system/menu/list",
    "/system/dept/list",
    "/system/post/list?pageNum=1&pageSize=10",
    "/system/notice/list?pageNum=1&pageSize=10",
    "/system/config/list?pageNum=1&pageSize=10",
    "/system/dict/type/list?pageNum=1&pageSize=10",
    "/system/dict/data/list?pageNum=1&pageSize=10",
    "/system/dict/data/type/mag_gis_type",
    "/system/client/list?pageNum=1&pageSize=10",
    "/system/social/list",
    "/monitor/online/list?pageNum=1&pageSize=10",
    "/monitor/operlog/list?pageNum=1&pageSize=10",
    "/monitor/loginInfo/list?pageNum=1&pageSize=10",
    "/monitor/cache",
    "/tool/gen/list?pageNum=1&pageSize=10",
    "/demo/demo/list?pageNum=1&pageSize=10",
    "/demo/tree/list",
    "/workflow/category/list",
    "/workflow/instance/pageByRunning?pageNum=1&pageSize=10",
    "/workflow/task/pageByTaskWait?pageNum=1&pageSize=10",
    "/workflow/leave/list?pageNum=1&pageSize=10",
    "/workflow/definition/list?pageNum=1&pageSize=10",
    "/resource/oss/list?pageNum=1&pageSize=10",
    "/resource/oss/config/list?pageNum=1&pageSize=10",
    "/resource/message/box",
    # /mag/* 业务域（20 个业务原型页的数据源）
    "/mag/bootstrap",
    "/mag/alerts/bootstrap",
    "/mag/algo/bootstrap",
    "/mag/api/bootstrap",
    "/mag/audit/bootstrap",
    "/mag/curves/bootstrap",
    "/mag/data/bootstrap",
    "/mag/datasource/bootstrap",
    "/mag/device/bootstrap",
    "/mag/gaps/bootstrap",
    "/mag/gateway/bootstrap",
    "/mag/gis/bootstrap",
    "/mag/magmap/bootstrap",
    "/mag/monitor/bootstrap",
    "/mag/ops/bootstrap",
    "/mag/production/bootstrap",
    "/mag/python/bootstrap",
    "/mag/replay/bootstrap",
    "/mag/system/bootstrap",
    "/mag/dashboard/kpi",
    "/mag/dashboard/todos",
    "/mag/dashboard/throughput-trend",
    "/mag/dashboard/map-overlay",
    "/mag/infra/status",
    "/mag/gis/types",
    "/mag/gis/tree",
    "/mag/alarm/list?pageNum=1&pageSize=20",
    "/mag/audit/list?pageNum=1&pageSize=20",
    "/mag/mission/list?pageNum=1&pageSize=20",
    "/mag/plan/list?pageNum=1&pageSize=20",
    "/mag/plan/latest",
    "/mag/spatial/list?pageNum=1&pageSize=20",
    "/mag/data/list?pageNum=1&pageSize=20",
    "/mag/monitor/positions",
    "/mag/monitor/telemetry/recent",
    "/mag/gateway/live/summary",
    "/mag/spatial/export",
    "/mag/replay/meta",
    "/mag/replay/nav",
    "/mag/replay/series",
    "/mag/curves/series",
]
# GET-to-POST 路由存在性探测（405=路由存在 / 404=旧 jar 无此路由）
POST_ROUTE_PROBES = [
    "/mag/mission/validate-route",
    "/mag/mission/draft",
    "/mag/spatial/conflict-check",
    "/mag/spatial/export",
    "/mag/gis/types/sync-dict",
    "/mag/infra/geoserver/sync",
    "/mag/monitor/trace/send",
]


def http(method, url, headers=None, body=None, timeout=30):
    h = dict(headers or {})
    if body is not None:
        h.setdefault("Content-Type", "application/json")
    req = urllib.request.Request(
        url, method=method,
        data=body.encode("utf-8") if body is not None else None, headers=h)
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            return resp.status, resp.read().decode("utf-8", "replace"), dict(resp.headers)
    except urllib.error.HTTPError as e:
        return e.code, e.read().decode("utf-8", "replace"), dict(e.headers)
    except Exception as e:  # 连接失败等
        return -1, str(e), {}


def login_old_front():
    """经 8092 走完整前端登录链（验证码 -> OAuth），返回旧栈请求头。"""
    status, raw, _ = http("GET", FRONT + "/dev-api/auth/code")
    if status != 200:
        raise RuntimeError(f"auth/code via front {status}: {raw[:160]}")
    uuid = json.loads(raw)["data"]["uuid"]
    ans = subprocess.run(
        ["docker", "exec", REDIS_CONTAINER, "redis-cli", "-a", REDIS_PASS,
         "--no-auth-warning", "GET", f"global:captcha_codes:{uuid}"],
        capture_output=True, text=True, timeout=30).stdout.strip().strip('"')
    body = json.dumps({
        "clientId": CLIENT_ID, "grantType": "password",
        "username": "admin", "password": "admin123",
        "code": ans, "uuid": uuid})
    status, raw2, _ = http("POST", FRONT + "/dev-api/auth/login",
                           {"Content-Type": "application/json"}, body)
    if status != 200:
        raise RuntimeError(f"login via front {status}: {raw2[:200]}")
    token = json.loads(raw2)["data"]["access_token"]
    return {"Authorization": "Bearer " + token, "clientid": CLIENT_ID}


def login_v2():
    status, raw, _ = http("POST", NEW + "/auth/login",
                          {"Content-Type": "application/json"},
                          json.dumps({"username": "admin", "password": "admin123"}))
    if status != 200:
        raise RuntimeError(f"v2 login {status}: {raw[:200]}")
    return {"Authorization": json.loads(raw)["data"]["access_token"]}


def login_v2_front():
    """经 8092 的 /v2-api/ 反代登录 v2（等价 v2-bridge 的静默登录路径）。"""
    status, raw, _ = http("POST", FRONT + "/v2-api/auth/login",
                          {"Content-Type": "application/json"},
                          json.dumps({"username": "admin", "password": "admin123"}))
    if status != 200:
        raise RuntimeError(f"v2 login via front {status}: {raw[:200]}")
    return {"Authorization": json.loads(raw)["data"]["access_token"]}


def classify(status, raw):
    if status == -1:
        return "CONN_ERR"
    head = raw.lstrip()[:20].lower()
    if head.startswith("<!doctype") or head.startswith("<html"):
        return "NOT_PROXIED"
    try:
        obj = json.loads(raw)
    except Exception:
        return "NON_JSON"
    code = obj.get("code")
    if code == 200:
        return "OK"
    if code == 404:
        return "MISSING"
    if code == 405:
        return "METHOD"
    if code == 401:
        return "AUTH_FAIL"
    if code == 500:
        return "SERVER_ERR"
    if code in (400, 429):
        return "PARAM"
    return f"CODE_{code}"


def probe(base, path, auth):
    status, raw, hdrs = http("GET", base + path, auth)
    cls = classify(status, raw)
    msg = ""
    ctype = hdrs.get("Content-Type", "")
    try:
        obj = json.loads(raw)
        msg = str(obj.get("msg", ""))[:70]
    except Exception:
        msg = raw.replace("\n", " ")[:70]
    return {"path": path, "http": status, "cls": cls, "msg": msg,
            "ctype": ctype[:40]}


def probe_post(base, path, auth, body, timeout=60):
    status, raw, hdrs = http("POST", base + path, auth,
                             json.dumps(body), timeout=timeout)
    cls = classify(status, raw)
    msg = ""
    ctype = hdrs.get("Content-Type", "")
    try:
        obj = json.loads(raw)
        msg = str(obj.get("msg", ""))[:70]
    except Exception:
        msg = raw.replace("\n", " ")[:70]
    return {"path": path, "http": status, "cls": cls, "msg": msg,
            "ctype": ctype[:40], "method": "POST"}


def main():
    print("== login via 8092 (full frontend chain) ==")
    old_auth = login_old_front()
    print("old token OK (captcha+oauth via /dev-api)")
    v2_auth = login_v2()
    print("v2 token OK (8083 /auth/login)")
    v2f_auth = login_v2_front()
    print("v2 token OK (via 8092 /v2-api, = v2-bridge)")

    report = {"pass_a_front": [], "pass_b_v2": [], "geoserver": {}}

    print("\n== PASS A: via 8092 /dev-api（v2 路径经 v2-bridge 换 v2 token）==")
    for path in GET_PROBES:
        auth = v2f_auth if is_v2(path) else old_auth
        r = probe(FRONT + "/dev-api", path, auth)
        r["auth"] = "v2" if is_v2(path) else "old"
        report["pass_a_front"].append(r)
        mark = "OK " if r["cls"] == "OK" else "!! "
        print(f"{mark}{r['cls']:<12} [{r['auth']}] {path}  [{r['http']}] {r['msg']}")

    post_bodies = {
        "/mag/spatial/conflict-check": {
            "geometry": {"type": "LineString",
                         "coordinates": [[121.44, 31.22], [121.45, 31.23]]}},
        "/mag/monitor/trace/send": {
            "deviceId": "UAV-001", "pointCode": "mag-bx", "value": 45000},
        "/mag/gis/types/sync-dict": {},
        "/mag/infra/geoserver/sync": {},
        "/mag/mission/validate-route": {"missionId": 1},
        "/mag/mission/draft": {"name": "probe"},
    }
    for path in POST_ROUTE_PROBES:
        if path == "/mag/spatial/export":
            continue
        auth = v2f_auth if is_v2(path) else old_auth
        r = probe_post(FRONT + "/dev-api", path, auth, post_bodies.get(path, {}))
        r["auth"] = "v2" if is_v2(path) else "old"
        r["note"] = "real POST"
        report["pass_a_front"].append(r)
        mark = "OK " if r["cls"] in ("OK", "METHOD") else "!! "
        print(f"{mark}{r['cls']:<12} [{r['auth']}] {path}  [{r['http']}] {r['msg']} (POST)")

    # getRouters 存档 = 框架页清单来源
    status, raw, _ = http("GET", FRONT + "/dev-api/system/menu/getRouters", old_auth)
    if status == 200:
        Path(__file__).with_name("probe_front_routers.json").write_text(
            raw, encoding="utf-8")
        print("\nrouters saved -> probe_front_routers.json")

    print("\n== PASS B: old-404/mismatch set direct on v2 8083 ==")
    cand = [r["path"] for r in report["pass_a_front"]
            if r["cls"] in ("MISSING", "AUTH_FAIL", "NOT_PROXIED", "NON_JSON", "CONN_ERR")]
    for path in sorted(set(cand + POST_ROUTE_PROBES)):
        r = probe(NEW, path, v2_auth)
        report["pass_b_v2"].append(r)
        mark = "SPLIT->v2" if r["cls"] in ("OK", "METHOD") else "-"
        print(f"{mark:<10} {r['cls']:<12} {path}  [{r['http']}] {r['msg']}")

    print("\n== GeoServer chain ==")
    for tag, base in (("via8092", FRONT), ("via8081", GEO)):
        url = (base + ("/geoserver/wms?service=WMS&version=1.3.0&request=GetCapabilities"
               if tag == "via8092" else
               "/geoserver/wms?service=WMS&version=1.3.0&request=GetCapabilities"))
        status, raw, hdrs = http("GET", url)
        cls = classify(status, raw)
        report["geoserver"][tag] = {"http": status, "cls": cls,
                                    "ctype": hdrs.get("Content-Type", "")[:40]}
        print(f"{tag:<8} [{status}] {cls} {report['geoserver'][tag]['ctype']}")

    # ---- 汇总 ----
    from collections import Counter
    cnt = Counter(r["cls"] for r in report["pass_a_front"])
    print("\n== PASS A summary ==")
    for k, v in sorted(cnt.items()):
        print(f"  {k}: {v}")
    bad = [r["path"] for r in report["pass_a_front"]
           if r["cls"] not in ("OK", "METHOD")]
    print(f"\nneeds attention ({len(bad)}):")
    for p in bad:
        print("  - " + p)
    REPORT.write_text(json.dumps(report, ensure_ascii=False, indent=1),
                      encoding="utf-8")
    print(f"\nreport -> {REPORT}")


if __name__ == "__main__":
    main()
