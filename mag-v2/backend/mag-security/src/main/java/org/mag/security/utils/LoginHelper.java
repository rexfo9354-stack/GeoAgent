package org.mag.security.utils;

import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.session.SaSession;
import cn.dev33.satoken.stp.SaLoginModel;
import cn.dev33.satoken.stp.StpUtil;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.mag.common.constant.GlobalConstants;
import org.mag.framework.core.constant.SystemConstants;
import org.mag.security.model.LoginUser;

/**
 * 登录鉴权助手（对应旧系统 org.dromara.common.satoken.utils.LoginHelper；
 * 会话数据来源：登录时写入 SaSession 的 mag LoginUser）。
 *
 * @author mag-v2
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class LoginHelper {

    public static LoginUser getLoginUser() {
        SaSession session = getSession();
        return session == null ? null : (LoginUser) session.get(GlobalConstants.USER_KEY);
    }

    public static Long getUserId() {
        LoginUser loginUser = getLoginUser();
        return loginUser == null ? null : loginUser.getUserId();
    }

    public static String getUserIdStr() {
        Long userId = getUserId();
        return userId == null ? null : String.valueOf(userId);
    }

    public static String getUsername() {
        LoginUser loginUser = getLoginUser();
        return loginUser == null ? null : loginUser.getUsername();
    }

    public static Long getDeptId() {
        LoginUser loginUser = getLoginUser();
        return loginUser == null ? null : loginUser.getDeptId();
    }

    public static Long getTenantId() {
        LoginUser loginUser = getLoginUser();
        return loginUser == null ? null : loginUser.getTenantId();
    }

    public static boolean isLogin() {
        try {
            return StpUtil.isLogin();
        } catch (Exception e) {
            return false;
        }
    }

    public static void login(Object loginId) {
        StpUtil.login(loginId);
    }

    public static void login(Object loginId, String device) {
        StpUtil.login(loginId, device);
    }

    /**
     * 携带设备/客户端参数登录，并将登录态写入 SaSession（对齐旧系统 LoginHelper.login(LoginUser, SaLoginModel)）。
     *
     * @param loginUser 登录用户
     * @param model     登录参数
     */
    public static void login(LoginUser loginUser, cn.dev33.satoken.stp.SaLoginModel model) {
        if (loginUser == null) {
            return;
        }
        if (model == null) {
            StpUtil.login(loginUser.getUserId());
        } else {
            StpUtil.login(loginUser.getUserId(), model);
        }
        StpUtil.getSession().set(GlobalConstants.USER_KEY, loginUser);
    }

    /** 客户端标识请求头（对齐旧系统 LoginHelper.CLIENT_KEY） */
    public static final String CLIENT_KEY = "clientid";

    /** 客户端可访问路径扩展键（对齐旧系统 LoginHelper.CLIENT_ACCESS_PATH_KEY） */
    public static final String CLIENT_ACCESS_PATH_KEY = "accessPath";

    /** 客户端 IP 白名单扩展键（对齐旧系统 LoginHelper.CLIENT_IP_WHITELIST_KEY） */
    public static final String CLIENT_IP_WHITELIST_KEY = "ipWhitelist";

    public static void logout() {
        try {
            StpUtil.logout();
        } catch (NotLoginException ignore) {
            // 已登出则忽略
        }
    }

    public static boolean isSuperAdmin() {
        return isSuperAdmin(getUserId());
    }

    /**
     * 判断指定用户是否为超级管理员（对齐旧系统 LoginHelper.isSuperAdmin(Long)）。
     *
     * @param userId 用户ID
     * @return 是否超级管理员
     */
    public static boolean isSuperAdmin(Long userId) {
        return userId != null && SystemConstants.SUPER_ADMIN_USER_ID.equals(userId);
    }

    /**
     * 根据 token 获取登录用户（对齐旧系统 LoginHelper.getLoginUser(String)）。
     *
     * @param token 登录令牌
     * @return 登录用户，token 无效时返回 null
     */
    public static LoginUser getLoginUser(String token) {
        Object loginId = StpUtil.getLoginIdByToken(token);
        if (loginId == null) {
            return null;
        }
        SaSession session = StpUtil.getSessionByLoginId(loginId);
        return session == null ? null : (LoginUser) session.get(GlobalConstants.USER_KEY);
    }

    private static SaSession getSession() {
        try {
            return StpUtil.getSession();
        } catch (NotLoginException e) {
            return null;
        }
    }
}