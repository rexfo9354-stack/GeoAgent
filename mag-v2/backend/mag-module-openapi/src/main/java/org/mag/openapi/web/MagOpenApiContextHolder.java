package org.mag.openapi.web;

/**
 * 开放 API 鉴权通过后暂存的客户端上下文（移植旧 MagOpenApiContextHolder——
 * 旧栈同样只 set 不 clear 且无消费方，逐行一致保留；后续租户/作用域特性再启用）。
 *
 * @author mag-v2
 */
public final class MagOpenApiContextHolder {

    private static final ThreadLocal<Long> TENANT = new ThreadLocal<>();
    private static final ThreadLocal<String> CLIENT = new ThreadLocal<>();
    private static final ThreadLocal<String> SCOPES = new ThreadLocal<>();

    public static void set(Long tenantId, String clientId, String scopes) {
        TENANT.set(tenantId);
        CLIENT.set(clientId);
        SCOPES.set(scopes);
    }

    public static Long getTenantId() {
        return TENANT.get();
    }

    public static String getClientId() {
        return CLIENT.get();
    }

    public static String getScopes() {
        return SCOPES.get();
    }

    public static void clear() {
        TENANT.remove();
        CLIENT.remove();
        SCOPES.remove();
    }

    private MagOpenApiContextHolder() {
    }
}
