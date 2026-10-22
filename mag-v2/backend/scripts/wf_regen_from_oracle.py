# -*- coding: utf-8 -*-
"""从 oracle(TM 的干净 workflow 模块) 重建 mag-module-workflow 的 java 源码。

oracle: E:\项目\terrestrialMagnetism\RuoYi-Vue-Plus\ruoyi-modules\ruoyi-workflow
    -> 该模块 = 上游 v6.0.0 + 3 处移植适配，纯净 UTF-8，与 mag 代码逐字节等价（仅包名不同）。
做法: 逐文件读取 oracle 的 src/main/java/org/dromara/workflow，应用包名重命名，写到
      mag 的 src/main/java/org/mag/workflow，统一 LF。
"""
import os
import sys

sys.stdout.reconfigure(encoding='utf-8', errors='replace')

TM = r'E:\项目\terrestrialMagnetism\RuoYi-Vue-Plus\ruoyi-modules\ruoyi-workflow\src\main\java\org\dromara\workflow'
MAG = r'E:\项目\地磁\mag-v2\backend\mag-module-workflow\src\main\java\org\mag\workflow'

# 上游 org.dromara.* -> mag 实际包名（顺序敏感：特异规则在前）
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


def rel_set(base):
    s = set()
    for dp, _, fns in os.walk(base):
        for fn in fns:
            if fn.endswith('.java'):
                s.add(os.path.relpath(os.path.join(dp, fn), base))
    return s


def main():
    ts = rel_set(TM)
    ms = rel_set(MAG)
    print(f'oracle java={len(ts)}  mag java={len(ms)}')
    only_mag = ms - ts
    if only_mag:
        print('!! mag-only files (WILL BE LEFT UNTOUCHED):')
        for x in sorted(only_mag):
            print('   ', x)
    n = 0
    for dp, _, fns in os.walk(TM):
        for fn in sorted(fns):
            if not fn.endswith('.java'):
                continue
            p = os.path.join(dp, fn)
            rel = os.path.relpath(p, TM)
            out = os.path.join(MAG, rel)
            text = open(p, 'rb').read().decode('utf-8')
            text = rn(text)
            os.makedirs(os.path.dirname(out), exist_ok=True)
            open(out, 'w', encoding='utf-8', newline='\n').write(text)
            n += 1
    print(f'regenerated {n} java files (LF)')


if __name__ == '__main__':
    main()
