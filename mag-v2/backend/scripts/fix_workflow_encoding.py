# -*- coding: utf-8 -*-
"""
修复 mag-module-workflow 源码中的编码塌缩损坏。

背景：workflow 模块移植时，多字节字符在缓冲区边界被截断，
中文字符+后续字节（含引号/换行）塌缩为单个 ASCII '?'：
  1. 字符串字面量引号失衡（编译报"未闭合的字符串"）
  2. 中文/注释内容缺失（合同差异隐患）

修复原理（以干净上游文本为参考）：
  对每个紧邻中文的 '?'（或整行引号数为奇数行上的 '?'）做 "前缀/续文拼接"：
   - 前缀 = '?' 前若干字符，续文 = '?' 后若干字符
   - 在参考文本中搜索：前缀 → 续文，取中间内容替换 '?'
   - 若参考文本在相同位置本来就有 '?'，展开结果等于 '?'，幂等无副作用
"""
import os
import sys

MAG_WORKFLOW_ROOT = r"E:\项目\地磁\mag-v2\backend\mag-module-workflow\src\main\java\org\mag\workflow"


def is_cjk(ch):
    if not ch:
        return False
    o = ord(ch)
    return (0x4E00 <= o <= 0x9FFF or 0x3400 <= o <= 0x4DBF or 0x3000 <= o <= 0x303F
            or 0xFF00 <= o <= 0xFFEF)


def target_positions(text):
    """需要修复的 '?' 下标列表：前一个字符是中文，或所在行引号数为奇数。"""
    lines = text.split('\n')
    out = []
    off = 0
    for line in lines:
        odd = line.count('"') % 2 == 1
        for i, ch in enumerate(line):
            if ch != '?':
                continue
            prev = line[i - 1] if i > 0 else ''
            if is_cjk(prev) or odd:
                out.append(off + i)
        off += len(line) + 1
    return out


def expand(text, p, ref):
    """对下标 p 的 '?' 求解展开串；返回 (expansion, mode)。mode: OK / NOOP / UNRESOLVED"""
    beg = max(0, p - 12)
    prefix = text[beg:p]
    end = p + 1
    while end < len(text) and end - (p + 1) < 24 and text[end] != '\n':
        end += 1
    cont = text[p + 1:end]
    # 前缀长度递减
    for tlen in range(min(12, len(prefix)), 2, -1):
        t = prefix[-tlen:]
        idx = ref.find(t)
        if idx < 0:
            continue
        pfx_end = idx + tlen
        # 续文长度递减
        for clen in range(min(24, len(cont)), 0, -1):
            c2 = cont[:clen]
            cidx = ref.find(c2, pfx_end, pfx_end + 40)
            if cidx >= 0:
                exp = ref[pfx_end:cidx]
                if len(exp) > 16:
                    continue
                if exp == '?':
                    return '?', 'NOOP'
                if exp == '':
                    return '', 'NOOP'
                return exp, 'OK'
    return None, 'UNRESOLVED'


def repair_text(text, ref, log):
    text = text.lstrip('\ufeff')
    targets = target_positions(text)
    fixed = 0
    noop = 0
    delta = 0
    for p in targets:
        p += delta
        if p < 0 or p >= len(text) or text[p] != '?':
            continue
        exp, mode = expand(text, p, ref)
        if mode == 'OK':
            text = text[:p] + exp + text[p + 1:]
            delta += len(exp) - 1
            fixed += 1
        elif mode == 'UNRESOLVED':
            ctx = text[max(0, p - 20):p + 20].replace('\n', '\\n')
            log.append(("UNRESOLVED", ctx))
        else:
            noop += 1
    return text, fixed, noop, log


def read_text(path):
    with open(path, 'rb') as f:
        raw = f.read()
    try:
        return raw.decode('utf-8')
    except UnicodeDecodeError:
        return raw.decode('gbk', errors='replace')


def main():
    if len(sys.argv) < 2:
        print("usage: python fix_workflow_encoding.py <cleansrc_root> [--apply]")
        sys.exit(1)
    ref_root = sys.argv[1]
    apply_mode = "--apply" in sys.argv
    upstream_base = os.path.join(
        ref_root, "ruoyi-modules", "ruoyi-workflow",
        "src", "main", "java", "org", "dromara", "workflow")
    if not os.path.isdir(upstream_base):
        print(f"ERROR: reference not found: {upstream_base}")
        sys.exit(1)

    total_fixed = 0
    problems = []
    for dp, _, fns in os.walk(MAG_WORKFLOW_ROOT):
        for fn in sorted(fns):
            if not fn.endswith(".java"):
                continue
            mag_path = os.path.join(dp, fn)
            rel = os.path.relpath(mag_path, MAG_WORKFLOW_ROOT)
            ref_path = os.path.join(upstream_base, rel)
            text = read_text(mag_path)
            if not os.path.isfile(ref_path):
                problems.append((rel, "NO_REF", ""))
                continue
            ref = read_text(ref_path)
            log = []
            new_text, fixed, noop, log = repair_text(text, ref, log)
            total_fixed += fixed
            if fixed:
                if apply_mode:
                    with open(mag_path, 'w', encoding='utf-8', newline='') as f:
                        f.write(new_text)
                    print(f"FIX {rel}: -{fixed} target,{noop} noop")
                else:
                    print(f"DRY {rel}: -{fixed} target,{noop} noop")
            elif noop:
                print(f"OK  {rel}: {noop} legit-'?' (no-op)")
            for (kind, ctx) in log:
                problems.append((rel, kind, ctx))

    print(f"\nTOTAL fixed: {total_fixed}")
    if problems:
        print(f"PROBLEMS ({len(problems)}):")
        for rel, kind, ctx in problems[:60]:
            print(f"  {rel} [{kind}] {ctx}")


if __name__ == "__main__":
    main()