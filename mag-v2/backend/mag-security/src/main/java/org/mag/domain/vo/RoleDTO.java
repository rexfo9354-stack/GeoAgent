package org.mag.domain.vo;

import lombok.Data;

import java.io.Serializable;

/**
 * 角色简要信息（登录态 roles 使用；对齐旧系统 api RoleDTO 字段面）。
 *
 * @author mag-v2
 */
@Data
public class RoleDTO implements Serializable {

    private Long roleId;

    private String roleName;

    private String roleKey;

    private String dataScope;
}
