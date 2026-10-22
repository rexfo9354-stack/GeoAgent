package org.mag.system.auth;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.mag.common.core.StringUtils;
import org.mag.common.core.exception.ServiceException;
import org.mag.framework.core.constant.SystemConstants;
import org.mag.framework.json.utils.JsonUtils;
import org.mag.security.model.LoginBody;
import org.mag.security.model.LoginVo;
import org.mag.security.service.LoginHandler;
import org.mag.system.domain.vo.SysClientVo;
import org.mag.system.service.ISysClientService;
import org.springframework.stereotype.Component;

/**
 * 登录分发处理器：解析 grantType，校验客户端后分发到 {@link IAuthStrategy}。
 *
 * <p>当请求未携带 grantType（或客户端不存在）时返回 {@code null}，
 * 交回 {@code AuthController} 的默认密码登录路径（保持既有契约）。</p>
 *
 * @author mag-v2
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AuthLoginHandler implements LoginHandler {

    private final ISysClientService clientService;

    /**
     * 处理携带 grantType 的登录请求。
     *
     * @param body    请求体
     * @param request HTTP 请求
     * @return 登录结果；返回 null 表示不处理
     */
    @Override
    public LoginVo handle(String body, HttpServletRequest request) {
        LoginBody loginBody = JsonUtils.parseObject(body, LoginBody.class);
        if (loginBody == null || StringUtils.isBlank(loginBody.getGrantType())) {
            return null;
        }
        String clientId = loginBody.getClientId();
        String grantType = loginBody.getGrantType();
        SysClientVo client = StringUtils.isNotBlank(clientId) ? clientService.queryByClientId(clientId) : null;
        if (client == null) {
            // 无客户端信息：回退默认登录路径（兼容仅发送账号密码的调用方）
            return null;
        }
        if (!StringUtils.contains(client.getGrantType(), grantType)) {
            log.info("客户端id: {} 认证类型：{} 异常!.", clientId, grantType);
            throw new ServiceException("认证权限类型错误");
        }
        if (!SystemConstants.NORMAL.equals(client.getStatus())) {
            throw new ServiceException("认证权限类型已禁用");
        }
        return IAuthStrategy.login(body, client, grantType);
    }
}
