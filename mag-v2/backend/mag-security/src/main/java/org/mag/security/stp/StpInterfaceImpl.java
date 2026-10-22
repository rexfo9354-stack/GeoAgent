package org.mag.security.stp;

import cn.dev33.satoken.session.SaSession;
import cn.dev33.satoken.stp.StpInterface;
import cn.dev33.satoken.stp.StpUtil;
import org.mag.common.constant.GlobalConstants;
import org.mag.framework.core.constant.SystemConstants;
import org.mag.security.model.LoginUser;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Sa-Token 权限源：为 @SaCheckPermission/@SaCheckRole 提供当前登录用户的角色与权限点。
 * <p>
 * 数据来源：登录时写入 SaSession(GlobalConstants.USER_KEY) 的 LoginUser（roles/perms）。
 * 缺失此实现时 sa-token 默认权限为空，所有接口对登录用户一律 403。
 *
 * @author mag-v2
 */
@Component
public class StpInterfaceImpl implements StpInterface {

    @Override
    public List<String> getPermissionList(Object loginId, String loginType) {
        LoginUser loginUser = sessionLoginUser(loginId);
        if (loginUser == null) {
            return new ArrayList<>();
        }
        if (SystemConstants.SUPER_ADMIN_USER_ID.equals(loginUser.getUserId())) {
            return List.of("*:*:*");
        }
        List<String> perms = loginUser.getMenuPermission() == null ? null : new ArrayList<>(loginUser.getMenuPermission());
        return perms == null ? new ArrayList<>() : perms;
    }

    @Override
    public List<String> getRoleList(Object loginId, String loginType) {
        LoginUser loginUser = sessionLoginUser(loginId);
        if (loginUser == null) {
            return new ArrayList<>();
        }
        if (SystemConstants.SUPER_ADMIN_USER_ID.equals(loginUser.getUserId())) {
            return List.of(SystemConstants.SUPER_ADMIN_ROLE_KEY);
        }
        List<String> roles = loginUser.getRolePermission() == null ? null : new ArrayList<>(loginUser.getRolePermission());
        return roles == null ? new ArrayList<>() : roles;
    }

    private LoginUser sessionLoginUser(Object loginId) {
        try {
            SaSession session = StpUtil.getSessionByLoginId(loginId);
            return session == null ? null : (LoginUser) session.get(GlobalConstants.USER_KEY);
        } catch (Exception e) {
            return null;
        }
    }
}