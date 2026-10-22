# -*- coding: utf-8 -*-
"""按行(以 ASCII 骨架为键)对齐 cur 与 baseline，统计“干净中文差异”行
（双方都有中文、且 cur 侧无 '?' 的差异）。用于判断是否存在版本漂移/真实中文改动。"""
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


def skel(s):
    return re.sub(r'[^\x00-\x7f]', '', s).strip()


def main():
    total = 0
    rows = []
    for dp, _, fns in os.walk(MAG):
        for fn in sorted(fns):
            if not fn.endswith('.java'):
                continue
            p = os.path.join(dp, fn)
            rel = os.path.relpath(p, MAG)
            upp = os.path.join(REF, rel)
            if not os.path.isfile(upp):
                continue
            raw = open(p, 'rb').read().decode('utf-8', errors='replace')
            rev = reverse_mojibake(raw)
            ref = renamed(open(upp, 'rb').read().decode('utf-8'))
            r_raw = difflib.SequenceMatcher(None, raw, ref, autojunk=False).ratio()
            r_rev = difflib.SequenceMatcher(None, rev, ref, autojunk=False).ratio()
            cur = (rev if r_rev > r_raw else raw).replace('\r\n', '\n').replace('\r', '\n')
            refn = ref.replace('\r\n', '\n').replace('\r', '\n')
            cl = [skel(x) for x in cur.split('\n')]
            rl = [skel(x) for x in refn.split('\n')]
            cult = cur.split('\n')
            refl = refn.split('\n')
            sm = difflib.SequenceMatcher(None, cl, rl, autojunk=False)
            diffs = []
            for tag, i1, i2, j1, j2 in sm.get_opcodes():
                if tag != 'equal':
                    continue
                for k in range(i2 - i1):
                    a = cult[i1 + k]
                    b = refl[j1 + k]
                    if a == b:
                        continue
                    has_cjk_a = any('\u4e00' <= c <= '\u9fff' for c in a)
                    has_cjk_b = any('\u4e00' <= c <= '\u9fff' for c in b)
                    if has_cjk_a and has_cjk_b and '?' not in a:
                        diffs.append((a, b))
            if diffs:
                rows.append((rel, diffs))
                total += len(diffs)
    for rel, diffs in rows:
        print(f"\n### {rel}  clean_cn_diffs={len(diffs)}")
        for a, b in diffs[:8]:
            print(f"   CUR {a.strip()!r}")
            print(f"   REF {b.strip()!r}")
    print(f"\nTOTAL clean-CN diff lines = {total} across {len(rows)} files")


if __name__ == '__main__':
    main()
