package org.mag.framework.encrypt.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 强制加密注解（对应旧系统 org.dromara.common.encrypt.annotation.ApiEncrypt；
 * 标记件：加密过滤器未移植，接口按明文收发，契约不受影响）。
 *
 * @author mag-v2
 */
@Documented
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface ApiEncrypt {

    /**
     * 响应加密忽略，默认不加密，为 true 时加密
     */
    boolean response() default false;
}