#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
迁移 A 移植脚本：框架适配层（org.mag.framework.*）+ system 域层（org.mag.system.*）。
- 机械复制 + 包名改写；已存在于 mag-common/security 的件映射到对应新包。
- 幂等可重跑；输出残留 org.dromara 引用清单供人工核对。
用法:
  python port_system.py framework   # 框架白名单（constants/utils/mybatis query+mapper+annotations/redis/translation）
  python port_system.py domain      # system 实体/BO/VO/Mapper -> org.mag.system.*
"""
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]            # 地磁/
COMMON = ROOT / "RuoYi-Vue-Plus" / "ruoyi-common"
SYSTEM_SRC = ROOT / "RuoYi-Vue-Plus" / "ruoyi-modules" / "ruoyi-system" / "src" / "main" / "java" / "org" / "dromara" / "system"
FW_DST = ROOT / "mag-v2" / "backend" / "mag-infra" / "src" / "main" / "java" / "org" / "mag" / "framework"
SYS_JAVA = ROOT / "mag-v2" / "backend" / "mag-module-system" / "src" / "main" / "java" / "org" / "mag"
SYS_DST = SYS_JAVA / "system"
GEN_SRC = ROOT / "RuoYi-Vue-Plus" / "ruoyi-modules" / "ruoyi-gen" / "src" / "main" / "java" / "org" / "dromara" / "gen"
GEN_RES = ROOT / "RuoYi-Vue-Plus" / "ruoyi-modules" / "ruoyi-gen" / "src" / "main" / "resources"
GEN_DST = SYS_JAVA / "gen"
GEN_RES_DST = ROOT / "mag-v2" / "backend" / "mag-module-system" / "src" / "main" / "resources"

# ---------- 通用前缀改写（先执行） ----------
PREFIX_REWRITES = [
    ("org.dromara.common.core", "org.mag.framework.core"),
    ("org.dromara.common.mybatis", "org.mag.framework.mybatis"),
    ("org.dromara.common.redis", "org.mag.framework.redis"),
    ("org.dromara.common.satoken", "org.mag.framework.satoken"),
    ("org.dromara.common.web", "org.mag.framework.web"),
    ("org.dromara.common.log", "org.mag.framework.log"),
    ("org.dromara.common.json", "org.mag.framework.json"),
    ("org.dromara.common.excel", "org.mag.framework.excel"),
    ("org.dromara.common.translation", "org.mag.framework.translation"),
    ("org.dromara.common.sensitive", "org.mag.framework.sensitive"),
    ("org.dromara.common.encrypt", "org.mag.framework.encrypt"),
    # 资源期：本地对象存储适配层 / 精简推送工具（org.mag.system.push）
    ("org.dromara.common.oss", "org.mag.framework.oss"),
    ("org.dromara.common.push", "org.mag.system.push"),
    ("org.dromara.system", "org.mag.system"),
    ("org.dromara.gen", "org.mag.gen"),
]

# ---------- excel 全名映射（在通用改写前执行，fesod 包不属于 dromara） ----------
EXCEL_MAPS = [
    ("org.apache.fesod.sheet.annotation.ExcelProperty", "org.mag.framework.excel.annotation.FesodExcelProperty"),
    ("org.apache.fesod.sheet.annotation.ExcelIgnoreUnannotated",
     "org.mag.framework.excel.annotation.ExcelIgnoreUnannotated"),
    # 注解用法改写（import 行已被上面改写，用法 @ExcelProperty(...) 无需限定名）
    ("@ExcelProperty(", "@FesodExcelProperty("),
]

# ---------- 删除子串（在通用改写前执行，整段替换为空） ----------
DROP_TEXT_REPLACES = [
    # 用户导入/导出 VO 的部门转换器引用（excel-core 级联依赖，用户模块阶段再引入）
    ", converter = DeptExcelConverter.class",
]

# ---------- 特殊类级改写（在通用改写之后执行；字符串为改写后的形态） ----------
SPECIAL_REWRITES = [
    ("org.mag.framework.core.domain.R", "org.mag.common.core.R"),
    ("org.mag.framework.core.domain.PageResult", "org.mag.common.core.PageResult"),
    ("org.mag.framework.mybatis.core.page.PageQuery", "org.mag.domain.page.PageQuery"),
    ("org.mag.framework.core.exception.ServiceException", "org.mag.common.core.exception.ServiceException"),
    ("org.mag.framework.core.exception.UserException", "org.mag.common.core.exception.UserException"),
    ("org.mag.framework.core.utils.StringUtils", "org.mag.common.core.StringUtils"),
    ("org.mag.framework.satoken.utils.LoginHelper", "org.mag.security.utils.LoginHelper"),
    # 资源期：缓存监控不再依赖 redisson，改用 Spring Data Redis 连接工厂（Lettuce）
    ("org.redisson.spring.data.connection.RedissonConnectionFactory",
     "org.springframework.data.redis.connection.RedisConnectionFactory"),
    # 上述全限定名改写后，仍需把字段/用法处的简单类名一并替换
    ("RedissonConnectionFactory", "RedisConnectionFactory"),
    # 注意：通用前缀改写把 org.dromara.system.api.model.LoginUser 变为 org.mag.system.api.model.LoginUser，
    # 因此特殊改写须以改写后的形态匹配，统一映射到自研 security.model.LoginUser。
    ("org.mag.system.api.model.LoginUser", "org.mag.security.model.LoginUser"),
]

# ---------- 删除行（子串匹配整行） ----------
DROP_LINE_FRAGMENTS = [
    "@AutoMapper(",
    "@AutoMappers(",
    "@Cacheable(",
    "@CachePut(",
    "@CacheEvict(",
    "@Caching(",
    "@CacheConfig(",
    # excel 动态下拉注解（依赖 excel-core 提供者接口，用户模块阶段再引入）
    "@ExcelDynamicOptions(",
    # 动态数据源注解（mag 单一 MySQL 数据源，@DS 空转）
    "@DS(",
]

# ---------- 删除导入行（import 前缀精确匹配） ----------
DROP_IMPORT_PREFIXES = [
    "import io.github.linpeilie.annotations.AutoMapper;",
    "import io.github.linpeilie.annotations.AutoMappers;",
    "import org.springframework.cache.annotation.",
    "import org.dromara.system.listener.",
    "import org.dromara.common.excel.annotation.ExcelDynamicOptions;",
    "import com.baomidou.dynamic.datasource.annotation.DS;",
    # 资源期：jetbrains @NotNull 非必需依赖，去除
    "import org.jetbrains.annotations.NotNull;",
]


def strip_mpj(text: str) -> str:
    """QueryBuilder 去除 MyBatis-Plus-Join 相关代码（lambdaJoin）。"""
    lines = []
    skipping = False
    for line in text.splitlines():
        if "import com.github.yulichang.toolkit.JoinWrappers;" in line:
            continue
        stripped = line.strip()
        if stripped.startswith("/**") or stripped.startswith("*") or stripped.startswith("*/"):
            # 方法注释块不作为 skip 依据，仅整体删除 lambdaJoin 方法
            pass
        if "LambdaJoinQueryBuilder<T> lambdaJoin" in line:
            skipping = True
            continue
        if skipping:
            if line.strip() == "}":
                skipping = False
            continue
        lines.append(line)
    return "\n".join(lines)


def rewrite(text: str, drop_listener_imports: bool = True) -> str:
    # 0) 删除子串（excel 转换器等未移植件引用）
    for frag in DROP_TEXT_REPLACES:
        text = text.replace(frag, "")
    # 1) excel 全名映射
    for old, new in EXCEL_MAPS:
        text = text.replace(old, new)
    # 2) 删除注解行（@AutoMapper/@Cacheable...），多行注解块按括号平衡连带删除
    drop_imports = list(DROP_IMPORT_PREFIXES)
    if not drop_listener_imports:
        drop_imports = [p for p in drop_imports if "system.listener." not in p]
    out_lines = []
    skip_net = 0
    for line in text.splitlines():
        if skip_net > 0:
            # 正在跳过某个多行注解块的后续行
            net = line.count("(") - line.count(")")
            skip_net += net
            continue
        if any(frag in line for frag in DROP_LINE_FRAGMENTS):
            net = line.count("(") - line.count(")")
            skip_net += net
            continue
        if any(line.lstrip().startswith(p) for p in drop_imports):
            continue
        out_lines.append(line)
    text = "\n".join(out_lines)
    # 3) 通用前缀改写
    for old, new in PREFIX_REWRITES:
        text = text.replace(old, new)
    # 4) 特殊类级改写
    for old, new in SPECIAL_REWRITES:
        text = text.replace(old, new)
    return text


def port_file(src: Path, dst: Path, post: callable = None, drop_listener_imports: bool = True) -> list:
    text = src.read_text(encoding="utf-8")
    text = rewrite(text, drop_listener_imports)
    if post:
        text = post(text)
    dst.parent.mkdir(parents=True, exist_ok=True)
    dst.write_text(text, encoding="utf-8", newline="\n")
    leftover = sorted(set(re.findall(r"org\.dromara\.[a-zA-Z0-9_.]*", text)))
    return leftover


# ---------- 手维护件（framework 移植时跳过，不再用 dromara 原版覆盖） ----------
HAND_MAINTAINED = {
    "core/utils/SpringUtils.java",     # 自建（无 hutool-extra/Threading）
    "core/utils/StreamUtils.java",     # JDK17 补充 StringUtils import
    "core/utils/ThreadUtils.java",     # JDK17 平台线程实现
    "core/utils/TreeBuildUtils.java",  # JDK17 get(0)
    "core/utils/ip/AddressUtils.java", # stub 实现
    "mybatis/core/mapper/BaseMapperPlus.java",  # 去除 MapperProxyMetadata
    "mybatis/enums/DataScopeType.java",         # 去除 LoginUser/DataPermissionHelper 依赖
    "mybatis/helper/DataBaseHelper.java",       # 单数据源 MySQL 简化
    "core/xss/XssValidator.java",               # 本地正则替代 hutool-http
}


# ---------- 框架白名单：相对 ruoyi-common 的路径 -> 目标相对框架根 ----------
FRAMEWORK_COPY = [
    ("ruoyi-common-core/src/main/java/org/dromara/common/core/constant/CacheNames.java", "core/constant/CacheNames.java", None),
    ("ruoyi-common-core/src/main/java/org/dromara/common/core/constant/SystemConstants.java", "core/constant/SystemConstants.java", None),
    ("ruoyi-common-core/src/main/java/org/dromara/common/core/constant/Constants.java", "core/constant/Constants.java", None),
    ("ruoyi-common-core/src/main/java/org/dromara/common/core/utils/StreamUtils.java", "core/utils/StreamUtils.java", None),
    ("ruoyi-common-core/src/main/java/org/dromara/common/core/utils/ObjectUtils.java", "core/utils/ObjectUtils.java", None),
    ("ruoyi-common-core/src/main/java/org/dromara/common/core/utils/TreeBuildUtils.java", "core/utils/TreeBuildUtils.java", None),
    ("ruoyi-common-core/src/main/java/org/dromara/common/core/utils/DateUtils.java", "core/utils/DateUtils.java", None),
    ("ruoyi-common-core/src/main/java/org/dromara/common/core/enums/UserType.java", "core/enums/UserType.java", None),
    # mybatis 查询栈
    ("ruoyi-common-mybatis/src/main/java/org/dromara/common/mybatis/core/query/QueryBuilder.java", "mybatis/core/query/QueryBuilder.java", None),
    ("ruoyi-common-mybatis/src/main/java/org/dromara/common/mybatis/core/query/LambdaJoinQueryBuilder.java", "mybatis/core/query/LambdaJoinQueryBuilder.java", None),
    ("ruoyi-common-mybatis/src/main/java/org/dromara/common/mybatis/core/query/LambdaQueryBuilder.java", "mybatis/core/query/LambdaQueryBuilder.java", None),
    ("ruoyi-common-mybatis/src/main/java/org/dromara/common/mybatis/core/query/AggregateLambdaQueryWrapper.java", "mybatis/core/query/AggregateLambdaQueryWrapper.java", None),
    ("ruoyi-common-mybatis/src/main/java/org/dromara/common/mybatis/core/query/AggregateSelectUtils.java", "mybatis/core/query/AggregateSelectUtils.java", None),
    ("ruoyi-common-mybatis/src/main/java/org/dromara/common/mybatis/core/query/LambdaQueryCondition.java", "mybatis/core/query/LambdaQueryCondition.java", None),
    ("ruoyi-common-mybatis/src/main/java/org/dromara/common/mybatis/core/query/SqlAggregateFunction.java", "mybatis/core/query/SqlAggregateFunction.java", None),
    ("ruoyi-common-mybatis/src/main/java/org/dromara/common/mybatis/core/query/SqlParamFormatter.java", "mybatis/core/query/SqlParamFormatter.java", None),
    ("ruoyi-common-mybatis/src/main/java/org/dromara/common/mybatis/core/query/SubQuery.java", "mybatis/core/query/SubQuery.java", None),
    # mybatis mapper（BaseMapperPlus 为手维护件，不入白名单）
    ("ruoyi-common-mybatis/src/main/java/org/dromara/common/mybatis/core/mapper/LambdaCrudChainWrapper.java", "mybatis/core/mapper/LambdaCrudChainWrapper.java", None),
    # mybatis 注解/枚举/helper（数据权限注解空转；DataScopeType/DataBaseHelper 为手维护件）
    ("ruoyi-common-mybatis/src/main/java/org/dromara/common/mybatis/annotation/DataPermission.java", "mybatis/annotation/DataPermission.java", None),
    ("ruoyi-common-mybatis/src/main/java/org/dromara/common/mybatis/annotation/DataColumn.java", "mybatis/annotation/DataColumn.java", None),
    ("ruoyi-common-mybatis/src/main/java/org/dromara/common/mybatis/core/domain/DataPermissionAccess.java", "mybatis/core/domain/DataPermissionAccess.java", None),
    ("ruoyi-common-mybatis/src/main/java/org/dromara/common/mybatis/enums/DataBaseType.java", "mybatis/enums/DataBaseType.java", None),
    # redis 注解
    ("ruoyi-common-redis/src/main/java/org/dromara/common/redis/annotation/RepeatSubmit.java", "redis/annotation/RepeatSubmit.java", None),
    # translation 注解
    ("ruoyi-common-translation/src/main/java/org/dromara/common/translation/annotation/Translation.java", "translation/annotation/Translation.java", None),
    ("ruoyi-common-translation/src/main/java/org/dromara/common/translation/annotation/TranslationType.java", "translation/annotation/TranslationType.java", None),
    ("ruoyi-common-translation/src/main/java/org/dromara/common/translation/constant/TransConstant.java", "translation/constant/TransConstant.java", None),
    # excel 附加注解（枚举格式/必填）
    ("ruoyi-common-excel/src/main/java/org/dromara/common/excel/annotation/ExcelEnumFormat.java", "excel/annotation/ExcelEnumFormat.java", None),
    ("ruoyi-common-excel/src/main/java/org/dromara/common/excel/annotation/ExcelNotation.java", "excel/annotation/ExcelNotation.java", None),
    # core dto / service / validate / 工具补件
    ("ruoyi-common-core/src/main/java/org/dromara/common/core/domain/dto/DictDataDTO.java", "core/domain/dto/DictDataDTO.java", None),
    ("ruoyi-common-core/src/main/java/org/dromara/common/core/domain/dto/DictTypeDTO.java", "core/domain/dto/DictTypeDTO.java", None),
    ("ruoyi-common-core/src/main/java/org/dromara/common/core/service/DictService.java", "core/service/DictService.java", None),
    ("ruoyi-common-core/src/main/java/org/dromara/common/core/service/PermissionService.java", "core/service/PermissionService.java", None),
    ("ruoyi-common-core/src/main/java/org/dromara/common/core/validate/AddGroup.java", "core/validate/AddGroup.java", None),
    ("ruoyi-common-core/src/main/java/org/dromara/common/core/validate/EditGroup.java", "core/validate/EditGroup.java", None),
    ("ruoyi-common-core/src/main/java/org/dromara/common/core/validate/QueryGroup.java", "core/validate/QueryGroup.java", None),
    ("ruoyi-common-core/src/main/java/org/dromara/common/core/utils/ThreadUtils.java", "core/utils/ThreadUtils.java", None),
    ("ruoyi-common-core/src/main/java/org/dromara/common/core/utils/ValidatorUtils.java", "core/utils/ValidatorUtils.java", None),
    ("ruoyi-common-core/src/main/java/org/dromara/common/core/utils/reflect/ReflectUtils.java", "core/utils/reflect/ReflectUtils.java", None),
    ("ruoyi-common-core/src/main/java/org/dromara/common/core/utils/reflect/AnnotationUtils.java", "core/utils/reflect/AnnotationUtils.java", None),
    ("ruoyi-common-core/src/main/java/org/dromara/common/core/utils/file/FileUtils.java", "core/utils/file/FileUtils.java", None),
    ("ruoyi-common-core/src/main/java/org/dromara/common/core/utils/file/MimeTypeUtils.java", "core/utils/file/MimeTypeUtils.java", None),
    # mybatis utils
    ("ruoyi-common-mybatis/src/main/java/org/dromara/common/mybatis/utils/IdGeneratorUtil.java", "mybatis/utils/IdGeneratorUtil.java", None),
    # translation core
    ("ruoyi-common-translation/src/main/java/org/dromara/common/translation/core/TranslationInterface.java", "translation/core/TranslationInterface.java", None),
    # log 事件
    ("ruoyi-common-log/src/main/java/org/dromara/common/log/event/LoginInfoEvent.java", "log/event/LoginInfoEvent.java", None),
    # core 枚举
    ("ruoyi-common-core/src/main/java/org/dromara/common/core/enums/PushSourceEnum.java", "core/enums/PushSourceEnum.java", None),
    ("ruoyi-common-core/src/main/java/org/dromara/common/core/enums/PushTypeEnum.java", "core/enums/PushTypeEnum.java", None),
    # core 常量
    ("ruoyi-common-core/src/main/java/org/dromara/common/core/constant/RegexConstants.java", "core/constant/RegexConstants.java", None),
    # sensitive service
    ("ruoyi-common-sensitive/src/main/java/org/dromara/common/sensitive/core/SensitiveService.java", "sensitive/core/SensitiveService.java", None),
    # core xss 校验（XssValidator 为手维护件：本地正则替代 hutool-http）
    ("ruoyi-common-core/src/main/java/org/dromara/common/core/xss/Xss.java", "core/xss/Xss.java", None),
    # json 校验注解
    ("ruoyi-common-json/src/main/java/org/dromara/common/json/validate/JsonPattern.java", "json/validate/JsonPattern.java", None),
    ("ruoyi-common-json/src/main/java/org/dromara/common/json/validate/JsonType.java", "json/validate/JsonType.java", None),
    ("ruoyi-common-json/src/main/java/org/dromara/common/json/validate/JsonPatternValidator.java", "json/validate/JsonPatternValidator.java", None),
]

# ---------- system 域层 ----------
# (源目录, 目标目录, 是否递归子目录)
SYSTEM_DOMAIN_DIRS = [
    (SYSTEM_SRC / "domain", SYS_DST / "domain", False),
    (SYSTEM_SRC / "domain" / "bo", SYS_DST / "domain" / "bo", False),
    (SYSTEM_SRC / "domain" / "vo", SYS_DST / "domain" / "vo", False),
    (SYSTEM_SRC / "mapper", SYS_DST / "mapper", False),
    (SYSTEM_SRC / "api", SYS_DST / "api", True),
]

# 不移植的文件（原始文件名）
SKIP_FILES = {"LoginUser.java"}

# ---------- system 服务/控制层 ----------
# (源目录, 目标目录)
SYSTEM_SERVICE_DIRS = [
    (SYSTEM_SRC / "service", SYS_DST / "service"),
    (SYSTEM_SRC / "service" / "impl", SYS_DST / "service" / "impl"),
    (SYSTEM_SRC / "controller" / "system", SYS_DST / "controller" / "system"),
    (SYSTEM_SRC / "controller" / "monitor", SYS_DST / "controller" / "monitor"),
    (SYSTEM_SRC / "event", SYS_DST / "event"),
    (SYSTEM_SRC / "listener", SYS_DST / "listener"),
    (SYSTEM_SRC / "runner", SYS_DST / "runner"),
]

# 暂不移植（相对 SYSTEM_SRC 的路径，使用 '/' 分隔）
# 资源期已全部落地：OSS 走本地磁盘适配层、push 走精简空转工具、缓存监控改 Spring Data Redis。
SERVICE_SKIP = set()

# 逐文件后处理：资源期个别件的精细调整
def service_post(name: str, text: str) -> str:
    if name == "SysOssServiceImpl.java":
        # 去除 jetbrains @NotNull 注解行（该依赖非必需，import 已由 DROP_IMPORT_PREFIXES 删除）
        text = text.replace("\n    @NotNull\n", "\n")
        text = text.replace("\n@NotNull\n", "\n")
    return text

# ---------- gen 域（ruoyi-gen -> org.mag.gen） ----------
# 不移植：依赖 anyline + dynamic-datasource（mag 单 MySQL 数据源改造）
GEN_SKIP = {"config/MyBatisDataSourceMonitor.java"}
# 手维护：元数据读取改用 information_schema（去 anyline），逻辑对齐原实现
GEN_HAND_MAINTAINED = {"service/GenTableServiceImpl.java"}
# 资源文件不移植
GEN_RES_SKIP = {"mapper/package-info.md"}


def gen_post(text: str) -> str:
    """GenUtils：commons-lang3 RegExUtils -> JDK String.replaceAll。"""
    text = text.replace("import org.apache.commons.lang3.RegExUtils;\n", "")
    text = text.replace('RegExUtils.replaceAll(text, "(?:表|若依)", "")',
                        'text.replaceAll("(?:表|若依)", "")')
    return text


def cmd_framework() -> int:
    missing, total, skipped = [], 0, 0
    for rel, dst_rel, post in FRAMEWORK_COPY:
        src = COMMON / rel
        if not src.is_file():
            missing.append(str(src))
            continue
        dst = FW_DST / dst_rel
        if dst_rel in HAND_MAINTAINED:
            print(f"  fw {dst_rel} [SKIP 手维护件]")
            skipped += 1
            continue
        leftover = port_file(src, dst, post)
        total += 1
        flag = f" [LEFTOVER:{leftover}]" if leftover else ""
        print(f"  fw {dst_rel}{flag}")
    print(f"FW DONE: {total} files (skipped {skipped} hand-maintained)")
    if missing:
        print("MISSING:", missing)
    return 1 if missing else 0


def cmd_domain() -> int:
    total, warnings = 0, []
    for src_dir, dst_dir, recursive in SYSTEM_DOMAIN_DIRS:
        if not src_dir.is_dir():
            warnings.append(f"缺源目录 {src_dir}")
            continue
        pattern = "**/*.java" if recursive else "*.java"
        for f in sorted(src_dir.glob(pattern)):
            if not f.is_file():
                continue
            if f.name in SKIP_FILES:
                continue
            dst = dst_dir / f.relative_to(src_dir)
            leftover = port_file(f, dst)
            total += 1
            if leftover:
                warnings.append(f"{f.name}: {leftover}")
            print(f"  sys {dst.relative_to(SYS_DST)}{' [WARN]' if leftover else ''}")
    print(f"DOMAIN DONE: {total} files")
    if warnings:
        print("WARNINGS:")
        for w in warnings:
            print("  " + w)
    return 0


def cmd_services() -> int:
    total, skipped, warnings = 0, 0, []
    for src_dir, dst_dir in SYSTEM_SERVICE_DIRS:
        if not src_dir.is_dir():
            warnings.append(f"缺源目录 {src_dir}")
            continue
        for f in sorted(src_dir.glob("*.java")):
            if not f.is_file():
                continue
            rel = f.relative_to(SYSTEM_SRC).as_posix()
            if rel in SERVICE_SKIP:
                print(f"  sys {rel} [SKIP 资源阶段]")
                skipped += 1
                continue
            dst = dst_dir / f.name
            leftover = port_file(f, dst, post=lambda t, n=f.name: service_post(n, t), drop_listener_imports=False)
            total += 1
            if leftover:
                warnings.append(f"{rel}: {leftover}")
            print(f"  sys {dst.relative_to(SYS_DST)}")
    print(f"SERVICES DONE: {total} files (skipped {skipped})")
    if warnings:
        print("WARNINGS (残留 org.dromara):")
        for w in warnings:
            print("  " + w)
    return 0


def cmd_gen() -> int:
    total, skipped, warnings = 0, 0, []
    # Java：机械改写移植
    for f in sorted(GEN_SRC.rglob("*.java")):
        rel = f.relative_to(GEN_SRC).as_posix()
        if rel in GEN_SKIP:
            print(f"  gen {rel} [SKIP anyline/dynamic]")
            skipped += 1
            continue
        if rel in GEN_HAND_MAINTAINED:
            print(f"  gen {rel} [SKIP 手维护]")
            skipped += 1
            continue
        dst = GEN_DST / rel
        post = gen_post if f.name == "GenUtils.java" else None
        leftover = port_file(f, dst, post=post)
        total += 1
        if leftover:
            warnings.append(f"{rel}: {leftover}")
        print(f"  gen {dst.relative_to(SYS_JAVA)}{' [WARN]' if leftover else ''}")
    # 资源：模板/映射/配置同步改写 dromara->mag
    for f in sorted(GEN_RES.rglob("*")):
        if not f.is_file():
            continue
        rel = f.relative_to(GEN_RES).as_posix()
        if rel in GEN_RES_SKIP:
            print(f"  gen res {rel} [SKIP]")
            skipped += 1
            continue
        text = f.read_text(encoding="utf-8")
        text = rewrite(text)
        dst = GEN_RES_DST / rel
        dst.parent.mkdir(parents=True, exist_ok=True)
        dst.write_text(text, encoding="utf-8", newline="\n")
        total += 1
        print(f"  gen res {rel}")
    print(f"GEN DONE: {total} files (skipped {skipped})")
    if warnings:
        print("WARNINGS (残留 org.dromara):")
        for w in warnings:
            print("  " + w)
    return 0


if __name__ == "__main__":
    if len(sys.argv) < 2:
        print(__doc__)
        sys.exit(2)
    cmd = sys.argv[1]
    if cmd == "framework":
        sys.exit(cmd_framework())
    elif cmd == "domain":
        sys.exit(cmd_domain())
    elif cmd == "services":
        sys.exit(cmd_services())
    elif cmd == "gen":
        sys.exit(cmd_gen())
    else:
        print("用法: python port_system.py framework|domain|services|gen")
        sys.exit(2)