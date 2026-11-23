package org.mag.infra.tenant;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpHeaders;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 请求进入时把当前登录用户租户写入 {@link TenantContext}，请求结束（含异常）时清理，
 * 使租户解析在整条请求链路上只需一次（避免每条 SQL 都访问会话存储）。
 *
 * @author mag-v2
 */
@Slf4j
public class TenantContextInterceptor implements HandlerInterceptor {

    private final ObjectProvider<TenantIdResolver> resolverProvider;

    public TenantContextInterceptor(ObjectProvider<TenantIdResolver> resolverProvider) {
        this.resolverProvider = resolverProvider;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        Long internalTenant = internalTenant(request);
        if (internalTenant != null) {
            TenantContext.set(internalTenant);
            return true;
        }
        TenantIdResolver resolver = resolverProvider.getIfAvailable();
        if (resolver != null) {
            try {
                TenantContext.set(resolver.currentTenantId());
            } catch (Exception e) {
                TenantContext.clear();
                log.debug("写入租户上下文失败, 本请求回退默认租户: {}", e.getMessage());
            }
        }
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) {
        TenantContext.clear();
    }

    /**
     * 服务间内部查询没有登录态。只在 /internal/ 且未带 Authorization 时接受 X-Mag-Tenant-Id，
     * 避免浏览器请求用请求头改租户。
     */
    private static Long internalTenant(HttpServletRequest request) {
        if (request == null) {
            return null;
        }
        String uri = request.getRequestURI();
        if (uri == null || !uri.startsWith("/internal/")) {
            return null;
        }
        String authorization = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (authorization != null && !authorization.isBlank()) {
            return null;
        }
        String header = request.getHeader("X-Mag-Tenant-Id");
        if (header == null || header.isBlank()) {
            return null;
        }
        try {
            long tenantId = Long.parseLong(header.trim());
            return tenantId > 0 ? tenantId : null;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }
}
