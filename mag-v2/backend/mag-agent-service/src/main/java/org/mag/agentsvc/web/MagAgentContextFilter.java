package org.mag.agentsvc.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.mag.agentsvc.knowledge.MagAgentRequestContext;
import org.mag.agentsvc.knowledge.MagCitationContext;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * 请求上下文兜底清理。
 *
 * <p>agent-service 的 ThreadLocal 上下文（runId/租户、可引用片段）都在请求线程或 lc4j 执行线程上写入，
 * 而 Tomcat 与 lc4j 的连接/线程池都会复用线程。任何一个出口漏清，下一个请求就可能读到上一个请求
 * （甚至别的租户）的片段 —— 引用拦截文案会把片段标题与正文回显，即跨租户泄漏。</p>
 *
 * <p>所以不依赖每个 Controller 自己记得清：入口先清一次（防前一个请求的残留），
 * 出口 finally 再清一次（防本请求的残留）。业务侧的按代际认领是第二道保险。</p>
 */
@Component
@Order(Integer.MIN_VALUE)
public class MagAgentContextFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        MagCitationContext.clear();
        MagAgentRequestContext.clear();
        try {
            chain.doFilter(request, response);
        } finally {
            MagCitationContext.clear();
            MagAgentRequestContext.clear();
        }
    }
}
