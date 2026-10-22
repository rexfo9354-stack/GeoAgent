package org.mag.security.controller;

import cn.dev33.satoken.annotation.SaIgnore;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.mag.common.core.R;
import org.mag.framework.json.utils.JsonUtils;
import org.mag.security.model.LoginVo;
import org.mag.security.model.PasswordLoginBody;
import org.mag.security.service.LoginHandler;
import org.mag.security.service.LoginService;
import org.mag.infra.tenant.TenantDirectory;
import org.mag.infra.tenant.TenantLoginOption;
import org.mag.security.model.SwitchTenantBody;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * 认证接口：登录/登出/当前用户。
 *
 * <p>登录支持按 grantType 分发到业务模块注册的 {@link LoginHandler}（email/sms/social/xcx 等），
 * 未提供 grantType 时回退到默认密码登录路径（保持既有契约）。</p>
 *
 * @author mag-v2
 */
@SaIgnore
@RestController
@RequestMapping("/auth")
public class AuthController {

    private final LoginService loginService;

    private final ObjectProvider<LoginHandler> loginHandlers;

    private final ObjectProvider<TenantDirectory> tenantDirectory;

    public AuthController(LoginService loginService, ObjectProvider<LoginHandler> loginHandlers,
                          ObjectProvider<TenantDirectory> tenantDirectory) {
        this.loginService = loginService;
        this.loginHandlers = loginHandlers;
        this.tenantDirectory = tenantDirectory;
    }

    @PostMapping("/login")
    public R<LoginVo> login(@RequestBody String body, HttpServletRequest request) {
        for (LoginHandler handler : loginHandlers) {
            LoginVo vo = handler.handle(body, request);
            if (vo != null) {
                return R.ok(vo);
            }
        }
        PasswordLoginBody passwordBody = org.mag.framework.json.utils.JsonUtils.parseObject(body, PasswordLoginBody.class);
        if (passwordBody == null || !org.springframework.util.StringUtils.hasText(passwordBody.getUsername())
            || !org.springframework.util.StringUtils.hasText(passwordBody.getPassword())) {
            return R.fail("用户名或密码不能为空");
        }
        return R.ok(loginService.login(
            passwordBody.getUsername(), passwordBody.getPassword(), passwordBody.getCode(), passwordBody.getUuid(),
            passwordBody.getTenantId(), request));
    }

    /** 登录页：可用租户列表 */
    @GetMapping("/tenants")
    public R<List<TenantLoginOption>> tenants() {
        TenantDirectory dir = tenantDirectory.getIfAvailable();
        return R.ok(dir == null ? Collections.emptyList() : dir.listActiveForLogin());
    }

    /** 切换当前会话租户（超级管理员跨租户运维） */
    @PostMapping("/switch-tenant")
    public R<Void> switchTenant(@RequestBody SwitchTenantBody body) {
        if (body == null || body.getTenantId() == null) {
            return R.fail("租户 ID 不能为空");
        }
        loginService.switchTenant(body.getTenantId());
        return R.ok();
    }

    @PostMapping("/logout")
    public R<Void> logout() {
        loginService.logout();
        return R.ok("退出成功");
    }

    @GetMapping("/me")
    public R<Map<String, Object>> me() {
        return R.ok(loginService.me());
    }
}
