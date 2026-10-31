package org.mag.mission.support;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.mag.infra.web.IpAllowlist;
import org.mag.infra.web.MagUnauthenticatedPermit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.regex.Pattern;

/**
 * mag-server 在确认票核销后调用 {@code POST /mag/mission/{id}/dispatch}。
 * 密钥只在两个进程的环境变量里，空密钥表示这条旁路关闭。
 */
@Slf4j
@Component
public class MagMissionDispatchPermit implements MagUnauthenticatedPermit {

    public static final String HEADER = "X-Mag-Mission-Key";

    private static final Pattern PATH = Pattern.compile("^/mag/mission/\\d+/dispatch$");

    @Value("${mag.mission.internal-key:}")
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
        if (!StringUtils.hasText(internalKey)) {
            return false;
        }
        String key = request.getHeader(HEADER);
        if (!internalKey.equals(key)) {
            return false;
        }
        if (!IpAllowlist.allowed(allowedIps, request.getRemoteAddr())) {
            log.warn("mission dispatch key matched but source ip denied: {}", request.getRemoteAddr());
            return false;
        }
        return true;
    }
}
