package org.mag.infra.web;

import org.springframework.util.StringUtils;

/**
 * 服务间调用的源地址白名单。规则与网关回传一致：精确 IP 或 IPv4 CIDR。
 */
public final class IpAllowlist {

    private IpAllowlist() {
    }

    public static boolean allowed(String allowedCsv, String remoteAddr) {
        if (!StringUtils.hasText(allowedCsv)) {
            return true;
        }
        String remote = normalize(remoteAddr);
        if (remote.isEmpty()) {
            return false;
        }
        for (String raw : allowedCsv.split(",")) {
            String rule = normalize(raw);
            if (rule.isEmpty()) {
                continue;
            }
            if (rule.indexOf('/') >= 0) {
                if (cidrMatchIpv4(rule, remote)) {
                    return true;
                }
            } else if (rule.equals(remote)) {
                return true;
            }
        }
        return false;
    }

    private static boolean cidrMatchIpv4(String rule, String remote) {
        String[] parts = rule.split("/");
        if (parts.length != 2) {
            return false;
        }
        long prefix;
        try {
            prefix = Long.parseLong(parts[1].trim());
        } catch (NumberFormatException e) {
            return false;
        }
        if (prefix < 0 || prefix > 32) {
            return false;
        }
        Long net = ipv4ToLong(parts[0].trim());
        Long ip = ipv4ToLong(remote);
        if (net == null || ip == null) {
            return false;
        }
        long mask = prefix == 0 ? 0L : (0xFFFFFFFFL << (32 - prefix)) & 0xFFFFFFFFL;
        return (net & mask) == (ip & mask);
    }

    private static Long ipv4ToLong(String ip) {
        String[] ps = ip.split("\\.");
        if (ps.length != 4) {
            return null;
        }
        long v = 0;
        for (String s : ps) {
            int b;
            try {
                b = Integer.parseInt(s);
            } catch (NumberFormatException e) {
                return null;
            }
            if (b < 0 || b > 255) {
                return null;
            }
            v = (v << 8) | b;
        }
        return v;
    }

    private static String normalize(String ip) {
        if (ip == null) {
            return "";
        }
        String s = ip.trim();
        if (s.startsWith("[") && s.endsWith("]") && s.length() > 1) {
            s = s.substring(1, s.length() - 1);
        }
        if (s.regionMatches(true, 0, "::ffff:", 0, 7)) {
            s = s.substring(7);
        }
        if ("0:0:0:0:0:0:0:1".equals(s)) {
            s = "::1";
        }
        return s;
    }
}
