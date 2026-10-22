package org.mag.system.controller;

import cn.dev33.satoken.annotation.SaIgnore;
import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.crypto.digest.BCrypt;
import lombok.RequiredArgsConstructor;
import me.zhyd.oauth.model.AuthResponse;
import me.zhyd.oauth.model.AuthUser;
import me.zhyd.oauth.request.AuthRequest;
import me.zhyd.oauth.utils.AuthStateUtils;
import org.mag.common.core.R;
import org.mag.common.core.StringUtils;
import org.mag.framework.social.config.properties.SocialLoginConfigProperties;
import org.mag.framework.social.config.properties.SocialProperties;
import org.mag.framework.social.utils.SocialUtils;
import org.mag.security.service.CaptchaService;
import org.mag.system.auth.model.SocialLoginBody;
import org.mag.system.domain.bo.SysUserBo;
import org.mag.system.service.ISysConfigService;
import org.mag.system.service.ISysSocialService;
import org.mag.system.service.ISysUserService;
import org.mag.system.service.impl.SocialRegisterService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 认证扩展面（移植旧栈 ruoyi-admin AuthController 的 register/binding/social/unlock）。
 *
 * <p>register 校验图形验证码、用户名唯一性并以 BCrypt 落库；binding 依据 justauth 配置生成
 * 第三方跳转地址；social/callback 完成第三方授权并绑定账号；unlock 取消授权。</p>
 *
 * @author mag-v2
 */
@SaIgnore
@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthExtensionController {

    private final ISysConfigService configService;
    private final ISysUserService userService;
    private final ISysSocialService socialUserService;
    private final CaptchaService captchaService;
    private final SocialProperties socialProperties;
    private final SocialRegisterService socialRegisterService;

    /**
     * 用户注册。与旧栈一致：注册开关校验 + 图形验证码校验 + 用户名唯一 + 密码复核 + BCrypt。
     */
    @PostMapping("/register")
    public R<Void> register(@RequestBody(required = false) Map<String, Object> body) {
        if (!configService.selectRegisterEnabled()) {
            return R.fail("当前系统没有开启注册功能！");
        }
        if (body == null) {
            return R.fail("注册信息不能为空");
        }
        String username = str(body.get("username"));
        String password = str(body.get("password"));
        String confirmPassword = str(body.get("confirmPassword"));
        String code = str(body.get("code"));
        String uuid = str(body.get("uuid"));
        // 图形验证码校验（旧栈 registerService 同等语义）
        captchaService.validate(code, uuid);
        if (StringUtils.isBlank(username) || StringUtils.isBlank(password)) {
            return R.fail("用户名或密码不能为空");
        }
        if (StringUtils.isNotBlank(confirmPassword) && !confirmPassword.equals(password)) {
            return R.fail("两次输入的密码不一致");
        }
        SysUserBo bo = new SysUserBo();
        bo.setUserName(username);
        bo.setNickName(username);
        bo.setStatus("0");
        bo.setPassword(BCrypt.hashpw(password));
        if (!userService.checkUserNameUnique(bo)) {
            return R.fail("新增用户'" + username + "'失败，登录账号已存在");
        }
        if (!userService.registerUser(bo)) {
            return R.fail("注册失败");
        }
        return R.ok();
    }

    /**
     * 获取第三方绑定跳转地址。
     *
     * @param source 登录来源
     * @return 跳转地址
     */
    @GetMapping("/binding/{source}")
    public R<String> authBinding(@PathVariable("source") String source) {
        if (socialProperties.getType() == null) {
            return R.fail(source + "平台账号暂不支持");
        }
        SocialLoginConfigProperties obj = socialProperties.getType().get(source);
        if (ObjectUtil.isNull(obj)) {
            return R.fail(source + "平台账号暂不支持");
        }
        AuthRequest authRequest = SocialUtils.getAuthRequest(source, socialProperties);
        String authorizeUrl = authRequest.authorize(AuthStateUtils.createState());
        return R.data(authorizeUrl);
    }

    /**
     * 处理前端回调后的社交账号绑定。
     *
     * @param loginBody 请求体
     * @return 操作结果
     */
    @PostMapping("/social/callback")
    public R<Void> socialCallback(@RequestBody(required = false) SocialLoginBody loginBody) {
        // 校验token
        StpUtil.checkLogin();
        if (loginBody == null) {
            return R.fail("第三方账号登录暂不支持");
        }
        // 获取第三方登录信息
        AuthResponse<AuthUser> response = SocialUtils.loginAuth(
            loginBody.getSource(), loginBody.getSocialCode(),
            loginBody.getSocialState(), socialProperties);
        AuthUser authUserData = response.getData();
        // 判断授权响应是否成功
        if (!response.ok()) {
            return R.fail(response.getMsg());
        }
        socialRegisterService.socialRegister(authUserData);
        return R.ok();
    }

    /**
     * 取消当前用户的社交账号授权。
     */
    @DeleteMapping("/unlock/{socialId}")
    public R<Void> unlockSocial(@PathVariable("socialId") Long socialId) {
        StpUtil.checkLogin();
        Boolean rows = socialUserService.deleteWithValidById(socialId);
        return Boolean.TRUE.equals(rows) ? R.ok() : R.fail("取消授权失败");
    }

    private static String str(Object v) {
        return v == null ? null : String.valueOf(v);
    }
}
