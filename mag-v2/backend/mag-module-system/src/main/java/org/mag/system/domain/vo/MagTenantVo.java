package org.mag.system.domain.vo;

import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 租户视图对象
 *
 * @author mag-v2
 */
@Data
public class MagTenantVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private Long id;
    private String tenantCode;
    private String tenantName;
    private String status;
    private String contact;
    private String remark;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
