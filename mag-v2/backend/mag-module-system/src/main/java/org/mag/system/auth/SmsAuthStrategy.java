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
import org.mag.system.auth.model.SmsLoginBody;
import org.mag.system.domain.SysUser;
import org.mag.system.domain.vo.SysClientVo;
import org.mag.system.domain.vo.SysUserVo;
import org.mag.system.mapper.SysUserMapper;
import org.springframework.stereotype.Service;

/**
 * 短信认证策略（对齐旧系统 org.dromara.web.service.impl.SmsAuthStrategy）。
 *
 * @author Michelle.Chung
 */
@Slf4j
@Service("sms" + IAuthStrategy.BASE_NAME)
@RequiredArgsConstructor
public class SmsAuthStrategy implements IAuthStrategy {

    private final LoginService loginService;
    private final SysUserMapper userMapper;

    /**
     * 执行短信验证码登录，并按客户端配置生成访问令牌。
     *
     * @param body   登录请求体
     * @param client 当前客户端配置
     * @return 登录结果
     */
    @Override
    public LoginVo login(String body, SysClientVo client) {
        SmsLoginBody loginBody = JsonUtils.parseObject(body, SmsLoginBody.class);
        ValidatorUtils.validate(loginBody);
        String phoneNumber = loginBody.getPhoneNumber();
        String smsCode = loginBody.getSmsCode();
        SysUserVo user = loadUserByPhoneNumber(phoneNumber);
        loginService.checkLogin(LoginType.SMS, user.getUserName(), () -> !validateSmsCode(phoneNumber, smsCode));
        LoginUser loginUser = loginService.buildLoginUserById(user.getUserId());
        loginUser.setClientKey(client.getClientKey());
        loginUser.setDeviceType(client.getDeviceType());
        SaLoginModel model = IAuthStrategy.buildLoginParameter(client);
        LoginVo vo = loginService.loginByLoginUser(loginUser, model, ServletUtils.getRequest());
        vo.setClientId(client.getClientId());
        return vo;
    }

    /**
     * 校验短信验证码是否存在且匹配。
     *
     * @param phoneNumber 手机号
     * @param smsCode     用户输入的短信验证码
     * @return 校验是否通过
     */
    private boolean validateSmsCode(String phoneNumber, String smsCode) {
        String code = RedisUtils.getCacheObject(GlobalConstants.CAPTCHA_CODE_KEY + phoneNumber);
        if (StringUtils.isBlank(code)) {
            loginService.recordLoginInfo(phoneNumber, GlobalConstants.LOGIN_FAIL, "验证码已失效");
            throw new UserException("验证码已失效");
        }
        return code.equals(smsCode);
    }

    /**
     * 按手机号加载可登录用户，并校验是否存在或被停用。
     *
     * @param phoneNumber 手机号
     * @return 用户信息
     */
    private SysUserVo loadUserByPhoneNumber(String phoneNumber) {
        SysUserVo user = userMapper.lambda()
            .eq(SysUser::getPhoneNumber, phoneNumber)
            .voOne();
        if (user == null) {
            log.info("登录用户：{} 不存在.", phoneNumber);
            throw new UserException("登录用户不存在");
        } else if (SystemConstants.DISABLE.equals(user.getStatus())) {
            log.info("登录用户：{} 已被停用.", phoneNumber);
            throw new UserException("用户已被停用");
        }
        return user;
    }

}
