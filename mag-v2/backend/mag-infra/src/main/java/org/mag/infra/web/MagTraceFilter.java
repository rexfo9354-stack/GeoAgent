package org.mag.infra.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

/**
 * 阶段4：贯通 {@code X-Mag-Trace}（入口 nginx → mag-server → 出站 HTTP）。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class MagTraceFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-Mag-Trace";
    public static final String MDC_KEY = "magTrace";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
        throws ServletException, IOException {
        String trace = request.getHeader(HEADER);
        if (trace == null || trace.isBlank()) {
            trace = UUID.randomUUID().toString().replace("-", "");
        } else if (trace.length() > 64) {
            trace = trace.substring(0, 64);
        }
        MDC.put(MDC_KEY, trace);
        response.setHeader(HEADER, trace);
        try {
            filterChain.doFilter(request, response);
        } finally {
            MDC.remove(MDC_KEY);
        }
    }
}
