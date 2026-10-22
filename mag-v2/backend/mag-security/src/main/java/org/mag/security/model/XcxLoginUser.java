package org.mag.security.model;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serial;

/**
 * 小程序登录用户（在通用登录态基础上扩展 openid），对齐旧系统 XcxLoginUser。
 *
 * @author Lion Li
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class XcxLoginUser extends LoginUser {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 小程序用户唯一标识
     */
    private String openid;
}
