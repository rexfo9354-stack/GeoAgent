package org.mag.system.mapper;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import org.apache.ibatis.annotations.Select;
import org.mag.framework.mybatis.core.mapper.BaseMapperPlus;
import org.mag.system.domain.MagTenant;
import org.mag.system.domain.vo.MagTenantVo;

/**
 * 租户 mag_tenant（无 tenant_id 列，须忽略租户行拦截）。
 *
 * @author mag-v2
 */
@InterceptorIgnore(tenantLine = "true", dataPermission = "true")
public interface MagTenantMapper extends BaseMapperPlus<MagTenant, MagTenantVo> {

    @Select("SELECT COUNT(1) FROM sys_user WHERE tenant_id = #{tenantId} AND del_flag = '0'")
    long countUsersByTenantId(Long tenantId);
}
