package org.mag.gateway.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.mag.common.core.R;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * 服务间密钥校验：X-Mag-Model-Key；空配置 = fail-closed（仅放行 /actuator/**）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MagModelKeyFilter extends OncePerRequestFilter {

    private final MagModelProps props;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        if (request.getRequestURI().startsWith("/actuator/")) {
            chain.doFilter(request, response);
            return;
        }
        String key = props.getKey();
        if (key == null || key.isBlank()) {
            reject(response, "模型网关未配置密钥");
            return;
        }
        String reqKey = request.getHeader("X-Mag-Model-Key");
        if (!key.equals(reqKey)) {
            log.warn("model gateway reject: uri={} remote={}", request.getRequestURI(), request.getRemoteAddr());
            reject(response, "密钥无效");
            return;
        }
        chain.doFilter(request, response);
    }

    private void reject(HttpServletResponse response, String msg) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(
            "{\"code\":401,\"msg\":\"" + msg + "\",\"data\":null}");
    }
}
