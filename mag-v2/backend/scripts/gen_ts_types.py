# -*- coding: utf-8 -*-
"""TS 类型生成器（P2-4：OpenAPI↔types 一一对应的落地第一步）。

从 Java VO/Model（mag-module-biz/domain/vo + mag-module-stream/model）解析字段，
生成 `mag-v2/web/src/api/mag/types.generated.ts`（接口契约的机器真源）。

解析规则：
  - 顶层类 + 嵌套静态类/record：嵌套生成 `父类$子类` 接口，父类内引用自动指向限定名
  - Lombok @Data `private Type name;` 形态 + record 组件
  - 类型映射：String→string、数值类→number、Boolean→boolean、
    时间类→string|number、List/X→X[]、Map<K,V>→Record<string,V'>
  - 引用解析：优先本文件生成接口，其次手写 `types.ts`（自动 import type），否则 unknown（可审计回退）

用法：python gen_ts_types.py [--check] [--report]
  --check   产物与磁盘不一致 exit 1（CI 闸门）
  --report  附加对账报告（stdout）：手写 types.ts ↔ 同名/同名+Vo 生成接口的字段差
"""
import re
import sys
from pathlib import Path

sys.stdout.reconfigure(encoding="utf-8")

ROOT = Path(__file__).resolve().parents[2]
SCAN_DIRS = [
    ROOT / "backend/mag-module-biz/src/main/java/org/mag/domain/vo",
    ROOT / "backend/mag-module-stream/src/main/java/org/mag/stream/model",
]
OUT_TS = ROOT / "web/src/api/mag/types.generated.ts"
HAND = ROOT / "web/src/api/mag/types.ts"

SCALARS = [
    (re.compile(r"^(String|BigDecimal|LocalDateTime|LocalDate|CharSequence|String\[\])$"), "string"),
    (re.compile(r"^(Long|Integer|Short|Byte|BigInteger|int|long|short|byte)$"), "number"),
    (re.compile(r"^(Double|Float|double|float)$"), "number"),
    (re.compile(r"^(Boolean|boolean)$"), "boolean"),
    (re.compile(r"Date|java\.time\.|Instant|Timestamp"), "string | number"),
]

FIELD_RE = re.compile(r"private\s+([\w<>,\.\s\[\]?\[\]]+?)\s+(\w+)\s*(?:=\s[^;]+)?;")
CLASSES_RE = re.compile(r"\b(?:class|record)\s+(\w+)")

BUILTINS = {"string", "number", "boolean", "unknown", "any", "void", "Record", "Partial", "Pick"}


def ts_type(java: str, nested: dict[str, str]) -> str:
    java = java.strip()
    for pat, ts in SCALARS:
        if pat.search(java):
            return ts
    m = re.match(r"List<(.+)>", java)
    if m:
        return ts_type(m.group(1), nested) + "[]"
    m = re.match(r"Map<\s*\w+\s*,\s*(.+)>", java)
    if m:
        inner = ts_type(m.group(1), nested)
        return f"Record<string, {inner}>"
    if re.match(r"^(Object|JsonNode)$", java):
        return "unknown"
    if java in nested:
        return nested[java]
    return java


def brace_body(text: str, open_idx: int) -> tuple[str, int]:
    """从 open_idx 的 '{' 取配对体。"""
    depth = 1
    j = open_idx + 1
    while j < len(text) and depth:
        c = text[j]
        if c == "{":
            depth += 1
        elif c == "}":
            depth -= 1
        j += 1
    return text[open_idx + 1: j - 1], j


def class_blocks(text: str) -> dict[str, str]:
    """类名 → 该类体内文（嵌套子类的声明也从体内剥离后余下部分另行解析）。"""
    blocks: dict[str, str] = {}
    for m in re.finditer(r"\b(?:class|record)\s+(\w+)\s*(?:\([^)]*\))?\s*\{", text):
        body, _ = brace_body(text, m.end() - 1)
        blocks[m.group(1)] = body
    return blocks


def strip_nested(body: str) -> str:
    """从类体内剥掉嵌套 class/record 声明（含其字段），避免父子字段混并。"""
    out = body
    while True:
        m = re.search(r"\b(?:class|record)\s+\w+\s*(?:\([^)]*\))?\s*\{", out)
        if not m:
            break
        _, end = brace_body(out, m.end() - 1)
        out = out[: m.start()] + out[end:]
    return out


def parse_fields(body: str, nested: dict[str, str]) -> list[tuple[str, str]]:
    fields: list[tuple[str, str]] = []
    # record 组件：BODY 头部（ 组）
    mrec = re.match(r"\s*\(([^)]*)\)", body)
    if mrec and "->" not in mrec.group(1):
        for part in mrec.group(1).split(","):
            ps = part.strip().split()
            if len(ps) >= 2:
                fields.append((ps[-1], ts_type(ps[-2], nested)))
        return fields
    for fm in FIELD_RE.finditer(body):
        name, jtype = fm.group(2), fm.group(1).strip()
        if name == "serialVersionUID":
            continue
        fields.append((name, ts_type(jtype, nested)))
    return fields


def parse_file(fp: Path) -> dict[str, list[tuple[str, str]]]:
    text = fp.read_text(encoding="utf-8", errors="replace")
    blocks = class_blocks(text)
    # 嵌套名（文件内唯一即可）：短名 → 限定名 父$子
    nested: dict[str, str] = {}
    if len(blocks) > 1:
        top = fp.stem
        for name in blocks:
            if name != top:
                nested[name] = f"{top}${name}"
    out: dict[str, list[tuple[str, str]]] = {}
    for cls, body in blocks.items():
        fields = parse_fields(strip_nested(body), nested)
        if fields:
            out[cls] = fields
    return out


def hand_interfaces() -> dict[str, set[str]]:
    text = HAND.read_text(encoding="utf-8", errors="replace") if HAND.exists() else ""
    out: dict[str, set[str]] = {}
    for m in re.finditer(r"export\s+interface\s+(\w+)", text):
        out[m.group(1)] = set()
    for m in re.finditer(r"export\s+interface\s+(\w+)\s*<?[^{]*>?\s*\{([^}]*)\}", text):
        out[m.group(1)] = set(re.findall(r"(\w+)\??\s*:", m.group(2)))
    return out


def resolve(ts: str, gen_names: set[str], hand_names: set[str], nested: dict[str, str]) -> str:
    def sub(m: re.Match) -> str:
        w = m.group(0)
        if w in BUILTINS:
            return w
        if w in gen_names:
            return w
        if w in nested:
            return nested[w]
        if w in hand_names:
            return w
        return "unknown"

    return re.sub(r"[A-Za-z_$][\w$]*", sub, ts)


def main():
    interfaces: dict[str, list[tuple[str, str]]] = {}
    nested_all: dict[str, str] = {}
    for d in SCAN_DIRS:
        if not d.exists():
            continue
        for fp in sorted(d.glob("*.java")):
            for cls, fields in parse_file(fp).items():
                interfaces[cls] = fields
    # 全局嵌套映射（跨文件以限定名引用）
    for d in SCAN_DIRS:
        if not d.exists():
            continue
        for fp in sorted(d.glob("*.java")):
            blocks = class_blocks(fp.read_text(encoding="utf-8", errors="replace"))
            if len(blocks) > 1:
                for name in blocks:
                    if name != fp.stem:
                        nested_all[name] = f"{fp.stem}${name}"

    gen_names = set(interfaces)
    hand = hand_interfaces()
    hand_names = set(hand)

    used_hand: set[str] = set()
    resolved: dict[str, list[tuple[str, str]]] = {}
    for cls, fields in interfaces.items():
        out_fields = []
        for name, ts in fields:
            r = resolve(ts, gen_names, hand_names, nested_all)
            for w in re.findall(r"[A-Za-z_$][\w$]*", r):
                if w in hand_names and w not in gen_names:
                    used_hand.add(w)
            out_fields.append((name, r))
        resolved[cls] = out_fields

    lines = [
        "/**",
        " * AUTOMATED — 由 mag-v2/backend/scripts/gen_ts_types.py 生成（P2-4 契约对账）。",
        " * 源：Java VO（mag-module-biz/vo + mag-module-stream/model），嵌套类以 `父$子` 限定。",
        " * 请勿手改；引用解析：本文件生成接口 > 手写 types.ts > unknown（生成器回退）。",
        " */",
        "",
    ]
    if used_hand:
        lines.append(f"import type {{ {', '.join(sorted(used_hand))} }} from './types';")
        lines.append("")
    for cls, fields in sorted(resolved.items()):
        lines.append(f"export interface {cls} {{")
        for name, ts in fields:
            lines.append(f"  {name}: {ts};")
        lines.append("}")
        lines.append("")
    payload = "\n".join(lines)

    if "--report" in sys.argv and HAND.exists():
        print(f"{len(resolved)} 接口生成；手写 {len(hand_names)} 个。对账（生成 vs 手写）：")
        reported = False
        for hcls, hfields in sorted(hand.items()):
            for gcls in (hcls, hcls + "Vo", hcls[:-2] if hcls.endswith("Vo") else None):
                if gcls and gcls in resolved:
                    gfields = {name for name, _ in resolved[gcls]}
                    miss, extra = gfields - hfields, hfields - gfields
                    if miss or extra:
                        reported = True
                        print(f"  {hcls} ↔ {gcls}: 手写缺 {sorted(miss) if miss else '∅'} / 多 {sorted(extra) if extra else '∅'}")
        if not reported:
            print("  同名接口无字段分歧")

    if "--check" in sys.argv:
        ok = OUT_TS.exists() and OUT_TS.read_text(encoding="utf-8") == payload
        print(("MATCH" if ok else "STALE") + f" · {len(resolved)} interfaces")
        raise SystemExit(0 if ok else 1)

    OUT_TS.write_text(payload, encoding="utf-8", newline="\n")
    print(f"已生成 {OUT_TS} · {len(resolved)} interfaces（手写导入 {len(used_hand)}）")


if __name__ == "__main__":
    main()
