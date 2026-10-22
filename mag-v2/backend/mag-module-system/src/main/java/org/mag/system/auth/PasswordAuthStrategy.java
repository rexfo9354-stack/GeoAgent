package org.mag.system.auth;

import cn.dev33.satoken.stp.SaLoginModel;
import cn.hutool.crypto.digest.BCrypt;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.mag.domain.entity.SysUser;
import org.mag.framework.core.utils.ValidatorUtils;
import org.mag.framework.json.utils.JsonUtils;
import org.mag.framework.web.utils.ServletUtils;
import org.mag.security.enums.LoginType;
import org.mag.security.model.LoginUser;
import org.mag.security.model.LoginVo;
import org.mag.security.model.PasswordLoginBody;
import org.mag.security.service.LoginService;
import org.mag.system.domain.vo.SysClientVo;
import org.springframework.stereotype.Service;

/**
 * 密码认证策略（对齐旧系统 org.dromara.web.service.impl.PasswordAuthStrategy）。
 *
 * @author Michelle.Chung
 */
@Slf4j
@Service("password" + IAuthStrategy.BASE_NAME)
@RequiredArgsConstructor
public class PasswordAuthStrategy implements IAuthStrategy {

    private final LoginService loginService;

    /**
     * 执行账号密码登录，并按客户端配置生成访问令牌。
     *
     * @param body   登录请求体
     * @param client 当前客户端配置
     * @return 登录结果
     */
    @Override
    public LoginVo login(String body, SysClientVo client) {
        org.mag.security.model.PasswordLoginBody loginBody = org.mag.framework.json.utils.JsonUtils.parseObject(body, PasswordLoginBody.class);
        org.mag.framework.core.utils.ValidatorUtils.validate(loginBody);
        String username = loginBody.getUsername();
        String password = loginBody.getPassword();
        loginService.validateCaptcha(username, loginBody.getCode(), loginBody.getUuid());
        SysUser user = loginService.loadUserByUsername(username, loginBody.getTenantId());
        loginService.checkLogin(LoginType.PASSWORD, username, () -> !BCrypt.checkpw(password, user.getPassword()));

        org.mag.security.model.LoginUser loginUser =
            loginService.buildLoginUser(user, loginService.resolveSessionTenantId(user, loginBody.getTenantId()));
        if (client != null) {
            loginUser.setClientKey(client.getClientKey());
            loginUser.setDeviceType(client.getDeviceType());
        }
        SaLoginModel model = IAuthStrategy.buildLoginParameter(client);
        org.mag.security.model.LoginVo vo =
            loginService.loginByLoginUser(loginUser, model, org.mag.framework.web.utils.ServletUtils.getRequest());
        vo.setClientId(client == null ? "magv2" : client.getClientId());
        return vo;
    }
}
