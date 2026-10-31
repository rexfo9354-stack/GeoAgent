#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
gis 域 E2E：8083 只读探测 + 空间对象变更端点双面 DUAL + 牺牲行还原。

阶段 R（只级，新 8083）：
  tree 叶子键 description / bootstrap 叶子键 desc / types 目录 /
  list total 形状 / export count / conflict-check 命中 104 / sync-dict 幂等且字典计数稳定。
阶段 M（变更，旧 8080 与新 8083 各跑一遍同一条链路，共享 MySQL）：
  牺牲行 POST -> GET -> PUT -> audits -> hide -> DELETE + 缺行三式（PUT/hide fail、DELETE ok）；
  每面跑完即还原（删牺牲行与其审计，随后核对回基线）；
  import 单跑（旧部署 jar 缺路由则记 OLD_MISSING，仅新面执行）；
  import 后经 /mag/infra/geoserver/sync 重建 PostGIS 空间副本。
双面契约对比：code/msg 逐键相等 + 递归 shape 相等（id/时间戳值不同故不做深值相等）。
已记录分歧 OLD_AUDIT_SILENT_FAIL：旧运行时审计恒 0 行 —— MagController L114 用裸
new ObjectMapper()（无 JavaTimeModule）序列化含 LocalDateTime 的实体必抛异常，
writeSpatialAudit L1198 catch(Exception ignored) 静默吞掉，general_log 实证
无任何 audit INSERT（scripts/probe_old_audit_write2.py）。旧源码与部署 jar 一致，
故非 jar 落后而是旧栈既有静默缺陷；v2 按源码意图成功写入。HTTP 形状不变
（audits 两端均为对象数组），此处旧面期望固化为 0/空、新面为 4 行。
终态断言：spatial/audit/dict/PG 回基线 + fixture 15 行快照逐行不变。

用法：python e2e_gis.py        （需旧 8080 与新 8083 同时在跑）
"""
import json
import subprocess
import sys
from pathlib import Path

_ROOT = next(p for p in Path(__file__).resolve().parents if (p / "scripts" / "magenv.py").exists())
sys.path.insert(0, str(_ROOT / "scripts"))
from magenv import require

sys.path.insert(0, str(Path(__file__).parent))
import golden_diff as g  # noqa: E402  复用 login_old/login_new/http/shape_of

OLD = g.OLD
NEW = g.NEW
MYSQL_PASS = require("MAG_DB_PASSWORD")
PREFIX = "E2E-GIS"  # 牺牲行命名前缀（连字符非 LIKE 通配符）
BASE = {"spatial": 15, "audit": 0, "dict": 65, "pg": 15}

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


def psql(q):
    r = subprocess.run(
        ["docker", "exec", "mag-postgis", "psql", "-U", "mag", "-d", "mag_gis",
         "-t", "-A", "-c", q],
        capture_output=True, text=True, timeout=30)
    if r.returncode != 0:
        raise RuntimeError(f"psql failed: {esc(r.stderr[:300])}")
    return [ln for ln in r.stdout.splitlines() if ln.strip()]


def num(rows):
    return int(rows[0]) if rows else 0


def op(base_url, auth, method, path, body=None):
    status, raw = g.http(method, g.route_base(base_url, path) + path, auth, body)
    try:
        payload = json.loads(raw)
    except Exception:
        payload = {"_raw": esc(raw[:300])}
    return status, payload


def snapshot():
    """fixture 全量快照（id/status/version/updated_at）。"""
    return mysql("SELECT id, status, version, updated_at FROM spatial_object ORDER BY id")


def cleanup():
    """删除全部牺牲行（名前缀）与其审计；再兜底清掉不属于任何空间对象的审计。"""
    ids = mysql(f"SELECT id FROM spatial_object WHERE name LIKE '{PREFIX}%'")
    if ids:
        in_list = ",".join(ids)
        mysql(f"DELETE FROM spatial_object_audit WHERE obj_id IN ({in_list})")
        mysql(f"DELETE FROM spatial_object WHERE id IN ({in_list})")
    mysql("DELETE FROM spatial_object_audit "
          "WHERE obj_id NOT IN (SELECT id FROM spatial_object)")


def find_leaf(node, want_type):
    if isinstance(node, dict):
        if node.get("type") == want_type:
            return node
        for v in node.values():
            hit = find_leaf(v, want_type)
            if hit is not None:
                return hit
    elif isinstance(node, list):
        for v in node:
            hit = find_leaf(v, want_type)
            if hit is not None:
                return hit
    return None


def find_type_entry(catalog, obj_type):
    for cat in catalog or []:
        for t in cat.get("types") or []:
            if isinstance(t, dict) and t.get("objType") == obj_type:
                return t
    return None


# ---------------- 阶段 R：只读探测（新 8083） ----------------

def phase_read(auth, dict_before):
    _, rb = op(NEW, auth, "GET", "/mag/gis/tree")
    leaf = find_leaf(rb.get("data"), "exp_area")
    check("R1 tree code=200 + exp_area leaf found",
          rb.get("code") == 200 and leaf is not None,
          f"code={rb.get('code')}")
    check("R2 tree exp_area leaf key 'description' (not 'desc')",
          leaf is not None and "description" in leaf and "desc" not in leaf,
          f"keys={sorted(leaf) if leaf else None}")

    _, rb = op(NEW, auth, "GET", "/mag/gis/bootstrap")
    data = rb.get("data") or {}
    bleaf = find_leaf(data.get("hierarchy"), "exp_area")
    check("R3 bootstrap exp_area leaf key 'desc' (not 'description')",
          rb.get("code") == 200 and bleaf is not None
          and "desc" in bleaf and "description" not in bleaf,
          f"keys={sorted(bleaf) if bleaf else None}")
    check("R4 bootstrap spatials=15",
          len(data.get("spatials") or []) == BASE["spatial"],
          f"n={len(data.get('spatials') or [])}")

    _, rb = op(NEW, auth, "GET", "/mag/gis/types")
    td = rb.get("data") or {}
    restricted = find_type_entry(td.get("catalog"), "restricted_zone")
    check("R5 types code=200 + categories=7",
          rb.get("code") == 200 and td.get("categories") == 7,
          f"code={rb.get('code')} categories={td.get('categories')}")
    check("R6 types catalog + restrictObjTypes + restricted_zone instanceCount=2",
          len(td.get("catalog") or []) == 7
          and "restricted_zone" in (td.get("restrictObjTypes") or [])
          and restricted is not None and restricted.get("instanceCount") == 2,
          f"catalog={len(td.get('catalog') or [])} "
          f"restrict={len(td.get('restrictObjTypes') or [])} "
          f"instances={restricted.get('instanceCount') if restricted else None}")

    _, rb = op(NEW, auth, "GET", "/mag/spatial/list?pageNum=1&pageSize=500")
    ld = rb.get("data") or {}
    check("R7 list code=200 + total=15 + rows=15 (total/rows shape)",
          rb.get("code") == 200 and ld.get("total") == BASE["spatial"]
          and len(ld.get("rows") or []) == BASE["spatial"],
          f"total={ld.get('total')} rows={len(ld.get('rows') or [])} "
          f"keys={sorted(ld)}")

    _, rb = op(NEW, auth, "GET", "/mag/spatial/export")
    ed = rb.get("data") or {}
    check("R8 export FeatureCollection count=15",
          rb.get("code") == 200 and ed.get("type") == "FeatureCollection"
          and ed.get("count") == BASE["spatial"]
          and len(ed.get("features") or []) == BASE["spatial"],
          f"count={ed.get('count')} features={len(ed.get('features') or [])}")

    probe = json.dumps({"geometry": {"type": "LineString",
                                     "coordinates": [[121.49, 31.25],
                                                     [121.485, 31.255]]}})
    _, rb = op(NEW, auth, "POST", "/mag/spatial/conflict-check", probe)
    cd = rb.get("data") or {}
    objects = [c.get("objectId") for c in (cd.get("conflicts") or [])]
    check("R9 conflict-check hasConflict=true + objectId=104",
          rb.get("code") == 200 and cd.get("hasConflict") is True and 104 in objects,
          f"objects={objects}")

    _, rb = op(NEW, auth, "POST", "/mag/gis/types/sync-dict", "{}")
    sd = rb.get("data") or {}
    after = num(mysql("SELECT COUNT(*) FROM sys_dict_data "
                      "WHERE dict_type LIKE 'mag_gis_%'"))
    check("R10 sync-dict categories=7 + sys_dict mag_gis_% stable",
          rb.get("code") == 200 and sd.get("categories") == 7
          and after == dict_before == sd.get("dataRows"),
          f"before={dict_before} after={after} dataRows={sd.get('dataRows')}")


# ---------------- 阶段 M：变更链路（双面） ----------------

def run_chain(tag, base_url, auth, total0):
    """跑完整变更链路，返回 (契约捕获, DB 审计序列, 是否完整)。"""
    cap = {}
    # 旧运行时审计恒 0（OLD_AUDIT_SILENT_FAIL，见文件头）；v2 正常写入。
    audit_live = tag != "old"
    suffix = "" if audit_live else " (OLD_AUDIT_SILENT_FAIL)"
    geom = json.dumps({"type": "Polygon",
                       "coordinates": [[[121.46, 31.22], [121.47, 31.22],
                                        [121.47, 31.23], [121.46, 31.23],
                                        [121.46, 31.22]]]})
    name = f"{PREFIX}-SACR-{tag}"

    # POST 新建
    add = json.dumps({"objType": "restricted_zone", "projectId": 1, "name": name,
                      "description": "e2e sacrifice", "geometry": geom})
    _, rb = op(base_url, auth, "POST", "/mag/spatial", add)
    cap["post"] = rb
    code = rb.get("code")
    if code in (404, 405):
        check(f"M-{tag} POST /mag/spatial route served", tag == "old",
              f"code={code} (deployed jar gap -> OLD_MISSING)")
        return cap, [], False
    d = rb.get("data") or {}
    rid = d.get("id")
    check(f"M-{tag} POST create code=200 ver=1 active + id",
          code == 200 and d.get("version") == 1 and d.get("status") == "active" and rid,
          f"id={rid} ver={d.get('version')} status={d.get('status')} "
          f"msg={esc(rb.get('msg'))}")
    if not rid:
        return cap, [], False

    row = num(mysql(f"SELECT COUNT(*) FROM spatial_object "
                    f"WHERE id={rid} AND name='{name}'"))
    a1 = num(mysql(f"SELECT COUNT(*) FROM spatial_object_audit WHERE obj_id={rid}"))
    check(f"M-{tag} POST db row", row == 1, f"row={row}")
    check(f"M-{tag} POST audit x{1 if audit_live else 0}{suffix}",
          a1 == (1 if audit_live else 0), f"audit={a1}")

    # GET info
    _, rb = op(base_url, auth, "GET", f"/mag/spatial/{rid}")
    cap["info1"] = rb
    check(f"M-{tag} GET info code=200 + name",
          rb.get("code") == 200 and (rb.get("data") or {}).get("name") == name,
          f"code={rb.get('code')}")

    # PUT 更新
    put = json.dumps({"id": rid, "objType": "restricted_zone", "projectId": 1,
                      "name": name + "-V2", "description": "e2e v2",
                      "geometry": geom})
    _, rb = op(base_url, auth, "PUT", "/mag/spatial", put)
    cap["put"] = rb
    d = rb.get("data") or {}
    a2 = num(mysql(f"SELECT COUNT(*) FROM spatial_object_audit WHERE obj_id={rid}"))
    check(f"M-{tag} PUT code=200 ver=2",
          rb.get("code") == 200 and d.get("version") == 2,
          f"ver={d.get('version')} msg={esc(rb.get('msg'))}")
    check(f"M-{tag} PUT audit x{2 if audit_live else 0}{suffix}",
          a2 == (2 if audit_live else 0), f"audit={a2}")

    # GET audits（API 形态）
    _, rb = op(base_url, auth, "GET", f"/mag/spatial/{rid}/audits")
    cap["audits2"] = rb
    seq2 = sorted((str(a.get("action")), a.get("version"))
                  for a in (rb.get("data") or []))
    if audit_live:
        check(f"M-{tag} audits after PUT == create@1 + update@2",
              rb.get("code") == 200 and seq2 == [("create", 1), ("update", 2)],
              f"seq={seq2}")
    else:
        check(f"M-{tag} audits after PUT == []{suffix}",
              rb.get("code") == 200 and seq2 == [],
              f"seq={seq2}")

    # hide -> hidden
    _, rb = op(base_url, auth, "POST", f"/mag/spatial/{rid}/hide")
    cap["hide"] = rb
    _, rb2 = op(base_url, auth, "GET", f"/mag/spatial/{rid}")
    a3 = num(mysql(f"SELECT COUNT(*) FROM spatial_object_audit WHERE obj_id={rid}"))
    check(f"M-{tag} hide -> status=hidden",
          rb.get("code") == 200
          and (rb2.get("data") or {}).get("status") == "hidden",
          f"status={(rb2.get('data') or {}).get('status')}")
    check(f"M-{tag} hide audit x{3 if audit_live else 0}{suffix}",
          a3 == (3 if audit_live else 0), f"audit={a3}")

    # DELETE -> deleted
    _, rb = op(base_url, auth, "DELETE", f"/mag/spatial/{rid}")
    cap["delete"] = rb
    _, rb2 = op(base_url, auth, "GET", f"/mag/spatial/{rid}")
    a4 = num(mysql(f"SELECT COUNT(*) FROM spatial_object_audit WHERE obj_id={rid}"))
    check(f"M-{tag} DELETE -> status=deleted",
          rb.get("code") == 200
          and (rb2.get("data") or {}).get("status") == "deleted",
          f"status={(rb2.get('data') or {}).get('status')}")
    check(f"M-{tag} DELETE audit x{4 if audit_live else 0}{suffix}",
          a4 == (4 if audit_live else 0), f"audit={a4}")

    _, rb = op(base_url, auth, "GET", f"/mag/spatial/{rid}/audits")
    cap["audits4"] = rb
    seq4 = sorted((str(a.get("action")), a.get("version"))
                  for a in (rb.get("data") or []))
    if audit_live:
        expect4 = sorted([("create", 1), ("update", 2), ("update", 2), ("delete", 2)])
        check(f"M-{tag} audits final multiset create@1 update@2 x2 delete@2",
              rb.get("code") == 200 and seq4 == expect4,
              f"seq={seq4}")
    else:
        check(f"M-{tag} audits final == []{suffix}",
              rb.get("code") == 200 and seq4 == [],
              f"seq={seq4}")

    # DB 层审计序列（跨面契约对比用，须在 cleanup 前取）
    db_seq = sorted(
        f"{r.split(chr(9))[0]}@{r.split(chr(9))[1]}"
        for r in mysql(f"SELECT action, version FROM spatial_object_audit "
                       f"WHERE obj_id={rid}"))

    # list total +1
    _, rb = op(base_url, auth, "GET", "/mag/spatial/list?pageNum=1&pageSize=500")
    check(f"M-{tag} list total+1",
          (rb.get("data") or {}).get("total") == total0 + 1,
          f"total={(rb.get('data') or {}).get('total')} expect={total0 + 1}")

    # 缺行三式（不改库）
    _, rb = op(base_url, auth, "PUT", "/mag/spatial",
               json.dumps({"id": 999999999, "name": "ghost"}))
    cap["put_missing"] = rb
    check(f"M-{tag} PUT missing -> 500 R.fail",
          rb.get("code") == 500 and rb.get("msg") == "空间对象不存在",
          f"code={rb.get('code')} msg={esc(rb.get('msg'))}")

    _, rb = op(base_url, auth, "POST", "/mag/spatial/999999999/hide")
    cap["hide_missing"] = rb
    check(f"M-{tag} hide missing -> 500 R.fail",
          rb.get("code") == 500 and rb.get("msg") == "空间对象不存在",
          f"code={rb.get('code')} msg={esc(rb.get('msg'))}")

    _, rb = op(base_url, auth, "DELETE", "/mag/spatial/999999999")
    cap["delete_missing"] = rb
    check(f"M-{tag} DELETE missing -> 200 ok",
          rb.get("code") == 200, f"code={rb.get('code')}")

    return cap, db_seq, True


def compare_faces(old_cap, new_cap, old_seq, new_seq, old_complete):
    check("X old face mutation chain complete (deployed jar serves CRUD routes)",
          old_complete, "old chain stopped early -> see M-old lines")
    keys = sorted(set(old_cap) | set(new_cap))
    for k in keys:
        if k not in old_cap or k not in new_cap:
            check(f"X[{k}] present on both faces", False,
                  f"old={'y' if k in old_cap else 'n'} "
                  f"new={'y' if k in new_cap else 'n'}")
            continue
        o, n = old_cap[k], new_cap[k]
        code_msg = (o.get("code") == n.get("code") and o.get("msg") == n.get("msg"))
        if k in ("audits2", "audits4"):
            # 数组长度为已记录分歧（OLD_AUDIT_SILENT_FAIL）：旧恒空、新非空
            check(f"X[{k}] code+msg equal + old=[] vs new non-empty (documented)",
                  code_msg and not (o.get("data") or []) and bool(n.get("data")),
                  f"old_len={len(o.get('data') or [])} "
                  f"new_len={len(n.get('data') or [])}")
            continue
        check(f"X[{k}] code+msg equal", code_msg,
              f"old={o.get('code')}/{esc(o.get('msg'))} "
              f"new={n.get('code')}/{esc(n.get('msg'))}")
        check(f"X[{k}] shape equal", g.shape_of(o) == g.shape_of(n))
    check("X db audit side-effect old=[] vs new=4 (OLD_AUDIT_SILENT_FAIL documented)",
          old_seq == [] and len(new_seq) == 4,
          f"old={old_seq} new={new_seq}")


# ---------------- import（变更，旧面缺路由则 OLD_MISSING） ----------------

def run_import(base_url, auth, tag):
    body = json.dumps({"type": "FeatureCollection", "features": [
        {"type": "Feature",
         "properties": {"objType": "restricted_zone", "projectId": 1,
                        "name": f"{PREFIX}-IMP-1", "description": "e2e import",
                        "version": 1, "status": "active"},
         "geometry": {"type": "Polygon",
                      "coordinates": [[[121.465, 31.225], [121.466, 31.225],
                                       [121.466, 31.226], [121.465, 31.226],
                                       [121.465, 31.225]]]}},
        {"type": "Feature",
         "properties": {"objType": "flyable_zone", "projectId": 1,
                        "name": f"{PREFIX}-IMP-2", "description": "e2e import",
                        "version": 1, "status": "active"},
         "geometry": {"type": "Point", "coordinates": [121.47, 31.23]}}]})
    _, rb = op(base_url, auth, "POST", "/mag/spatial/import", body)
    code = rb.get("code")
    msg = str(rb.get("msg") or "")
    if code in (404, 405) or (code == 500 and "参数类型不匹配" in msg):
        # 旧部署 jar 无 MagSpatialController（与 conflict-check/export 同缺口）
        check(f"M-{tag} import OLD_MISSING (deployed jar gap)",
              tag == "old", f"code={code}")
        return None
    d = rb.get("data") or {}
    if tag == "new":
        check(f"M-{tag} import imported=2 + ids=2 + postgisSpatialSynced key",
              code == 200 and d.get("imported") == 2
              and len(d.get("ids") or []) == 2 and "postgisSpatialSynced" in d,
              f"code={code} imported={d.get('imported')} "
              f"ids={len(d.get('ids') or [])} "
              f"synced={d.get('postgisSpatialSynced')} msg={esc(rb.get('msg'))}")
        rows = num(mysql(f"SELECT COUNT(*) FROM spatial_object "
                         f"WHERE name LIKE '{PREFIX}%'"))
        check(f"M-{tag} import db rows=2", rows == 2, f"rows={rows}")
    else:
        check(f"M-{tag} import served (report key presence)",
              code == 200 and d.get("imported") == 2,
              f"code={code} imported={d.get('imported')} "
              f"hasSyncKey={'postgisSpatialSynced' in d}")
    return rb


# ---------------- 终态断言 ----------------

def final_state(snap_before):
    sp = num(mysql("SELECT COUNT(*) FROM spatial_object"))
    au = num(mysql("SELECT COUNT(*) FROM spatial_object_audit"))
    di = num(mysql("SELECT COUNT(*) FROM sys_dict_data "
                   "WHERE dict_type LIKE 'mag_gis_%'"))
    pg = num(psql("SELECT COUNT(*) FROM mag_spatial_feature"))
    check("F1 spatial_object count restored", sp == BASE["spatial"],
          f"{sp} expect {BASE['spatial']}")
    check("F2 spatial_object_audit zeroed", au == BASE["audit"],
          f"{au} expect {BASE['audit']}")
    check("F3 sys_dict mag_gis_% stable", di == BASE["dict"],
          f"{di} expect {BASE['dict']}")
    check("F4 pg mag_spatial_feature restored", pg == BASE["pg"],
          f"{pg} expect {BASE['pg']}")
    after = snapshot()
    check("F5 fixture 15-row snapshot identical (status/version/updated_at)",
          after == snap_before,
          f"rows={len(after)} diff="
          f"{[r for r in after if r not in snap_before][:3]}")


def main():
    # 起跑前清残留（脚本幂等）
    cleanup()
    snap_before = snapshot()
    sp = num(mysql("SELECT COUNT(*) FROM spatial_object"))
    au = num(mysql("SELECT COUNT(*) FROM spatial_object_audit"))
    di = num(mysql("SELECT COUNT(*) FROM sys_dict_data WHERE dict_type LIKE 'mag_gis_%'"))
    pg = num(psql("SELECT COUNT(*) FROM mag_spatial_feature"))
    check("B1 baseline spatial=15", sp == BASE["spatial"], f"{sp}")
    check("B2 baseline audit=0", au == BASE["audit"], f"{au}")
    check("B3 baseline sys_dict mag_gis=65", di == BASE["dict"], f"{di}")
    check("B4 baseline pg=15", pg == BASE["pg"], f"{pg}")

    old_auth = g.login_old()
    new_auth = g.login_new()

    # 阶段 R：只读
    phase_read(new_auth, di)

    # 阶段 M：旧面 -> 还原 -> 新面 -> 还原
    total0 = sp
    old_cap, old_seq, old_ok = run_chain("old", OLD, old_auth, total0)
    cleanup()
    check("M-old restore -> spatial=15 + audit=0",
          num(mysql("SELECT COUNT(*) FROM spatial_object")) == total0
          and num(mysql("SELECT COUNT(*) FROM spatial_object_audit")) == 0,
          f"spatial={num(mysql('SELECT COUNT(*) FROM spatial_object'))} "
          f"audit={num(mysql('SELECT COUNT(*) FROM spatial_object_audit'))}")

    new_cap, new_seq, new_ok = run_chain("new", NEW, new_auth, total0)
    cleanup()
    check("M-new restore -> spatial=15 + audit=0",
          num(mysql("SELECT COUNT(*) FROM spatial_object")) == total0
          and num(mysql("SELECT COUNT(*) FROM spatial_object_audit")) == 0,
          f"spatial={num(mysql('SELECT COUNT(*) FROM spatial_object'))} "
          f"audit={num(mysql('SELECT COUNT(*) FROM spatial_object_audit'))}")

    # 双面契约对比
    compare_faces(old_cap, new_cap, old_seq, new_seq, old_ok)

    # import：旧面（缺路由则 OLD_MISSING）-> 还原 -> 新面 -> 还原
    run_import(OLD, old_auth, "old")
    cleanup()
    run_import(NEW, new_auth, "new")
    cleanup()

    # 重建 PostGIS 空间副本（import 曾把牺牲行灌进 PG）
    _, rb = op(NEW, new_auth, "POST", "/mag/infra/geoserver/sync", "{}")
    check("M postgis resync via /mag/infra/geoserver/sync",
          rb.get("code") == 200, f"code={rb.get('code')} msg={esc(rb.get('msg'))}")

    final_state(snap_before)

    fails = [n for n, ok in results if not ok]
    summary = (f"\nRESULT: {len(results) - len(fails)}/{len(results)} PASS, "
               f"{len(fails)} FAIL")
    print(summary)
    for n in fails:
        print(f"  FAILED: {n}")
    report = Path(__file__).resolve().parents[1] / "golden" / "e2e_gis_report.txt"
    report.parent.mkdir(parents=True, exist_ok=True)
    report.write_text(
        "\n".join(f"[{'PASS' if ok else 'FAIL'}] {n}" for n, ok in results)
        + "\n" + summary + "\n",
        encoding="utf-8")
    print(f"report -> {report}")
    return 1 if fails else 0


if __name__ == "__main__":
    sys.exit(main())
