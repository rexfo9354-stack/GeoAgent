#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""阶段0 后仅新栈的任务状态机 E2E（旧栈 8080 已退役，frozen 模式的行为面验证）。

复用 e2e_mission.py 的全部新侧断言（dispatch→DISPATCHING 受理、Outbox 投递、
ack 幂等、终态非法流、reject 必填），只跳过旧栈 404 对比面。
用法：python e2e_mission_new.py    （需 8083 在跑）
"""
import json
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent))

from golden_diff import NEW, login_new  # noqa: E402
import e2e_mission as M  # noqa: E402


def main():
    auth = M.login_new()
    M.flow_new(NEW, auth, "new")
    M.db_cleanup()
    print()
    if M.FAILS:
        print(f"E2E_MISSION_NEW_FAIL ({len(M.FAILS)} failed of {M.TOTAL})")
        for f in M.FAILS:
            print("  - " + f)
        return 1
    print(f"E2E_MISSION_NEW_OK checks={M.TOTAL}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
