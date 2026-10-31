#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
任务域 SM-1 状态机 E2E：/mag/mission CRUD + 8 流转 + 驳回必填 + 非法源态。

双面语义：
- 部署旧 jar 未构建 MagMissionController 状态段（源码有、jar 更早），
  旧侧对 approve/reject/publish/dispatch/ack/pause/resume/cancel 全部 404
  → 按 golden NEW_ONLY 惯例，旧侧断言 404、新侧行为全断言（source 契约权威）。
- 任务 CRUD（list/info/add/edit/delete）双面都在（旧 MagController/MagMissionController）
  → 两侧均跑。

新侧断言的生命周期（单任务）：
  PENDING_REVIEW --approve--> APPROVED --publish--> PUBLISHED --dispatch--> DISPATCHING
  --ack--> EXECUTING --pause--> PAUSED --resume--> EXECUTING --cancel--> CANCELLED
另测：reject 必填原因（500 文案）、reject 带原因 -> REJECTED、终态非法流转 -> 500。

副作用：任务行流程末尾删除。
用法：python e2e_mission.py   （需 8080 与 8083 同时在跑）
"""
import json
import subprocess
import sys
import time
from pathlib import Path
_ROOT = next(p for p in Path(__file__).resolve().parents if (p / "scripts" / "magenv.py").exists())
sys.path.insert(0, str(_ROOT / "scripts"))
from magenv import require

from golden_diff import OLD, NEW, http, login_old, login_new

FAILS = []
TOTAL = 0
ACTIONS = ["approve", "reject", "publish", "dispatch", "ack", "pause", "resume", "cancel"]
MYSQL_CONTAINER = "ruoyi-mysql"
MYSQL_PASS = require("MAG_DB_PASSWORD")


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


def find_id(base, auth, name):
    st, raw = http("GET",
                   base + "/mag/mission/list?pageNum=1&pageSize=20"
                          "&orderByColumn=id&isAsc=desc",
                   auth)
    data = body_of(st, raw).get("data") or {}
    for r in data.get("rows") or []:
        if r.get("name") == name:
            return r.get("id")
    return None


def create_mission(base, auth, tag, name, code):
    payload = json.dumps({
        "missionType": "mapping", "name": name, "code": code, "projectId": 1,
        "status": "PENDING_REVIEW", "priority": "normal",
        "progress": 0, "version": 1, "paramsSnapshot": "{}",
    }, ensure_ascii=False)
    st, raw = http("POST", base + "/mag/mission", auth, payload)
    envelope(tag, f"add[{name}].data_null", st, raw, 200, True)
    mid = find_id(base, auth, name)
    check(tag, f"add[{name}].located", mid is not None, f"id={mid}")
    return mid


def state(base, auth, mid, action, payload=None):
    p = payload if payload is not None else "{}"
    return http("POST", base + f"/mag/mission/{mid}/{action}", auth, p)


def db_cleanup():
    """清除本 E2E 建的任务；mission_review FK 为 NO ACTION，
    被审核过的任务无法经 /mag/mission 物理删除（旧源码同为裸 deleteByIds），
    故收尾用 DB 直删（旧栈铁律不变量：不改代码，仅清测试残留）。"""
    # 覆盖全部 E2E 前缀（e2e_mission 的 E2E-MISSION-* 与 outbox 探针的 E2E-OUTBOX-*）；
    # mission_dispatch_item 有 FK，必须先于 mission 删除
    sql = ("DELETE FROM mission_review WHERE mission_id IN "
           "(SELECT id FROM mission WHERE name LIKE 'E2E-%');"
           "DELETE FROM mission_dispatch_item WHERE mission_id IN "
           "(SELECT id FROM mission WHERE name LIKE 'E2E-%');"
           "DELETE FROM mission WHERE name LIKE 'E2E-%';")
    subprocess.run(
        ["docker", "exec", MYSQL_CONTAINER, "mysql", "-uroot", f"-p{MYSQL_PASS}",
         "-D", "ry-vue", "-e", sql],
        capture_output=True, text=True, timeout=60,
    )


def flow_old(base, auth, tag):
    """旧 jar：CRUD 可用，状态段 404。"""
    ts = str(int(time.time()))
    name = f"E2E-MISSION-OLD-{ts}"
    mid = create_mission(base, auth, tag, name, f"E2E-OLD-{ts}")
    if mid is None:
        return None
    # 详情
    st, raw = http("GET", base + f"/mag/mission/{mid}", auth)
    got = (envelope(tag, "info.envelope", st, raw) or {}).get("data") or {}
    check(tag, "info.values", got.get("name") == name and got.get("status") == "PENDING_REVIEW",
          f"name={got.get('name')!r} status={got.get('status')!r}")
    # 8 条状态路由在旧 jar 均缺 -> 404
    for act in ACTIONS:
        st, raw = state(base, auth, mid, act)
        b = body_of(st, raw)
        check(tag, f"{act}.old_route_absent_404",
              b.get("code") == 404 and b.get("msg") == "请求地址不存在",
              f"code={b.get('code')} msg={b.get('msg')!r}")
    # 删除 + 回读 null
    st, raw = http("DELETE", base + f"/mag/mission/{mid}", auth)
    envelope(tag, "delete.data_null", st, raw, 200, True)
    st, raw = http("GET", base + f"/mag/mission/{mid}", auth)
    envelope(tag, "delete.gone_null", st, raw, 200, True)
    return mid


def flow_new(base, auth, tag):
    ts = str(int(time.time()))
    name = f"E2E-MISSION-NEW-{ts}"
    mid = create_mission(base, auth, tag, name, f"E2E-NEW-{ts}")
    if mid is None:
        return None
    code = f"E2E-NEW-{ts}"

    # 0) 详情
    st, raw = http("GET", base + f"/mag/mission/{mid}", auth)
    got = (envelope(tag, "info.envelope", st, raw) or {}).get("data") or {}
    check(tag, "info.values", got.get("name") == name and got.get("status") == "PENDING_REVIEW",
          f"status={got.get('status')!r}")

    # 1) reject 必填：空 comment -> 500 精确文案
    st, raw = state(base, auth, mid, "reject", "{}")
    b = body_of(st, raw)
    check(tag, "reject.required_comment",
          b.get("code") == 500 and b.get("msg") == "驳回必须填写原因",
          f"code={b.get('code')} msg={b.get('msg')!r}")

    # 2) 非法源态：PENDING_REVIEW 上 publish 不允许
    st, raw = state(base, auth, mid, "publish")
    b = body_of(st, raw)
    check(tag, "illegal.publish_from_pending",
          b.get("code") == 500 and "不允许执行「publish」" in (b.get("msg") or ""),
          f"msg={b.get('msg')!r}")

    # 3) approve -> APPROVED
    st, raw = state(base, auth, mid, "approve")
    got = (envelope(tag, "approve.envelope", st, raw) or {}).get("data") or {}
    check(tag, "approve.values",
          got.get("status") == "APPROVED" and got.get("reviewer") == "admin"
          and got.get("reviewTime") is not None and got.get("reviewerComment") is None,
          f"status={got.get('status')!r} reviewer={got.get('reviewer')!r}")

    # 4) 非法源态：APPROVED 上 approve 再次
    st, raw = state(base, auth, mid, "approve")
    b = body_of(st, raw)
    check(tag, "illegal.approve_again",
          b.get("code") == 500 and "不允许执行「approve」" in (b.get("msg") or ""),
          f"msg={b.get('msg')!r}")

    # 5) publish -> PUBLISHED
    st, raw = state(base, auth, mid, "publish")
    got = (envelope(tag, "publish.envelope", st, raw) or {}).get("data") or {}
    check(tag, "publish.values",
          got.get("status") == "PUBLISHED" and got.get("publishTime") is not None,
          f"status={got.get('status')!r}")

    # 6) dispatch -> DISPATCHING
    st, raw = state(base, auth, mid, "dispatch")
    got = (envelope(tag, "dispatch.envelope", st, raw) or {}).get("data") or {}
    check(tag, "dispatch.values", got.get("status") == "DISPATCHING",
          f"status={got.get('status')!r} msg={(body_of(st, raw).get('msg'))!r}")

    # 7) ack -> EXECUTING（progress>=5）
    st, raw = state(base, auth, mid, "ack")
    got = (envelope(tag, "ack.envelope", st, raw) or {}).get("data") or {}
    check(tag, "ack.values",
          got.get("status") == "EXECUTING" and (got.get("progress") or 0) >= 5,
          f"status={got.get('status')!r} progress={got.get('progress')}")

    # 8) pause -> PAUSED
    st, raw = state(base, auth, mid, "pause")
    got = (envelope(tag, "pause.envelope", st, raw) or {}).get("data") or {}
    check(tag, "pause.values", got.get("status") == "PAUSED", f"status={got.get('status')!r}")

    # 9) resume -> EXECUTING
    st, raw = state(base, auth, mid, "resume")
    got = (envelope(tag, "resume.envelope", st, raw) or {}).get("data") or {}
    check(tag, "resume.values", got.get("status") == "EXECUTING", f"status={got.get('status')!r}")

    # 10) cancel -> CANCELLED（progress 归 0）
    st, raw = state(base, auth, mid, "cancel")
    got = (envelope(tag, "cancel.envelope", st, raw) or {}).get("data") or {}
    check(tag, "cancel.values",
          got.get("status") == "CANCELLED" and got.get("progress") == 0,
          f"status={got.get('status')!r} progress={got.get('progress')}")

    # 11) 终态非法流转
    st, raw = state(base, auth, mid, "pause")
    b = body_of(st, raw)
    check(tag, "illegal.pause_from_cancelled",
          b.get("code") == 500 and "不允许执行「pause」" in (b.get("msg") or ""),
          f"msg={b.get('msg')!r}")

    # 12) 第二任务：PENDING_REVIEW + reject 带原因 -> REJECTED
    name2 = name + "-R"
    mid2 = create_mission(base, auth, tag, name2, code + "-R")
    if mid2 is not None:
        st, raw = state(base, auth, mid2, "reject",
                        json.dumps({"comment": "  e2e reject  "}))
        got = (envelope(tag, "reject_with_comment.envelope", st, raw) or {}).get("data") or {}
        check(tag, "reject_with_comment.values",
              got.get("status") == "REJECTED" and got.get("reviewerComment") == "e2e reject",
              f"status={got.get('status')!r} comment={got.get('reviewerComment')!r}")

    # 13) 未审核任务物理删除：data null + 回读 null（双面同）
    name3 = name + "-D"
    mid3 = create_mission(base, auth, tag, name3, code + "-D")
    if mid3 is not None:
        st, raw = http("DELETE", base + f"/mag/mission/{mid3}", auth)
        envelope(tag, "delete.data_null", st, raw, 200, True)
        st, raw = http("GET", base + f"/mag/mission/{mid3}", auth)
        envelope(tag, "delete.gone_null", st, raw, 200, True)

    # 被审核任务（M1/M2）留待 main() 收尾清理（FK NO ACTION）
    return mid


def main():
    auth_old = login_old()
    auth_new = login_new()
    id_old = flow_old(OLD, auth_old, "old")
    id_new = flow_new(NEW, auth_new, "new")
    db_cleanup()
    print()
    if FAILS:
        print(f"E2E_MISSION_FAIL ({len(FAILS)} failed)")
        for f in FAILS:
            print("  - " + f)
        return 1
    print(f"E2E_MISSION_OK checks={TOTAL} old_id={id_old} new_id={id_new}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
