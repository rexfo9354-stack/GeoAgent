#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""边界面补充探测（旧 8080 运行时为契约权威）：
 1 缺 clientSecret / null secret -> sha256Hex(null) 的 hutool 语义（NPE 500 vs 放行 200）
 2 GET /open-api/mag/token（错误方法面）
 3 POST 无 Content-Type（415 面）
只读（token 端点无写副作用）。
"""
import json
import sys
import urllib.error
import urllib.request

sys.stdout.reconfigure(encoding="utf-8", errors="replace")
sys.stderr.reconfigure(encoding="utf-8", errors="replace")

URL = "http://127.0.0.1:8080/open-api/mag/token"


def hit(tag, method="POST", body=None, ctype=True):
    headers = {"Content-Type": "application/json"} if ctype else {}
    data = body.encode("utf-8") if body is not None else None
    req = urllib.request.Request(URL, method=method, data=data, headers=headers)
    try:
        with urllib.request.urlopen(req, timeout=15) as r:
            print(f"[{tag}] HTTP {r.status} | {r.read().decode('utf-8')[:300]}")
    except urllib.error.HTTPError as e:
        print(f"[{tag}] HTTP {e.code} | {e.read().decode('utf-8')[:300]}")


def main():
    hit("missing-secret", body=json.dumps({"clientId": "mag-demo-client"}))
    hit("null-secret",
        body=json.dumps({"clientId": "mag-demo-client", "clientSecret": None}))
    hit("get-token", method="GET")
    hit("post-no-ct", body='{"clientId":"x"}', ctype=False)
    return 0


if __name__ == "__main__":
    sys.exit(main())
