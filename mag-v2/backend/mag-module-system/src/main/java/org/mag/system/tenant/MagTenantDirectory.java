package org.mag.system.tenant;

import lombok.RequiredArgsConstructor;
import org.mag.infra.tenant.TenantDirectory;
import org.mag.infra.tenant.TenantLoginOption;
import org.mag.system.service.IMagTenantService;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * {@link TenantDirectory} 实现，供登录与鉴权模块使用。
 *
 * @author mag-v2
 */
@Component
@RequiredArgsConstructor
public class MagTenantDirectory implements TenantDirectory {

    private final IMagTenantService tenantService;

    @Override
    public void assertActive(Long tenantId) {
        tenantService.assertActive(tenantId);
    }

    @Override
    public List<TenantLoginOption> listActiveForLogin() {
        return tenantService.listActiveForLogin();
    }

    @Override
    public String resolveName(Long tenantId) {
        return tenantService.resolveName(tenantId);
    }
}
