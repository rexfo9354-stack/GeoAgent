package org.mag.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.mag.common.core.PageResult;
import org.mag.common.core.exception.ServiceException;
import org.mag.common.core.StringUtils;
import org.mag.domain.page.PageQuery;
import org.mag.framework.core.utils.MapstructUtils;
import org.mag.infra.tenant.TenantLoginOption;
import org.mag.system.domain.MagTenant;
import org.mag.system.domain.bo.MagTenantBo;
import org.mag.system.domain.vo.MagTenantVo;
import org.mag.system.mapper.MagTenantMapper;
import org.mag.system.service.IMagTenantService;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.List;

/**
 * 租户管理
 *
 * @author mag-v2
 */
@RequiredArgsConstructor
@Service
public class MagTenantServiceImpl implements IMagTenantService {

    public static final String STATUS_ACTIVE = "active";

    private final MagTenantMapper tenantMapper;

    @Override
    public PageResult<MagTenantVo> selectPageList(MagTenantBo bo, PageQuery pageQuery) {
        LambdaQueryWrapper<MagTenant> lqw = buildQueryWrapper(bo);
        Page<MagTenantVo> page = tenantMapper.selectVoPage(pageQuery.build(), lqw);
        return PageResult.build(page.getRecords(), page.getTotal());
    }

    @Override
    public MagTenantVo selectById(Long id) {
        return tenantMapper.selectVoById(id);
    }

    @Override
    public List<TenantLoginOption> listActiveForLogin() {
        return tenantMapper.selectVoList(new LambdaQueryWrapper<MagTenant>()
                .eq(MagTenant::getStatus, STATUS_ACTIVE)
                .orderByAsc(MagTenant::getId))
            .stream()
            .map(v -> new TenantLoginOption(v.getId(), v.getTenantCode(), v.getTenantName()))
            .toList();
    }

    @Override
    public void assertActive(Long tenantId) {
        if (tenantId == null) {
            throw new ServiceException("请选择租户");
        }
        MagTenant tenant = tenantMapper.selectById(tenantId);
        if (tenant == null) {
            throw new ServiceException("租户不存在");
        }
        if (!STATUS_ACTIVE.equals(tenant.getStatus())) {
            throw new ServiceException("租户已停用，无法登录");
        }
    }

    @Override
    public String resolveName(Long tenantId) {
        if (tenantId == null) {
            return null;
        }
        MagTenant tenant = tenantMapper.selectById(tenantId);
        return tenant == null ? null : tenant.getTenantName();
    }

    @Override
    public boolean checkTenantCodeUnique(MagTenantBo bo) {
        boolean exist = tenantMapper.lambda()
            .eq(MagTenant::getTenantCode, bo.getTenantCode())
            .neIfPresent(MagTenant::getId, bo.getId())
            .exists();
        return !exist;
    }

    @Override
    public int insertTenant(MagTenantBo bo) {
        MagTenant entity = MapstructUtils.convert(bo, MagTenant.class);
        return tenantMapper.insert(entity);
    }

    @Override
    public int updateTenant(MagTenantBo bo) {
        MagTenant entity = MapstructUtils.convert(bo, MagTenant.class);
        return tenantMapper.updateById(entity);
    }

    @Override
    public int deleteByIds(Long[] ids) {
        for (Long id : ids) {
            if (id != null && id == 1L) {
                throw new ServiceException("默认租户不可删除");
            }
            if (id != null && tenantMapper.countUsersByTenantId(id) > 0) {
                throw new ServiceException("租户下仍存在用户，无法删除");
            }
        }
        return tenantMapper.deleteByIds(Arrays.asList(ids));
    }

    private LambdaQueryWrapper<MagTenant> buildQueryWrapper(MagTenantBo bo) {
        LambdaQueryWrapper<MagTenant> lqw = new LambdaQueryWrapper<>();
        if (StringUtils.isNotBlank(bo.getKeyword())) {
            lqw.and(w -> w.like(MagTenant::getTenantCode, bo.getKeyword())
                .or()
                .like(MagTenant::getTenantName, bo.getKeyword()));
        }
        lqw.eq(StringUtils.isNotBlank(bo.getStatus()), MagTenant::getStatus, bo.getStatus());
        lqw.orderByAsc(MagTenant::getId);
        return lqw;
    }
}
