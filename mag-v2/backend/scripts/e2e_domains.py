#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
六域写面 E2E：device / group / mapprod(含 SM-3 状态机) / nav / coverage / datasource。

双面语义：
- device/group/nav/datasource/mapprod CRUD 与 coverage 读面：旧 8080 与新 8083 双面同跑。
- mapprod 状态机（publish/gray/deprecate/retest）：部署旧 jar 未构建
  MagMapProdController（源码有、jar 更早）→ 旧侧 404、新侧行为全断言。
- device/news 分组 /mag/group/*：旧 jar 已在 MagController → 双面同跑。

关键 quirk 断言（新侧）：
- publish 把同 project 的其它 CURRENT 置 ARCHIVED（demoteCurrentOnProject）。
- retest 克隆：mapCode+"-RT"、version 进位、recheckFromId=源 id、status=PROCESSING。
- 非法源态流转 -> 500（如 DEPRECATED 上 publish/retest、DEPRECATED 上 deprecate 再次）。
- FK NO ACTION：带成员的分组物理删除被拒（旧源码同为裸 deleteByIds）——
  删除路径用「无成员分组」验证；带成员分组收尾 DB 直删。

副作用：所有 E2E 行流程末尾删除；分组/设备残留由 db_cleanup() 收尾。
用法：python e2e_domains.py   （需 8080 与 8083 同时在跑）
"""
import json
import subprocess
import sys
import time
from pathlib import Path
_ROOT = next(p for p in Path(__file__).resolve().parents if (p / "scripts" / "magenv.py").exists())
sys.path.insert(0, str(_ROOT / "scripts"))
from magenv import require

from golden_diff import DEVICE, SPATIAL, OLD, NEW, http, login_old, login_new

FAILS = []
TOTAL = 0
MYSQL_CONTAINER = "ruoyi-mysql"
MYSQL_PASS = require("MAG_DB_PASSWORD")
MP_ACTIONS = ["publish", "gray", "deprecate", "retest"]


def check(tag, name, ok, detail=""):
    global TOTAL
    TOTAL += 1
    mark = "ok  " if ok else "FAIL"
    print(f"[{tag}] {mark} {name}" + (f" :: {detail}" if detail else ""))
    if not ok:
        FAILS.append(f"{tag}/{name}: {detail}")
    return ok


def body_of(st, raw):
    try:
        return json.loads(raw)
    except ValueError:
        return {}


def envelope(tag, name, st, raw, expect_code=200, expect_data_null=False):
    b = body_of(st, raw)
    ok = st == 200 and b.get("code") == expect_code
    detail = f"st={st} code={b.get('code')} msg={b.get('msg')!r}"
    if expect_data_null:
        ok = ok and b.get("data") is None
        detail += f" data={b.get('data')!r}"
    check(tag, name, ok, detail)
    return b


def req(method, base, auth, path, obj=None):
    payload = None if obj is None else json.dumps(obj, ensure_ascii=False)
    return http(method, base + path, auth, payload)


def find_row(base, auth, path, key, value):
    st, raw = http("GET", base + path, auth)
    data = body_of(st, raw).get("data") or {}
    for r in data.get("rows") or []:
        if r.get(key) == value:
            return r
    return None


# ---------------------------------------------------------------- device

def flow_device(base, auth, tag, ts):
    sn = f"E2E-SN-{tag}-{ts}"
    b = envelope(tag, "device.add.envelope",
                 *req("POST", base, auth, "/mag/device",
                      {"sn": sn, "model": "E2E-MODEL", "fwVersion": "1.0.0"}), 200)
    d = b.get("data") or {}
    check(tag, "device.add.values",
          d.get("id") is not None and d.get("onlineStatus") == "REGISTERED"
          and d.get("status") == "active" and d.get("createdAt") is not None,
          f"id={d.get('id')} onlineStatus={d.get('onlineStatus')!r} status={d.get('status')!r}")
    did = d.get("id")
    if did is None:
        return None, None

    got = (envelope(tag, "device.info.envelope",
                    *req("GET", base, auth, f"/mag/device/{did}"), 200) or {}).get("data") or {}
    check(tag, "device.info.values", got.get("sn") == sn and got.get("model") == "E2E-MODEL",
          f"sn={got.get('sn')!r}")

    row = find_row(base, auth, f"/mag/device/list?pageNum=1&pageSize=10&sn={sn}", "sn", sn)
    check(tag, "device.list.find", row is not None, f"id={row.get('id') if row else None}")

    envelope(tag, "device.edit.data_null",
             *req("PUT", base, auth, "/mag/device", {"id": did, "model": "E2E-MODEL-2"}), 200, True)
    got2 = (envelope(tag, "device.edit.envelope",
                     *req("GET", base, auth, f"/mag/device/{did}"), 200) or {}).get("data") or {}
    check(tag, "device.edit.values",
          got2.get("model") == "E2E-MODEL-2" and got2.get("onlineStatus") == "REGISTERED",
          f"model={got2.get('model')!r} onlineStatus={got2.get('onlineStatus')!r}")

    # 删除路径用独立设备（不与分组/nav 关联）
    sn2 = f"E2E-SN-{tag}-{ts}-D"
    d2 = (envelope(tag, "device.add_throwaway.envelope",
                   *req("POST", base, auth, "/mag/device", {"sn": sn2}), 200) or {}).get("data") or {}
    did2 = d2.get("id")
    if did2 is not None:
        envelope(tag, "device.delete.data_null",
                 *req("DELETE", base, auth, f"/mag/device/{did2}"), 200, True)
        envelope(tag, "device.delete.gone_null",
                 *req("GET", base, auth, f"/mag/device/{did2}"), 200, True)
    return did, sn


# ---------------------------------------------------------------- group

def flow_group(base, auth, tag, ts, did, sn):
    name = f"E2E-GROUP-{tag}-{ts}"
    b = envelope(tag, "group.add.envelope",
                 *req("POST", base, auth, "/mag/group",
                      {"name": name, "description": "e2e", "members": [sn]}), 200)
    g = b.get("data") or {}
    check(tag, "group.add.values",
          g.get("id") is not None and g.get("members") == [sn],
          f"id={g.get('id')} members={g.get('members')!r}")
    gid = g.get("id")
    if gid is None:
        return

    got = (envelope(tag, "group.info.envelope",
                    *req("GET", base, auth, f"/mag/group/{gid}"), 200) or {}).get("data") or {}
    check(tag, "group.info.members", got.get("members") == [sn], f"members={got.get('members')!r}")

    row = find_row(base, auth, f"/mag/group/list?pageNum=1&pageSize=10&name={name}", "name", name)
    check(tag, "group.list.find",
          row is not None and row.get("members") == [sn],
          f"id={row.get('id') if row else None} members={row.get('members') if row else None}")

    envelope(tag, "group.edit.data_null",
             *req("PUT", base, auth, "/mag/group",
                  {"id": gid, "name": name + "-2", "members": [sn]}), 200, True)
    got2 = (envelope(tag, "group.edit.envelope",
                     *req("GET", base, auth, f"/mag/group/{gid}"), 200) or {}).get("data") or {}
    check(tag, "group.edit.values",
          got2.get("name") == name + "-2" and got2.get("members") == [sn],
          f"name={got2.get('name')!r} members={got2.get('members')!r}")

    # 删除路径：无成员分组（带成员分组因 FK NO ACTION 不可删，见模块 docstring）
    name2 = f"E2E-GROUP-{tag}-{ts}-D"
    g2 = (envelope(tag, "group.add_empty.envelope",
                   *req("POST", base, auth, "/mag/group", {"name": name2}), 200) or {}).get("data") or {}
    gid2 = g2.get("id")
    if gid2 is not None:
        envelope(tag, "group.delete.data_null",
                 *req("DELETE", base, auth, f"/mag/group/{gid2}"), 200, True)
        envelope(tag, "group.delete.gone_null",
                 *req("GET", base, auth, f"/mag/group/{gid2}"), 200, True)


# ---------------------------------------------------------------- mapprod

def flow_mapprod(base, auth, tag, ts, is_old):
    code = f"E2E-MAP-{tag}-{ts}"
    envelope(tag, "mapprod.add.data_null",
             *req("POST", base, auth, "/mag/mapprod",
                  {"mapCode": code, "name": "E2E-MAP", "projectId": 3,
                   "version": "v1.0", "status": "PROCESSING"}), 200, True)
    row = find_row(base, auth, f"/mag/mapprod/list?pageNum=1&pageSize=10&mapCode={code}",
                   "mapCode", code)
    check(tag, "mapprod.add.located", row is not None, f"id={row.get('id') if row else None}")
    if row is None:
        return
    mid = row["id"]

    got = (envelope(tag, "mapprod.info.envelope",
                    *req("GET", base, auth, f"/mag/mapprod/{mid}"), 200) or {}).get("data") or {}
    check(tag, "mapprod.info.values",
          got.get("status") == "PROCESSING" and got.get("version") == "v1.0",
          f"status={got.get('status')!r} version={got.get('version')!r}")

    envelope(tag, "mapprod.edit.data_null",
             *req("PUT", base, auth, "/mag/mapprod", {"id": mid, "name": "E2E-MAP-2"}), 200, True)
    got2 = (envelope(tag, "mapprod.edit.envelope",
                     *req("GET", base, auth, f"/mag/mapprod/{mid}"), 200) or {}).get("data") or {}
    check(tag, "mapprod.edit.values", got2.get("name") == "E2E-MAP-2", f"name={got2.get('name')!r}")

    if is_old:
        for act in MP_ACTIONS:
            b = body_of(*req("POST", base, auth, f"/mag/mapprod/{mid}/{act}"))
            check(tag, f"mapprod.{act}.old_route_absent_404",
                  b.get("code") == 404 and b.get("msg") == "请求地址不存在",
                  f"code={b.get('code')} msg={b.get('msg')!r}")
        envelope(tag, "mapprod.delete.data_null",
                 *req("DELETE", base, auth, f"/mag/mapprod/{mid}"), 200, True)
        return

    # ---- 新侧 SM-3 状态机 ----
    # M1 publish -> CURRENT
    m1 = (envelope(tag, "publish.M1.envelope",
                   *req("POST", base, auth, f"/mag/mapprod/{mid}/publish")) or {}).get("data") or {}
    check(tag, "publish.M1.values",
          m1.get("status") == "CURRENT" and m1.get("publishedBy") == "admin"
          and m1.get("publishedAt") is not None,
          f"status={m1.get('status')!r} by={m1.get('publishedBy')!r}")

    # M2 同 project publish -> CURRENT，M1 被 demote 为 ARCHIVED
    code2 = code + "-2"
    envelope(tag, "mapprod.add_M2.data_null",
             *req("POST", base, auth, "/mag/mapprod",
                  {"mapCode": code2, "name": "E2E-MAP-M2", "projectId": 3,
                   "version": "v1.0", "status": "PROCESSING"}), 200, True)
    row2 = find_row(base, auth, f"/mag/mapprod/list?pageNum=1&pageSize=10&mapCode={code2}",
                    "mapCode", code2)
    mid2 = (row2 or {}).get("id")
    check(tag, "mapprod.add_M2.located", mid2 is not None, f"id={mid2}")
    if mid2 is None:
        return
    (envelope(tag, "publish.M2.envelope",
              *req("POST", base, auth, f"/mag/mapprod/{mid2}/publish")) or {}).get("data") or {}
    m1b = (envelope(tag, "demote.M1.info",
                    *req("GET", base, auth, f"/mag/mapprod/{mid}"), 200) or {}).get("data") or {}
    check(tag, "demote.M1.archived", m1b.get("status") == "ARCHIVED", f"status={m1b.get('status')!r}")

    # M2 gray -> GRAY；retest -> 克隆 PROCESSING / -RT / recheckFromId / v1.1
    mm2 = (envelope(tag, "gray.M2.envelope",
                    *req("POST", base, auth, f"/mag/mapprod/{mid2}/gray")) or {}).get("data") or {}
    check(tag, "gray.M2.values", mm2.get("status") == "GRAY", f"status={mm2.get('status')!r}")
    m3 = (envelope(tag, "retest.M2.envelope",
                   *req("POST", base, auth, f"/mag/mapprod/{mid2}/retest")) or {}).get("data") or {}
    check(tag, "retest.M2.values",
          m3.get("status") == "PROCESSING" and m3.get("mapCode") == code2 + "-RT"
          and m3.get("recheckFromId") == mid2 and m3.get("version") == "v1.1",
          f"status={m3.get('status')!r} code={m3.get('mapCode')!r} "
          f"recheckFromId={m3.get('recheckFromId')} version={m3.get('version')!r}")
    mid3 = m3.get("id")

    # 克隆非法源态：PROCESSING 上 deprecate -> 500
    b = body_of(*req("POST", base, auth, f"/mag/mapprod/{mid3}/deprecate"))
    check(tag, "illegal.deprecate_from_processing",
          b.get("code") == 500 and "不允许失效" in (b.get("msg") or ""),
          f"msg={b.get('msg')!r}")
    # 克隆 gray -> GRAY -> deprecate -> DEPRECATED -> 再 deprecate/retest/publish 均 500
    (envelope(tag, "gray.M3.envelope",
              *req("POST", base, auth, f"/mag/mapprod/{mid3}/gray")) or {}).get("data") or {}
    m3d = (envelope(tag, "deprecate.M3.envelope",
                    *req("POST", base, auth, f"/mag/mapprod/{mid3}/deprecate")) or {}).get("data") or {}
    check(tag, "deprecate.M3.values", m3d.get("status") == "DEPRECATED", f"status={m3d.get('status')!r}")
    for act, frag in (("deprecate", "不允许失效"), ("retest", "不允许发起复测"),
                      ("publish", "不允许发布为 CURRENT")):
        b = body_of(*req("POST", base, auth, f"/mag/mapprod/{mid3}/{act}"))
        check(tag, f"illegal.{act}_from_deprecated",
              b.get("code") == 500 and frag in (b.get("msg") or ""),
              f"msg={b.get('msg')!r}")

    # 清账
    for x in (mid, mid2, mid3):
        if x is not None:
            envelope(tag, "mapprod.delete.data_null",
                     *req("DELETE", base, auth, f"/mag/mapprod/{x}"), 200, True)
    envelope(tag, "mapprod.delete.gone_null",
             *req("GET", base, auth, f"/mag/mapprod/{mid}"), 200, True)


# ---------------------------------------------------------------- nav

def flow_nav(base, auth, tag, ts, did):
    tsval = "2026-10-09T12:00:00"
    envelope(tag, "nav.add.data_null",
             *req("POST", base, auth, "/mag/nav",
                  {"taskId": 1001, "deviceId": did, "ts": tsval, "lat": 31.2304,
                   "lon": 121.4737, "altitude": 120.5, "heading": 90.0,
                   "protectionLevel": 3.5, "confidence": 0.98,
                   "navState": "OK", "fusionMode": "INS_GNSS"}), 200, True)
    row = find_row(base, auth, f"/mag/nav/list?pageNum=1&pageSize=10&deviceId={did}",
                   "deviceId", did)
    check(tag, "nav.add.located", row is not None, f"id={row.get('id') if row else None}")
    if row is None:
        return
    got = (envelope(tag, "nav.info.envelope",
                    *req("GET", base, auth, f"/mag/nav/{row['id']}"), 200) or {}).get("data") or {}
    check(tag, "nav.info.values",
          got.get("deviceId") == did and got.get("taskId") == 1001
          and abs((got.get("protectionLevel") or 0) - 3.5) < 1e-6
          and got.get("navState") == "OK",
          f"taskId={got.get('taskId')} pl={got.get('protectionLevel')} state={got.get('navState')!r}")


# ---------------------------------------------------------------- coverage

def flow_coverage(base, auth, tag):
    b = envelope(tag, "coverage.list.envelope",
                 *req("GET", base, auth, "/mag/coverage/list?pageNum=1&pageSize=5"))
    data = b.get("data") or {}
    rows = data.get("rows") or []
    check(tag, "coverage.list.shape",
          isinstance(rows, list) and isinstance(data.get("total"), int) and len(rows) > 0,
          f"rows={len(rows)} total={data.get('total')}")
    if not rows:
        return
    magmap = rows[0].get("magMapId")
    bymap = (envelope(tag, "coverage.bymap.envelope",
                      *req("GET", base, auth, f"/mag/coverage/{magmap}")) or {}).get("data")
    ok = isinstance(bymap, list) and len(bymap) > 0 and all(c.get("magMapId") == magmap for c in bymap)
    check(tag, "coverage.bymap.values", ok,
          f"magMapId={magmap} n={len(bymap) if isinstance(bymap, list) else None}")
    missing = (envelope(tag, "coverage.missing.envelope",
                        *req("GET", base, auth, "/mag/coverage/99999999")) or {}).get("data")
    check(tag, "coverage.missing.empty", missing == [], f"data={missing!r}")


# ---------------------------------------------------------------- datasource

def flow_datasource(base, auth, tag, ts):
    name = f"E2E-DS-{tag}-{ts}"
    envelope(tag, "ds.add.data_null",
             *req("POST", base, auth, "/mag/datasource",
                  {"name": name, "sourceType": "external", "status": "READY",
                   "recordCount": 10, "totalSize": 1024, "batchNo": "E2E-BATCH"}), 200, True)
    row = find_row(base, auth, f"/mag/datasource/list?pageNum=1&pageSize=10&name={name}", "name", name)
    check(tag, "ds.add.located", row is not None, f"id={row.get('id') if row else None}")
    if row is None:
        return
    did = row["id"]
    got = (envelope(tag, "ds.info.envelope",
                    *req("GET", base, auth, f"/mag/datasource/{did}"), 200) or {}).get("data") or {}
    check(tag, "ds.info.values",
          got.get("sourceType") == "external" and got.get("status") == "READY"
          and got.get("recordCount") == 10,
          f"type={got.get('sourceType')!r} status={got.get('status')!r} rc={got.get('recordCount')}")
    envelope(tag, "ds.edit.data_null",
             *req("PUT", base, auth, "/mag/datasource", {"id": did, "name": name + "-2"}), 200, True)
    got2 = (envelope(tag, "ds.edit.envelope",
                     *req("GET", base, auth, f"/mag/datasource/{did}"), 200) or {}).get("data") or {}
    check(tag, "ds.edit.values", got2.get("name") == name + "-2", f"name={got2.get('name')!r}")
    envelope(tag, "ds.delete.data_null",
             *req("DELETE", base, auth, f"/mag/datasource/{did}"), 200, True)
    envelope(tag, "ds.delete.gone_null",
             *req("GET", base, auth, f"/mag/datasource/{did}"), 200, True)


def flow(base, auth, tag, is_old):
    ts = str(int(time.time()))
    device_base = DEVICE if base == NEW else base
    spatial_base = SPATIAL if base == NEW else base
    did, sn = flow_device(device_base, auth, tag, ts)
    if did is not None:
        flow_group(device_base, auth, tag, ts, did, sn)
        flow_nav(spatial_base, auth, tag, ts, did)
    flow_mapprod(base, auth, tag, ts, is_old)
    flow_coverage(spatial_base, auth, tag)
    flow_datasource(base, auth, tag, ts)


def db_cleanup():
    """清除 E2E 残留（FK NO ACTION：先清成员/导航，再清分组/设备）。
    旧栈铁律不变量：不改代码，仅清测试残留。"""
    sql = (
        "DELETE FROM device_group_member WHERE group_id IN "
        "(SELECT id FROM device_group WHERE name LIKE 'E2E-GROUP-%');"
        "DELETE FROM nav_result WHERE device_id IN "
        "(SELECT id FROM device WHERE sn LIKE 'E2E-SN-%');"
        "DELETE FROM device_group WHERE name LIKE 'E2E-GROUP-%';"
        "DELETE FROM mag_map_product WHERE map_code LIKE 'E2E-MAP-%';"
        "DELETE FROM data_source WHERE name LIKE 'E2E-DS-%';"
        "DELETE FROM device WHERE sn LIKE 'E2E-SN-%';"
    )
    subprocess.run(
        ["docker", "exec", MYSQL_CONTAINER, "mysql", "-uroot", f"-p{MYSQL_PASS}",
         "-D", "ry-vue", "-e", sql],
        capture_output=True, text=True, timeout=60,
    )


def main():
    auth_old = login_old()
    auth_new = login_new()
    flow(OLD, auth_old, "old", True)
    flow(NEW, auth_new, "new", False)
    db_cleanup()
    print()
    if FAILS:
        print(f"E2E_DOMAINS_FAIL ({len(FAILS)} failed)")
        for f in FAILS:
            print("  - " + f)
        return 1
    print(f"E2E_DOMAINS_OK checks={TOTAL}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
