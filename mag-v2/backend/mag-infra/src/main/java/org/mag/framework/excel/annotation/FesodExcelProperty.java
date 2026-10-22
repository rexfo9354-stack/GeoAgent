package org.mag.framework.excel.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Excel 导出列注解（对应旧系统 org.apache.fesod.sheet.annotation.ExcelProperty 的本地标记件，
 * 仅保留导出标题语义，转换器由 hutool 导出器处理）。
 *
 * @author mag-v2
 */
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface FesodExcelProperty {

    /**
     * 列标题
     */
    String value() default "";

    /**
     * 转换器（标记用，当前导出实现不执行）
     */
    Class<?> converter() default Object.class;
}