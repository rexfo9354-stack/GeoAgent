#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
黄金 API diff：旧 8080 录制 -> 新 8083 回放 -> 结构/契约对比。

- 旧登录：/auth/code 取 uuid -> ruoyi-redis 读验证码答案 -> OAuth 登录（Bearer JWT）
- 新登录：自有 /auth/login（username/password）-> Sa-Token（Authorization 直带 token）
- diff 维度：HTTP 状态、body.code、msg、递归键集/数组长度/标量类型；
  深值相等另报明细（双轨同库，绝大多数应全等；infra 探活含实时字段以结构为准）。

用法：python golden_diff.py [--record-dir DIR]  默认 golden/ 下 old|new 分目录
"""
import hashlib
import json
import os
import subprocess
import sys
import time
import urllib.error
import urllib.request
from pathlib import Path
_ROOT = next(p for p in Path(__file__).resolve().parents if (p / "scripts" / "magenv.py").exists())
sys.path.insert(0, str(_ROOT / "scripts"))
from magenv import require

OLD = os.environ.get("MAG_GOLDEN_OLD", "http://127.0.0.1:8080")
NEW = os.environ.get("MAG_GOLDEN_NEW", "http://127.0.0.1:8083")
DEVICE = os.environ.get("MAG_DEVICE_BASE", "http://127.0.0.1:8093")
SPATIAL = os.environ.get("MAG_SPATIAL_BASE", "http://127.0.0.1:8094")
ALARM = os.environ.get("MAG_ALARM_BASE", "http://127.0.0.1:8096")
REDIS_CONTAINER = os.environ.get("MAG_REDIS_CONTAINER", "ruoyi-redis")
# REDIS 密码延迟到实际登录旧栈时再读取（require 会加载 script/docker/.env）。
# golden_drift_sync.py 通过 exec_module 导入本模块仅取 DEFAULT_KNOWN_DRIFT，
# 若在 import 期 require，CI 闸门因缺 .env（gitignore 不入库）会误抛 RuntimeError。
CLIENT_ID = "e5cd7e4891bf95d1d19206ce24a7b32e"
RECORD_DIR = Path(os.environ.get("MAG_GOLDEN_DIR", "golden"))

# 开放 API 种子客户端（mag_api_client 表；签名用【存储值】直接摘要，非明文）。
# 注意与上面 CLIENT_ID 区分：那是旧栈 OAuth 的 clientid 请求头值，与此无关。
MAG_CLIENT_ID = "mag-demo-client"
MAG_CLIENT_SECRET_STORED = ("f1c4cb7179aa99908a86e38ca3c04eef"
                            "2208a4b2a4bc56d3c69bb934a21f0692")
# 合法签名面的公共时间戳/签名（模块加载时计算，两侧录制均在 ±5min 偏斜窗内；
# 签名 payload = clientId\n{ts}\nMETHOD\npath\n{存储secret}）
SIG_TS = str(int(time.time() * 1000))
SIG_SIGNATURE = hashlib.sha256(
    (MAG_CLIENT_ID + "\n" + SIG_TS + "\nGET\n/open-api/mag/bootstrap\n"
     + MAG_CLIENT_SECRET_STORED).encode("utf-8")).hexdigest()

# 本回合覆盖：dashboard / infra / gis / spatial 读写面 + alarm/audit 读面
# + bootstrap 域 + open-api 换票/签名鉴权面
# （alarm 变更面（add/edit/remove/ack/assign）不入 golden：非幂等且写共享库，
#   由 e2e_alarm.py 双面契约流覆盖；open-api 限流/过期牺牲行面由 e2e_openapi.py 覆盖）
ENDPOINTS = [
    ("GET", "/mag/dashboard/kpi", None),
    ("GET", "/mag/dashboard/todos", None),
    ("GET", "/mag/dashboard/map-overlay", None),
    ("GET", "/mag/infra/status", None),
    ("POST", "/mag/infra/geoserver/sync", "{}"),
    # ---- gis 域（本回合新增）：树/目录/bootstrap/空间对象读写面（读 + 幂等） ----
    ("GET", "/mag/gis/tree", None),
    ("GET", "/mag/gis/types", None),
    ("GET", "/mag/gis/bootstrap", None),
    ("GET", "/mag/spatial/list?pageNum=1&pageSize=500", None),
    ("GET", "/mag/spatial/104", None),
    ("GET", "/mag/spatial/104/audits", None),
    ("GET", "/mag/spatial/export", None),
    # 探针落在 104 号 restricted_zone（121.48-121.50 × 31.24-31.26）内部，必然命中冲突
    ("POST", "/mag/spatial/conflict-check",
     '{"geometry":{"type":"LineString","coordinates":[[121.49,31.25],[121.485,31.255]]}}'),
    # 幂等：删后按 gis_type_dict 重灌 sys_dict（双面各跑一次终态一致）
    ("POST", "/mag/gis/types/sync-dict", "{}"),
    # ---- alarm/audit 域（本回合新增）：读面 + 无副作用失败面 ----
    ("GET", "/mag/alarm/list?pageNum=1&pageSize=50&orderByColumn=id&isAsc=desc", None),
    ("GET", "/mag/alarm/1", None),
    ("GET", "/mag/alarm/999999", None),
    ("POST", "/mag/alarm/999999/ack", None),
    ("GET", "/mag/audit/list?pageNum=1&pageSize=50&orderByColumn=id&isAsc=desc", None),
    # ---- bootstrap + open-api 域（本回合新增） ----
    ("GET", "/mag/bootstrap", None),
    # 路径绑定类型错面：两侧都应回「请求参数类型不匹配」500（handler 文案逐字深比）
    ("GET", "/mag/spatial/abc", None),
    # ---- open-api 换票面：200 成功信封 + 固定失败文案 ----
    ("POST", "/open-api/mag/token",
     json.dumps({"clientId": MAG_CLIENT_ID, "clientSecret": MAG_CLIENT_SECRET_STORED}),
     {"name": "open-api_mag_token_valid"}),
    ("POST", "/open-api/mag/token",
     json.dumps({"clientId": MAG_CLIENT_ID, "clientSecret": "wrong"}),
     {"name": "open-api_mag_token_bad_secret"}),
    ("POST", "/open-api/mag/token",
     json.dumps({"clientId": "no-such-client", "clientSecret": "x"}),
     {"name": "open-api_mag_token_bad_id"}),
    # 畸形请求体 → 400 请求参数格式错误（两侧 HttpMessageNotReadable handler）
    ("POST", "/open-api/mag/token", "not-json",
     {"name": "open-api_mag_token_malformed"}),
    # 空对象 → client_id 无效（MP eq(null) 无命中，两侧同机制）
    ("POST", "/open-api/mag/token", "{}",
     {"name": "open-api_mag_token_empty"}),
    # 错误方法面 → 405（两侧镜像同一 code → DUAL 深比）
    ("GET", "/open-api/mag/token", None),
    # ---- open-api 签名鉴权面：401 裸信封（无 data 键）+ 合法签名读面 ----
    ("GET", "/open-api/mag/bootstrap", None,
     {"name": "open-api_mag_bootstrap_nosig"}),
    ("GET", "/open-api/mag/bootstrap", None,
     {"name": "open-api_mag_bootstrap_signed",
      "headers": {"X-Mag-Client-Id": MAG_CLIENT_ID,
                  "X-Mag-Timestamp": SIG_TS,
                  "X-Mag-Signature": SIG_SIGNATURE}}),
    # ---- mission / device / mapprod / nav / coverage / datasource（读面） ----
    ("GET", "/mag/mission/list?pageNum=1&pageSize=20", None),
    ("GET", "/mag/device/list?pageNum=1&pageSize=20", None),
    ("GET", "/mag/mapprod/list?pageNum=1&pageSize=20", None),
    ("GET", "/mag/nav/list?pageNum=1&pageSize=20", None),
    ("GET", "/mag/coverage/list?pageNum=1&pageSize=20", None),
    ("GET", "/mag/datasource/list?pageNum=1&pageSize=20", None),
]

# --- 已知漂移豁免（结构闸门策略，详见 golden/BASELINE.md） ---
# 旧栈（:8080）已下线，golden/old 为【冻结契约快照】。下列端点由可变共享库数据或
# 运行配置驱动：数组长度、null↔非空标量翻转、特定 code/msg 迁移不构成契约漂移。
# 豁免后闸门对这些端点降为「信封 + 键结构」比较（键集/嵌套强弱仍校验，但忽略长度与 null）。
# P2-4 外置化：优先读 golden/KNOWN_DRIFT.json（可审计配置），缺省回落到内置默认；
# 改豁免时同步更新 BASELINE.md §3 与该 JSON（golden_drift_sync.py --check 会双向校验）。
DEFAULT_KNOWN_DRIFT = {
    "mag_alarm_list.json": {
        "why": "告警状态 open→acknowledged（handler/handledAt 由 null 变有值，共享库数据）",
    },
    "mag_bootstrap.json": {
        "why": "同上：告警状态漂移",
    },
    "open-api_mag_bootstrap_signed.json": {
        "why": "同上：告警状态漂移",
    },
    "mag_audit_list.json": {
        "why": "审计行数漂移（旧录制 27 → 现 28，共享库持续追加）",
    },
    "mag_datasource_list.json": {
        "why": "数据源行数漂移（旧录制 0 → v2 种子 12）",
    },
    "mag_dashboard_todos.json": {
        "why": "待办随共享库告警/任务状态漂移",
    },
    "mag_infra_geoserver_sync.json": {
        "why": "PostGIS 已启用：旧录制时 postgis-enabled=false（配置性，非契约）",
        "allow_code": [(500, 200)],
        "allow_msg": True,
    },
    "mag_device_list.json": {
        "why": "只增型契约演进：2026-10-20 数据权限业务化给设备行补 createdBy/deptId 两键（旧冻结快照无此键，只增不改）",
    },
    "mag_mission_list.json": {
        "why": "只增型契约演进：同上，任务行补 createdBy/deptId",
    },
    "mag_alarm_1.json": {
        "why": "同上：单条告警共享库状态漂移（与 mag_alarm_list 同源）",
    },
    "mag_gis_bootstrap.json": {
        "why": "spatials 行数漂移（旧录制 15 → 现 20+，共享库空间要素持续追加；与 mag_spatial_list 同源）",
    },
    "mag_spatial_export.json": {
        "why": "同上：导出行数随共享库空间要素漂移（与 mag_spatial_list 同源）",
    },
    "mag_dashboard_map-overlay.json": {
        "why": "只增型契约演进：dashboard 汇聚的 onlineDevices 复用设备 VO，同随 createdBy/deptId 增键",
    },
    "mag_spatial_list.json": {
        "why": "运行态行数漂移（旧录制 15 行 → 现 16，共享库空间要素持续追加）",
    },
}

def _load_known_drift():
    """豁免表外置：golden/KNOWN_DRIFT.json 优先，缺省回落 DEFAULT_KNOWN_DRIFT。"""
    cfg = Path(__file__).resolve().parent / "golden" / "KNOWN_DRIFT.json"
    try:
        data = json.loads(cfg.read_text(encoding="utf-8"))
        if isinstance(data, dict):
            # 归一化 allow_code：JSON 数组 [(500,200)] 是 list-of-list，
            # 与运行期元组比较永不相等——折叠为 tuple-of-tuple，避免外置豁免静默失效。
            for entry in data.values():
                if isinstance(entry, dict) and isinstance(entry.get("allow_code"), list):
                    entry["allow_code"] = [tuple(pair) for pair in entry["allow_code"]]
            return data
    except FileNotFoundError:
        pass
    except Exception as e:  # 配置坏则快速失败，避免静默放大豁免
        raise RuntimeError(f"KNOWN_DRIFT.json 解析失败: {e}") from e
    return DEFAULT_KNOWN_DRIFT

KNOWN_DRIFT = _load_known_drift()


def ep_name(entry):
    """端点文件名（查询串不入文件名，Windows 文件名禁 ? & ；
    同路径多面用条目第 4 元 opts['name'] 指定唯一主干）。"""
    if len(entry) > 3 and "name" in entry[3]:
        return entry[3]["name"] + ".json"
    return entry[1].split("?")[0].strip("/").replace("/", "_") + ".json"


def http(method, url, headers=None, body=None, timeout=60):
    h = dict(headers or {})
    if body is not None:
        # POST/PUT 带体时缺 Content-Type 会被 Spring 判 415（@RequestBody 端点需要）
        h.setdefault("Content-Type", "application/json")
    req = urllib.request.Request(
        url, method=method, data=body.encode("utf-8") if body is not None else None,
        headers=h,
    )
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            return resp.status, resp.read().decode("utf-8")
    except urllib.error.HTTPError as e:
        return e.code, e.read().decode("utf-8")


def login_old():
    redis_pass = require("MAG_REDIS_PASSWORD")
    _, raw = http("GET", OLD + "/auth/code")
    uuid = json.loads(raw)["data"]["uuid"]
    ans = subprocess.run(
        ["docker", "exec", REDIS_CONTAINER, "redis-cli", "-a", redis_pass,
         "--no-auth-warning", "GET", f"global:captcha_codes:{uuid}"],
        capture_output=True, text=True, timeout=30,
    ).stdout.strip().strip('"')
    body = json.dumps({
        "clientId": CLIENT_ID, "grantType": "password",
        "username": "admin", "password": "admin123",
        "code": ans, "uuid": uuid,
    })
    status, raw2 = http("POST", OLD + "/auth/login",
                        {"Content-Type": "application/json"}, body)
    if status != 200:
        raise RuntimeError(f"old login {status}: {raw2[:200]}")
    token = json.loads(raw2)["data"]["access_token"]
    # RuoYi-Vue-Plus Sa-Token 客户端绑定：每请求须带 clientid（plus-ui 同款头）
    return {"Authorization": "Bearer " + token, "clientid": CLIENT_ID}


def login_new():
    body = json.dumps({"username": "admin", "password": "admin123"})
    status, raw = http("POST", NEW + "/auth/login",
                       {"Content-Type": "application/json"}, body)
    if status != 200:
        raise RuntimeError(f"new login {status}: {raw[:200]}")
    token = json.loads(raw)["data"]["access_token"]
    return {"Authorization": token}


def route_base(base, path):
    """双进程时把设备/空间写面指到独立端口。字典同步、bootstrap、/mag/infra 留在 NEW。"""
    if base != NEW:
        return base
    if path == "/mag/gis/types/sync-dict" or path.startswith("/mag/gis/types/sync-dict/") or path.startswith("/mag/gis/types/sync-dict?"):
        return base
    if path == "/mag/device/bootstrap" or path.startswith("/mag/device/bootstrap/") or path.startswith("/mag/device/bootstrap?"):
        return base
    if path == "/mag/audit/bootstrap" or path.startswith("/mag/audit/bootstrap/") or path.startswith("/mag/audit/bootstrap?"):
        return base
    for prefix in ("/mag/device", "/mag/group", "/mag/gw", "/mag/cert"):
        if path == prefix or path.startswith(prefix + "/") or path.startswith(prefix + "?"):
            return DEVICE
    for prefix in ("/mag/alarm", "/mag/audit"):
        if path == prefix or path.startswith(prefix + "/") or path.startswith(prefix + "?"):
            return ALARM
    for prefix in ("/mag/spatial", "/mag/gis", "/mag/nav", "/mag/coverage"):
        if path == prefix or path.startswith(prefix + "/") or path.startswith(prefix + "?"):
            return SPATIAL
    return base


def record(base, auth, tag):
    out = RECORD_DIR / tag
    out.mkdir(parents=True, exist_ok=True)
    # 路由就绪预检：防止对半启动实例误录（曾观测 404 竞态）
    if base == NEW:
        for attempt in range(10):
            status, raw = http("GET", base + "/mag/infra/status", auth)
            if json.loads(raw).get("code") != 404:
                break
            time.sleep(2)
        else:
            raise RuntimeError("new server routes not ready (404 persists)")
    for entry in ENDPOINTS:
        method, path, body = entry[0], entry[1], entry[2]
        opts = entry[3] if len(entry) > 3 else {}
        name = ep_name(entry)
        headers = dict(auth)
        headers.update(opts.get("headers") or {})
        target = route_base(base, path)
        status, raw = http(method, target + path, headers, body)
        payload = {"http_status": status, "body": json.loads(raw)}
        (out / name).write_text(json.dumps(payload, ensure_ascii=False, indent=1),
                                encoding="utf-8")
        print(f"[record {tag}] {method} {path} -> {status}")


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


def shape_relaxed(v):
    """已知漂移端点的宽松形状：忽略数组长度；null 视为通配（可与非空标量互认）。"""
    if isinstance(v, dict):
        return {k: shape_relaxed(x) for k, x in sorted(v.items())}
    if isinstance(v, list):
        return ["arr"] + ([shape_relaxed(v[0])] if v else [])
    if v is None:
        return "any"
    if isinstance(v, bool):
        return "bool"
    if isinstance(v, (int, float)):
        return "num"
    if isinstance(v, str):
        return "str"
    return type(v).__name__


def shape_eq_relaxed(a, b):
    """宽松形状相等（仅用于已知漂移豁免行）：'any' 为通配；数组仅比元素形状、空/非空互认。

    字典键采用「只增」语义：旧键必须全部存在于新侧（防删除/改名破坏结构闸门），
    新侧多余键（如 v2 补的 createdBy/deptId 增列）视为增量契约演进、不判 FAIL。
    """
    if a == "any" or b == "any":
        return True
    if isinstance(a, dict) and isinstance(b, dict):
        return set(a) <= set(b) and all(shape_eq_relaxed(a[k], b[k]) for k in a)
    if isinstance(a, list) and isinstance(b, list):
        if len(a) <= 1 or len(b) <= 1:
            return True
        return shape_eq_relaxed(a[-1], b[-1])
    return a == b


def deep_eq(a, b, path="$"):
    """返回 (是否相等, 差异列表)"""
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


def diff():
    names = [ep_name(entry) for entry in ENDPOINTS]
    rows = []
    for name in names:
        old = json.loads((RECORD_DIR / "old" / name).read_text(encoding="utf-8"))
        new = json.loads((RECORD_DIR / "new" / name).read_text(encoding="utf-8"))
        issues = []
        # 旧运行实例未部署该路由（旧构建缺 dashboard/infra/gis-tree/sync-dict/conflict-check）：
        # 属「仅新侧新增」资产，无旧基线可比，只校验新侧合法 R 信封。
        # 405 = 部署 jar 无该方法映射（路径落到 /mag/spatial/{id} 等既有模式）；
        # 500 + 「参数类型不匹配」= 路径落入 /mag/spatial/{id} 的 [id] Long 绑定失败
        #   （部署 jar 无 GET /mag/spatial/export），同义处理：无旧基线可比。
        old_code = old["body"].get("code")
        old_msg = str(old["body"].get("msg") or "")
        new_body = new["body"]
        new_code = new_body.get("code") if isinstance(new_body, dict) else None
        type_mismatch = old_code == 500 and "参数类型不匹配" in old_msg
        # 旧运行实例未部署该路由（404）/缺方法映射（405），且【新侧未镜像同一 code】：
        # 属「仅新侧新增/补全」资产，无旧基线可比，只校验新侧合法 R 信封。
        # 若新侧镜像同一 code（两侧同回 405，或两侧同回「参数类型不匹配」500），
        # 说明是真实可比契约面 → 落入下方 DUAL 深比
        # （本回合补 405/类型错 handler 后的强校验）。
        # 500 + 「参数类型不匹配」+ 新侧非 500 = 部署 jar 缺路由（如 GET /mag/spatial/export
        #   落入 /mag/spatial/{id} 的 [id] Long 绑定失败），新侧已有真路由 → 无旧基线可比。
        if ((old_code in (404, 405) and new_code != old_code)
                or (type_mismatch and new_code != 500)):
            mode = "NEW_ONLY"
            nb = new["body"]
            if new["http_status"] != 200 or not isinstance(nb, dict) or "code" not in nb:
                issues.append(f"new bad envelope: http={new['http_status']} body={nb}")
            elif nb["code"] not in (200, 500):
                issues.append(f"new unexpected code {nb['code']}")
            rows.append({
                "name": name, "mode": mode, "pass": not issues, "issues": issues,
                "deep_eq": None, "deep_diffs": [],
            })
            continue
        mode = "DUAL"
        drift = KNOWN_DRIFT.get(name)
        if old["http_status"] != new["http_status"]:
            issues.append(f"http {old['http_status']} != {new['http_status']}")
        ob, nb = old["body"], new["body"]
        if ob.get("code") != nb.get("code"):
            allow_code = drift and (ob.get("code"), nb.get("code")) in drift.get("allow_code", [])
            if not allow_code:
                issues.append(f"code {ob.get('code')} != {nb.get('code')}")
        if ob.get("msg") != nb.get("msg") and not (drift and drift.get("allow_msg")):
            issues.append(f"msg {ob.get('msg')!r} != {nb.get('msg')!r}")
        strict_shape_bad = shape_of(ob) != shape_of(nb)
        if drift:
            if not shape_eq_relaxed(shape_relaxed(ob), shape_relaxed(nb)):
                issues.append("shape mismatch (键结构)")
        elif strict_shape_bad:
            issues.append("shape mismatch")
        eq, diffs = deep_eq(ob, nb)
        waived = None
        if drift and not issues and (strict_shape_bad
                                     or ob.get("code") != nb.get("code")
                                     or ob.get("msg") != nb.get("msg")):
            waived = drift["why"]
        rows.append({
            "name": name, "mode": mode, "pass": not issues, "issues": issues,
            "deep_eq": eq, "deep_diffs": diffs, "waived": waived,
        })
    print("\n=== GOLDEN DIFF REPORT ===")
    for r in rows:
        status = "PASS" if r["pass"] else "FAIL"
        if r["pass"] and r.get("waived"):
            status = "PASS*"
        extra = f"issues={r['issues']} deep_eq={r['deep_eq']} deep_diff_count={len(r['deep_diffs'])}"
        print(f"[{status}] ({r['mode']}) {r['name']} {extra}")
        if r.get("waived"):
            print(f"        ! known-drift 豁免: {r['waived']}")
        for d in r["deep_diffs"][:6]:
            print(f"        ~ {d}")
    ok = sum(1 for r in rows if r["pass"])
    dual = sum(1 for r in rows if r["mode"] == "DUAL")
    new_only = sum(1 for r in rows if r["mode"] == "NEW_ONLY")
    waived = sum(1 for r in rows if r.get("waived"))
    print(f"\nRESULT: {ok}/{len(rows)} PASS (dual={dual}, new_only={new_only}, "
          f"known_drift_waived={waived}) "
          f"new_only_ok={sum(1 for r in rows if r['mode'] == 'NEW_ONLY' and r['pass'])}")
    (RECORD_DIR / "report.txt").write_text(
        "\n".join(f"[{('PASS*' if r.get('waived') else ('PASS' if r['pass'] else 'FAIL'))}] "
                  f"({r['mode']}) {r['name']}" for r in rows),
        encoding="utf-8")
    return 0 if ok == len(rows) else 1


def main():
    # Windows GBK 控制台/部分重定向管道无法编码 ✔/⛔ 等字符 → 统一 UTF-8 输出
    try:
        sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    except (AttributeError, ValueError):
        pass
    frozen_old = "--frozen-old" in sys.argv or os.environ.get("MAG_GOLDEN_FROZEN") == "1"
    if frozen_old:
        # 旧栈（:8080）已退役：跳过旧栈登录/录制，直接复用 golden/old 冻结契约快照。
        # 与结构闸门口径一致（ARCHITECTURE_REVIEW.md §2/golden/BASELINE.md）——
        # 若快照目录缺失则显式失败，避免拿空目录比出假绿。
        missing = [n for n in [ep_name(e) for e in ENDPOINTS]
                   if not (RECORD_DIR / "old" / n).exists()]
        if missing:
            raise RuntimeError(f"golden/old 冻结快照缺失: {missing}")
        rec_old = None
        print(f"[record old] FROZEN · 复用 {RECORD_DIR / 'old'} 冻结快照（{len(ENDPOINTS)} 例）")
    else:
        rec_old = login_old()
        record(OLD, rec_old, "old")
    rec_new = login_new()
    record(NEW, rec_new, "new")
    return diff()


if __name__ == "__main__":
    sys.exit(main())