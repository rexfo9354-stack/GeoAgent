package org.mag.alarm.anomaly;

import java.time.LocalDateTime;

/**
 * 判定用的一帧磁测数据（来自 {@code mag_tele.mag_raw}）。
 *
 * <p>{@code mag_raw} 的三轴为 nT 分量；总场 F 由三轴合成，缺轴时按可用分量合成并标记
 * {@link #partial()}，避免把单分量数据当成总场解释。</p>
 */
public record MagFrame(
    long deviceId,
    LocalDateTime ts,
    Double x,
    Double y,
    Double z,
    Integer quality,
    Double lat,
    Double lon,
    Long missionId
) {

    /** 质量码 ≥2（BAD）不参与判定 */
    public boolean bad() {
        return quality != null && quality >= 2;
    }

    /** 三轴齐全 = 总场；缺轴 = 可用分量合成（partial） */
    public boolean partial() {
        return x == null || y == null || z == null;
    }

    /** 总场强度（nT），无任何分量返回 null */
    public Double field() {
        double sum = 0;
        boolean any = false;
        if (x != null) {
            sum += x * x;
            any = true;
        }
        if (y != null) {
            sum += y * y;
            any = true;
        }
        if (z != null) {
            sum += z * z;
            any = true;
        }
        return any ? Math.sqrt(sum) : null;
    }

    public boolean hasPosition() {
        return lat != null && lon != null && Math.abs(lat) <= 90 && Math.abs(lon) <= 180;
    }
}
