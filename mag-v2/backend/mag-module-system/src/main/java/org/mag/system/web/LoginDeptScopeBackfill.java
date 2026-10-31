package org.mag.system.web;

import cn.dev33.satoken.stp.StpUtil;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.mag.common.constant.GlobalConstants;
import org.mag.domain.vo.RoleDTO;
import org.mag.security.datascope.LoginDeptScope;
import org.mag.security.model.LoginUser;
import org.mag.security.utils.LoginHelper;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 已登录但会话里还没有部门 id 的旧令牌，在下一次打到 mag-server 时补上。
 * 领域进程扫不到 org.mag.system，不会执行这段。
 */
@Component
@RequiredArgsConstructor
public class LoginDeptScopeBackfill implements HandlerInterceptor, WebMvcConfigurer {

    private final LoginDeptScope deptScope;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this);
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!LoginHelper.isLogin()) {
            return true;
        }
        LoginUser loginUser = LoginHelper.getLoginUser();
        if (loginUser == null || loginUser.deptScopeReady()) {
            return true;
        }
        loginUser.setDeptAndChildRaw(deptScope.deptAndChild(loginUser.getDeptId()));
        StringBuilder packed = new StringBuilder();
        if (loginUser.getRoles() != null) {
            for (RoleDTO role : loginUser.getRoles()) {
                if (role.getRoleId() == null) {
                    continue;
                }
                if (!packed.isEmpty()) {
                    packed.append('|');
                }
                packed.append(role.getRoleId()).append('=').append(deptScope.roleCustom(role.getRoleId()));
            }
        }
        loginUser.setRoleDeptRaw(packed.toString());
        StpUtil.getSession().set(GlobalConstants.USER_KEY, loginUser);
        return true;
    }
}
