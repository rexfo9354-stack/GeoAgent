package org.mag.framework.web.core;

import org.mag.common.core.R;
import org.mag.common.core.StringUtils;

/**
 * 控制器基类（对应旧系统 org.dromara.common.web.core.BaseController）。
 *
 * @author Lion Li
 */
public class BaseController {

    /**
     * 响应返回结果。
     *
     * @param rows 影响行数
     * @return 操作结果
     */
    protected R<Void> toAjax(int rows) {
        return rows > 0 ? R.ok() : R.fail();
    }

    /**
     * 响应返回结果。
     *
     * @param result 结果
     * @return 操作结果
     */
    protected R<Void> toAjax(boolean result) {
        return result ? R.ok() : R.fail();
    }

    /**
     * 页面跳转。
     *
     * @param url 目标跳转地址
     * @return Spring MVC 重定向路径表达式
     */
    public String redirect(String url) {
        return StringUtils.format("redirect:{}", url);
    }

}
