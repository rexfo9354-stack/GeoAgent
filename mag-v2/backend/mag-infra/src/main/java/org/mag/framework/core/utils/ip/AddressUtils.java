package org.mag.framework.core.utils.ip;

import org.mag.common.core.StringUtils;

/**
 * IP 归属地解析工具（对应旧系统 AddressUtils；简化实现，不引入 IP 库资源）。
 *
 * @author mag-v2
 */
public final class AddressUtils {

    private AddressUtils() {
    }

    /**
     * 根据 IP 获取归属地（当前返回空串，后续可接入 IP 库）。
     */
    public static String getRealAddressByIP(String ip) {
        if (StringUtils.isBlank(ip) || "unknown".equalsIgnoreCase(ip)) {
            return "";
        }
        return "";
    }
}