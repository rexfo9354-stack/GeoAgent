package org.mag.security.enums;

/**
 * 登录类型与重试提示模板（对齐旧系统 org.dromara.common.core.enums.LoginType，
 * 模板文案取旧栈 messages_zh_CN.properties）。
 *
 * @author Lion Li
 */
public enum LoginType {

    /**
     * 密码登录
     */
    PASSWORD("密码输入错误{0}次", "密码输入错误{0}次，账户锁定{1}分钟"),

    /**
     * 短信登录
     */
    SMS("短信验证码输入错误{0}次", "短信验证码输入错误{0}次，账户锁定{1}分钟"),

    /**
     * 邮箱登录
     */
    EMAIL("邮箱验证码输入错误{0}次", "邮箱验证码输入错误{0}次，账户锁定{1}分钟"),

    /**
     * 小程序登录
     */
    XCX("", "");

    /**
     * 登录重试限制计数提示模板。
     */
    private final String retryLimitCount;

    /**
     * 登录重试超出限制提示模板。
     */
    private final String retryLimitExceed;

    LoginType(String retryLimitCount, String retryLimitExceed) {
        this.retryLimitCount = retryLimitCount;
        this.retryLimitExceed = retryLimitExceed;
    }

    public String getRetryLimitCount() {
        return retryLimitCount;
    }

    public String getRetryLimitExceed() {
        return retryLimitExceed;
    }
}
