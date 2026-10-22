package org.mag.system.domain.bo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;

/**
 * 租户业务对象
 *
 * @author mag-v2
 */
@Data
public class MagTenantBo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private Long id;

    @NotBlank(message = "租户编码不能为空")
    @Size(max = 64, message = "租户编码长度不能超过64")
    @Pattern(regexp = "^[a-zA-Z0-9_-]+$", message = "租户编码仅允许字母、数字、下划线、连字符")
    private String tenantCode;

    @NotBlank(message = "租户名称不能为空")
    @Size(max = 128, message = "租户名称长度不能超过128")
    private String tenantName;

    @NotBlank(message = "状态不能为空")
    private String status;

    @Size(max = 64, message = "联系人长度不能超过64")
    private String contact;

    @Size(max = 255, message = "备注长度不能超过255")
    private String remark;

    /** 列表筛选：租户编码/名称模糊 */
    private String keyword;
}
