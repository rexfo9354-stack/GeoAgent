# -*- coding: utf-8 -*-
"""分析 mag-module-workflow 当前状态：
- 是否仍含 GBK 乱码（可逆）
- '?' 塌缩串数量
- 奇数引号行（会导致编译错误）
- 与上游参考的相似度（若提供参考根）
用法：python wf_analyze.py [upstream_root]
"""
import os
import re
import sys
import difflib

sys.stdout.reconfigure(encoding='utf-8', errors='replace')

MAG = r"E:\项目\地磁\mag-v2\backend\mag-module-workflow\src\main\java\org\mag\workflow"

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


def is_moji(text):
    """启发式：含大量 GBK 区汉字且能反转出更少问号"""
    return any('\u4e00' <= c <= '\u9fff' for c in text) and '娴' in text or '鏄' in text


def q_runs(text):
    return len(re.findall(r'\?+', text))


def odd_quote_lines(text):
    return [i + 1 for i, l in enumerate(text.splitlines())
            if l.count('"') % 2 == 1]


def main():
    ref_root = sys.argv[1] if len(sys.argv) > 1 else None
    up_base = None
    if ref_root:
        up_base = os.path.join(ref_root, "ruoyi-modules", "ruoyi-workflow",
                               "src", "main", "java", "org", "dromara", "workflow")
    rows = []
    n_moji = n_q = n_odd = 0
    for dp, _, fns in os.walk(MAG):
        for fn in sorted(fns):
            if not fn.endswith('.java'):
                continue
            p = os.path.join(dp, fn)
            rel = os.path.relpath(p, MAG)
            raw = open(p, 'rb').read().decode('utf-8', errors='replace')
            rev = reverse_mojibake(raw)
            # 选择更接近参考/更“干净”的形态
            if ref_root:
                upp = os.path.join(up_base, rel)
                if os.path.isfile(upp):
                    ref = renamed(open(upp, 'rb').read().decode('utf-8'))
                else:
                    ref = ''
            else:
                ref = ''
            if ref:
                r_raw = difflib.SequenceMatcher(None, raw, ref, autojunk=False).ratio()
                r_rev = difflib.SequenceMatcher(None, rev, ref, autojunk=False).ratio()
                cur, chosen = (rev, 'REV') if r_rev > r_raw else (raw, 'RAW')
            else:
                chosen, cur = '?', raw
            qr = q_runs(cur)
            odd = odd_quote_lines(cur)
            moji = any(c in cur for c in '娴鏄銆锛鐨勬') and chosen == 'RAW'
            if moji:
                n_moji += 1
            if qr:
                n_q += 1
            if odd:
                n_odd += 1
            rows.append((rel, chosen, qr, len(odd), odd[:5], r_raw if ref else 0, r_rev if ref else 0))

    rows.sort(key=lambda r: (-r[2], -r[3]))
    print(f"{'file':48s} {'sel':4s} {'?runs':>5s} {'odd':>4s} {'rawR':>6s} {'revR':>6s}  odd_lines")
    for rel, chosen, qr, no, odd, rr, rv in rows:
        flag = '*' if (qr or no) else ' '
        print(f"{flag}{rel:47s} {chosen:4s} {qr:5d} {no:4d} {rr:6.3f} {rv:6.3f}  {odd}")
    print(f"\nTOTAL files={len(rows)} still_moji={n_moji} with_?={n_q} with_odd_quotes={n_odd}")


if __name__ == '__main__':
    main()
