#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
单栈 E2E（仅 mag-server :8083）：登录 → 六域读面 → 数据权限 → stream ingest 密钥/IP 校验。

用法：python e2e_single_stack.py
环境：MAG_E2E_BASE（默认 http://127.0.0.1:8083）
      MAG_DEVICE_BASE（默认 http://127.0.0.1:8093，设备写面）
      MAG_GW_INGEST_KEY（来自 script/docker/.env）
      MAG_DP_USER/MAG_DP_PWD（非超管验收账号，默认 test/666666，data_scope=本部门及以下）
      MAG_DP_NOPERM_USER/MAG_DP_NOPERM_PWD（无 system 权限账号，默认 test1/666666）
"""
import json
import os
import sys
from pathlib import Path
_ROOT = next(p for p in Path(__file__).resolve().parents if (p / "scripts" / "magenv.py").exists())
sys.path.insert(0, str(_ROOT / "scripts"))
from magenv import require

from golden_diff import NEW, http, login_new

BASE = os.environ.get("MAG_E2E_BASE", NEW)
DEVICE = os.environ.get("MAG_DEVICE_BASE", "http://127.0.0.1:8093")
GW_KEY = require("MAG_GW_INGEST_KEY")
# 数据权限验收账号（种子：test→role test1 data_scope=4 本部门及以下；test1→role test2 无 system 权限）
DP_USER = os.environ.get("MAG_DP_USER", "test")
DP_PWD = os.environ.get("MAG_DP_PWD", "666666")
NOPERM_USER = os.environ.get("MAG_DP_NOPERM_USER", "test1")
NOPERM_PWD = os.environ.get("MAG_DP_NOPERM_PWD", "666666")
FAILS = []
CHECKS = []


def check(name, ok, detail=""):
    mark = "OK" if ok else "FAIL"
    print(f"[e2e] {mark} {name}" + (f" :: {detail}" if detail else ""))
    CHECKS.append(name)
    if not ok:
        FAILS.append(f"{name}: {detail}")


def login(user, pwd):
    """按用户名/口令登录，返回 Authorization 头（Sa-Token 裸 token）。"""
    body = json.dumps({"username": user, "password": pwd})
    st, raw = http("POST", BASE + "/auth/login",
                   {"Content-Type": "application/json"}, body)
    if st != 200:
        raise RuntimeError(f"login {user} -> {st}: {raw[:200]}")
    return {"Authorization": json.loads(raw)["data"]["access_token"]}


def data_permission_checks():
    """数据权限验收：超管全量；非超管仅本部门（及以下）；无权限 403；未认证 401。"""
    # 超管基线
    st, raw = http("GET", BASE + "/system/user/list?pageNum=1&pageSize=200", login_new())
    admin_total = json.loads(raw)["data"]["total"]
    check("dp super admin unfiltered", st == 200 and admin_total >= 1, f"total={admin_total}")

    # 非超管（本部门及以下）：应为超管的真子集
    dp_auth = login(DP_USER, DP_PWD)
    st, raw = http("GET", BASE + "/system/user/list?pageNum=1&pageSize=200", dp_auth)
    body = json.loads(raw)
    rows = body.get("data", {}).get("rows", []) if isinstance(body.get("data"), dict) else []
    dp_total = body.get("data", {}).get("total") if isinstance(body.get("data"), dict) else -1
    check("dp non-admin filtered subset",
          st == 200 and body.get("code") == 200 and 0 <= dp_total < admin_total,
          f"admin={admin_total} {DP_USER}={dp_total}")

    # 非超管可见用户必须落在其可见部门（本部门及以下）子树内
    st, raw = http("GET", BASE + "/system/dept/list", dp_auth)
    dept_ids = {d.get("deptId") for d in (json.loads(raw).get("data") or [])}
    outside = [u.get("userName") for u in rows if u.get("deptId") not in dept_ids]
    check("dp non-admin users within dept subtree", not outside,
          f"depts={sorted(dept_ids)} outside={outside}")

    # 无 system 权限账号：旧栈 sa-token 契约 → HTTP200 + body.code=403
    st, raw = http("GET", BASE + "/system/user/list?pageNum=1&pageSize=5", login(NOPERM_USER, NOPERM_PWD))
    code = json.loads(raw).get("code") if raw else None
    check("dp no-permission denied 403", st == 200 and code == 403, f"st={st} code={code}")

    # 未认证 → 401
    st, raw = http("GET", BASE + "/system/user/list?pageNum=1&pageSize=5")
    check("dp unauthenticated 401", st == 200 and json.loads(raw).get("code") == 401,
          f"st={st} code={json.loads(raw).get('code')}")


def main():
    auth = login_new()
    paths = [
        ("GET", "/mag/mission/list?pageNum=1&pageSize=5"),
        ("GET", "/mag/device/list?pageNum=1&pageSize=5"),
        ("GET", "/mag/mapprod/list?pageNum=1&pageSize=5"),
        ("GET", "/mag/plan/list?pageNum=1&pageSize=5"),
        ("GET", "/mag/datasource/list?pageNum=1&pageSize=5"),
        ("GET", "/mag/infra/postgis/sync-status"),
    ]
    for method, path in paths:
        target = DEVICE if path.startswith("/mag/device/") else BASE
        st, raw = http(method, target + path, auth)
        body = json.loads(raw) if raw else {}
        check(path, st == 200 and body.get("code") == 200, f"st={st} code={body.get('code')}")

    # 数据权限验收（P1-R4）：超管全量 / 非超管仅本部门 / 无权限 403 / 未认证 401
    data_permission_checks()

    # ingest：无 key 应拒
    st, raw = http(
        "POST",
        BASE + "/mag/stream/ingest",
        {"Content-Type": "application/json"},
        '{"messages":[]}',
    )
    b = json.loads(raw) if raw else {}
    check("ingest no key", b.get("code") != 200 or "invalid" in str(b.get("msg", "")).lower(), raw[:120])

    # ingest：有 key 空 messages 应 OK
    st, raw = http(
        "POST",
        BASE + "/mag/stream/ingest",
        {"Content-Type": "application/json", "X-Mag-Gateway-Key": GW_KEY},
        '{"messages":[]}',
    )
    b = json.loads(raw) if raw else {}
    check("ingest with key", st == 200 and b.get("code") == 200, f"st={st} code={b.get('code')}")

    if FAILS:
        print("\n".join(FAILS), file=sys.stderr)
        sys.exit(1)
    print(f"[e2e] ALL PASS ({len(CHECKS)} checks)")


if __name__ == "__main__":
    main()
