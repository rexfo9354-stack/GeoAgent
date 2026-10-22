#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""开放 API 面探测：旧 8080 运行时为契约权威，输出精确 status / content-type / body。

覆盖：token 四式（合法/坏 id/坏 secret/畸形体/空对象）、签名五式（无头/幽灵客户端/
时间戳过期/坏签名/合法签名）、/mag/bootstrap 认证读面。
全部只读（token 与签名鉴权均为读路径，不写库）。
"""
import hashlib
import json
import sys
import time

sys.stdout.reconfigure(encoding="utf-8", errors="replace")
sys.stderr.reconfigure(encoding="utf-8", errors="replace")

import urllib.error
import urllib.request

from golden_diff import OLD, login_old

# mag_api_client 种子客户端（注意：不是 golden_diff.CLIENT_ID——
# 那个是旧栈 OAuth 的 clientid 请求头值，与此处开放 API 客户端 id 无关）
MAG_CLIENT_ID = "mag-demo-client"
# 库内 mag_api_client 种子（sha256 形态存储；签名直接用存储值，token 走恒等分支）
SECRET_STORED = ("f1c4cb7179aa99908a86e38ca3c04eef"
                 "2208a4b2a4bc56d3c69bb934a21f0692")


def make_sig(ts, method, path, client_id=MAG_CLIENT_ID, secret=SECRET_STORED):
    payload = f"{client_id}\n{ts}\n{method}\n{path}\n{secret}"
    return hashlib.sha256(payload.encode("utf-8")).hexdigest()


def http_full(method, url, headers=None, body=None, timeout=30):
    """http() 的超集：额外返回响应头（探测 401 面的 content-type）。"""
    h = dict(headers or {})
    if body is not None:
        h.setdefault("Content-Type", "application/json")
    req = urllib.request.Request(
        url, method=method, data=body.encode("utf-8") if body is not None else None,
        headers=h,
    )
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            return resp.status, dict(resp.headers), resp.read().decode("utf-8")
    except urllib.error.HTTPError as e:
        return e.code, dict(e.headers), e.read().decode("utf-8")


def show(tag, status, headers, raw):
    ct = headers.get("Content-Type") or headers.get("content-type")
    print(f"[{tag}] HTTP {status} ct={ct}")
    print(f"    body={raw[:600]}")


def main():
    now = str(int(time.time() * 1000))
    results = []

    # ---- token 四式 + 空对象 ----
    probes = [
        ("token.valid",
         json.dumps({"clientId": MAG_CLIENT_ID, "clientSecret": SECRET_STORED})),
        ("token.bad_id",
         json.dumps({"clientId": "no-such-client", "clientSecret": "x"})),
        ("token.bad_secret",
         json.dumps({"clientId": MAG_CLIENT_ID, "clientSecret": "wrong"})),
        ("token.malformed", "not-json"),
        ("token.empty_obj", "{}"),
    ]
    for tag, body in probes:
        st, hdrs, raw = http_full("POST", OLD + "/open-api/mag/token", None, body)
        show(tag, st, hdrs, raw)
        results.append({"tag": tag, "status": st, "body": _try_json(raw)})

    # ---- 签名五式 ----
    path = "/open-api/mag/bootstrap"
    sig_probes = [
        ("boot.no_headers", {}),
        ("boot.ghost_client",
         {"X-Mag-Client-Id": "ghost-client",
          "X-Mag-Timestamp": now,
          "X-Mag-Signature": "00" * 32}),
        ("boot.expired_ts",
         {"X-Mag-Client-Id": MAG_CLIENT_ID,
          "X-Mag-Timestamp": "1000",
          "X-Mag-Signature": "00" * 32}),
        ("boot.bad_sig",
         {"X-Mag-Client-Id": MAG_CLIENT_ID,
          "X-Mag-Timestamp": now,
          "X-Mag-Signature": "00" * 32}),
        ("boot.valid_sig",
         {"X-Mag-Client-Id": MAG_CLIENT_ID,
          "X-Mag-Timestamp": now,
          "X-Mag-Signature": make_sig(now, "GET", path)}),
    ]
    for tag, hdrs in sig_probes:
        st, rh, raw = http_full("GET", OLD + path, hdrs, None)
        if tag == "boot.valid_sig":
            try:
                j = json.loads(raw)
                keys = sorted(j.get("data") or {})
                raw = (f"<bootstrap envelope code={j.get('code')} "
                       f"data_keys={keys}>")
            except ValueError:
                pass
        show(tag, st, rh, raw)
        results.append({"tag": tag, "status": st,
                        "body": _try_json(raw)})

    # ---- /mag/bootstrap 认证读面（确认部署 jar 含该路由） ----
    auth = login_old()
    st, rh, raw = http_full("GET", OLD + "/mag/bootstrap", auth, None)
    try:
        j = json.loads(raw)
        data = j.get("data") or {}
        brief = (f"code={j.get('code')} "
                 f"data_keys={sorted(data) if isinstance(data, dict) else type(data).__name__}")
        if isinstance(data, dict):
            brief += " counts=" + json.dumps(
                {k: len(v) for k, v in data.items() if isinstance(v, list)},
                ensure_ascii=False)
    except ValueError:
        brief = raw[:300]
    show("mag.bootstrap.authed", st, rh, brief)
    results.append({"tag": "mag.bootstrap.authed", "status": st, "body": "brief"})

    out = Path("golden") / "probe_openapi.json"
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text(json.dumps(results, ensure_ascii=False, indent=1),
                   encoding="utf-8")
    print(f"\nsaved -> {out}")
    return 0


def _try_json(raw):
    try:
        return json.loads(raw)
    except ValueError:
        return raw[:400]


if __name__ == "__main__":
    from pathlib import Path
    sys.exit(main())
