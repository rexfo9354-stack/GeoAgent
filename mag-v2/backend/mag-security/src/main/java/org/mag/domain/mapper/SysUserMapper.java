package org.mag.domain.mapper;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import org.mag.domain.entity.SysUser;
import org.mag.domain.vo.RoleDTO;

import java.util.List;

/**
 * 用户 Mapper：基础 CRUD + 认证所需的角色/权限点查询。
 *
 * @author mag-v2
 */
public interface SysUserMapper extends BaseMapper<SysUser> {

    @Select("SELECT * FROM sys_user WHERE user_name = #{userName} AND del_flag = '0' LIMIT 1")
    SysUser selectByUserName(String userName);

    /**
     * 登录专用：显式按租户查用户，不受租户行拦截与默认租户影响。
     */
    @InterceptorIgnore(tenantLine = "true", dataPermission = "true")
    @Select("""
        SELECT * FROM sys_user
        WHERE user_name = #{userName} AND del_flag = '0' AND tenant_id = #{tenantId}
        LIMIT 1
        """)
    SysUser selectByUserNameAndTenant(@Param("userName") String userName, @Param("tenantId") Long tenantId);

    /**
     * 会话租户切换专用：跨任意目标租户精确定位用户行（行级过滤豁免，仅超管 switch 接口调用）。
     */
    @InterceptorIgnore(tenantLine = "true", dataPermission = "true")
    @Select("SELECT * FROM sys_user WHERE user_id = #{userId} AND del_flag = '0' LIMIT 1")
    SysUser selectUserIdIgnoreTenant(@Param("userId") Long userId);

    @Select("""
            SELECT DISTINCT r.role_key
            FROM sys_role r
            INNER JOIN sys_user_role ur ON ur.role_id = r.role_id
            WHERE ur.user_id = #{userId}
              AND r.status = '0'
              AND r.del_flag = '0'
            """)
    List<String> selectRoleKeys(Long userId);

    @Select("""
            SELECT DISTINCT r.role_id AS roleId, r.role_name AS roleName, r.role_key AS roleKey, r.data_scope AS dataScope
            FROM sys_role r
            INNER JOIN sys_user_role ur ON ur.role_id = r.role_id
            WHERE ur.user_id = #{userId}
              AND r.status = '0'
              AND r.del_flag = '0'
            """)
    List<RoleDTO> selectRoleDTOByUserId(Long userId);

    @Select("""
            SELECT DISTINCT m.perms
            FROM sys_menu m
            INNER JOIN sys_role_menu rm ON rm.menu_id = m.menu_id
            INNER JOIN sys_user_role ur ON ur.role_id = rm.role_id
            INNER JOIN sys_role r ON r.role_id = ur.role_id
            WHERE ur.user_id = #{userId}
              AND m.status = '0'
              AND r.status = '0'
              AND m.perms IS NOT NULL
              AND m.perms <> ''
            """)
    List<String> selectPerms(Long userId);

    @Update("UPDATE sys_user SET login_ip = #{ip}, login_date = NOW() WHERE user_id = #{userId}")
    int updateLoginInfo(@Param("userId") Long userId, @Param("ip") String ip);
}