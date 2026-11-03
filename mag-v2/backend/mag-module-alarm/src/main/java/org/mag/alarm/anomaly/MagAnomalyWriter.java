package org.mag.alarm.anomaly;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.mag.domain.entity.MagAlarm;
import org.mag.domain.mapper.MagAlarmAnomalyMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 异常判定结果落 {@code alarm} 表。
 *
 * <p>抑制策略：同一规则、同一设备在 {@code suppressionWindowMin} 内只保留一条告警，
 * 重复命中累加 {@code occurrence_count} 并推进 {@code last_seen_at}——既保留事件强度，
 * 又不会让高频数据把告警表刷爆。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MagAnomalyWriter {

    private static final String ALARM_TYPE = "mag_anomaly";
    private static final String SOURCE = "server:anomaly-detector";

    private final MagAlarmAnomalyMapper mapper;
    private final ObjectMapper objectMapper;

    /** 落库结果 */
    public record WriteResult(int inserted, int merged, int skipped) {
    }

    public WriteResult save(List<AnomalyCandidate> candidates, int suppressionWindowMin) {
        if (candidates == null || candidates.isEmpty()) {
            return new WriteResult(0, 0, 0);
        }
        int inserted = 0;
        int merged = 0;
        int skipped = 0;
        for (AnomalyCandidate c : candidates) {
            try {
                if (upsert(c, suppressionWindowMin)) {
                    merged++;
                } else {
                    inserted++;
                }
            } catch (Exception e) {
                skipped++;
                log.warn("异常告警落库失败 device={} rule={} at={}: {}",
                    c.deviceId(), c.ruleCode(), c.occurredAt(), e.getMessage());
            }
        }
        return new WriteResult(inserted, merged, skipped);
    }

    /** @return true = 合并进已有告警；false = 新建 */
    private boolean upsert(AnomalyCandidate c, int suppressionWindowMin) {
        String dedupeKey = c.dedupeKey(suppressionWindowMin);
        String evidence = toJson(c, dedupeKey, suppressionWindowMin);
        Map<String, Object> existing = mapper.findOpenByDedupe(dedupeKey);
        if (existing != null && !existing.isEmpty()) {
            Long id = asLong(existing.get("id"));
            if (id != null) {
                String currentLevel = String.valueOf(existing.getOrDefault("level", c.level()));
                mapper.touchAnomaly(id, c.lastSeenAt(), c.metricValue(),
                    worseLevel(currentLevel, c.level()), evidence);
                return true;
            }
        }
        MagAlarm alarm = new MagAlarm();
        alarm.setLevel(c.level());
        alarm.setAlarmType(ALARM_TYPE);
        alarm.setSource(SOURCE);
        alarm.setRuleCode(c.ruleCode());
        alarm.setRuleVersion(c.ruleVersion());
        alarm.setDedupeKey(dedupeKey);
        alarm.setMetricValue(round(c.metricValue(), 3));
        alarm.setLon(toDecimal(c.lon()));
        alarm.setLat(toDecimal(c.lat()));
        alarm.setOccurredAt(c.occurredAt());
        alarm.setLastSeenAt(c.lastSeenAt());
        alarm.setOccurrenceCount(1);
        alarm.setEvidence(evidence);
        alarm.setMissionId(c.missionId());
        alarm.setDeviceId(c.deviceId());
        alarm.setMessage(c.message());
        alarm.setStatus("open");
        alarm.setCreatedAt(LocalDateTime.now());
        try {
            mapper.insertAnomaly(alarm);
            return false;
        } catch (DuplicateKeyException race) {
            // 并发扫描撞唯一键：退化为合并，不丢事件
            Map<String, Object> again = mapper.findOpenByDedupe(dedupeKey);
            Long id = again == null ? null : asLong(again.get("id"));
            if (id != null) {
                mapper.touchAnomaly(id, c.lastSeenAt(), c.metricValue(), c.level(), evidence);
                return true;
            }
            throw race;
        }
    }

    private String toJson(AnomalyCandidate c, String dedupeKey, int suppressionWindowMin) {
        Map<String, Object> ev = c.evidence() == null ? Map.of() : c.evidence();
        try {
            Map<String, Object> payload = new java.util.LinkedHashMap<>(ev);
            payload.put("dedupeKey", dedupeKey);
            payload.put("suppressionWindowMin", suppressionWindowMin);
            payload.put("deviceId", c.deviceId());
            return objectMapper.writeValueAsString(payload);
        } catch (Exception e) {
            return "{}";
        }
    }

    private static String worseLevel(String a, String b) {
        return rank(b) > rank(a) ? b : a;
    }

    private static int rank(String level) {
        if (level == null) {
            return 0;
        }
        return switch (level.toLowerCase()) {
            case "critical" -> 3;
            case "warning" -> 2;
            case "info" -> 1;
            default -> 0;
        };
    }

    private static Long asLong(Object v) {
        if (v instanceof Number n) {
            return n.longValue();
        }
        if (v instanceof String s && !s.isBlank()) {
            try {
                return Long.parseLong(s.trim());
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }

    private static BigDecimal toDecimal(Double v) {
        if (v == null || !Double.isFinite(v)) {
            return null;
        }
        return BigDecimal.valueOf(v).setScale(7, RoundingMode.HALF_UP);
    }

    private static Double round(double v, int scale) {
        double f = Math.pow(10, scale);
        return Math.round(v * f) / f;
    }
}
