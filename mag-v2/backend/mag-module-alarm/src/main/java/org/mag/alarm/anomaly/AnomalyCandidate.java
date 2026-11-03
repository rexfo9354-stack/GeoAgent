package org.mag.alarm.anomaly;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 一次异常判定的结果（尚未落库）。
 *
 * <p>{@code level} 由规则给出基础级别（critical/warning），经过多传感器联合校验后，
 * 无邻近佐证的候选会按配置降级为 {@code info} 或直接丢弃——见 {@link #withCorroboration}。</p>
 */
public record AnomalyCandidate(
    long deviceId,
    Long missionId,
    String ruleCode,
    String ruleVersion,
    String level,
    double metricValue,
    String metricUnit,
    LocalDateTime occurredAt,
    LocalDateTime lastSeenAt,
    int samples,
    Double lon,
    Double lat,
    double score,
    boolean corroborated,
    List<Long> neighbors,
    Map<String, Object> evidence
) {

    /** 抑制窗口键：rule|dev{n}|{窗口起点}，与库中唯一键 uk_alarm_dedupe 对应 */
    public String dedupeKey(int suppressionWindowMin) {
        int window = Math.max(1, suppressionWindowMin);
        int minute = occurredAt.getMinute() / window * window;
        LocalDateTime bucket = occurredAt.withMinute(minute).withSecond(0).withNano(0);
        return ruleCode + "|dev" + deviceId + "|" + bucket;
    }

    /** 补位：帧本身无坐标时用设备最近一次定位（用于地图落点与邻近校验）。 */
    public AnomalyCandidate withPosition(Double newLon, Double newLat) {
        if (newLon == null || newLat == null) {
            return this;
        }
        return new AnomalyCandidate(deviceId, missionId, ruleCode, ruleVersion, level, metricValue,
            metricUnit, occurredAt, lastSeenAt, samples, newLon, newLat, score, corroborated,
            neighbors, evidence);
    }

    /**
     * 施加多传感器联合校验结果。
     *
     * @param hit               是否有邻近设备在同一时空窗内佐证
     * @param neighborDeviceIds 佐证设备
     * @param uncorroboratedLevel 无佐证时的级别；off/空 = 丢弃
     * @return 新候选；丢弃时返回 null
     */
    public AnomalyCandidate withCorroboration(boolean hit, List<Long> neighborDeviceIds,
                                              String uncorroboratedLevel) {
        Map<String, Object> next = new LinkedHashMap<>(evidence == null ? Map.of() : evidence);
        next.put("corroborated", hit);
        next.put("neighbors", neighborDeviceIds == null ? List.of() : neighborDeviceIds);
        if (hit) {
            return new AnomalyCandidate(deviceId, missionId, ruleCode, ruleVersion, level, metricValue,
                metricUnit, occurredAt, lastSeenAt, samples, lon, lat, score, true,
                neighborDeviceIds == null ? List.of() : neighborDeviceIds, next);
        }
        String fallback = uncorroboratedLevel == null ? "" : uncorroboratedLevel.trim().toLowerCase();
        if (fallback.isEmpty() || "off".equals(fallback) || "none".equals(fallback)) {
            return null;
        }
        next.put("singleNode", true);
        return new AnomalyCandidate(deviceId, missionId, ruleCode, ruleVersion, fallback, metricValue,
            metricUnit, occurredAt, lastSeenAt, samples, lon, lat, score, false, List.of(), next);
    }

    /** 人类可读的告警正文 */
    public String message() {
        String rule = switch (ruleCode) {
            case MagAnomalyDetector.RULE_AMPLITUDE -> "幅值偏离动态基线";
            case MagAnomalyDetector.RULE_RATE -> "磁场变化率超限";
            case MagAnomalyDetector.RULE_GRADIENT -> "水平梯度超限";
            default -> ruleCode;
        };
        StringBuilder sb = new StringBuilder();
        sb.append("磁异常（").append(rule).append("）：").append(fmt(metricValue)).append(metricUnit);
        if (MagAnomalyDetector.RULE_AMPLITUDE.equals(ruleCode)) {
            sb.append("，偏离 ").append(score > 0 ? fmt(score) + "σ" : "—");
        }
        sb.append("，持续 ").append(samples).append(" 帧 @ ");
        sb.append(occurredAt).append("，规则 ").append(ruleVersion);
        if (corroborated && neighbors != null && !neighbors.isEmpty()) {
            sb.append("；邻近设备 ").append(neighbors).append(" 佐证");
        } else {
            sb.append("；单节点无佐证，需人工复核");
        }
        return sb.toString();
    }

    private static String fmt(double v) {
        if (Math.abs(v) >= 100) {
            return String.format("%.0f", v);
        }
        return String.format("%.2f", v);
    }
}
