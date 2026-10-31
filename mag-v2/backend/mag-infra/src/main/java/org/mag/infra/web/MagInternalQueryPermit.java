package org.mag.infra.web;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.regex.Pattern;

/**
 * 领域进程的内部查询口。带登录态的请求仍走 Sa-Token；没有登录态时只接受内部密钥。
 */
@Slf4j
@Component
public class MagInternalQueryPermit implements MagUnauthenticatedPermit {

    public static final String HEADER = "X-Mag-Internal-Key";

    private static final Pattern PATH = Pattern.compile(
        "^/internal/(device|mission|spatial|product|stream|alarm)/query$|^/mag/spatial/conflict-check$");

    @Value("${mag.internal.key:${mag.mission.internal-key:}}")
    private String internalKey;

    @Value("${mag.stream.ingest-allowed-ips:127.0.0.1,::1}")
    private String allowedIps;

    @Override
    public boolean permit(HttpServletRequest request) {
        if (request == null || !"POST".equalsIgnoreCase(request.getMethod())) {
            return false;
        }
        String uri = request.getRequestURI();
        if (uri == null || !PATH.matcher(uri).matches()) {
            return false;
        }
        if (StringUtils.hasText(request.getHeader(HttpHeaders.AUTHORIZATION))) {
            return false;
        }
        if (!StringUtils.hasText(internalKey)) {
            return false;
        }
        if (!internalKey.equals(request.getHeader(HEADER))) {
            return false;
        }
        if (!IpAllowlist.allowed(allowedIps, request.getRemoteAddr())) {
            log.warn("internal query key matched but source ip denied: {}", request.getRemoteAddr());
            return false;
        }
        return true;
    }
}
