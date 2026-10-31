# -*- coding: utf-8 -*-
"""gap_checklist DB→SQL 沉淀（P3-2 双向同步的落地侧）。

状态改造在需求对照页完成（→ POST /mag/gaps/checklist/{id}/status 落库），
本脚本把库内最新状态导出为幂等 SQL 补丁 `sql/patch-gap-checklist.generated.sql`，
作为 seed 的增量真相（下次重建库后 seed + patch 即达当前状态）。

用法：python gap_sync.py [--check]
  --check：与磁盘上已有导出对比，不一致 exit 1（CI 闸门，提醒续提交种子）
前置：docker 服务 ruoyi-mysql 存活。
"""
import subprocess
import sys
from pathlib import Path
_ROOT = next(p for p in Path(__file__).resolve().parents if (p / "scripts" / "magenv.py").exists())
sys.path.insert(0, str(_ROOT / "scripts"))
from magenv import require

sys.stdout.reconfigure(encoding="utf-8")
HERE = Path(__file__).resolve().parents[2]     # mag-v2
OUT = HERE.parent / "sql" / "patch-gap-checklist.generated.sql"

HEADER = """\
-- ============ 生成文件（gap_sync.py，勿手改） ============
-- 需求对照清单 gap_checklist 的库内状态导出（幂等：REPLACE 语义）。
-- 同步链路：需求对照页（POST /mag/gaps/checklist/{id}/status）
--           → DB → 本脚本导出 → 与 seed_v6_pages.sql 初始值叠加。
USE `ry-vue`;
"""


def fetch_rows():
    cmd = ["docker", "exec", "ruoyi-mysql", "mysql", "-uroot", "-p" + require("MAG_DB_PASSWORD"),
           "-D", "ry-vue", "-N", "-B", "--raw", "-e",
           "SELECT id,module,name,priority,demo_view,fn_name,status,sort_no "
           "FROM gap_checklist ORDER BY sort_no, id"]
    r = subprocess.run(cmd, capture_output=True, text=True, timeout=30)
    if r.returncode != 0:
        raise RuntimeError(f"mysql 查询失败: {r.stderr.strip()[:200]}")
    rows = []
    for line in r.stdout.splitlines():
        if not line.strip():
            continue
        f = tuple(s.replace("\\", "\\\\").replace("'", "''") for s in line.split("\t"))
        rows.append(f)
    return rows


def build_sql(rows):
    lines = [HEADER, ""]
    for row in rows:
        vals = ", ".join(("NULL" if v == "NULL" else "'" + v + "'") for v in row)
        lines.append(f"REPLACE INTO gap_checklist (id, module, name, priority, demo_view, fn_name, status, sort_no) VALUES ({vals});")
    lines.append("")
    return "\n".join(lines)


def main():
    rows = fetch_rows()
    payload = build_sql(rows)
    if "--check" in sys.argv:
        ok = OUT.exists() and OUT.read_text(encoding="utf-8") == payload
        print(("MATCH" if ok else "STALE") + f" · {len(rows)} rows")
        raise SystemExit(0 if ok else 1)
    OUT.write_text(payload, encoding="utf-8", newline="\n")
    print(f"已导出 {len(rows)} 条 → {OUT}（相对仓库 sql/ 目录）")


if __name__ == "__main__":
    main()
