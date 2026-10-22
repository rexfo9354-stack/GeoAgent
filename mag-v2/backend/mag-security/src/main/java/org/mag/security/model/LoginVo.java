package org.mag.security.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.io.Serializable;

/**
 * 登录成功令牌返回体（字段名与旧系统 LoginVo 兼容）。
 *
 * @author mag-v2
 */
@Data
public class LoginVo implements Serializable {

    @JsonProperty("access_token")
    private String accessToken;

    @JsonProperty("expire_in")
    private Long expireIn;

    @JsonProperty("client_id")
    private String clientId;

    /** 小程序 openid（小程序登录时返回） */
    @JsonProperty("openid")
    private String openid;
}