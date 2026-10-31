#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
A 类通用模块契约 diff：旧 8080 vs 新 8083（/system/*、/monitor/*、/resource/*、/tool/gen/*）。
复用 golden_diff 的登录与 diff 口径：HTTP 状态 + body.code/msg + 递归键集/数组长度/深度等值。
用法：python a_type_diff.py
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

OLD = "http://127.0.0.1:8080"
NEW = "http://127.0.0.1:8083"
REDIS_CONTAINER = "ruoyi-redis"
REDIS_PASS = require("MAG_REDIS_PASSWORD")
CLIENT_ID = "e5cd7e4891bf95d1d19206ce24a7b32e"

# 只读、无副作用面（分页/列表/详情/状态）
ENDPOINTS = [
    ("GET", "/system/user/list?pageNum=1&pageSize=10", None),
    ("GET", "/system/config/list?pageNum=1&pageSize=10", None),
    ("GET", "/system/dict/type/list?pageNum=1&pageSize=10", None),
    ("GET", "/system/dict/data/list?pageNum=1&pageSize=10", None),
    ("GET", "/system/notice/list?pageNum=1&pageSize=10", None),
    ("GET", "/system/role/list?pageNum=1&pageSize=10", None),
    ("GET", "/system/dept/list", None),
    ("GET", "/system/post/list?pageNum=1&pageSize=10", None),
    ("GET", "/system/menu/list", None),
    ("GET", "/system/user/profile", None),
    ("GET", "/resource/oss/list?pageNum=1&pageSize=10", None),
    ("GET", "/resource/oss/config/list?pageNum=1&pageSize=10", None),
    ("GET", "/resource/message/list?pageNum=1&pageSize=10", None),
    ("GET", "/monitor/loginInfo/list?pageNum=1&pageSize=10", None),
    ("GET", "/monitor/logininfor/list?pageNum=1&pageSize=10", None),
    ("GET", "/monitor/operlog/list?pageNum=1&pageSize=10", None),
    ("GET", "/monitor/online/list", None),
    ("GET", "/monitor/cache", None),
    ("GET", "/tool/gen/list?pageNum=1&pageSize=10", None),
]


def http(method, url, headers=None, body=None, timeout=60):
    h = dict(headers or {})
    if body is not None:
        h.setdefault("Content-Type", "application/json")
    req = urllib.request.Request(
        url, method=method, data=body.encode("utf-8") if body is not None else None, headers=h)
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            return resp.status, resp.read().decode("utf-8", "replace")
    except urllib.error.HTTPError as e:
        return e.code, e.read().decode("utf-8", "replace")


def login_old():
    _, raw = http("GET", OLD + "/auth/code")
    uuid = json.loads(raw)["data"]["uuid"]
    ans = subprocess.run(
        ["docker", "exec", REDIS_CONTAINER, "redis-cli", "-a", REDIS_PASS,
         "--no-auth-warning", "GET", f"global:captcha_codes:{uuid}"],
        capture_output=True, text=True, timeout=30).stdout.strip().strip('"')
    body = json.dumps({"clientId": CLIENT_ID, "grantType": "password",
                       "username": "admin", "password": "admin123", "code": ans, "uuid": uuid})
    status, raw2 = http("POST", OLD + "/auth/login", {"Content-Type": "application/json"}, body)
    if status != 200:
        raise RuntimeError(f"old login {status}: {raw2[:200]}")
    token = json.loads(raw2)["data"]["access_token"]
    return {"Authorization": "Bearer " + token, "clientid": CLIENT_ID}


def login_new():
    body = json.dumps({"username": "admin", "password": "admin123"})
    status, raw = http("POST", NEW + "/auth/login", {"Content-Type": "application/json"}, body)
    if status != 200:
        raise RuntimeError(f"new login {status}: {raw[:200]}")
    token = json.loads(raw)["data"]["access_token"]
    return {"Authorization": token}


def shape_of(v):
    if isinstance(v, dict):
        return {k: shape_of(val) for k, val in sorted(v.items())}
    if isinstance(v, list):
        return ["arr", len(v)] + ([shape_of(v[0])] if v else [])
    if isinstance(v, bool):
        return "bool"
    if isinstance(v, (int, float)):
        return "num"
    if isinstance(v, str):
        return "str"
    return type(v).__name__


def deep_eq(a, b, path="$"):
    if isinstance(a, bool) or isinstance(b, bool):
        return (a == b, [] if a == b else [f"{path}: bool {a!r} != {b!r}"])
    if isinstance(a, (int, float)) and isinstance(b, (int, float)):
        return (a == b, [] if a == b else [f"{path}: num {a!r} != {b!r}"])
    if isinstance(a, str) and isinstance(b, str):
        return (a == b, [] if a == b else [f"{path}: str {a!r} != {b!r}"])
    if isinstance(a, dict) and isinstance(b, dict):
        if a.keys() != b.keys():
            return False, [f"{path}: keys old={sorted(a)} new={sorted(b)}"]
        diffs = []
        for k in sorted(a):
            ok, d = deep_eq(a[k], b[k], f"{path}.{k}")
            if not ok:
                diffs.extend(d)
        return (len(diffs) == 0, diffs)
    if isinstance(a, list) and isinstance(b, list):
        if len(a) != len(b):
            return False, [f"{path}: arrlen old={len(a)} new={len(b)}"]
        diffs = []
        for i, (x, y) in enumerate(zip(a, b)):
            ok, d = deep_eq(x, y, f"{path}[{i}]")
            if not ok:
                diffs.extend(d)
        return (len(diffs) == 0, diffs)
    if type(a) != type(b):
        return False, [f"{path}: type {type(a)} != {type(b)}"]
    return (a == b, [] if a == b else [f"{path}: {a!r} != {b!r}"])


def main():
    old_h = login_old()
    new_h = login_new()
    print(f"old auth OK / new auth OK (token len {len(old_h['Authorization'])})")
    rows = []
    for method, path, body in ENDPOINTS:
        os_, ob_ = http(method, OLD + path, old_h, body)
        ns, nb_ = http(method, NEW + path, new_h, body)
        try:
            ob = json.loads(ob_)
        except Exception:
            ob = ob_
        try:
            nb = json.loads(nb_)
        except Exception:
            nb = nb_
        # 旧面缺失（404/405）且新面非镜像 → OLD_MISSING（新面合法信封即过）
        oc = ob.get("code") if isinstance(ob, dict) else None
        nc = nb.get("code") if isinstance(nb, dict) else None
        if (os_ in (404, 405) and os_ != ns) or (oc in (404, 405) and nc not in (404, 405)):
            mode = "OLD_MISSING"
            issues = []
            if not (ns == 200 and isinstance(nb, dict) and nc == 200):
                issues.append(f"new not ok: http={ns} code={nc}")
            rows.append((path, mode, not issues, issues, None, []))
            print(f"[{'PASS' if not issues else 'FAIL'}] ({mode}) {path} old={os_}/{(oc)} new={ns}/{nc} {issues if issues else ''}")
            continue
        mode = "DUAL"
        issues = []
        if os_ != ns:
            issues.append(f"http {os_} != {ns}")
        if isinstance(ob, dict) and isinstance(nb, dict):
            if ob.get("code") != nb.get("code"):
                issues.append(f"code {ob.get('code')} != {nb.get('code')}")
            if ob.get("msg") != nb.get("msg"):
                issues.append(f"msg {str(ob.get('msg'))[:40]!r} != {str(nb.get('msg'))[:40]!r}")
            if shape_of(ob) != shape_of(nb):
                issues.append("shape mismatch")
        eq, diffs = deep_eq(ob, nb)
        if diffs:
            issues.append(f"deep_diff_count={len(diffs)}")
        detail = diffs[:3]
        rows.append((path, mode, not issues, issues, eq, detail))
        print(f"[{'PASS' if not issues else 'FAIL'}] ({mode}) {path} old={os_}/{oc} new={ns}/{nc} "
              f"deep_eq={eq} {issues if issues else ''}")
        for d in detail:
            print(f"        ~ {d}")
    ok = sum(1 for r in rows if r[3] is False or r[3] == [])
    pass_n = sum(1 for r in rows if r[2])
    print(f"\nRESULT: {pass_n}/{len(rows)} PASS")
    return 0 if pass_n == len(rows) else 1


if __name__ == "__main__":
    sys.exit(main())