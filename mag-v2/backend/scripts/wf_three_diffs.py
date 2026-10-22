# -*- coding: utf-8 -*-
"""对含真实适配的 3 个文件，输出 cur(最优恢复) vs baseline(上游+重命名) 的逐行 diff。"""
import os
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
FILES = [
    r'service\impl\FlwTaskServiceImpl.java',
    r'service\impl\FlwNodeExtServiceImpl.java',
    r'listener\WorkflowGlobalListener.java',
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


out = []
for rel in FILES:
    p = os.path.join(MAG, rel)
    upp = os.path.join(REF, rel)
    raw = open(p, 'rb').read().decode('utf-8', errors='replace')
    rev = reverse_mojibake(raw)
    ref = renamed(open(upp, 'rb').read().decode('utf-8'))
    r_raw = difflib.SequenceMatcher(None, raw, ref, autojunk=False).ratio()
    r_rev = difflib.SequenceMatcher(None, rev, ref, autojunk=False).ratio()
    cur = rev if r_rev > r_raw else raw
    cur_n = cur.replace('\r\n', '\n').replace('\r', '\n')
    ref_n = ref.replace('\r\n', '\n').replace('\r', '\n')
    out.append("=" * 100)
    out.append(f"### {rel}  rawR={r_raw:.4f} revR={r_rev:.4f} chosen={'REV' if cur is rev else 'RAW'}")
    diff = difflib.unified_diff(ref_n.splitlines(), cur_n.splitlines(),
                                fromfile='BASELINE(上游+rename)', tofile='CUR(mag恢复)',
                                lineterm='', n=3)
    for line in diff:
        out.append(line)

open(r'E:\项目\opencode-ref\three_diffs.txt', 'w', encoding='utf-8').write("\n".join(out))
print("wrote", len(out), "lines")
