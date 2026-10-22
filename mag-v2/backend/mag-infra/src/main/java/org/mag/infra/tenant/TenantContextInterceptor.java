package org.mag.infra.tenant;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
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
}
