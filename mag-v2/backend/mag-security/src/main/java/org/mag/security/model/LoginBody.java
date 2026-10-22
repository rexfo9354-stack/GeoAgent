package org.mag.security.model;

import lombok.Data;

import java.io.Serializable;

/**
 * 通用登录请求体（客户端 id + 授权类型），对齐旧系统 org.dromara.system.api.model.LoginBody。
 *
 * @author Lion Li
 */
@Data
public class LoginBody implements Serializable {

    /**
     * 客户端id
     */
    private String clientId;

    /**
     * 授权类型
     */
    private String grantType;
}
