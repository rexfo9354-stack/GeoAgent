package org.mag.system.auth.model;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.io.Serializable;

/**
 * 第三方授权登录请求体。
 *
 * @author thiszhc
 */
@Data
public class SocialLoginBody implements Serializable {

    /**
     * 第三方登录平台
     */
    @NotBlank(message = "平台不能为空")
    private String source;

    /**
     * 授权码
     */
    @NotBlank(message = "授权码不能为空")
    private String socialCode;

    /**
     * 状态码
     */
    @NotBlank(message = "状态码不能为空")
    private String socialState;
}
