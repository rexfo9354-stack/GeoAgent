package org.mag.framework.sensitive.annotation;

import org.mag.framework.sensitive.core.SensitiveStrategy;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 字段脱敏注解（对应旧系统 org.dromara.common.sensitive.annotation.Sensitive；
 * 标记件：JSON 输出暂不脱敏，策略枚举与 perms 语义保留）。
 *
 * @author mag-v2
 */
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface Sensitive {

    /**
     * 脱敏策略
     */
    SensitiveStrategy strategy() default SensitiveStrategy.DEFAULT;

    /**
     * 角色权限（空串则不过滤）
     */
    String perms() default "";
}