package org.mag.framework.core.xss;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import org.mag.common.core.StringUtils;

import java.util.regex.Pattern;

/**
 * 自定义xss校验注解实现（对应旧系统 XssValidator；
 * 用 JDK 正则替代 hutool-http 的 HtmlUtil.RE_HTML_MARK）。
 *
 * @author Lion Li / mag-v2
 */
public class XssValidator implements ConstraintValidator<Xss, String> {

    private static final Pattern HTML_MARK = Pattern.compile("<[^>]*>");

    /**
     * 校验字符串是否包含 HTML 标签。
     *
     * @param value                      待校验值
     * @param constraintValidatorContext 校验上下文
     * @return true 校验通过 false 包含 HTML 标签
     */
    @Override
    public boolean isValid(String value, ConstraintValidatorContext constraintValidatorContext) {
        if (StringUtils.isBlank(value)) {
            return true;
        }
        return !HTML_MARK.matcher(value).find();
    }

}