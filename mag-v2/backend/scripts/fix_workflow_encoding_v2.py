# -*- coding: utf-8 -*-
"""
修复 mag-module-workflow 源码（v2）。
损坏链：原始干净 UTF-8 → 移植写坏（GBK 乱码化 + 多字节塌缩为 '?'
        + 覆盖点永久丢失为 U+FFFD / 私有区字符）
修复步骤：
  1. 反转：UTF8(GBK-decode(UTF8(clean))) → encode('gbk') → decode('utf-8')
     得到“干净中文 + 塌缩标记”，不可逆点以 '?' 替代
  2. 归一化：\ufffd/\ue100 等 → '?'
  3. 拼接修复：以干净上游为参考，对每个塌缩 '?' 串做 前缀/续文 匹配还原
  4. ConditionalOnEnable（整文件被毁）用上游整体重建（包名重命名）

用法：python fix_workflow_encoding_v2.py <upstream_root> [--apply]
"""
import os
import sys

MAG_WORKFLOW_ROOT = r"E:\项目\地磁\mag-v2\backend\mag-module-workflow\src\main\java\org\mag\workflow"

# UTF8->GBK 乱码常见特征字（用于判定文件处于乱码态）
MOJI = set("宸ヤ绮娴佸阅鍙锛鎸挳鏉冮檺娣锋穻涓氬姟氬姟閮ㄩ棬鍒嗙被娴佺▼鍙戣捣鍥炵粨綺敓鎴愯嚜鍔ㄥ垎閰嶅姟浠垮姟浠庣睄琛ㄦ祦绋嬪疄渚嬪姟瀵煎嚭闄ら噸")


def is_cjk(ch):
    if not ch:
        return False
    o = ord(ch)
    return 0x4E00 <= o <= 0x9FFF or 0x3400 <= o <= 0x4DBF or 0x3000 <= o <= 0x303F or 0xFF00 <= o <= 0xFFEF


def has_moji(text):
    hits = 0
    for ch in text:
        if ch in MOJI:
            hits += 1
            if hits >= 2:
                return True
    return False


def reverse_mojibake(text):
    """UTF8(GBK-decode(UTF8(clean))) → clean(带塌缩标记)。不可逆处补 '?'。"""
    try:
        b = text.encode('gbk')
    except Exception:
        b = text.encode('gbk', errors='replace')
    out = b.decode('utf-8', errors='replace')
    # 归一化：所有不可解码字符/私有区 → '?'
    out = ''.join('?' if (ch == '\ufffd' or 0xE000 <= ord(ch) <= 0xF8FF) else ch for ch in out)
    return out


def collapse_runs(text):
    """返回塌缩串 [start,end) 列表：'?' 连续段，且段前字符为中文 或 段后字符为中文
       或 所在行引号数为奇数。"""
    runs = []
    n = len(text)
    i = 0
    line_odd = {}
    lines = text.split('\n')
    off = 0
    line_idx = []
    for l in lines:
        line_idx.append((off, off + len(l)))
        off += len(l) + 1
    def is_odd(pos):
        for s, e in line_idx:
            if s <= pos <= e:
                return lines[line_idx.index((s, e))].count('"') % 2 == 1
        return False
    while i < n:
        if text[i] == '?':
            j = i
            while j < n and text[j] == '?':
                j += 1
            before = text[i - 1] if i > 0 else ''
            after = text[j] if j < n else ''
            if is_cjk(before) or is_cjk(after) or is_odd(i):
                runs.append((i, j))
            i = j
        else:
            i += 1
    return runs


def splice(text, start, end, ref):
    """用参考文本恢复塌缩段 [start,end)。返回 (new_text, mode)"""
    prefix = text[max(0, start - 12):start]
    cont_end = end
    while cont_end < len(text) and cont_end - end < 24 and text[cont_end] != '\n':
        cont_end += 1
    cont = text[end:cont_end]
    for tlen in range(min(12, len(prefix)), 1, -1):
        t = prefix[-tlen:]
        idx = ref.find(t)
        if idx < 0:
            continue
        pfx_end = idx + tlen
        for clen in range(min(24, len(cont)), 0, -1):
            c2 = cont[:clen]
            cidx = ref.find(c2, pfx_end, pfx_end + 40)
            if cidx >= 0:
                exp = ref[pfx_end:cidx]
                if len(exp) > 16:
                    continue
                if exp in ('?', ''):
                    return text, 'noop'
                return text[:start] + exp + text[end:], 'ok'
    return text, 'unresolved'


def read_u8(p):
    with open(p, 'rb') as f:
        return f.read().decode('utf-8', errors='replace')


def main():
    if len(sys.argv) < 2:
        print("usage: python fix_workflow_encoding_v2.py <upstream_root> [--apply]")
        sys.exit(1)
    ref_base = os.path.join(sys.argv[1], "ruoyi-modules", "ruoyi-workflow",
                            "src", "main", "java", "org", "dromara", "workflow")
    apply_mode = "--apply" in sys.argv
    total_ok = 0
    total_noop = 0
    problems = []
    restored = []
    for dp, _, fns in os.walk(MAG_WORKFLOW_ROOT):
        for fn in sorted(fns):
            if not fn.endswith('.java'):
                continue
            p = os.path.join(dp, fn)
            rel = os.path.relpath(p, MAG_WORKFLOW_ROOT)
            text = read_u8(p)
            ref_path = os.path.join(ref_base, rel)
            if not os.path.isfile(ref_path):
                problems.append((rel, 'NO_UPSTREAM_REF', ''))
                continue
            ref = read_u8(ref_path)
            # ConditionalOnEnable 等整文件被毁：整体重建
            if len(text.strip('\ufeff\ufffd? \n')) == 0 or text.count('package') == 0:
                if len(text) < 120:
                    new = ref.replace('org.dromara.workflow', 'org.mag.workflow')
                    if apply_mode:
                        with open(p, 'w', encoding='utf-8', newline='') as f:
                            f.write(new)
                    restored.append(rel)
                    continue
            if has_moji(text):
                text = reverse_mojibake(text)
            # 拼接修复
            runs = collapse_runs(text)
            ok = noop = 0
            for s, e in runs:
                text, mode = splice(text, s, e, ref)
                if mode == 'ok':
                    ok += 1
                elif mode == 'noop':
                    noop += 1
                else:
                    ctx = text[max(0, s - 20):e + 20].replace('\n', '\\n')
                    problems.append((rel, 'UNRESOLVED', ctx))
            if ok and apply_mode:
                with open(p, 'w', encoding='utf-8', newline='') as f:
                    f.write(text)
                print(f"FIX {rel}: +{ok} ok,{noop} noop")
            elif ok:
                print(f"DRY {rel}: +{ok} ok,{noop} noop")
            total_ok += ok
            total_noop += noop
    print(f"\nTOTAL ok={total_ok} noop={total_noop} restored={len(restored)}")
    for_show = problems[:50]
    for rel, kind, ctx in for_show:
        print(f"  {rel} [{kind}] {ctx}")
    print(f"problems total: {len(problems)}")


if __name__ == '__main__':
    main()