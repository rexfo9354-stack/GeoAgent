package org.mag.infra.tenant;

/**
 * 当前登录用户租户解析器。
 *
 * <p>接口定义在 mag-infra，实现由上层安全模块（mag-security）提供，避免
 * {@code mag-infra -> mag-security} 的反向依赖（模块依赖方向为 mag-security -> mag-infra）。</p>
 *
 * @author mag-v2
 */
@FunctionalInterface
public interface TenantIdResolver {

    /**
     * 解析当前登录用户的租户 ID。
     *
     * @return 租户 ID；未登录或无法解析时返回 {@code null}，由租户处理器回退默认租户
     */
    Long currentTenantId();
}
