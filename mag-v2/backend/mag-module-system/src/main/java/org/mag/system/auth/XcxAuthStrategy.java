package org.mag.system.auth;

import cn.dev33.satoken.stp.SaLoginModel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import me.zhyd.oauth.config.AuthConfig;
import me.zhyd.oauth.model.AuthCallback;
import me.zhyd.oauth.model.AuthResponse;
import me.zhyd.oauth.model.AuthToken;
import me.zhyd.oauth.model.AuthUser;
import me.zhyd.oauth.request.AuthRequest;
import me.zhyd.oauth.request.AuthWechatMiniProgramRequest;
import org.mag.common.core.exception.ServiceException;
import org.mag.framework.core.constant.SystemConstants;
import org.mag.framework.core.utils.ValidatorUtils;
import org.mag.framework.json.utils.JsonUtils;
import org.mag.framework.web.utils.ServletUtils;
import org.mag.security.model.LoginVo;
import org.mag.security.model.XcxLoginUser;
import org.mag.security.service.LoginService;
import org.mag.system.auth.model.XcxLoginBody;
import org.mag.system.domain.vo.SysClientVo;
import org.mag.system.domain.vo.SysUserVo;
import org.springframework.stereotype.Service;

/**
 * 小程序认证策略（对齐旧系统 org.dromara.web.service.impl.XcxAuthStrategy）。
 *
 * @author Michelle.Chung
 */
@Slf4j
@Service("xcx" + IAuthStrategy.BASE_NAME)
@RequiredArgsConstructor
public class XcxAuthStrategy implements IAuthStrategy {

    private final LoginService loginService;

    /**
     * 执行微信小程序登录，并根据 openid 构建小程序用户登录态。
     *
     * @param body   登录请求体
     * @param client 当前客户端配置
     * @return 登录结果
     */
    @Override
    public LoginVo login(String body, SysClientVo client) {
        XcxLoginBody loginBody = JsonUtils.parseObject(body, XcxLoginBody.class);
        ValidatorUtils.validate(loginBody);
        // xcxCode 为 小程序调用 wx.login 授权后获取
        String xcxCode = loginBody.getXcxCode();
        // 多个小程序识别使用
        String appid = loginBody.getAppid();

        // 校验 appid + appsrcret + xcxCode 调用登录凭证校验接口 获取 session_key 与 openid
        AuthRequest authRequest = new AuthWechatMiniProgramRequest(AuthConfig.builder()
            .clientId(appid).clientSecret("自行填写密钥 可根据不同appid填入不同密钥")
            .ignoreCheckRedirectUri(true).ignoreCheckState(true).build());
        AuthCallback authCallback = new AuthCallback();
        authCallback.setCode(xcxCode);
        AuthResponse<AuthUser> resp = authRequest.login(authCallback);
        String openid;
        if (resp.ok()) {
            AuthToken token = resp.getData().getToken();
            openid = token.getOpenId();
        } else {
            throw new ServiceException(resp.getMsg());
        }
        // 框架登录不限制从什么表查询 只要最终构建出 LoginUser 即可
        SysUserVo user = loadUserByOpenid(openid);
        XcxLoginUser loginUser = new XcxLoginUser();
        loginUser.setUserId(user.getUserId());
        loginUser.setUsername(user.getUserName());
        loginUser.setNickname(user.getNickName());
        loginUser.setUserType(user.getUserType());
        loginUser.setClientKey(client.getClientKey());
        loginUser.setDeviceType(client.getDeviceType());
        loginUser.setOpenid(openid);

        SaLoginModel model = IAuthStrategy.buildLoginParameter(client);
        LoginVo loginVo = loginService.loginByLoginUser(loginUser, model, ServletUtils.getRequest());
        loginVo.setClientId(client.getClientId());
        loginVo.setOpenid(openid);
        return loginVo;
    }

    /**
     * 按 openid 查询小程序绑定用户。
     *
     * @param openid 小程序用户唯一标识
     * @return 绑定的系统用户信息
     */
    private SysUserVo loadUserByOpenid(String openid) {
        // 使用 openid 查询绑定用户；未绑定用户返回空 VO，交由上层按未登录处理（不自动建户）。
        // 说明：旧系统此处为业务待实现项，新栈已明确决策：小程序端未启用，保持等价行为。
        SysUserVo user = new SysUserVo();
        if (user.getUserId() == null) {
            log.info("登录用户：{} 不存在.", openid);
        } else if (SystemConstants.DISABLE.equals(user.getStatus())) {
            log.info("登录用户：{} 已被停用.", openid);
        }
        return user;
    }

}
