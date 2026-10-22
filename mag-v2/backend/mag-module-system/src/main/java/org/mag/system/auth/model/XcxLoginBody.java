package org.mag.system.auth.model;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.io.Serializable;

/**
 * 小程序登录请求体。
 *
 * @author Michelle.Chung
 */
@Data
public class XcxLoginBody implements Serializable {

    /**
     * 小程序调用 wx.login 授权后获取的 code。
     */
    @NotBlank(message = "xcxCode 不能为空")
    private String xcxCode;

    /**
     * 多个小程序识别使用（appid）。
     */
    @NotBlank(message = "appid 不能为空")
    private String appid;
}
