# -*- coding: utf-8 -*-
"""golden 豁免一致性校验（CI 闸门，P2-4 配基）。

校验：
  1) KNOWN_DRIFT.json 的端点键 == golden_diff.py 内置 DEFAULT_KNOWN_DRIFT（防未审计扩权/漏脱；
     JSON 中以 _ 开头的文档键豁免比较）
  2) 每个豁免键出现在 BASELINE.md §3（豁免必须可审计）

用法：python golden_drift_sync.py   （不一致 exit 1）
"""
import importlib.util
import json
import re
import sys
from pathlib import Path

sys.stdout.reconfigure(encoding="utf-8")
HERE = Path(__file__).resolve().parent

FAIL = []


def main():
    spec = importlib.util.spec_from_file_location("golden_diff", HERE / "golden_diff.py")
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)  # 只为拿 DEFAULT_KNOWN_DRIFT；main() 由 __name__ 守卫

    cfg_path = HERE / "golden" / "KNOWN_DRIFT.json"
    cfg = json.loads(cfg_path.read_text(encoding="utf-8"))
    keys = {k for k in cfg if not k.startswith("_")}
    default_keys = set(mod.DEFAULT_KNOWN_DRIFT)

    if keys != default_keys:
        FAIL.append(f"豁免键不一致：JSON 独有 {sorted(keys - default_keys)} / 内置独有 {sorted(default_keys - keys)}")

    baseline = (HERE / "golden" / "BASELINE.md").read_text(encoding="utf-8")
    for k in sorted(keys):
        if k not in baseline:
            FAIL.append(f"豁免 {k} 未记录于 BASELINE.md §3")

    if FAIL:
        print("STALE:")
        for f in FAIL:
            print(" -", f)
        raise SystemExit(1)
    print(f"MATCH · {len(keys)} 豁免与 BASELINE.md 双向一致")


if __name__ == "__main__":
    main()
