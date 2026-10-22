# -*- coding: utf-8 -*-
"""修复 mag-module-workflow 源码（v3）。
损坏链：干净UTF-8 → 移植写坏（GBK乱码化 + 多字节塌缩为 '?'，部分点位永久丢失/私有区）
修复：
  1. 反转：encode('gbk') → decode('utf-8')，还原为"含塌缩标记的干净中文"；
     不可逆点位（私有区/替换符）统一记为 '?'
  2. 塌缩串拼接：以干净上游为参考做 前缀/续文 匹配；每次替换后重扫描 run
     （避免下标漂移），幂等保留合法 '?'
  3. 整文件被毁（ConditionalOnEnable 等）用上游整体重建 + 包名重命名

用法：python fix_workflow_encoding_v3.py <upstream_root> [--apply]
"""
import os
import sys

MAG_WORKFLOW_ROOT = r"E:\项目\地磁\mag-v2\backend\mag-module-workflow\src\main\java\org\mag\workflow"

MOJI = set("宸ヤ绮娴佸阅鍙锛鎸挳鏉冮檺娣锋穻涓氬姟氬姟閮ㄩ棬鍒嗙被娴佺▼鍙戣捣鍥炵粨绮敓鎴愯嚜鍔ㄥ垎閰嶅姟浠垮姟浠庣睄琛ㄦ祦绋嬪疄渚嬪姟瀵煎嚭闄ら噸")


def is_cjk(ch):
    if not ch:
        return False
    o = ord(ch)
    return (0x4E00 <= o <= 0x9FFF or 0x3400 <= o <= 0x4DBF
            or 0x3000 <= o <= 0x303F or 0xFF00 <= o <= 0xFFEF)


def has_moji(text):
    return sum(1 for ch in text if ch in MOJI) >= 2


def reverse_mojibake(text):
    try:
        b = text.encode('gbk')
    except Exception:
        b = text.encode('gbk', errors='replace')
    out = b.decode('utf-8', errors='replace')
    out = ''.join('?' if (ch == '\ufffd' or 0xE000 <= ord(ch) <= 0xF8FF) else ch for ch in out)
    return out


def split_lines(text):
    lines = text.split('\n')
    off = 0
    spans = []
    for l in lines:
        spans.append((off, off + len(l)))
        off += len(l) + 1
    return lines, spans


def line_odd_at(text, spans, pos):
    for s, e in spans:
        if s <= pos <= e:
            line = text[s:e]
            return line.count('"') % 2 == 1
    return False


def collapse_runs(text):
    spans = split_lines(text)[1]
    runs = []
    n = len(text)
    i = 0
    while i < n:
        if text[i] == '?':
            j = i
            while j < n and text[j] == '?':
                j += 1
            before = text[i - 1] if i > 0 else ''
            after = text[j] if j < n else ''
            if is_cjk(before) or is_cjk(after) or line_odd_at(text, spans, i):
                runs.append((i, j))
            i = j
        else:
            i += 1
    return runs


def splice(text, start, end, ref):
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
            cidx = ref.find(c2, pfx_end, pfx_end + 60)
            if cidx >= 0:
                exp = ref[pfx_end:cidx]
                if len(exp) > 16:
                    continue
                if exp in ('?', ''):
                    return text, 'noop'
                return text[:start] + exp + text[end:], 'ok'
    return text, 'unresolved'


def repair_file(text, ref):
    """整文件修复：反转 + 循环拼接。返回 (text, ok, noop, unresolved_ctx_list)"""
    if has_moji(text):
        text = reverse_mojibake(text)
    text = text.lstrip('\ufeff')
    ok = noop = 0
    unresolved = []
    guard = 0
    while True:
        runs = collapse_runs(text)
        if not runs:
            break
        s, e = runs[0]
        new_text, mode = splice(text, s, e, ref)
        if mode == 'ok':
            text = new_text
            ok += 1
            marker = ''
        elif mode == 'noop':
            noop += 1
            marker = '?'  # 合法 '?'，保留原样
            # 为避免再次命中，将其临时替换为占位符，同 '?' 等长
            text = text[:s] + '\x01' + text[e:]
        else:
            ctx = text[max(0, s - 20):e + 20].replace('\n', '\\n')
            unresolved.append((s, ctx))
            marker = '?'
            # 占位，避免死循环
            text = text[:s] + '\x01' + text[e:]
        guard += 1
        if guard > 4000:
            unresolved.append((s, 'LOOP_GUARD'))
            break
    text = text.replace('\x01', '?')
    return text, ok, noop, unresolved


def read_u8(p):
    with open(p, 'rb') as f:
        return f.read().decode('utf-8', errors='replace')


def main():
    if len(sys.argv) < 2:
        print("usage: python fix_workflow_encoding_v3.py <upstream_root> [--apply]")
        sys.exit(1)
    ref_base = os.path.join(sys.argv[1], "ruoyi-modules", "ruoyi-workflow",
                            "src", "main", "java", "org", "dromara", "workflow")
    apply_mode = "--apply" in sys.argv
    total_ok = total_noop = 0
    problems = []
    restored = []
    files = 0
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
            if len(text.strip('\ufeff\ufffd? \n')) <= 2 or text.count('package') == 0:
                new = ref.replace('org.dromara.workflow', 'org.mag.workflow')
                if apply_mode:
                    with open(p, 'w', encoding='utf-8', newline='') as f:
                        f.write(new)
                restored.append(rel)
                files += 1
                continue
            new_text, ok, noop, unresolved = repair_file(text, ref)
            files += 1
            if (ok or noop or unresolved) and apply_mode:
                with open(p, 'w', encoding='utf-8', newline='') as f:
                    f.write(new_text)
            total_ok += ok
            total_noop += noop
            tag = 'FIX' if (ok and apply_mode) else ('DRY' if not apply_mode else 'PASS')
            if ok or noop or unresolved:
                print(f"{tag} {rel}: ok={ok} noop={noop} un={len(unresolved)}")
            for s, ctx in unresolved:
                problems.append((rel, 'UNRESOLVED@%d' % s, ctx))
    print(f"\nFILES={files} TOTAL ok={total_ok} noop={total_noop} restored={len(restored)}")
    if restored:
        print("RESTORED:", ", ".join(restored))
    print(f"PROBLEMS ({len(problems)}):")
    for rel, kind, ctx in problems[:80]:
        print(f"  {rel} [{kind}] {ctx}")


if __name__ == '__main__':
    main()