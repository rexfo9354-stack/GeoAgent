# -*- coding: utf-8 -*-
"""API 清单静态扫描器（P3-1：API_INVENTORY 可重复生成 / CI 闸门）。

扫描 mag-v2/backend/**/*Controller.java:
  - 类级 @RequestMapping("/xxx") 前缀
  - 方法级 @GetMapping/@PostMapping/@PutMapping/@DeleteMapping/@PatchMapping
产出:
  1. docs/api_inventory.json            结构化清单 [{module,class,method,verb,path}]
  2. docs/API_INVENTORY.md              重算 §1/§2/§5（§3/§4 手写节原样保留）

用法：python api_inventory_scan.py [--check]
  --check  只对比，不写文件；不一致 exit 1（供 CI 闸门）。

约定：
  - 路径由 mag-v2 仓库结构推断（脚本位于 backend/scripts/），无需参数；
  - 生成时间以 git 提交记录为准（生成物内不含时间戳，保证 --check 跨运行稳定）。
"""
import json
import re
import sys
from collections import Counter, defaultdict
from pathlib import Path

sys.stdout.reconfigure(encoding="utf-8")

ROOT = Path(__file__).resolve().parents[2]          # mag-v2
BACKEND = ROOT / "backend"
DOCS = ROOT / "docs"
JSON_OUT = DOCS / "api_inventory.json"
MD_OUT = DOCS / "API_INVENTORY.md"

MODULE_OF = {
    "mag-security": "mag-security",
    "mag-module-system": "mag-module-system",
    "mag-module-biz": "mag-module-biz",
    "mag-module-stream": "mag-module-stream",
    "mag-module-workflow": "mag-module-workflow",
    "mag-module-openapi": "mag-module-openapi",
    "mag-infra": "mag-infra",
}


def normalize(prefix: str, sub: str) -> str:
    sub = (sub or "").strip()
    path = f"{prefix.rstrip('/')}/{sub.lstrip('/')}" if prefix else sub
    path = "/" + path.strip("/")
    return re.sub(r"/{2,}", "/", path)


def scan_controller(fp: Path):
    text = fp.read_text(encoding="utf-8", errors="replace")
    module = "other"
    for part in fp.parts:
        if part in MODULE_OF:
            module = MODULE_OF[part]
            break
    cls = fp.stem

    prefix = ""
    m = re.search(r"@RequestMapping\s*\(\s*(?:value\s*=\s*)?[\"']([^\"']+)[\"']", text)
    if m:
        prefix = m.group(1)

    endpoints = []
    for am in re.finditer(r"@(Get|Post|Put|Delete|Patch)Mapping\s*(\(([^)]*)\))?", text):
        verb = am.group(1).upper()
        raw = am.group(3) or ""
        vals = re.findall(r"[\"']([^\"']+)[\"']", raw)
        sub = ""
        if vals:
            sub = vals[0]
        else:
            vm = re.search(r"value\s*=\s*[\"']([^\"']+)[\"']", raw)
            if vm:
                sub = vm.group(1)
        tail = text[am.end(): am.end() + 600]
        mm = re.search(r"public\s+[\w<>,\s\.\[\]?]+?\s+(\w+)\s*\(", tail)
        method = mm.group(1) if mm else "?"
        endpoints.append({
            "module": module, "class": cls, "method": method,
            "verb": verb, "path": normalize(prefix, sub),
        })
    return endpoints


def style_buckets(rows):
    paths_by_verbs = defaultdict(set)
    for r in rows:
        paths_by_verbs[r["path"]].add(r["verb"])
    multi_verb = sum(1 for v in paths_by_verbs.values() if len(v) >= 2)
    rpc_kw = re.compile(r"(/list|/export|/import|/getInfo|/refreshCache|/clean|/unlock|/sync|/ack|/assign|/bootstrap|/send|/check|/[a-z]\w*Cache)", re.I)
    rpc = sum(1 for r in rows if rpc_kw.search(r["path"]))
    resource = sum(1 for r in rows if re.search(r"\{\w+\}$", r["path"]) and not rpc_kw.search(r["path"]))
    return multi_verb, rpc, resource


def gen_md(rows, old_md: str):
    n_controllers = len({(r["module"], r["class"]) for r in rows})
    verbs = Counter(r["verb"] for r in rows)
    per_mod = Counter(r["module"] for r in rows)
    top = Counter("/".join([p for p in r["path"].split("/")[:3] if p]) for r in rows)
    multi_verb, rpc, resource = style_buckets(rows)
    line = "\n"

    s = [
        "# 后端 REST API 全景清单（mag-v2）",
        ">", "  来源：`mag-v2/backend/scripts/api_inventory_scan.py` 静态扫描（P3-1：本文件由脚本生成，勿手改 §1/§2/§5；手写节 §3/§4 原样保留；生成时间以 git 提交为准）",
        "",
    ]
    s += ["## 1. 总量与分布", "| 维度 | 数据 |", "|---|---|",
          f"| Controller | {n_controllers} 个 |",
          f"| 端点总数 | **{len(rows)}** |",
          "| HTTP 动词 | " + " · ".join(f"{v} {verbs.get(v, 0)}" for v in ("GET", "POST", "PUT", "DELETE", "PATCH") if verbs.get(v)) + " |",
          ""]
    s += ["**按模块：**", "", "| 模块 | 端点数 |", "|---|---|"]
    for k in sorted(per_mod):
        s.append(f"| `{k}` | {per_mod[k]} |")
    s += ["", "**按路径前缀 TOP：**", "", "```"]
    for k, c in top.most_common(12):
        s.append(f"{k:42s} {c:>4}")
    s += ["```", ""]
    s += ["## 2. RESTful 风格画像（脚本口径：静态可判部分）", "| 样式 | 数量 |", "|---|---|",
          f"| 集合资源（同路径多动词复用） | {multi_verb} |",
          f"| 动作型/列表型端点（list / export / getInfo / sync…） | {rpc} |",
          f"| 标准资源 路径参数 `{{…Id}}` 结尾形态估算 | {resource} |",
          "", "> 深度风格评价与瑕疵清单见 §3/§4（手写节，人工维护）。", ""]

    # ---- 保留手写节 §3/§4 ----
    cut = old_md.find("## 3.")
    if cut > 0:
        cut2 = old_md.find("## 5.")
        if cut2 > cut:
            s.append("<!-- ===== 以下 §3/§4 为人工评审节，脚本生成时原样保留 ===== -->")
            s.append(old_md[cut:cut2].rstrip())
            s.append("")

    # ---- §5 全量清单 ----
    by_mod = defaultdict(list)
    for r in rows:
        by_mod[r["module"]].append(r)
    s += ["## 5. 全量端点清单（脚本生成）", ""]
    for mod in sorted(by_mod):
        sub = sorted(by_mod[mod], key=lambda r: (r["path"], r["verb"]))
        s += [f"### `{mod}`（{len(sub)}）", "",
              "| 动词 | 路径 | Controller.method |", "|---|---|---|"]
        for r in sub:
            s.append(f"| {r['verb']} | `{r['path']}` | {r['class']}.{r['method']} |")
        s.append("")
    return line.join(s)


def main():
    rows = []
    for fp in sorted(BACKEND.rglob("*Controller.java")):
        if "target" in fp.parts:
            continue
        rows.extend(scan_controller(fp))
    # 显式按内容排序，避免 Windows Path（大小写不敏感）与 Linux Path（大小写敏感）
    # 的 rglob 顺序差异导致 JSON 生成物跨平台不稳定（CI --check 误报 STALE）。
    rows.sort(key=lambda r: (r["module"], r["class"], r["path"], r["verb"], r["method"]))
    old_md = MD_OUT.read_text(encoding="utf-8") if MD_OUT.exists() else ""

    new_md = gen_md(rows, old_md)
    payload = json.dumps(rows, ensure_ascii=False, indent=1)

    if "--check" in sys.argv:
        old_json = JSON_OUT.read_text(encoding="utf-8") if JSON_OUT.exists() else ""
        ok = (old_md == new_md) and (old_json == payload)
        print(("MATCH" if ok else "STALE") + f" · {len(rows)} endpoints")
        raise SystemExit(0 if ok else 1)

    JSON_OUT.write_text(payload, encoding="utf-8", newline="\n")
    MD_OUT.write_text(new_md, encoding="utf-8", newline="\n")
    verbs = Counter(r["verb"] for r in rows)
    print(f"扫描 {len(rows)} 端点：GET={verbs['GET']} POST={verbs['POST']} PUT={verbs['PUT']} DELETE={verbs['DELETE']}")
    print(f"已写入 {JSON_OUT.name} / {MD_OUT.name}")


if __name__ == "__main__":
    main()
