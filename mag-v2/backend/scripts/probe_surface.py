#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""旧运行实例（:8080）真实路由面探测：验证 38 契约全部在服、识别 NEW_ONLY 路由。"""
import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
import golden_diff as g

# 38 契约 + 新增域代表路径
PROBE = [
    "/mag/bootstrap",
    "/mag/mission/list", "/mag/device/list", "/mag/spatial/list",
    "/mag/mapprod/list", "/mag/nav/list", "/mag/alarm/list",
    "/mag/audit/list", "/mag/coverage/list", "/mag/datasource/list",
    "/mag/device/bootstrap", "/mag/gis/bootstrap", "/mag/dashboard/kpi",
    "/mag/infra/status", "/mag/plan/list", "/mag/prodjob/list",
    "/mag/gw/list", "/mag/transfer/list", "/mag/cert/list", "/mag/group/list",
    "/mag/data/bootstrap", "/mag/replay/meta",
]


def main():
    auth = g.login_old()
    lines = []
    for path in PROBE:
        query = "?pageNum=1&pageSize=1" if "list" in path else ""
        status, raw = g.http("GET", g.OLD + path + query, auth)
        try:
            code = json.loads(raw).get("code")
        except Exception:
            code = raw[:60]
        tag = "OK" if code in (200, 401) else "GAP" if code == 404 else f"code={code}"
        lines.append(f"{status} {tag:5} {path}")
        print(f"{status} {tag:5} {path}")
    out = Path(g.RECORD_DIR) / "old-surface.txt"
    out.write_text("\n".join(lines), encoding="utf-8")
    print(f"\nsurface saved -> {out}")


if __name__ == "__main__":
    main()