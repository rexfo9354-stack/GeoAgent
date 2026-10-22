package org.mag.framework.sensitive.core;

/**
 * 脱敏策略枚举（对应旧系统 SensitiveStrategy；当前仅保留枚举定义，序列化不执行脱敏）。
 *
 * @author mag-v2
 */
public enum SensitiveStrategy {

    /** 默认 */
    DEFAULT,
    /** 中文名 */
    CHINESE_NAME,
    /** 身份证号 */
    ID_CARD,
    /** 手机号 */
    PHONE,
    /** 座机号 */
    FIXED_PHONE,
    /** 地址 */
    ADDRESS,
    /** 电子邮件 */
    EMAIL,
    /** 银行卡 */
    BANK_CARD,
    /** 密码 */
    PASSWORD,
    /** 密钥 */
    KEY,
    /** 车牌号 */
    CAR_LICENSE
}