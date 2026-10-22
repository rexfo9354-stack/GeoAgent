# -*- coding: utf-8 -*-
"""扫描：mag 文件（最优恢复形态）与 上游+重命名 之间是否存在“真实代码差异”。
真实代码差异 = 双方都不含中文、不涉及 '?' 的 ASCII 差异。
若几乎不存在，则证明移植 == 纯包名重命名，可安全从上游重建。
"""
import os
import re
import sys
import difflib

sys.stdout.reconfigure(encoding='utf-8', errors='replace')

MAG = r"E:\项目\地磁\mag-v2\backend\mag-module-workflow\src\main\java\org\mag\workflow"
REF = r"E:\项目\opencode-ref\dromara-RuoYi-Vue-Plus-420f89b\ruoyi-modules\ruoyi-workflow\src\main\java\org\dromara\workflow"

RENAMES = [
    ('org.dromara.common', 'org.mag.framework'),
    ('org.dromara.workflow', 'org.mag.workflow'),
    ('org.dromara.system', 'org.mag.system'),
]


def renamed(s):
    for a, b in RENAMES:
        s = s.replace(a, b)
    return s


def reverse_mojibake(text):
    try:
        b = text.encode('gbk')
    except Exception:
        b = text.encode('gbk', errors='replace')
    out = b.decode('utf-8', errors='replace')
    return ''.join('?' if (ch == '\ufffd' or 0xE000 <= ord(ch) <= 0xF8FF) else ch for ch in out)


def has_cjk(s):
    return any('\u4e00' <= c <= '\u9fff' or 0x3000 <= ord(c) <= 0x303f for c in s)


def main():
    rows = []
    for dp, _, fns in os.walk(MAG):
        for fn in sorted(fns):
            if not fn.endswith('.java'):
                continue
            p = os.path.join(dp, fn)
            rel = os.path.relpath(p, MAG)
            upp = os.path.join(REF, rel)
            if not os.path.isfile(upp):
                rows.append((rel, 'NO_REF', 0, []))
                continue
            raw = open(p, 'rb').read().decode('utf-8', errors='replace')
            rev = reverse_mojibake(raw)
            ref = renamed(open(upp, 'rb').read().decode('utf-8'))
            r_raw = difflib.SequenceMatcher(None, raw, ref, autojunk=False).ratio()
            r_rev = difflib.SequenceMatcher(None, rev, ref, autojunk=False).ratio()
            cur = rev if r_rev > r_raw else raw
            sm = difflib.SequenceMatcher(None, cur, ref, autojunk=False)
            code_diffs = []
            for tag, i1, i2, j1, j2 in sm.get_opcodes():
                if tag == 'equal':
                    continue
                a = cur[i1:i2]
                b = ref[j1:j2]
                # 忽略空白/换行差异
                if a.replace('\r', '').replace('\n', '').strip() == b.replace('\r', '').replace('\n', '').strip():
                    continue
                # 真实代码差异：两边都不含中文/'?'
                if has_cjk(a) or has_cjk(b) or '?' in a or '?' in b:
                    continue
                code_diffs.append((tag, i1, a, b))
            rows.append((rel, 'OK', r_rev if cur is rev else r_raw, code_diffs))

    rows.sort(key=lambda r: -len(r[3]))
    nbad = 0
    for rel, kind, ratio, cds in rows:
        if kind == 'NO_REF':
            print(f"{rel}: NO_REF")
            continue
        if cds:
            nbad += 1
            print(f"\n### {rel}  ratio={ratio:.4f}  code_diffs={len(cds)}")
            for tag, pos, a, b in cds[:14]:
                print(f"   [{tag}] cur={a!r}")
                print(f"           ref={b!r}")
    print(f"\nFILES WITH REAL CODE DIFFS: {nbad} / {len(rows)}")


if __name__ == '__main__':
    main()
