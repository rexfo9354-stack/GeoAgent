package org.mag.system.auth;

import cn.dev33.satoken.stp.SaLoginModel;
import org.mag.common.core.StringUtils;
import org.mag.common.core.exception.ServiceException;
import org.mag.framework.core.utils.SpringUtils;
import org.mag.security.model.LoginVo;
import org.mag.security.utils.LoginHelper;
import org.mag.system.domain.vo.SysClientVo;

/**
 * 认证策略接口（对齐旧系统 org.dromara.web.service.IAuthStrategy）。
 *
 * <p>各实现以 {@code grantType + BASE_NAME} 命名注册为 Spring Bean，
 * 由 {@link #login(String, SysClientVo, String)} 按 grantType 反射分发。</p>
 *
 * @author Michelle.Chung
 */
public interface IAuthStrategy {

    /**
     * bean 名称后缀。
     */
    String BASE_NAME = "AuthStrategy";

    /**
     * 执行认证并生成登录结果。
     *
     * @param body   登录请求体（原始 JSON）
     * @param client 当前客户端配置
     * @return 登录结果
     */
    LoginVo login(String body, SysClientVo client);

    /**
     * 按授权类型分发到对应认证策略。
     *
     * @param body      登录请求体
     * @param client    客户端配置
     * @param grantType 授权类型
     * @return 登录结果
     */
    static LoginVo login(String body, SysClientVo client, String grantType) {
        String beanName = grantType + BASE_NAME;
        if (!SpringUtils.containsBean(beanName)) {
            throw new ServiceException("认证权限类型错误");
        }
        return ((IAuthStrategy) SpringUtils.getBean(beanName)).login(body, client);
    }

    /**
     * 根据客户端配置构建 Sa-Token 登录模型。
     *
     * @param client 客户端配置
     * @return 登录模型
     */
    static SaLoginModel buildLoginParameter(SysClientVo client) {
        SaLoginModel model = new SaLoginModel();
        if (client != null) {
            if (StringUtils.isNotBlank(client.getDeviceType())) {
                model.setDevice(client.getDeviceType());
            }
            if (client.getTimeout() != null) {
                model.setTimeout(client.getTimeout());
            }
            if (client.getActiveTimeout() != null) {
                model.setActiveTimeout(client.getActiveTimeout());
            }
            if (StringUtils.isNotBlank(client.getClientId())) {
                model.setExtra(LoginHelper.CLIENT_KEY, client.getClientId());
            }
        }
        return model;
    }
}
