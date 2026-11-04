#!/usr/bin/env python3
"""扫描 git 已跟踪文件里的凭据残留。

设计取舍：
  - 只看 `git ls-files`（已入库的文件），不看工作区。.env 之类未跟踪文件
    本来就不该进仓库，扫它只会制造噪音。
  - 命中时只输出「规则名 + 文件:行号 + 长度」，**不输出任何字符片段**。
    打码保留首尾字符等于泄露一半，之前的 token 打码就是这么出问题的。
  - 规则偏保守：宁可漏报可疑值，也要把误报压到零，否则第一次接入就会
    被 CI 里的一堆 false positive 淹没，最后被加进 ignore 列表。

用法：
    python scripts/secret_scan.py                  # 只报新增（读 baseline）
    python scripts/secret_scan.py --all            # 全量报告存量 + 新增
    python scripts/secret_scan.py --write-baseline # 把当前命中写进 baseline（棘轮基线）
    python scripts/secret_scan.py --staged         # 只扫暂存区（pre-commit 用）
退出码：0 干净 / 1 有新增命中
"""

from __future__ import annotations

import fnmatch
import hashlib
import json
import math
import re
import subprocess
import sys
from pathlib import Path

BASELINE = Path(__file__).resolve().parent.parent / ".secrets-baseline.json"

# 构建产物与大体积第三方目录不扫（它们不该被跟踪，若被跟踪是另一个问题）
SKIP_GLOBS = [
    "*.min.js", "*.min.css", "*.map", "*.lock", "package-lock.json",
    "*.png", "*.jpg", "*.jpeg", "*.gif", "*.ico", "*.svg", "*.pdf",
    "*.jar", "*.war", "*.zip", "*.tar", "*.gz", "*.7z", "*.exe", "*.dll",
    "*.woff", "*.woff2", "*.ttf", "*.eot", "*.mp4", "*.shp", "*.dbf", "*.shx",
    "*.prj", "*.cpg", "*.pyc",
    # GeoServer 运行时自写文件：digest1 是随机加盐单向摘要，每次 GeoServer
    # 持久化都会变值 → 指纹必变，棘轮永远追不上（run#59/#61 连续误拦）。
    # 已从版本库移除跟踪并 gitignore；这里再兜一层，防有人 -f 强加回来。
    # 只跳这两处运行态文件，security/ 其余配置仍严格扫描。
    "geoserver_data/security/usergroup/default/users.xml",
    "geoserver_data/security/usergroup/default/users.xml.orig",
    "geoserver_data/security/role/default/roles.xml.orig",
    "geoserver_data/security/*/*/*.orig",
]

# 这个文件自身会命中所有规则文本，必须跳过
SELF = "scripts/secret_scan.py"

RULES: list[tuple[str, re.Pattern[str]]] = [
    # 40 位十六进制：Gitea / GitLab personal token 的常见形态
    ("gitea-token", re.compile(r"\b[0-9a-f]{40}\b")),
    # GitHub
    ("github-token", re.compile(r"\b(?:ghp|gho|ghu|ghs|ghr)_[A-Za-z0-9]{36,}\b")),
    ("github-pat", re.compile(r"\bgithub_pat_[A-Za-z0-9_]{50,}\b")),
    # 云厂商
    ("aws-access-key", re.compile(r"\bAKIA[0-9A-Z]{16}\b")),
    ("aliyun-access-key", re.compile(r"\bLTAI[0-9A-Za-z]{12,20}\b")),
    # 私钥块
    ("private-key", re.compile(r"-----BEGIN (?:RSA |OPENSSH |EC |DSA |PGP )?PRIVATE KEY-----")),
    # 连接串里带明文口令
    ("conn-string-password", re.compile(r"(?:jdbc|postgres(?:ql)?|mysql|mongodb(?:\+srv)?|redis)://[^\s:@/]+:[^\s@/]{3,}@")),
    # 键值对形式的赋值（只认明显的凭据键名，且值不是占位符）
    # 值字符集里排除反引号：文档/代码里 `token: xxx` 这种行内代码不该算凭据。
    # run#73 复盘：`password: acc.password!` 这类**对象属性访问**被误报为明文凭据
    # （值恰好 13 字符过最短门槛）。补排除「标识符. 开头」的取值形态——
    # 真实明文凭据几乎不会以 `word.` 开头，符合本脚本「误报压到零」的取舍。
    ("assigned-secret", re.compile(
        r"(?i)\b(?:password|passwd|pwd|secret|api[_-]?key|access[_-]?key|token)\b"
        r"\s*[:=]\s*[\"']?(?!\s*[\"']?\s*$)(?!\*+)(?!CHANGE_?ME)(?!<)(?!\$\{)(?!\$env:)"
        r"(?!\{\{)(?!xxx)(?!placeholder)(?!your[_-])(?!this\.)(?!\w+\()"
        r"(?![A-Za-z_$][\w$]*\.)"
        r"([^\s\"',;#}`]{8,})"
    )),
]

# 允许出现的「看起来像凭据但不是」的值，命中后按行内容白名单放过
LINE_ALLOW = [
    re.compile(r"(?i)\bplaceholder\b"),
    re.compile(r"(?i)\bexample\b"),
    re.compile(r"(?i)\bchange[_-]?me\b"),
    re.compile(r"\$\{[^}]+\}"),          # 模板变量
    re.compile(r"^\s*#"),                 # 注释行
]


def tracked_files() -> list[str]:
    out = subprocess.run(
        ["git", "ls-files", "-z"], capture_output=True, check=True
    ).stdout.decode("utf-8", "replace")
    return [p for p in out.split("\0") if p]


def staged_files() -> list[str]:
    out = subprocess.run(
        ["git", "diff", "--cached", "--name-only", "--diff-filter=ACMR", "-z"],
        capture_output=True, check=True,
    ).stdout.decode("utf-8", "replace")
    return [p for p in out.split("\0") if p]


def entropy(s: str) -> float:
    """Shannon 熵（bit/char）。真实密钥接近 3.5–4.5，代码标识符通常 < 3。

    这是压误报的关键：`token: this.tokenCache` 和 `token: 8b6055bb...`
    在正则眼里完全一样，只有熵能区分。
    """
    if not s:
        return 0.0
    counts: dict[str, int] = {}
    for ch in s:
        counts[ch] = counts.get(ch, 0) + 1
    n = len(s)
    return -sum((c / n) * math.log2(c / n) for c in counts.values())


# 这些规则的命中本身就是强特征，不看熵
HIGH_CONFIDENCE = {
    "gitea-token", "github-token", "github-pat",
    "aws-access-key", "aliyun-access-key", "private-key", "conn-string-password",
}

ENTROPY_FLOOR = 3.2


def skipped(path: str) -> bool:
    base = path.rsplit("/", 1)[-1]
    return path == SELF or any(
        fnmatch.fnmatch(base, g) or fnmatch.fnmatch(path, g) for g in SKIP_GLOBS
    )


def fingerprint(path: str, rule: str, value: str) -> str:
    """命中指纹：path + 规则 + 值 的哈希。

    行号不进指纹——代码上下移动不算"新泄露"，改了值才算。
    存哈希不存原值，baseline 文件本身可以安全入库。
    """
    return hashlib.sha256(f"{path}\0{rule}\0{value}".encode()).hexdigest()[:16]


def scan(paths: list[str]) -> list[tuple[str, int, str, int, str]]:
    hits: list[tuple[str, int, str, int, str]] = []
    for path in paths:
        if skipped(path):
            continue
        try:
            with open(path, "r", encoding="utf-8", errors="strict") as fh:
                for lineno, line in enumerate(fh, 1):
                    if any(a.search(line) for a in LINE_ALLOW):
                        continue
                    for name, pat in RULES:
                        m = pat.search(line)
                        if not m:
                            continue
                        # 只对「值」算熵：assigned-secret 的 group(1) 是值本身，
                        # 把 `token:` 前缀算进去会人为抬高熵，误报会漏过滤。
                        value = m.group(1) if m.lastindex else m.group(0)
                        if name not in HIGH_CONFIDENCE and entropy(value) < ENTROPY_FLOOR:
                            continue  # 低熵 = 代码标识符 / 普通单词，放过
                        hits.append((path, lineno, name, len(value), fingerprint(path, name, value)))
                        break
        except (UnicodeDecodeError, OSError):
            continue
    return hits


def load_baseline() -> set[str]:
    if not BASELINE.exists():
        return set()
    try:
        data = json.loads(BASELINE.read_text(encoding="utf-8"))
        return set(data.get("fingerprints", []))
    except (json.JSONDecodeError, OSError):
        return set()


def main() -> int:
    use_staged = "--staged" in sys.argv
    show_all = "--all" in sys.argv
    write_baseline = "--write-baseline" in sys.argv

    try:
        paths = staged_files() if use_staged else tracked_files()
    except subprocess.CalledProcessError:
        print("secret-scan: 不在 git 仓库内，跳过", file=sys.stderr)
        return 0

    hits = scan(paths)
    scope = "暂存区" if use_staged else "已跟踪文件"

    if write_baseline:
        BASELINE.write_text(
            json.dumps(
                {
                    "_note": "存量明文凭据的棘轮基线。只存指纹不存值，可安全入库。"
                             "清理掉某条后从 fingerprints 里删掉它，防止它再进来。",
                    "fingerprints": sorted(h[4] for h in hits),
                },
                ensure_ascii=False,
                indent=2,
            ) + "\n",
            encoding="utf-8",
        )
        print(f"secret-scan: 已写入基线 {len(hits)} 条 → {BASELINE.name}")
        return 0

    known = load_baseline()
    new_hits = [h for h in hits if h[4] not in known]

    if not hits:
        print(f"secret-scan: {scope} {len(paths)} 个文件，无命中 ✓")
        return 0

    if show_all:
        print(f"secret-scan: {scope} 共 {len(hits)} 处（其中新增 {len(new_hits)}）", file=sys.stderr)
        for path, lineno, rule, length, fp in hits:
            mark = "新增" if fp not in known else "存量"
            print(f"  [{mark}] {path}:{lineno}  [{rule}]  长度={length}", file=sys.stderr)
    elif new_hits:
        print(f"secret-scan: {scope} 发现 {len(new_hits)} 处**新增**凭据（内容已隐藏）", file=sys.stderr)
        for path, lineno, rule, length, _ in new_hits:
            print(f"  {path}:{lineno}  [{rule}]  长度={length}", file=sys.stderr)

    if new_hits:
        print("\n处理方式：删除明文 → 改用环境变量 → 轮换该凭据（历史里仍有，视为已泄露）", file=sys.stderr)
        return 1

    print(f"secret-scan: {scope} 无新增命中 ✓（存量 {len(hits)} 条见 .secrets-baseline.json）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
