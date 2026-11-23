package org.mag.common.sensitive;

/**
 * 设备序列号脱敏：保留首 2 位与末 2 位，中间用星号代替。
 * 短序列号不回显原文。
 */
public final class MagSnMask {

    private MagSnMask() {
    }

    public static String mask(String sn) {
        if (sn == null) {
            return null;
        }
        String value = sn.trim();
        if (value.isEmpty()) {
            return value;
        }
        if (value.length() <= 4) {
            return "****";
        }
        int tail = value.length() >= 8 ? 2 : 1;
        return value.substring(0, 2) + "****" + value.substring(value.length() - tail);
    }
}
