package org.mag.framework.log.annotation;

import org.mag.framework.log.enums.BusinessType;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 操作日志注解（对应旧系统 org.dromara.common.log.annotation.Log）。
 *
 * @author mag-v2
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface Log {

    /**
     * 模块标题
     */
    String title() default "";

    /**
     * 业务类型
     */
    BusinessType businessType() default BusinessType.OTHER;

    /**
     * 是否保存请求参数
     */
    boolean saveRequest() default true;

    /**
     * 是否保存响应参数
     */
    boolean saveResponse() default true;

    /**
     * 排除参数名（例如敏感字段）
     */
    String[] ignoreParamNames() default {};
}