package org.mag.system.auth;

import cn.dev33.satoken.stp.SaLoginModel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import me.zhyd.oauth.model.AuthResponse;
import me.zhyd.oauth.model.AuthUser;
import org.mag.common.core.exception.ServiceException;
import org.mag.common.core.exception.UserException;
import org.mag.framework.core.constant.SystemConstants;
import org.mag.framework.core.utils.ValidatorUtils;
import org.mag.framework.json.utils.JsonUtils;
import org.mag.framework.social.config.properties.SocialProperties;
import org.mag.framework.social.utils.SocialUtils;
import org.mag.framework.web.utils.ServletUtils;
import org.mag.security.model.LoginUser;
import org.mag.security.model.LoginVo;
import org.mag.security.service.LoginService;
import org.mag.system.auth.model.SocialLoginBody;
import org.mag.system.domain.vo.SysClientVo;
import org.mag.system.domain.vo.SysSocialVo;
import org.mag.system.domain.vo.SysUserVo;
import org.mag.system.mapper.SysUserMapper;
import org.mag.system.service.ISysSocialService;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 第三方授权策略（对齐旧系统 org.dromara.web.service.impl.SocialAuthStrategy）。
 *
 * @author thiszhc
 */
@Slf4j
@Service("social" + IAuthStrategy.BASE_NAME)
@RequiredArgsConstructor
public class SocialAuthStrategy implements IAuthStrategy {

    private final SocialProperties socialProperties;
    private final ISysSocialService sysSocialService;
    private final SysUserMapper userMapper;
    private final LoginService loginService;

    /**
     * 执行第三方授权登录，并校验授权账号与系统账号的绑定关系。
     *
     * @param body   登录信息
     * @param client 客户端信息
     * @return 登录结果
     */
    @Override
    public LoginVo login(String body, SysClientVo client) {
        SocialLoginBody loginBody = JsonUtils.parseObject(body, SocialLoginBody.class);
        ValidatorUtils.validate(loginBody);
        AuthResponse<AuthUser> response = SocialUtils.loginAuth(
            loginBody.getSource(), loginBody.getSocialCode(),
            loginBody.getSocialState(), socialProperties);
        if (!response.ok()) {
            throw new ServiceException(response.getMsg());
        }
        AuthUser authUserData = response.getData();

        java.util.List<org.mag.system.domain.vo.SysSocialVo> list =
            sysSocialService.selectByAuthId(authUserData.getSource() + authUserData.getUuid());
        if (list == null || list.isEmpty()) {
            throw new ServiceException("你还没有绑定第三方账号，绑定后才可以登录！");
        }
        org.mag.system.domain.vo.SysUserVo user = loadUser(list.get(0).getUserId());
        org.mag.security.model.LoginUser loginUser = loginService.buildLoginUserById(user.getUserId());
        loginUser.setClientKey(client.getClientKey());
        loginUser.setDeviceType(client.getDeviceType());
        SaLoginModel model = IAuthStrategy.buildLoginParameter(client);
        org.mag.security.model.LoginVo loginVo = loginService.loginByLoginUser(loginUser, model, org.mag.framework.web.utils.ServletUtils.getRequest());
        loginVo.setClientId(client.getClientId());
        return loginVo;
    }

    /**
     * 根据用户ID加载用户，并校验账号状态是否允许登录。
     *
     * @param userId 用户ID
     * @return 用户信息
     */
    private org.mag.system.domain.vo.SysUserVo loadUser(Long userId) {
        org.mag.system.domain.vo.SysUserVo user = userMapper.selectVoById(userId);
        if (user == null) {
            log.info("登录用户：{} 不存在.", "");
            throw new UserException("登录用户不存在");
        } else if (SystemConstants.DISABLE.equals(user.getStatus())) {
            log.info("登录用户：{} 已被停用.", "");
            throw new UserException("用户已被停用");
        }
        return user;
    }

}
