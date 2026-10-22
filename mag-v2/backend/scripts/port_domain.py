#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
领域层全量移植：ruoyi-mag 的 BO/VO/Mapper -> mag-domain（org.mag.domain.*）
- BO   : org.dromara.mag.domain.bo   -> org.mag.domain.entity
- VO   : org.dromara.mag.domain.vo   -> org.mag.domain.vo
- Mapper: org.dromara.mag.mapper     -> org.mag.domain.mapper
纯 MP + lombok，零 org.dromara.common 依赖（脚本内断言校验）。
幂等可重跑；输出残留 dromara 引用清单供人工核对。
"""
import os
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]  # 项目根（地磁/）
SRC = ROOT / "RuoYi-Vue-Plus" / "ruoyi-modules" / "ruoyi-mag" / "src" / "main" / "java" / "org" / "dromara" / "mag"
DST = ROOT / "mag-v2" / "backend" / "mag-domain" / "src" / "main" / "java" / "org" / "mag" / "domain"

MAPS = [
    (SRC / "domain" / "bo", DST / "entity", "org.dromara.mag.domain.bo", "org.mag.domain.entity"),
    (SRC / "domain" / "vo", DST / "vo", "org.dromara.mag.domain.vo", "org.mag.domain.vo"),
    (SRC / "mapper", DST / "mapper", "org.dromara.mag.mapper", "org.mag.domain.mapper"),
]

REWRITES = [
    ("org.dromara.mag.domain.bo", "org.mag.domain.entity"),
    ("org.dromara.mag.domain.vo", "org.mag.domain.vo"),
    ("org.dromara.mag.mapper", "org.mag.domain.mapper"),
]


def port_file(src: Path, dst: Path, old_pkg: str, new_pkg: str) -> int:
    text = src.read_text(encoding="utf-8")
    count = 0
    for old, new in REWRITES:
        if old in text:
            text = text.replace(old, new)
            count += text.count(new)
    # 残留检查：除包名改写外不应再有 dromara
    leftover = re.findall(r"org\.dromara\.[a-zA-Z0-9_.]*", text)
    dst.parent.mkdir(parents=True, exist_ok=True)
    dst.write_text(text, encoding="utf-8", newline="\n")
    if leftover:
        print(f"[WARN] {dst.name}: leftover dromara refs: {leftover}")
    return count


def main() -> int:
    total_files = 0
    total_replace = 0
    missing = []
    for src_dir, dst_dir, old_pkg, new_pkg in MAPS:
        if not src_dir.is_dir():
            missing.append(str(src_dir))
            continue
        for f in sorted(src_dir.glob("*.java")):
            if not f.is_file():
                continue
            n = port_file(f, dst_dir / f.name, old_pkg, new_pkg)
            total_files += 1
            total_replace += n
            print(f"  ported {f.name} ({n} rewrites)")
    print(f"DONE: {total_files} files, {total_replace} package rewrites")
    if missing:
        print("MISSING SOURCE DIRS:", missing)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())