package org.mag.system.service;

import org.mag.common.core.PageResult;
import org.mag.domain.page.PageQuery;
import org.mag.infra.tenant.TenantLoginOption;
import org.mag.system.domain.bo.MagTenantBo;
import org.mag.system.domain.vo.MagTenantVo;

import java.util.List;

/**
 * 租户管理
 *
 * @author mag-v2
 */
public interface IMagTenantService {

    PageResult<MagTenantVo> selectPageList(MagTenantBo bo, PageQuery pageQuery);

    MagTenantVo selectById(Long id);

    List<TenantLoginOption> listActiveForLogin();

    void assertActive(Long tenantId);

    String resolveName(Long tenantId);

    boolean checkTenantCodeUnique(MagTenantBo bo);

    int insertTenant(MagTenantBo bo);

    int updateTenant(MagTenantBo bo);

    int deleteByIds(Long[] ids);
}
