package org.mag.security.service;

import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.stp.SaLoginModel;
import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.crypto.digest.BCrypt;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.mag.common.constant.GlobalConstants;
import org.mag.common.core.exception.UserException;
import org.mag.domain.entity.SysUser;
import org.mag.domain.vo.RoleDTO;
import org.mag.domain.mapper.SysUserMapper;
import org.mag.security.datascope.LoginDeptScope;
import org.mag.security.enums.LoginType;
import org.mag.security.model.LoginUser;
import org.mag.security.model.LoginVo;
import org.mag.framework.core.constant.SystemConstants;
import org.mag.infra.tenant.TenantDirectory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * 登录/登出/当前用户：与旧系统行为等效（BCrypt 校验、错误次数锁定、Sa-Token 令牌）。
 *
 * @author mag-v2
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LoginService {

    private final SysUserMapper userMapper;
    private final StringRedisTemplate redis;
    private final CaptchaService captchaService;
    private final ObjectProvider<TenantDirectory> tenantDirectory;
    private final ObjectProvider<LoginDeptScope> deptScope;

    @Value("${mag.captcha.enabled:false}")
    private boolean captchaEnabled;

    @Value("${user.password.maxRetryCount:5}")
    private int maxRetryCount;

    @Value("${user.password.lockTime:10}")
    private long lockTime;

    public LoginVo login(String username, String password, String code, String uuid, Long tenantId,
                         HttpServletRequest request) {
        if (captchaEnabled) {
            captchaService.validate(code, uuid);
        }
        SysUser user = loadUserByUsername(username, tenantId);
        if (!"0".equals(user.getStatus())) {
            log.info("登录用户 {} 已被停用", username);
            throw new UserException("用户已被停用");
        }
        // 密码错误次数锁定 + BCrypt 校验（与旧系统同算法，现有密文直接可验）
        checkPassword(username, () -> !BCrypt.checkpw(password, user.getPassword()));

        LoginUser loginUser = buildLoginUser(user, resolveSessionTenantId(user, tenantId));
        StpUtil.login(loginUser.getUserId());
        StpUtil.getSession().set(GlobalConstants.USER_KEY, loginUser);

        String ip = resolveIp(request);
        userMapper.updateLoginInfo(user.getUserId(), ip);
        log.info("用户 {} 登录成功, ip={}", username, ip);

        LoginVo vo = new LoginVo();
        vo.setAccessToken(StpUtil.getTokenValue());
        vo.setExpireIn(StpUtil.getTokenTimeout());
        vo.setClientId("magv2");
        return vo;
    }

    public void logout() {
        try {
            StpUtil.logout();
        } catch (NotLoginException ignored) {
            // 已登出则忽略
        }
    }

    /**
     * 校验图形验证码（供密码认证策略复用；与 login 内校验逻辑一致）。
     *
     * @param username 用户名（用于日志）
     * @param code     验证码
     * @param uuid     验证码缓存标识
     */
    public void validateCaptcha(String username, String code, String uuid) {
        if (captchaEnabled) {
            captchaService.validate(code, uuid);
        }
    }

    /**
     * 按用户名加载可登录用户，并校验存在性与停用状态（对齐旧系统 SysLoginService.loadUserByUsername）。
     *
     * @param username 用户名
     * @return 用户实体
     */
    public SysUser loadUserByUsername(String username) {
        return loadUserByUsername(username, null);
    }

    /**
     * 按用户名与租户加载用户（登录 / 多租户认证策略）。
     *
     * @param username 用户名
     * @param tenantId 租户 ID，null 时按默认租户 1
     */
    public SysUser loadUserByUsername(String username, Long tenantId) {
        long effectiveTenant = tenantId != null ? tenantId : 1L;
        tenantDirectory.ifAvailable(dir -> dir.assertActive(effectiveTenant));
        SysUser user = userMapper.selectByUserNameAndTenant(username, effectiveTenant);
        if (user == null) {
            log.info("登录用户 {} 在租户 {} 下不存在", username, effectiveTenant);
            throw new UserException("登录用户不存在");
        }
        if (!"0".equals(user.getStatus())) {
            log.info("登录用户 {} 已被停用", username);
            throw new UserException("用户已被停用");
        }
        return user;
    }

    /**
     * 使用已构建的登录态完成 Sa-Token 登录并登记登录信息（供各认证策略复用）。
     *
     * @param loginUser 登录用户
     * @param model     客户端登录模型（可为 null）
     * @param request   HTTP 请求
     * @return 登录结果
     */
    public LoginVo loginByLoginUser(LoginUser loginUser, SaLoginModel model, HttpServletRequest request) {
        if (model == null) {
            StpUtil.login(loginUser.getUserId());
        } else {
            StpUtil.login(loginUser.getUserId(), model);
        }
        StpUtil.getSession().set(GlobalConstants.USER_KEY, loginUser);

        String ip = request == null ? "unknown" : resolveIp(request);
        userMapper.updateLoginInfo(loginUser.getUserId(), ip);
        log.info("用户 {} 登录成功, ip={}", loginUser.getUsername(), ip);

        LoginVo vo = new LoginVo();
        vo.setAccessToken(StpUtil.getTokenValue());
        vo.setExpireIn(StpUtil.getTokenTimeout());
        return vo;
    }

    public Map<String, Object> me() {
        Long userId = StpUtil.getLoginIdAsLong();
        SysUser user = userMapper.selectById(userId);
        Map<String, Object> userInfo = new LinkedHashMap<>();
        userInfo.put("userId", user.getUserId());
        userInfo.put("userName", user.getUserName());
        userInfo.put("nickName", user.getNickName());
        userInfo.put("avatar", user.getAvatar());
        LoginUser sessionUser = org.mag.security.utils.LoginHelper.getLoginUser();
        Long sessionTenant = sessionUser != null ? sessionUser.getTenantId() : user.getTenantId();
        userInfo.put("tenantId", sessionTenant);
        tenantDirectory.ifAvailable(dir -> userInfo.put("tenantName", dir.resolveName(sessionTenant)));
        userInfo.put("deptId", user.getDeptId());
        userInfo.put("userType", user.getUserType());
        userInfo.put("loginIp", user.getLoginIp());
        userInfo.put("loginDate", user.getLoginDate());
        userInfo.put("roles", userMapper.selectRoleKeys(userId));
        userInfo.put("perms", userMapper.selectPerms(userId));
        return userInfo;
    }

    private void checkPassword(String username, Supplier<Boolean> failSupplier) {
        String key = GlobalConstants.PWD_ERR_CNT_KEY + username;
        String cntStr = redis.opsForValue().get(key);
        int cnt = cntStr == null ? 0 : Integer.parseInt(cntStr);
        if (cnt >= maxRetryCount) {
            throw new UserException("密码错误次数过多，账号已锁定，请 " + lockTime + " 分钟后再试");
        }
        if (Boolean.TRUE.equals(failSupplier.get())) {
            cnt++;
            redis.opsForValue().set(key, String.valueOf(cnt), Duration.ofMinutes(lockTime));
            if (cnt >= maxRetryCount) {
                throw new UserException("密码错误次数过多，账号已锁定，请 " + lockTime + " 分钟后再试");
            }
            throw new UserException("密码错误，剩余尝试次数 " + (maxRetryCount - cnt));
        }
        redis.delete(key);
    }

    public LoginUser buildLoginUser(SysUser user) {
        return buildLoginUser(user, user.getTenantId() == null ? 1L : user.getTenantId());
    }

    /**
     * 构建登录态；超级管理员可将会话租户设为登录所选租户（跨租户运维）。
     */
    public LoginUser buildLoginUser(SysUser user, Long sessionTenantId) {
        LoginUser lu = new LoginUser();
        lu.setUserId(user.getUserId());
        lu.setDeptId(user.getDeptId());
        long tid = sessionTenantId != null ? sessionTenantId : (user.getTenantId() == null ? 1L : user.getTenantId());
        if (!SystemConstants.SUPER_ADMIN_USER_ID.equals(user.getUserId())) {
            long bound = user.getTenantId() == null ? 1L : user.getTenantId();
            if (tid != bound) {
                throw new UserException("无权在该租户下登录");
            }
        }
        lu.setTenantId(tid);
        lu.setUsername(user.getUserName());
        lu.setNickname(user.getNickName());
        lu.setUserType(user.getUserType());
        lu.setRoles(userMapper.selectRoleDTOByUserId(user.getUserId()));
        lu.setRolePermission(new HashSet<>(userMapper.selectRoleKeys(user.getUserId())));
        lu.setMenuPermission(new HashSet<>(userMapper.selectPerms(user.getUserId())));
        deptScope.ifAvailable(scope -> attachDeptScope(lu, scope));
        return lu;
    }

    private static void attachDeptScope(LoginUser loginUser, LoginDeptScope scope) {
        loginUser.setDeptAndChildRaw(scope.deptAndChild(loginUser.getDeptId()));
        StringBuilder packed = new StringBuilder();
        if (loginUser.getRoles() != null) {
            for (RoleDTO role : loginUser.getRoles()) {
                if (role.getRoleId() == null) {
                    continue;
                }
                if (!packed.isEmpty()) {
                    packed.append('|');
                }
                packed.append(role.getRoleId()).append('=').append(scope.roleCustom(role.getRoleId()));
            }
        }
        loginUser.setRoleDeptRaw(packed.toString());
    }

    private String resolveIp(HttpServletRequest request) {
        String xff = request.getHeader("X-Forwarded-For");
        if (StringUtils.hasText(xff)) {
            return xff.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    /**
     * 根据用户ID构建登录态（供认证策略复用）。
     *
     * @param userId 用户ID
     * @return 登录用户，用户不存在时返回 null
     */
    public LoginUser buildLoginUserById(Long userId) {
        SysUser user = userMapper.selectById(userId);
        return user == null ? null : buildLoginUser(user);
    }

    /**
     * 登录失败次数校验与锁定（对齐旧系统 SysLoginService.checkLogin，供验证码类登录策略复用）。
     *
     * @param loginType 登录类型
     * @param username  登录标识
     * @param supplier  返回 true 表示本次认证失败
     */
    public void checkLogin(LoginType loginType, String username, Supplier<Boolean> supplier) {
        String key = GlobalConstants.PWD_ERR_CNT_KEY + username;
        String cntStr = redis.opsForValue().get(key);
        int errorNumber = cntStr == null ? 0 : Integer.parseInt(cntStr);
        if (errorNumber >= maxRetryCount) {
            String msg = org.mag.common.core.StringUtils.format(loginType.getRetryLimitExceed(), maxRetryCount, lockTime);
            recordLoginInfo(username, GlobalConstants.LOGIN_FAIL, msg);
            throw new UserException(msg);
        }
        if (Boolean.TRUE.equals(supplier.get())) {
            errorNumber++;
            redis.opsForValue().set(key, String.valueOf(errorNumber), Duration.ofMinutes(lockTime));
            if (errorNumber >= maxRetryCount) {
                String msg = org.mag.common.core.StringUtils.format(loginType.getRetryLimitExceed(), maxRetryCount, lockTime);
                recordLoginInfo(username, GlobalConstants.LOGIN_FAIL, msg);
                throw new UserException(msg);
            }
            String msg = org.mag.common.core.StringUtils.format(loginType.getRetryLimitCount(), errorNumber);
            recordLoginInfo(username, GlobalConstants.LOGIN_FAIL, msg);
            throw new UserException(msg);
        }
        redis.delete(key);
    }

    /**
     * 记录登录信息（对齐旧系统 SysLoginService.recordLoginInfo；新栈仅记录日志）。
     *
     * @param username 用户名
     * @param status   状态
     * @param message  消息内容
     */
    public void recordLoginInfo(String username, String status, String message) {
        log.info("登录日志 username={}, status={}, message={}", username, status, message);
    }

    /**
     * 切换当前会话租户（仅超级管理员可切换到任意活跃租户；普通用户仅能与账号绑定租户一致）。
     */
    public void switchTenant(Long tenantId) {
        if (!org.mag.security.utils.LoginHelper.isLogin()) {
            throw new UserException("未登录");
        }
        tenantDirectory.ifAvailable(dir -> dir.assertActive(tenantId));
        LoginUser loginUser = org.mag.security.utils.LoginHelper.getLoginUser();
        if (loginUser == null) {
            throw new UserException("未登录");
        }
        // 会话租户上下文会污染普通 selectById（切回原租户时会话上下文仍指向切换前租户，
        // 行级过滤把目标用户行滤成"用户不存在"）。语义对齐上游 TenantHelper.ignore：
        // 切换专用查询显式豁免行级过滤（仅超管 switch 入口可达），随后按目标租户重建会话。
        SysUser user = userMapper.selectUserIdIgnoreTenant(loginUser.getUserId());
        if (user == null) {
            throw new UserException("用户不存在");
        }
        LoginUser refreshed = buildLoginUser(user, tenantId);
        refreshed.setClientKey(loginUser.getClientKey());
        refreshed.setDeviceType(loginUser.getDeviceType());
        StpUtil.getSession().set(GlobalConstants.USER_KEY, refreshed);
    }

    public Long resolveSessionTenantId(SysUser user, Long requestedTenantId) {
        long effective = requestedTenantId != null ? requestedTenantId : (user.getTenantId() == null ? 1L : user.getTenantId());
        return effective;
    }
}