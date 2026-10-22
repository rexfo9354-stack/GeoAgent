# -*- coding: utf-8 -*-
"""分析 ruoyi-system 中 api 接口的必需方法面：
对每对 (ISysXxxService, SysXxxServiceImpl, ApiXxx)，列出 impl 独有(ISys 接口未声明)的 public 方法签名。
这些签名就是 org.mag.system.api.XxxService 需要声明的方法（保证 @Override 合法 + 跨模块契约）。
也收集 api DTO 字段引用点。
"""
import re
from pathlib import Path

SYS = Path(r"E:\项目\地磁\RuoYi-Vue-Plus\ruoyi-modules\ruoyi-system\src\main\java\org\dromara\system")

PAIRS = [
    ("service/ISysConfigService.java", "service/impl/SysConfigServiceImpl.java", "ConfigService"),
    ("service/ISysPostService.java", "service/impl/SysPostServiceImpl.java", "PostService"),
    ("service/ISysDeptService.java", "service/impl/SysDeptServiceImpl.java", "DeptService"),
    ("service/ISysRoleService.java", "service/impl/SysRoleServiceImpl.java", "RoleService"),
    ("service/ISysUserService.java", "service/impl/SysUserServiceImpl.java", "UserService"),
    ("service/ISysMessageService.java", "service/impl/SysMessageServiceImpl.java", "MessageService"),
    ("service/ISysOssService.java", "service/impl/SysOssServiceImpl.java", "OssService"),
]


def strip_comment(line):
    # 去掉行内注释（粗处理）
    return re.sub(r"//.*$", "", line)


def collect_methods(text, top_only=True):
    """收集顶层(深度1)方法签名。返回 (sig_by_name, name_list)。
    sig 形如 "String selectConfigByKey(String configKey)"（无返回类型匹配问题，保留完整以便区分重载）。"""
    sigs = {}
    depth = 0
    cur = "".join(strip_comment(l) for l in text.splitlines())
    # 去掉块注释
    cur = re.sub(r"/\*.*?\*/", "", cur, flags=re.S)
    # 按行再处理
    for line in cur.splitlines():
        depth += line.count("{") - line.count("}")
        if depth == 1:
            m = re.match(r"\s*(?:default\s+)?([A-Za-z0-9_<>, ?\[\].\s]+?)\s+([a-zA-Z0-9_]+)\s*\(([^)]*)\)\s*([;{])", line)
            if m and m.group(2) not in ("if", "for", "while", "switch", "catch", "synchronized"):
                name = m.group(2)
                params = ", ".join(p.strip() for p in m.group(3).split(",") if p.strip())
                sigs.setdefault(name, []).append(params)
    return sigs


def normalize_param(params):
    ps = []
    for p in params:
        p = p.strip()
        # 去掉 final 与可变参数尾部
        p = re.sub(r"^final\s+", "", p)
        p = re.sub(r"\[\s*$", "", p).strip()  # 可变参数留类型名部分
        # 去掉参数名，只留类型（含泛型）
        m = re.match(r"([\[\]A-Za-z0-9_<>, ?.]+)(?:\s+\w+)?$", p)
        if m:
            ps.append(m.group(1).strip())
        else:
            ps.append(p)
    return ps


for iface_rel, impl_rel, api in PAIRS:
    iface_text = (SYS / iface_rel).read_text(encoding="utf-8")
    impl_text = (SYS / impl_rel).read_text(encoding="utf-8")
    iface_sigs = collect_methods(iface_text)
    impl_sigs = collect_methods(impl_text)
    print(f"==== {api}（impl 独有，ISys 未声明） ====")
    for name, params_list in impl_sigs.items():
        if name in iface_sigs:
            continue  # ISys 已声明同名 → 视为接口方法
        for params in params_list:
            print(f"    {name}({params})")
    print()

# 记录 api DTO 在 system 模块内的字段/构造引用（帮助手写 DTO 字段）
print("==== DTO 字段引用（system 模块内） ====")
for f in sorted(SYS.rglob("*.java")):
    text = f.read_text(encoding="utf-8")
    for dto in ["DeptDTO", "UserDTO", "RoleDTO", "OssDTO", "PushPayloadDTO",
                "TaskAssigneeDTO", "UserOnlineDTO", "TaskAssigneeBody"]:
        for m in re.finditer(rf"\b{dto}\b", text):
            line_no = text[:m.start()].count("\n") + 1
            line = text.splitlines()[line_no - 1].strip()
            if "import " not in line:
                print(f"  {f.relative_to(SYS)}:{line_no}: {line}")