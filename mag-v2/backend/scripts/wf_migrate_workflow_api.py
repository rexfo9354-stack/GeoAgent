# -*- coding: utf-8 -*-
"""把上游 ruoyi-api 里的 org.dromara.workflow.api.* 迁进 mag-module-workflow。

旧栈 ruoyi-api（轻量接口模块）同时含 org.dromara.system.api.* 与 org.dromara.workflow.api.*；
mag 把 system.api 放进了 mag-module-system，workflow.api 仅被 workflow 自己使用，
因此直接放进 mag-module-workflow 的 org.mag.workflow.api.*。
"""
import os
import sys

sys.stdout.reconfigure(encoding='utf-8', errors='replace')

SRC = r'E:\项目\terrestrialMagnetism\RuoYi-Vue-Plus\ruoyi-api\src\main\java\org\dromara\workflow'
DST = r'E:\项目\地磁\mag-v2\backend\mag-module-workflow\src\main\java\org\mag\workflow'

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
    return s


def main():
    n = 0
    for dp, _, fns in os.walk(SRC):
        for fn in fns:
            if not fn.endswith('.java'):
                continue
            p = os.path.join(dp, fn)
            rel = os.path.relpath(p, SRC)          # api\domain\X.java
            out = os.path.join(DST, rel)
            text = rn(open(p, 'rb').read().decode('utf-8'))
            os.makedirs(os.path.dirname(out), exist_ok=True)
            open(out, 'w', encoding='utf-8', newline='\n').write(text)
            n += 1
            print('wrote', os.path.relpath(out, DST))
    print('total', n)


if __name__ == '__main__':
    main()
