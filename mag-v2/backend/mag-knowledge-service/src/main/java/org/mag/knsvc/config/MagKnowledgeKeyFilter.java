package org.mag.knsvc.config;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * 服务间鉴权：X-Mag-Knowledge-Key，一服务一把、互不复用（§8.5）。
 * 空值 fail-closed（除 /actuator/** 监控口外全部拒绝）；比较用常量时间防时序侧信道。
 */
@Component
@Order(1)
@RequiredArgsConstructor
public class MagKnowledgeKeyFilter implements Filter {

    private static final String HEADER = "X-Mag-Knowledge-Key";

    private final MagKnowledgeProps props;

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
        throws IOException, ServletException {
        HttpServletRequest req = (HttpServletRequest) request;
        HttpServletResponse resp = (HttpServletResponse) response;

        if (req.getRequestURI().startsWith("/actuator")) {
            chain.doFilter(request, response);
            return;
        }

        String configured = props.getKey();
        if (configured == null || configured.isBlank()) {
            writeError(resp, 503, "MAG_KNOWLEDGE_KEY 未配置，服务 fail-closed");
            return;
        }
        String provided = req.getHeader(HEADER);
        if (provided == null || !MessageDigest.isEqual(
            configured.getBytes(StandardCharsets.UTF_8), provided.getBytes(StandardCharsets.UTF_8))) {
            writeError(resp, 401, "缺少或错误的 " + HEADER);
            return;
        }
        chain.doFilter(request, response);
    }

    private static void writeError(HttpServletResponse resp, int status, String msg) throws IOException {
        resp.setStatus(status);
        resp.setContentType("application/json;charset=UTF-8");
        resp.getWriter().write("{\"code\":" + status + ",\"msg\":\"" + msg + "\"}");
    }
}
