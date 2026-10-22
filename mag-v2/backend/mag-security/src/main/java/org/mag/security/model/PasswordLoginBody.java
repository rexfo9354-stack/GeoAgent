package org.mag.security.model;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.io.Serializable;

/**
 * 密码登录请求体。
 *
 * @author mag-v2
 */
@Data
public class PasswordLoginBody implements Serializable {

    @NotBlank(message = "用户名不能为空")
    private String username;

    @NotBlank(message = "密码不能为空")
    private String password;

    /** 验证码（captcha.enabled=true 时必填） */
    private String code;

    /** 验证码缓存标识 */
    private String uuid;

    /** 登录所选租户 ID（多租户；未传时默认 1） */
    private Long tenantId;
}