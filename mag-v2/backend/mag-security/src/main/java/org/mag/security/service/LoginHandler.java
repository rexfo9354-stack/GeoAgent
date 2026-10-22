package org.mag.security.service;

import jakarta.servlet.http.HttpServletRequest;
import org.mag.security.model.LoginVo;

/**
 * 登录处理器扩展点：由业务模块（mag-module-system）实现，按 grantType 分发到具体认证策略。
 *
 * <p>约定：返回 {@code null} 表示当前请求不由该处理器处理，交回默认密码登录路径。</p>
 *
 * @author mag-v2
 */
public interface LoginHandler {

    /**
     * 处理登录请求。
     *
     * @param body    请求体（原始 JSON 字符串）
     * @param request HTTP 请求
     * @return 登录结果；返回 null 表示不处理
     */
    LoginVo handle(String body, HttpServletRequest request);
}
