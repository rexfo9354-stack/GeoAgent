#!/usr/bin/env python
# -*- coding: utf-8 -*-
"""
切流前联调预检（只读，零副作用）
对 旧栈(8080) 与 新栈(8083) 打同一批只读接口，比对 HTTP 状态 + 业务 code + data 结构摘要。

关键字：两栈鉴权格式不同
  旧栈: Authorization: Bearer <JWT>   + clientid: e5cd7e4891bf95d1d19206ce24a7b32e
  新栈: Authorization: <裸UUID token>  + clientid: magv2   (无 Bearer 前缀)

验证码从 Redis 直读（旧栈 global:captcha_codes:{uuid} / 新栈 magv2:captcha:code:{uuid}），免 OCR。
用法: python cutover_precheck.py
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

STACKS = {
    "OLD": {
        "base": "http://127.0.0.1:8080",
        "clientid": "e5cd7e4891bf95d1d19206ce24a7b32e",
        "bearer": True,
        "captcha_keys": ["global:captcha_codes:"],
    },
    "NEW": {
        "base": "http://127.0.0.1:8083",
        "clientid": "magv2",
        "bearer": False,
        "captcha_keys": ["magv2:captcha:code:", "global:captcha_codes:"],
    },
}
USER = "admin"
PWD = "admin123"
REDIS_PASS = require("MAG_REDIS_PASSWORD")

PROBES = [
    "/getInfo",
    "/system/user/getInfo",
    "/getRouters",
    "/system/menu/getRouters",
    "/system/user/list?pageNum=1&pageSize=1",
    "/system/role/list?pageNum=1&pageSize=1",
    "/system/menu/list",
    "/system/dept/list",
    "/system/post/list?pageNum=1&pageSize=1",
    "/system/dict/type/list?pageNum=1&pageSize=1",
    "/system/config/list?pageNum=1&pageSize=1",
    "/system/notice/list?pageNum=1&pageSize=1",
    "/system/client/list?pageNum=1&pageSize=1",
    "/system/oss/list?pageNum=1&pageSize=1",
    "/monitor/cache",
    "/monitor/online/list?pageNum=1&pageSize=1",
    "/mag/dashboard/kpi",
    "/mag/infra/status",
]


def http(url, method="GET", headers=None, payload=None, timeout=10):
    req = urllib.request.Request(url, method=method)
    for k, v in (headers or {}).items():
        req.add_header(k, v)
    if payload is not None:
        req.add_header("Content-Type", "application/json")
        req.data = json.dumps(payload).encode()
    try:
        with urllib.request.urlopen(req, timeout=timeout) as r:
            return r.status, r.read().decode("utf-8", "ignore")
    except urllib.error.HTTPError as e:
        return e.code, e.read().decode("utf-8", "ignore")
    except Exception as e:  # noqa
        return -1, "ERR:%s" % e


def redis_get(key):
    p = subprocess.run(
        ["docker", "exec", "ruoyi-redis", "redis-cli", "-a", REDIS_PASS,
         "--no-auth-warning", "GET", key],
        capture_output=True, text=True,
    )
    v = p.stdout.strip()
    if len(v) >= 2 and v[0] == '"' and v[-1] == '"':
        v = v[1:-1]
    return v


def login(cfg):
    st, body = http(cfg["base"] + "/auth/code")
    try:
        uuid = json.loads(body)["data"]["uuid"]
    except Exception:
        return None, "captcha获取失败 st=%s" % st
    code = ""
    for pfx in cfg["captcha_keys"]:
        code = redis_get(pfx + uuid)
        if code:
            break
    st, body = http(cfg["base"] + "/auth/login", "POST", payload={
        "username": USER, "password": PWD, "code": code, "uuid": uuid,
        "clientId": cfg["clientid"], "grantType": "password",
    })
    try:
        d = json.loads(body)
    except Exception:
        return None, "登录返回非JSON st=%s" % st
    tok = (d.get("data") or {}).get("access_token")
    if not tok:
        return None, "登录失败 code=%s msg=%s" % (d.get("code"), d.get("msg"))
    return tok, "OK(code=%s)" % (code or "空")


def auth_headers(cfg, token):
    val = ("Bearer " + token) if cfg["bearer"] else token
    return {"Authorization": val, "clientid": cfg["clientid"]}


def shape(body):
    try:
        d = json.loads(body)
    except Exception:
        return "-", "非JSON(%dB)" % len(body)
    code = d.get("code", "-")
    data = d.get("data", None)
    if data is None:
        return code, "data=null"
    if isinstance(data, list):
        return code, "list[%d]" % len(data)
    if isinstance(data, dict):
        extra = ""
        for k in ("total", "rows"):
            if k in data:
                v = data[k]
                extra += " %s=%s" % (k, len(v) if isinstance(v, list) else v)
        return code, "obj{%d}%s" % (len(data), extra)
    return code, type(data).__name__


def main():
    print("=" * 92)
    print("切流前联调预检（只读）—— 旧栈 8080 vs 新栈 8083")
    print("=" * 92)
    tokens = {}
    for name, cfg in STACKS.items():
        tok, msg = login(cfg)
        tokens[name] = tok
        fmt = "Bearer <JWT>" if cfg["bearer"] else "<裸token>"
        print("  [%s] %-22s 鉴权=%-14s clientid=%-34s 登录=%s"
              % (name, cfg["base"], fmt, cfg["clientid"], msg))
    if not all(tokens.values()):
        print("\n!! 登录未全部成功，无法继续")
        return
    print()
    hdr = "%-44s %-24s %-24s %s" % ("接口", "OLD(8080)", "NEW(8083)", "判定")
    print(hdr)
    print("-" * len(hdr))
    same = diff = 0
    rows = []
    for path in PROBES:
        cells = {}
        for name, cfg in STACKS.items():
            st, body = http(cfg["base"] + path, headers=auth_headers(cfg, tokens[name]))
            code, sh = shape(body)
            cells[name] = "HTTP%s/code%s %s" % (st, code, sh)
            cells[name + "_code"] = code
        verdict = "==" if cells["OLD_code"] == cells["NEW_code"] else "!! DIFF"
        if verdict == "==":
            same += 1
        else:
            diff += 1
        rows.append((path, cells["OLD"], cells["NEW"], verdict))
    for path, o, n, v in rows:
        print("%-44s %-24s %-24s %s" % (path[:44], o, n, v))
    print("-" * len(hdr))
    print("合计: %d 项一致 / %d 项差异 / 共 %d 项" % (same, diff, len(PROBES)))


if __name__ == "__main__":
    main()
