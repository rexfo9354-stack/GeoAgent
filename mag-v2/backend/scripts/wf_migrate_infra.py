# -*- coding: utf-8 -*-
"""把 workflow 依赖、但 mag 尚未迁移的 3 个公共类迁移进 mag-infra。

来源（干净 oracle: terrestrialMagnetism）:
  ruoyi-common-core   : org.dromara.common.core.enums.BusinessStatusEnum
  ruoyi-common-liteflow: org.dromara.common.liteflow.*
  ruoyi-common-mail   : org.dromara.common.mail.*

目标（mag-infra, 保持移植者期望的包名）:
  org.mag.framework.core.enums.BusinessStatusEnum
  org.mag.framework.liteflow.*
  org.mag.framework.mail.*

mag 用 @SpringBootApplication(scanBasePackages="org.mag") 组件扫描（无 AutoConfiguration.imports），
因此把 @AutoConfiguration 改为 @Configuration。
"""
import os
import sys

sys.stdout.reconfigure(encoding='utf-8', errors='replace')

TM = r'E:\项目\terrestrialMagnetism\RuoYi-Vue-Plus'
MAGINFRA = r'E:\项目\地磁\mag-v2\backend\mag-infra\src\main\java'

REN = [
    ('org.dromara.common.core.domain.R', 'org.mag.common.core.R'),
    ('org.dromara.common.core.domain.PageResult', 'org.mag.common.core.PageResult'),
    ('org.dromara.common.core.exception.', 'org.mag.common.core.exception.'),
    ('org.dromara.common.mybatis.core.page.PageQuery', 'org.mag.domain.page.PageQuery'),
    ('org.dromara.common.satoken.utils.LoginHelper', 'org.mag.security.utils.LoginHelper'),
    ('org.dromara.common.liteflow.', 'org.mag.framework.liteflow.'),
    ('org.dromara.common.mail.', 'org.mag.framework.mail.'),
    ('org.dromara.common.', 'org.mag.framework.'),
    ('org.dromara.workflow.', 'org.mag.workflow.'),
    ('org.dromara.system.', 'org.mag.system.'),
]


def rn(s):
    for a, b in REN:
        s = s.replace(a, b)
    # mag 无 AutoConfiguration.imports，改用组件扫描
    s = s.replace('import org.springframework.boot.autoconfigure.AutoConfiguration;',
                  'import org.springframework.context.annotation.Configuration;')
    s = s.replace('@AutoConfiguration', '@Configuration')
    return s


def rel_java(root):
    out = []
    for dp, _, fns in os.walk(root):
        for fn in fns:
            if fn.endswith('.java'):
                out.append(os.path.join(dp, fn))
    return out


def main():
    roots = [
        os.path.join(TM, r'ruoyi-common\ruoyi-common-liteflow\src\main\java'),
        os.path.join(TM, r'ruoyi-common\ruoyi-common-mail\src\main\java'),
    ]
    extra = [
        os.path.join(TM, r'ruoyi-common\ruoyi-common-core\src\main\java\org\dromara\common\core\enums\BusinessStatusEnum.java'),
    ]
    srcs = []
    for r in roots:
        srcs += rel_java(r)
    srcs += extra

    n = 0
    for p in srcs:
        # 计算相对 org/dromara/common/ 的路径
        marker = os.sep + 'org' + os.sep + 'dromara' + os.sep + 'common' + os.sep
        idx = p.find(marker)
        if idx < 0:
            print('SKIP (not under org/dromara/common):', p)
            continue
        tail = p[idx + len(marker):]  # e.g. liteflow\utils\LiteFlowUtils.java
        rel = ('org/mag/framework/' + tail.replace('\\', '/'))
        out = os.path.join(MAGINFRA, rel.replace('/', os.sep))
        text = rn(open(p, 'rb').read().decode('utf-8'))
        os.makedirs(os.path.dirname(out), exist_ok=True)
        open(out, 'w', encoding='utf-8', newline='\n').write(text)
        n += 1
        print('wrote', rel)
    print('total', n)


if __name__ == '__main__':
    main()
