#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
open-api 域 E2E：旧 8080 vs 新 8083 逐面双面深等 + 牺牲行负向面。

面清单（每面双侧同打：新侧钉期望值，双面 http + body 深等）：
  1  token.valid        换票成功信封（data 键序 / headers 键集 / signPayload 字面量）
  2  token.bad_id       client_id 无效
  3  token.bad_secret   client_secret 无效
  4  token.malformed    畸形体 400 请求参数格式错误
  5  token.empty        空对象 → client_id 无效（MP eq(null) 无命中）
  6  token.no_secret    合法 id 缺 secret → client_secret 无效（sha256Hex(null) 不摘要）
  7  token.get_405      错误方法 405（Spring 原文）
  8  token.no_ct        POST 无 Content-Type → servlet 族固定文案 500
  9  boot.nosig         401 裸信封（无 data 键 + ct 双面一致）
 10  boot.ghost         幽灵客户端 401 无效的 client_id
 11  boot.ts_expired    时间戳过期 401
 12  boot.ts_nan        时间戳非数字 401 X-Mag-Timestamp 无效
 13  boot.bad_sig       坏签名 401 签名验证失败
 14  boot.signed        合法签名 200 13 键 bootstrap（深等整包）
 15  expire.*           牺牲行过期客户端：token 路径 500 + 签名路径 401「客户端已过期」
 16  rate.*             牺牲行 rpm=2：8 连打 →「开放 API 请求超限（2 RPM）」（抗分钟边界）
牺牲行前缀 E2E-OA-，finally 清除（mag_api_client；旧栈内存缓存按 id 隔离无残留影响）。

用法：python e2e_openapi.py        （需旧 8080 与新 8083 同时在跑）
"""
import hashlib
import json
import subprocess
import sys
import time
import urllib.error
import urllib.request
import uuid
from pathlib import Path
_ROOT = next(p for p in Path(__file__).resolve().parents if (p / "scripts" / "magenv.py").exists())
sys.path.insert(0, str(_ROOT / "scripts"))
from magenv import require

sys.path.insert(0, str(Path(__file__).parent))
import golden_diff as g  # noqa: E402  复用 OLD/NEW/MAG_CLIENT_ID/MAG_CLIENT_SECRET_STORED/deep_eq

try:
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    sys.stderr.reconfigure(encoding="utf-8", errors="replace")
except Exception:
    pass

OLD = g.OLD
NEW = g.NEW
MYSQL_PASS = require("MAG_DB_PASSWORD")
SECRET_STORED = "e2e-openapi-secret"  # 牺牲行存储值（明文即存储值，签名与换票两支均可用）
SIGNED_PATH = "/open-api/mag/bootstrap"

results = []


def esc(v):
    """ASCII 安全转义（PS 控制台避免 mojibake）。"""
    return str(v).encode("unicode_escape").decode("ascii")


def check(name, cond, detail=""):
    ok = bool(cond)
    results.append((name, ok))
    line = f"[{'PASS' if ok else 'FAIL'}] {name}"
    if detail:
        line += f"  ({detail})"
    print(line, flush=True)
    return ok


def mysql(q):
    r = subprocess.run(
        ["docker", "exec", "ruoyi-mysql", "mysql", "-uroot", "-p" + MYSQL_PASS,
         "-D", "ry-vue", "-N", "-e", q],
        capture_output=True, text=True, timeout=30)
    if r.returncode != 0:
        raise RuntimeError(f"mysql failed: {esc(r.stderr[:300])}")
    return [ln for ln in r.stdout.splitlines() if ln.strip()]


def cleanup():
    mysql("DELETE FROM mag_api_client WHERE client_id LIKE 'E2E-OA-%'")


def insert_client(cid, rpm, expire_at="NULL"):
    exp = "NULL" if expire_at == "NULL" else f"'{expire_at}'"
    mysql(
        "INSERT INTO mag_api_client (client_id, client_secret, client_name,"
        " scopes, rate_limit_rpm, status, expire_at)"
        f" VALUES ('{cid}', '{SECRET_STORED}', 'e2e-openapi',"
        f" 'mag:read', {rpm}, 'active', {exp})")


def now_ts():
    return str(int(time.time() * 1000))


def sig_headers(client_id, secret_stored, method="GET", path=SIGNED_PATH):
    """逐面现算合法签名（±5min 偏斜窗内，存储值参与摘要）。"""
    ts = now_ts()
    payload = f"{client_id}\n{ts}\n{method}\n{path}\n{secret_stored}"
    sig = hashlib.sha256(payload.encode("utf-8")).hexdigest()
    return {"X-Mag-Client-Id": client_id, "X-Mag-Timestamp": ts, "X-Mag-Signature": sig}


def call(base, method, path, body=None, hdr_fn=None, with_ct=True):
    """返回 (http_status, parsed_body, content_type)；hdr_fn 每次调用现算（时间戳新鲜度）。"""
    headers = dict(hdr_fn() or {}) if hdr_fn else {}
    data = None
    if body is not None:
        data = body.encode("utf-8")
        if with_ct:
            headers.setdefault("Content-Type", "application/json")
    req = urllib.request.Request(base + path, method=method, data=data, headers=headers)
    try:
        with urllib.request.urlopen(req, timeout=60) as resp:
            status = resp.status
            raw = resp.read().decode("utf-8")
            ct = resp.headers.get("Content-Type")
    except urllib.error.HTTPError as e:
        status = e.code
        raw = e.read().decode("utf-8")
        ct = e.headers.get("Content-Type")
    try:
        payload = json.loads(raw)
    except Exception:
        payload = {"_raw": esc(raw[:300])}
    return status, payload, ct


def face(name, method, path, body=None, hdr_fn=None, with_ct=True,
         exp_http=None, exp_code=None, exp_msg=None):
    """双面同打：新侧期望值 + 双面 http 相等 + body 深等。返回 (old, new) 三元组。"""
    o = call(OLD, method, path, body, hdr_fn, with_ct)
    n = call(NEW, method, path, body, hdr_fn, with_ct)
    if exp_http is not None:
        check(f"{name} new http={exp_http}", n[0] == exp_http,
              f"got {n[0]} body={esc(str(n[1])[:200])}")
    if exp_code is not None:
        check(f"{name} new code={exp_code}", n[1].get("code") == exp_code,
              f"got {n[1].get('code')}")
    if exp_msg is not None:
        check(f"{name} new msg", n[1].get("msg") == exp_msg,
              f"got {esc(n[1].get('msg'))}")
    check(f"{name} 双面 http", o[0] == n[0], f"old={o[0]} new={n[0]}")
    eq, diffs = g.deep_eq(o[1], n[1])
    check(f"{name} 双面 body 深等", eq, esc("; ".join(diffs[:3])[:300]))
    return o, n


def run_rate(base, hdr_fn):
    return [call(base, "GET", SIGNED_PATH, None, hdr_fn)[:2] for _ in range(8)]


def main():
    cleanup()  # 上轮残留兜底
    exp_id = f"E2E-OA-EXP-{uuid.uuid4().hex[:8]}"
    rate_id = f"E2E-OA-RATE-{uuid.uuid4().hex[:8]}"
    try:
        # ---- 预检：双侧可达且签名面无头 → 401 ----
        for base in (OLD, NEW):
            try:
                s, p, _ = call(base, "GET", SIGNED_PATH)
            except urllib.error.URLError as e:
                raise RuntimeError(f"{base} 不可达（需旧 8080 与新 8083 同时在跑）: {e}")
            if s != 401:
                raise RuntimeError(f"{base} 预检异常：无头签名面期望 401，实得 {s} {esc(str(p)[:200])}")

        # ---- 1 token.valid：成功信封与字面量 ----
        body_ok = json.dumps({"clientId": g.MAG_CLIENT_ID,
                              "clientSecret": g.MAG_CLIENT_SECRET_STORED})
        _, n = face("token.valid", "POST", "/open-api/mag/token", body_ok,
                    exp_http=200, exp_code=200, exp_msg="操作成功")
        d = n[1].get("data") or {}
        check("token.valid data 键序",
              list(d.keys()) == ["clientId", "tenantId", "scopes", "rateLimitRpm",
                                 "signAlgo", "signPayload", "headers"],
              f"got {list(d.keys())}")
        check("token.valid headers 键集",
              set((d.get("headers") or {}).keys())
              == {"X-Mag-Client-Id", "X-Mag-Timestamp", "X-Mag-Signature"},
              f"got {sorted((d.get('headers') or {}).keys())}")
        check("token.valid signPayload 字面量",
              d.get("signPayload") == "clientId\\ntimestamp\\nMETHOD\\npath\\nclientSecret",
              f"got {esc(d.get('signPayload'))}")
        check("token.valid 常量",
              d.get("signAlgo") == "SHA256" and d.get("rateLimitRpm") == 600
              and d.get("tenantId") == 1 and d.get("scopes") == "mag:read,mag:write"
              and d.get("clientId") == g.MAG_CLIENT_ID,
              f"got {esc(str({k: d.get(k) for k in ('signAlgo','rateLimitRpm','tenantId','scopes','clientId')}))}")

        # ---- 2-6 token 失败五式 ----
        face("token.bad_id", "POST", "/open-api/mag/token",
             json.dumps({"clientId": "no-such-client", "clientSecret": "x"}),
             exp_http=200, exp_code=500, exp_msg="client_id 无效")
        face("token.bad_secret", "POST", "/open-api/mag/token",
             json.dumps({"clientId": g.MAG_CLIENT_ID, "clientSecret": "wrong"}),
             exp_http=200, exp_code=500, exp_msg="client_secret 无效")
        face("token.malformed", "POST", "/open-api/mag/token", "not-json",
             exp_http=200, exp_code=400, exp_msg="请求参数格式错误")
        face("token.empty", "POST", "/open-api/mag/token", "{}",
             exp_http=200, exp_code=500, exp_msg="client_id 无效")
        face("token.no_secret", "POST", "/open-api/mag/token",
             json.dumps({"clientId": g.MAG_CLIENT_ID}),
             exp_http=200, exp_code=500, exp_msg="client_secret 无效")

        # ---- 7-8 方法/媒体类型面 ----
        face("token.get_405", "GET", "/open-api/mag/token",
             exp_http=200, exp_code=405,
             exp_msg="Request method 'GET' is not supported")
        face("token.no_ct", "POST", "/open-api/mag/token", '{"clientId":"x"}',
             with_ct=False, exp_http=200, exp_code=500,
             exp_msg="发生未知异常，请联系管理员")

        # ---- 9 签名鉴权 401 裸信封（无 data 键 + ct 一致） ----
        o, n = face("boot.nosig", "GET", SIGNED_PATH,
                    exp_http=401, exp_code=401,
                    exp_msg="缺少开放 API 鉴权头：X-Mag-Client-Id / X-Mag-Timestamp / X-Mag-Signature")
        check("boot.nosig 无 data 键", "data" not in o[1] and "data" not in n[1],
              f"old={sorted(o[1])} new={sorted(n[1])}")
        check("boot.nosig ct 双面一致", o[2] == n[2], f"old={o[2]} new={n[2]}")
        check("boot.nosig ct json", (n[2] or "").startswith("application/json"),
              f"got {n[2]}")

        # ---- 10-13 签名鉴权失败面 ----
        face("boot.ghost", "GET", SIGNED_PATH,
             hdr_fn=lambda: {"X-Mag-Client-Id": "ghost-client",
                             "X-Mag-Timestamp": now_ts(),
                             "X-Mag-Signature": "00" * 32},
             exp_http=401, exp_code=401, exp_msg="无效的 client_id")
        face("boot.ts_expired", "GET", SIGNED_PATH,
             hdr_fn=lambda: {"X-Mag-Client-Id": g.MAG_CLIENT_ID,
                             "X-Mag-Timestamp": "1000",
                             "X-Mag-Signature": "00" * 32},
             exp_http=401, exp_code=401, exp_msg="请求时间戳过期")
        face("boot.ts_nan", "GET", SIGNED_PATH,
             hdr_fn=lambda: {"X-Mag-Client-Id": g.MAG_CLIENT_ID,
                             "X-Mag-Timestamp": "abc",
                             "X-Mag-Signature": "00" * 32},
             exp_http=401, exp_code=401, exp_msg="X-Mag-Timestamp 无效")
        face("boot.bad_sig", "GET", SIGNED_PATH,
             hdr_fn=lambda: {"X-Mag-Client-Id": g.MAG_CLIENT_ID,
                             "X-Mag-Timestamp": now_ts(),
                             "X-Mag-Signature": "00" * 32},
             exp_http=401, exp_code=401, exp_msg="签名验证失败")

        # ---- 14 合法签名读面 ----
        _, n = face("boot.signed", "GET", SIGNED_PATH,
                    hdr_fn=lambda: sig_headers(g.MAG_CLIENT_ID,
                                               g.MAG_CLIENT_SECRET_STORED),
                    exp_http=200, exp_code=200, exp_msg="操作成功")
        want_keys = {"alarms", "calibCoeffs", "coverageCells", "deviceCerts",
                     "deviceGroups", "devices", "gwConnections", "mapProducts",
                     "missions", "plans", "prodJobs", "spatials", "transferJobs"}
        check("boot.signed 13 键集", set((n[1].get("data") or {}).keys()) == want_keys,
              f"got {sorted((n[1].get('data') or {}).keys())}")

        # ---- 15 牺牲行：过期客户端 ----
        insert_client(exp_id, 600, expire_at="2020-01-01 00:00:00")
        face("expire.token", "POST", "/open-api/mag/token",
             json.dumps({"clientId": exp_id, "clientSecret": SECRET_STORED}),
             exp_http=200, exp_code=500, exp_msg="客户端已过期")
        # 过期检查先于签名：占位签名即可到达过期面
        face("expire.boot", "GET", SIGNED_PATH,
             hdr_fn=lambda: {"X-Mag-Client-Id": exp_id,
                             "X-Mag-Timestamp": now_ts(),
                             "X-Mag-Signature": "00" * 32},
             exp_http=401, exp_code=401, exp_msg="客户端已过期")

        # ---- 16 牺牲行：限流 rpm=2（8 连打抗分钟边界） ----
        insert_client(rate_id, 2)
        hdr = lambda: sig_headers(rate_id, SECRET_STORED)  # noqa: E731
        o_res = run_rate(OLD, hdr)
        n_res = run_rate(NEW, hdr)
        first_limited = {}
        for tag, res in (("old", o_res), ("new", n_res)):
            check(f"rate.{tag} 前两枚放行",
                  all(s == 200 for s, _ in res[:2]),
                  f"got {[s for s, _ in res[:2]]}")
            lim = next((p for s, p in res
                        if s == 401 and str(p.get("msg", "")).startswith("开放 API 请求超限")),
                       None)
            check(f"rate.{tag} 出现限流面", lim is not None,
                  f"statuses={[s for s, _ in res]}")
            first_limited[tag] = lim
            last_s, last_p = res[-1]
            check(f"rate.{tag} 末次限流文案",
                  last_s == 401 and last_p.get("msg") == "开放 API 请求超限（2 RPM）",
                  f"got {last_s} {esc(last_p.get('msg'))}")
        if first_limited["old"] is not None and first_limited["new"] is not None:
            eq, diffs = g.deep_eq(first_limited["old"], first_limited["new"])
            check("rate 限流体双面深等", eq, esc("; ".join(diffs[:3])[:300]))
        else:
            check("rate 限流体双面深等", False, "limited body missing")
    finally:
        cleanup()

    ok = sum(1 for _, r in results if r)
    print(f"\nRESULT: {ok}/{len(results)} PASS")
    return 0 if ok == len(results) else 1


if __name__ == "__main__":
    sys.exit(main())
