package org.mag.infra.tenant;

import java.util.List;

/**
 * 租户目录（登录选租户、校验租户状态）；由 system 模块提供实现。
 *
 * @author mag-v2
 */
public interface TenantDirectory {

    /**
     * 校验租户存在且为可用状态。
     *
     * @param tenantId 租户 ID
     * @throws org.mag.common.core.exception.ServiceException 不存在或已停用
     */
    void assertActive(Long tenantId);

    /**
     * 登录页可选租户列表（仅返回 id、编码、名称）。
     */
    List<TenantLoginOption> listActiveForLogin();

    /**
     * 按 ID 查询展示名（不存在时返回 null）。
     */
    String resolveName(Long tenantId);
}
