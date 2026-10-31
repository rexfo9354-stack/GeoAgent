#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
告警域双面 E2E：/mag/alarm CRUD + ack/assign + /mag/audit 追加。

双面各跑同一契约流（旧 8080 = Bearer JWT + clientid，新 8083 = Sa-Token）：
- 变更端点逐项断言（code/msg/键集/null 态 + 实体关键值；id、时间戳为动态值不比对）
- 失败面：GET /mag/alarm/{missing} -> data null；POST /{missing}/ack -> 新侧 500 精确 msg
- ack/assign 三路：部署旧 jar 无 MagAlarmController 路由（源码有、jar 构建更早），
  旧侧按 golden NEW_ONLY 惯例断言 404，新侧行为全断言（source 契约权威）
- 新侧额外断言 audit_log 追加链（action/detail/operator/hash 链衔接；
  旧侧无 @Log->audit_log 落点（旧 @Log 只写框架 sys_oper_log），属预期差异）

共享库时序：旧流程先跑（含旧侧 /mag/audit 直追 O1），新流程后跑——
新侧首条告警审计 R1 的 prevHash 应衔接 O1.hash，证明双面同一条链。

副作用：alarm 行流程末尾删除；audit_log 追加行保留作 E2E 标记
（action=e2e.append / resource=alarm:{id}，双方 golden 后续读面均可见，稳态一致）。

用法：python e2e_alarm.py   （需 8080 与 8083 同时在跑）
"""
import json
import sys

from golden_diff import OLD, NEW, http, login_old, login_new, route_base

FAILS = []
TOTAL = 0


def check(tag, name, ok, detail=""):
    global TOTAL
    TOTAL += 1
    mark = "ok  " if ok else "FAIL"
    print(f"[{tag}] {mark} {name}" + (f" :: {detail}" if detail else ""))
    if not ok:
        FAILS.append(f"{tag}/{name}: {detail}")
    return ok


def envelope(tag, name, st, raw, expect_code=200, expect_data_null=False):
    body = json.loads(raw)
    ok = st == 200 and body.get("code") == expect_code
    detail = f"st={st} code={body.get('code')} msg={body.get('msg')!r}"
    if expect_data_null:
        ok = ok and body.get("data") is None
        detail += f" data={body.get('data')!r}"
    check(tag, name, ok, detail)
    return body


def flow(base, auth, tag, ctx_old=None):
    # 1) 新增：R.ok() 空载荷契约（data null）
    body = json.dumps({"level": "info", "alarmType": "e2e", "source": "e2e",
                       "message": "E2E-ALARM", "status": "open"}, ensure_ascii=False)
    st, raw = http("POST", route_base(base, "/mag/alarm"), auth, body)
    envelope(tag, "add.data_null", st, raw, 200, True)

    # 2) 列表定位（level/status 入条件，message 客户端过滤；id 倒序取本行）
    st, raw = http("GET",
                   route_base(base, "/mag/alarm/list?pageNum=1&pageSize=50&level=info&status=open"
                          "&orderByColumn=id&isAsc=desc"), auth)
    list_body = json.loads(raw)
    data = list_body.get("data") or {}
    rows = data.get("rows") or []
    check(tag, "list.envelope",
          st == 200 and list_body.get("code") == 200
          and isinstance(rows, list) and "total" in data,
          f"rows={len(rows)} total={data.get('total')}")
    mine = None
    for r in rows:
        if r.get("alarmType") == "e2e" and str(r.get("message", "")).startswith("E2E-ALARM"):
            mine = r
            break
    if not check(tag, "list.find", mine is not None,
                 f"id={mine.get('id') if mine else None}"):
        return None
    aid = mine["id"]

    # 3) 详情关键值
    st, raw = http("GET", route_base(base, f"/mag/alarm/{aid}"), auth)
    got = (envelope(tag, "info.envelope", st, raw) or {}).get("data") or {}
    check(tag, "info.values",
          got.get("message") == "E2E-ALARM" and got.get("status") == "open"
          and got.get("level") == "info" and got.get("source") == "e2e",
          f"status={got.get('status')} message={got.get('message')!r}")

    # 4) 不存在 id：data null
    st, raw = http("GET", route_base(base, "/mag/alarm/999999"), auth)
    envelope(tag, "info.missing_null", st, raw, 200, True)

    # 5) 编辑：R.ok() 空载荷 + 回读生效（updateById 只更新非空字段）
    st, raw = http("PUT", route_base(base, "/mag/alarm"), auth,
                   json.dumps({"id": aid, "message": "E2E-ALARM-2"}))
    envelope(tag, "edit.data_null", st, raw, 200, True)
    st, raw = http("GET", route_base(base, f"/mag/alarm/{aid}"), auth)
    got2 = (envelope(tag, "edit.envelope", st, raw) or {}).get("data") or {}
    check(tag, "edit.values",
          got2.get("message") == "E2E-ALARM-2" and got2.get("level") == "info",
          f"message={got2.get('message')!r}")

    # 6) 确认 ack。部署旧 jar 无 MagAlarmController 路由（源码有、jar 构建更早，
    #    golden 录得旧侧 404）→ 旧侧按 NEW_ONLY 惯例断言 404，新侧行为全断言。
    st, raw = http("POST", route_base(base, f"/mag/alarm/{aid}/ack"), auth)
    if base == OLD:
        old_ack = json.loads(raw)
        check(tag, "ack.old_route_absent_404",
              old_ack.get("code") == 404 and old_ack.get("msg") == "请求地址不存在",
              f"code={old_ack.get('code')} msg={old_ack.get('msg')!r}")
    else:
        ack = envelope(tag, "ack.envelope", st, raw) or {}
        ackdata = ack.get("data") or {}
        check(tag, "ack.values",
              ackdata.get("status") == "acknowledged"
              and ackdata.get("handler") == "admin" and ackdata.get("handledAt") is not None,
              f"status={ackdata.get('status')} handler={ackdata.get('handler')!r}")

    # 7) 指派带首尾空格：trim 契约（旧侧同 404 分支）
    st, raw = http("POST", route_base(base, f"/mag/alarm/{aid}/assign"), auth,
                   json.dumps({"handler": " lishen "}))
    if base == OLD:
        old_asg = json.loads(raw)
        check(tag, "assign.old_route_absent_404",
              old_asg.get("code") == 404,
              f"code={old_asg.get('code')} msg={old_asg.get('msg')!r}")
    else:
        asg = envelope(tag, "assign.envelope", st, raw) or {}
        check(tag, "assign.trim",
              (asg.get("data") or {}).get("handler") == "lishen",
              f"handler={(asg.get('data') or {}).get('handler')!r}")

    # 8) 指派无 body：回退当前操作人（旧侧同 404 分支）
    st, raw = http("POST", route_base(base, f"/mag/alarm/{aid}/assign"), auth)
    if base == OLD:
        old_asg2 = json.loads(raw)
        check(tag, "assign_fallback.old_route_absent_404",
              old_asg2.get("code") == 404,
              f"code={old_asg2.get('code')}")
    else:
        asg2 = envelope(tag, "assign_fallback.envelope", st, raw) or {}
        check(tag, "assign.fallback",
              (asg2.get("data") or {}).get("handler") == "admin",
              f"handler={(asg2.get('data') or {}).get('handler')!r}")

    # 9) 失败面：不存在告警 ack —— 旧侧路由缺 404，新侧精确 500 msg
    st, raw = http("POST", route_base(base, "/mag/alarm/999999/ack"), auth)
    miss = json.loads(raw)
    if base == OLD:
        check(tag, "ack.missing.old_404",
              miss.get("code") == 404 and miss.get("data") is None,
              f"code={miss.get('code')} msg={miss.get('msg')!r}")
    else:
        check(tag, "ack.missing_fail",
              st == 200 and miss.get("code") == 500
              and miss.get("msg") == "告警不存在: 999999" and miss.get("data") is None,
              f"code={miss.get('code')} msg={miss.get('msg')!r}")

    # 10) /mag/audit POST 直追：哈希链 append 契约
    st, raw = http("POST", route_base(base, "/mag/audit"), auth,
                   json.dumps({"operator": "e2e", "action": "e2e.append",
                               "resource": "e2e:alarm", "detail": '{"tag":"e2e"}'}))
    app = envelope(tag, "audit_append.envelope", st, raw) or {}
    appdata = app.get("data") or {}
    h = appdata.get("hash")
    prev = appdata.get("prevHash")
    ok_hash = isinstance(h, str) and len(h) == 64
    check(tag, "audit_append.hash64", ok_hash,
          f"hash_len={len(h) if isinstance(h, str) else None} prev={prev!r}")
    if tag == "new":
        check(tag, "audit_append.prev64", isinstance(prev, str) and len(prev) == 64,
              f"prev={prev!r}")

    # 11) 删除 + 回读 null
    st, raw = http("DELETE", route_base(base, f"/mag/alarm/{aid}"), auth)
    envelope(tag, "delete.data_null", st, raw, 200, True)
    st, raw = http("GET", route_base(base, f"/mag/alarm/{aid}"), auth)
    envelope(tag, "delete.gone_null", st, raw, 200, True)

    ctx = {"aid": aid, "append_hash": h}

    # 12) 新侧专属：audit_log 追加链（旧侧 @Log 不落 audit_log，无此断言）
    #     本流程写 6 行：create + update×4(edit/ack/assign/assign) + delete，
    #     直追行 e2e.append 插在 assign 与 delete 之间 → 用全表链校验跨界衔接。
    if base == NEW:
        st, raw = http("GET",
                       route_base(base, "/mag/audit/list?pageNum=1&pageSize=200"
                              "&orderByColumn=id&isAsc=desc"), auth)
        al = json.loads(raw)
        arows = ((al.get("data") or {}).get("rows")) or []
        check(tag, "audit_list.envelope",
              st == 200 and al.get("code") == 200 and isinstance(arows, list),
              f"rows={len(arows)}")
        broken = [i for i in range(len(arows) - 1)
                  if arows[i].get("prevHash") != arows[i + 1].get("hash")]
        check(tag, "audit.chain_global", not broken,
              f"rows={len(arows)} broken_at_ids={[arows[i].get('id') for i in broken]}")
        mine_rows = [r for r in arows if r.get("resource") == f"alarm:{aid}"]
        acts = [r.get("action") for r in mine_rows]
        check(tag, "audit.actions",
              acts == ["alarm.delete", "alarm.update", "alarm.update",
                       "alarm.update", "alarm.update", "alarm.create"],
              f"acts={acts}")
        try:
            titles = [json.loads(r.get("detail") or "{}").get("title") for r in mine_rows]
        except ValueError:
            titles = ["<bad-json>"]
        check(tag, "audit.titles",
              titles == ["告警", "告警指派", "告警指派", "告警确认", "告警", "告警"],
              f"titles={titles}")
        check(tag, "audit.count", len(mine_rows) == 6, f"n={len(mine_rows)}")
        check(tag, "audit.operator",
              all(r.get("operator") == "admin" for r in mine_rows),
              f"ops={[r.get('operator') for r in mine_rows]}")
        check(tag, "audit.hash64",
              all(isinstance(r.get("hash"), str) and len(r["hash"]) == 64 for r in mine_rows),
              "")
        if ctx_old and ctx_old.get("append_hash"):
            check(tag, "audit.chain_root",
                  mine_rows and mine_rows[-1].get("prevHash") == ctx_old["append_hash"],
                  f"R1.prev={mine_rows[-1].get('prevHash') and mine_rows[-1]['prevHash'][:16]}"
                  f"... O1.hash={ctx_old['append_hash'][:16]}...")

    return ctx


def main():
    auth_old = login_old()
    auth_new = login_new()
    ctx_old = flow(OLD, auth_old, "old")
    ctx_new = flow(NEW, auth_new, "new", ctx_old)
    print()
    if FAILS:
        print(f"E2E_ALARM_FAIL ({len(FAILS)} failed)")
        for f in FAILS:
            print("  - " + f)
        return 1
    print(f"E2E_ALARM_OK checks={TOTAL} old_aid={ctx_old and ctx_old.get('aid')} "
          f"new_aid={ctx_new and ctx_new.get('aid')} "
          "(audit e2e rows kept as markers)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
