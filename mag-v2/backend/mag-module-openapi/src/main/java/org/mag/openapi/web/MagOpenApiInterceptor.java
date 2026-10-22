package org.mag.openapi.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.mag.common.core.exception.ServiceException;
import org.mag.domain.entity.MagApiClient;
import org.mag.openapi.service.MagOpenApiAuthService;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 开放 API 签名鉴权拦截（/open-api/mag/**，/token 端点除外——移植旧 MagOpenApiInterceptor）。
 * <p>
 * 失败面与旧栈逐字节一致（实测钉死）：HTTP 401 + 裸 JSON {@code {"code":401,"msg":...}}
 * （无 data 键），content-type {@code application/json;charset=utf-8}——
 * 即旧 ServletUtils.renderString（setStatus(200)+print）与拦截器后置 setStatus(401) 的最终状态。
 *
 * @author mag-v2
 */
@Component
@RequiredArgsConstructor
public class MagOpenApiInterceptor implements HandlerInterceptor {

    private final MagOpenApiAuthService authService;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        String clientId = request.getHeader("X-Mag-Client-Id");
        String timestamp = request.getHeader("X-Mag-Timestamp");
        String signature = request.getHeader("X-Mag-Signature");
        try {
            MagApiClient client = authService.authenticate(
                clientId, timestamp, signature, request.getMethod(), request.getRequestURI());
            // 旧栈同款 set 不 clear 且无消费方，逐行一致
            MagOpenApiContextHolder.set(client.getTenantId(), client.getClientId(), client.getScopes());
            return true;
        } catch (ServiceException e) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType("application/json");
            response.setCharacterEncoding("utf-8");
            response.getWriter().print("{\"code\":401,\"msg\":\"" + e.getMessage() + "\"}");
            return false;
        }
    }
}
