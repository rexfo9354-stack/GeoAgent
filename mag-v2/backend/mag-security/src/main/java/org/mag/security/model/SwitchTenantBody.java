package org.mag.security.model;

import lombok.Data;

import java.io.Serializable;

/**
 * 切换会话租户请求体。
 *
 * @author mag-v2
 */
@Data
public class SwitchTenantBody implements Serializable {

    private Long tenantId;
}
