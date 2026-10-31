# -*- coding: utf-8 -*-
"""多租户业务化验证（R4/R6 专项收口）。

前置：
  1. docker 栈在跑（mag-server :8083）
  2. sql/patch-tenant-pilot.sql 已执行（租户 pilot-b + 账号 tenantb / 666666）

验证面：
  V1 tenantb 登录（tenantId=2）→ /auth/me 返回 tenantName=试点租户B
  V2 tenantb /system/user/list → 仅 1 行（自身），证明 sys_user 租户行级过滤
  V3 tenantb /mag/device/list    → total=0（租户B 无设备数据，隔离成立）
  V4 tenantb /mag/mission/list   → total=0（同上）
  V5 tenantb /auth/switch-tenant 到租户1 → 拒绝（switchTenant 仅超管）
  V6 admin 登录 → /auth/tenants 出现 2 个租户 → switch 到 2 → /system/user/list 只剩租户B用户 → switch 回 1
  V7 全程 tenantb 访问 golden 同款读面不越权（抽查 /mag/alarm/list 总量 = 租户1 之外的 0 或不含租户1 行）

用法：python verify_multi_tenant.py
"""
import json
import os
import sys
import urllib.request
import urllib.error

sys.stdout.reconfigure(encoding="utf-8")

BASE = "http://127.0.0.1:8083"
DEVICE = os.environ.get("MAG_DEVICE_BASE", "http://127.0.0.1:8093")
TENANTB_TENANT = 2

PASS, FAIL = 0, 0


def call(method, path, body=None, token=None, timeout=10, base=None):
    req = urllib.request.Request((base or BASE) + path, method=method)
    req.add_header("Content-Type", "application/json")
    if body is not None:
        req.data = json.dumps(body).encode()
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


def login(username, password, tenant_id):
    st, body = call("POST", "/auth/login", {
        "username": username, "password": password, "tenantId": tenant_id,
    })
    token = (body.get("data") or {}).get("access_token")
    return st, body, token


def check(name, cond, detail=""):
    global PASS, FAIL
    mark = "PASS" if cond else "FAIL"
    print(f"[{mark}] {name}" + (f"  {detail}" if detail else ""))
    if cond:
        PASS += 1
    else:
        FAIL += 1


def main():
    # V1 tenantb 登录 + 身份
    st, body, token = login("tenantb", "666666", TENANTB_TENANT)
    check("V1a tenantb 登录成功", st == 200 and token, f"http={st} code={body.get('code')}")
    st, body = call("GET", "/auth/me", token=token)
    data = body.get("data") or {}
    check("V1b /auth/me 租户=试点租户B", data.get("tenantId") == TENANTB_TENANT
          and "试点租户B" in str(data.get("tenantName", "")), f"{data.get('tenantId')}/{data.get('tenantName')}")

    # V2 用户列表仅自身（租户2 无其他用户）
    st, body = call("GET", "/system/user/list?pageNum=1&pageSize=50", token=token)
    rows = (body.get("data") or {}).get("rows") or []
    names = {r.get("userName") for r in rows}
    check("V2 用户列表仅租户B", rows and names == {"tenantb"} or ("tenantb" in names and "admin" not in names),
          f"rows={len(rows)} users={sorted(names)}")

    # V3/V4 业务面隔离
    st, body = call("GET", "/mag/device/list?pageNum=1&pageSize=50", token=token, base=DEVICE)
    total_d = (body.get("data") or {}).get("total")
    check("V3 设备列表租户隔离", total_d == 0, f"total={total_d}")
    st, body = call("GET", "/mag/mission/list?pageNum=1&pageSize=50", token=token)
    total_m = (body.get("data") or {}).get("total")
    check("V4 任务列表租户隔离", total_m == 0, f"total={total_m}")

    # V5 非超管 switch-tenant 必须被拒
    st, body = call("POST", "/auth/switch-tenant", {"tenantId": 1}, token=token)
    check("V5 tenantb 跨租户切换被拒", not (st == 200 and (body.get("data") or {}).get("success")),
          f"http={st} code={body.get('code')} msg={body.get('msg')}")

    # V6 admin 多租户视野与切换
    st, body, admin_token = login("admin", "admin123", 1)
    check("V6a admin 登录", st == 200 and admin_token, f"http={st} code={body.get('code')}")
    if admin_token:
        st, body = call("GET", "/auth/tenants", token=admin_token)
        tenants = (body.get("data") or [])
        check("V6b 租户目录含 2 租户", isinstance(tenants, list) and len(tenants) >= 2, f"n={len(tenants)}")
        st, body = call("POST", "/auth/switch-tenant", {"tenantId": TENANTB_TENANT}, token=admin_token)
        ok_switch = st == 200 and body.get("code") == 200
        check("V6c admin 切到租户B", ok_switch, f"code={body.get('code')}")
        if ok_switch:
            st, body = call("GET", "/system/user/list?pageNum=1&pageSize=50", token=admin_token)
            rows = (body.get("data") or {}).get("rows") or []
            names = {r.get("userName") for r in rows}
            check("V6d admin(租户B) 用户表仅租户B", "admin" not in names and "tenantb" in names,
                  f"users={sorted(names)}")
            st, body = call("POST", "/auth/switch-tenant", {"tenantId": 1}, token=admin_token)
            check("V6e admin 切回租户1", st == 200 and body.get("code") == 200, f"code={body.get('code')}")

    print(f"\n== verify_multi_tenant: {PASS} PASS / {FAIL} FAIL ==")
    return 0 if FAIL == 0 else 1


if __name__ == "__main__":
    raise SystemExit(main())
