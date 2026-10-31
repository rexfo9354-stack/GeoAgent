package org.mag.agent.dify;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.Map;

@Mapper
public interface MagDifyLinkMapper {

    @Select("""
        SELECT id, tenant_id AS tenantId, user_id AS userId,
               dify_tenant_id AS difyTenantId, dify_account_id AS difyAccountId, dify_role AS difyRole
        FROM mag_dify_link
        WHERE tenant_id = #{tenantId} AND user_id = #{userId}
        LIMIT 1
        """)
    Map<String, Object> find(@Param("tenantId") Long tenantId, @Param("userId") Long userId);

    @Select("""
        SELECT dify_tenant_id AS difyTenantId
        FROM mag_dify_link
        WHERE tenant_id = #{tenantId}
        ORDER BY id ASC
        LIMIT 1
        """)
    String findAnyTenantWorkspace(@Param("tenantId") Long tenantId);

    @Insert("""
        INSERT INTO mag_dify_link (tenant_id, user_id, dify_tenant_id, dify_account_id, dify_role)
        VALUES (#{tenantId}, #{userId}, #{difyTenantId}, #{difyAccountId}, #{difyRole})
        """)
    int insert(
        @Param("tenantId") Long tenantId,
        @Param("userId") Long userId,
        @Param("difyTenantId") String difyTenantId,
        @Param("difyAccountId") String difyAccountId,
        @Param("difyRole") String difyRole
    );

    @Update("""
        UPDATE mag_dify_link
        SET dify_tenant_id = #{difyTenantId},
            dify_account_id = #{difyAccountId},
            dify_role = #{difyRole}
        WHERE tenant_id = #{tenantId} AND user_id = #{userId}
        """)
    int update(
        @Param("tenantId") Long tenantId,
        @Param("userId") Long userId,
        @Param("difyTenantId") String difyTenantId,
        @Param("difyAccountId") String difyAccountId,
        @Param("difyRole") String difyRole
    );
}
