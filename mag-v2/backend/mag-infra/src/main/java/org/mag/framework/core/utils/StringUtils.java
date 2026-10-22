package org.mag.framework.core.utils;

/**
 * 框架包名下的字符串工具（继承 org.mag.common.core.StringUtils）。
 * <p>
 * 旧系统 org.dromara.common.core.utils.StringUtils 在移植后统一映射到 org.mag.common.core.StringUtils；
 * 部分旧文件使用 `import org.dromara.common.core.utils.*;` 通配导入，改写后为
 * `import org.mag.framework.core.utils.*;`，需要本类作为桥接，静态方法由父类继承。
 *
 * @author mag-v2
 */
public class StringUtils extends org.mag.common.core.StringUtils {

    private StringUtils() {
    }
}
