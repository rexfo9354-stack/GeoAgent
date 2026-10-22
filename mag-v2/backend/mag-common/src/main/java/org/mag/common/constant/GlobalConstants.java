package org.mag.common.constant;

/**
 * 全局常量（key 带 magv2 前缀与旧系统隔离）。
 *
 * @author mag-v2
 */
public final class GlobalConstants {

    private GlobalConstants() {
    }

    /** 全局 redis key 前缀（业务无关 key，对齐旧栈 GlobalConstants.GLOBAL_REDIS_KEY） */
    public static final String GLOBAL_REDIS_KEY = "magv2:global:";

    /** 验证码 Redis key 前缀 */
    public static final String CAPTCHA_CODE_KEY = "magv2:captcha:code:";

    /** 密码错误计数 Redis key 前缀 */
    public static final String PWD_ERR_CNT_KEY = "magv2:pwd_err_cnt:";

    /** 防重提交 redis key 前缀 */
    public static final String REPEAT_SUBMIT_KEY = GLOBAL_REDIS_KEY + "repeat_submit:";

    /** 限流 redis key 前缀 */
    public static final String RATE_LIMIT_KEY = GLOBAL_REDIS_KEY + "rate_limit:";

    /** 三方认证 redis key 前缀 */
    public static final String SOCIAL_AUTH_CODE_KEY = GLOBAL_REDIS_KEY + "social_auth_codes:";

    /** SaSession 中登录用户存储 key（沿用旧系统约定） */
    public static final String USER_KEY = "LoginUser";

    /** 登录成功态 */
    public static final String LOGIN_SUCCESS = "0";

    /** 登录失败态 */
    public static final String LOGIN_FAIL = "1";
}