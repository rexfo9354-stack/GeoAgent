package org.mag.infra.tenant;

/**
 * 租户上下文（请求/线程级）。
 *
 * <p>由 {@link TenantContextInterceptor} 在请求进入时写入、请求结束或异常时清除。
 * 非 Web 线程（定时任务、流式写入线程等）无值，此时由 {@link MagTenantLineHandler}
 * 回退默认租户，避免误加条件导致查询为空。</p>
 *
 * @author mag-v2
 */
public final class TenantContext {

    private static final ThreadLocal<Long> HOLDER = new ThreadLocal<>();

    private TenantContext() {
    }

    public static void set(Long tenantId) {
        if (tenantId == null) {
            HOLDER.remove();
        } else {
            HOLDER.set(tenantId);
        }
    }

    /** @return 当前线程绑定的租户 ID；未绑定时返回 {@code null}（由处理器回退默认租户）。 */
    public static Long get() {
        return HOLDER.get();
    }

    public static void clear() {
        HOLDER.remove();
    }
}
