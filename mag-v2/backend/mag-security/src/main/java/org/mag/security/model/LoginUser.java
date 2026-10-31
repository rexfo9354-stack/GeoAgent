package org.mag.security.model;

import lombok.Data;
import org.mag.domain.vo.RoleDTO;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 登录态上下文（存入 SaSession，Redis Jackson 序列化）。
 *
 * @author mag-v2
 */
@Data
public class LoginUser implements Serializable {

    private Long userId;

    private Long tenantId;

    private Long deptId;

    private String username;

    private String nickname;

    private String userType;

    /** 客户端 key（对齐旧系统 LoginUser.clientKey） */
    private String clientKey;

    /** 设备类型（对齐旧系统 LoginUser.deviceType） */
    private String deviceType;

    /** 部门名称（对齐旧系统 LoginUser.deptName） */
    private String deptName;

    /** 部门类别编码（对齐旧系统 LoginUser.deptCategory） */
    private String deptCategory;

    /** 菜单权限点（sys_menu.perms） */
    private Set<String> menuPermission = new HashSet<>();

    /** 角色标识（sys_role.role_key） */
    private Set<String> rolePermission = new HashSet<>();

    /** 角色对象（含 roleId，用于在线用户按角色清理等） */
    private List<RoleDTO> roles = new ArrayList<>();

    /**
     * 当前参与数据权限过滤的角色ID。
     * <p>
     * 数据权限 SpEL 模板 {@code CUSTOM} 使用 {@code #user.roleId} 取角色自定义范围；
     * 该字段在按角色迭代过滤条件时被逐次覆写，非持久业务字段（对齐旧系统 LoginUser.roleId）。
     */
    private Long roleId;

    /**
     * 登录时由 mag-server 展开的「本部门及子部门」id，逗号分隔。
     * 领域进程不再查询 sys_dept。
     */
    private String deptAndChildRaw;

    /**
     * 登录时展开的角色自定义部门，形如 {@code 角色id=部门id,部门id|角色id=...}。
     */
    private String roleDeptRaw;

    /** 数据权限模板调用。只接受数字和逗号，避免把会话内容拼进 SQL。 */
    public String deptScopeIds() {
        return idsOrDeny(deptAndChildRaw);
    }

    /** 数据权限模板调用。取当前 {@link #roleId} 对应的部门 id 列表。 */
    public String roleScopeIds() {
        if (roleId == null || roleDeptRaw == null || roleDeptRaw.isBlank()) {
            return "-1";
        }
        String prefix = roleId + "=";
        for (String part : roleDeptRaw.split("\\|")) {
            if (part.startsWith(prefix)) {
                return idsOrDeny(part.substring(prefix.length()));
            }
        }
        return "-1";
    }

    public boolean deptScopeReady() {
        return deptAndChildRaw != null;
    }

    private static String idsOrDeny(String raw) {
        if (raw == null || !raw.matches("[0-9]+(,[0-9]+)*")) {
            return "-1";
        }
        return raw;
    }
}
