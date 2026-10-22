package org.mag.system.auth;

import cn.dev33.satoken.stp.SaLoginModel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.mag.common.constant.GlobalConstants;
import org.mag.common.core.StringUtils;
import org.mag.common.core.exception.UserException;
import org.mag.framework.core.constant.SystemConstants;
import org.mag.framework.core.utils.ValidatorUtils;
import org.mag.framework.json.utils.JsonUtils;
import org.mag.framework.redis.utils.RedisUtils;
import org.mag.framework.web.utils.ServletUtils;
import org.mag.security.enums.LoginType;
import org.mag.security.model.LoginUser;
import org.mag.security.model.LoginVo;
import org.mag.security.service.LoginService;
import org.mag.system.auth.model.EmailLoginBody;
import org.mag.system.domain.SysUser;
import org.mag.system.domain.vo.SysClientVo;
import org.mag.system.domain.vo.SysUserVo;
import org.mag.system.mapper.SysUserMapper;
import org.springframework.stereotype.Service;

/**
 * 邮件认证策略（对齐旧系统 org.dromara.web.service.impl.EmailAuthStrategy）。
 *
 * @author Michelle.Chung
 */
@Slf4j
@Service("email" + IAuthStrategy.BASE_NAME)
@RequiredArgsConstructor
public class EmailAuthStrategy implements IAuthStrategy {

    private final LoginService loginService;
    private final SysUserMapper userMapper;

    /**
     * 执行邮箱验证码登录，并按客户端配置生成访问令牌。
     *
     * @param body   登录请求体
     * @param client 当前客户端配置
     * @return 登录结果
     */
    @Override
    public LoginVo login(String body, SysClientVo client) {
        EmailLoginBody loginBody = JsonUtils.parseObject(body, EmailLoginBody.class);
        ValidatorUtils.validate(loginBody);
        String email = loginBody.getEmail();
        String emailCode = loginBody.getEmailCode();
        SysUserVo user = loadUserByEmail(email);
        loginService.checkLogin(LoginType.EMAIL, user.getUserName(), () -> !validateEmailCode(email, emailCode));
        LoginUser loginUser = loginService.buildLoginUserById(user.getUserId());
        loginUser.setClientKey(client.getClientKey());
        loginUser.setDeviceType(client.getDeviceType());
        SaLoginModel model = IAuthStrategy.buildLoginParameter(client);
        LoginVo vo = loginService.loginByLoginUser(loginUser, model, ServletUtils.getRequest());
        vo.setClientId(client.getClientId());
        return vo;
    }

    /**
     * 校验邮箱验证码是否存在且匹配。
     *
     * @param email     邮箱
     * @param emailCode 用户输入的邮箱验证码
     * @return 校验是否通过
     */
    private boolean validateEmailCode(String email, String emailCode) {
        String code = RedisUtils.getCacheObject(GlobalConstants.CAPTCHA_CODE_KEY + email);
        if (StringUtils.isBlank(code)) {
            loginService.recordLoginInfo(email, GlobalConstants.LOGIN_FAIL, "验证码已失效");
            throw new UserException("验证码已失效");
        }
        return code.equals(emailCode);
    }

    /**
     * 按邮箱加载可登录用户，并校验是否存在或被停用。
     *
     * @param email 用户邮箱
     * @return 用户信息
     */
    private SysUserVo loadUserByEmail(String email) {
        SysUserVo user = userMapper.lambda().eq(SysUser::getEmail, email).voOne();
        if (user == null) {
            log.info("登录用户：{} 不存在.", email);
            throw new UserException("登录用户不存在");
        } else if (SystemConstants.DISABLE.equals(user.getStatus())) {
            log.info("登录用户：{} 已被停用.", email);
            throw new UserException("用户已被停用");
        }
        return user;
    }

}
