package org.mag.infra.tenant;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 登录页租户下拉项。
 *
 * @author mag-v2
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class TenantLoginOption {

    private Long id;
    private String tenantCode;
    private String tenantName;
}
