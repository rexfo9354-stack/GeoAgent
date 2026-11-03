package org.mag.domain.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import org.mag.domain.entity.MagAlarm;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 磁异常告警读写：只在 {@code alarm} 原表上增加规则字段，保持手工告警 CRUD 契约不变。
 */
@Mapper
public interface MagAlarmAnomalyMapper {

    /** 抑制窗口内是否已有同事件告警（open/acknowledged 才算「同一事件仍在持续」）。 */
    @Select("""
        SELECT id, level, occurrence_count
        FROM alarm
        WHERE dedupe_key = #{key} AND status IN ('open','acknowledged')
        ORDER BY id DESC LIMIT 1
        """)
    Map<String, Object> findOpenByDedupe(@Param("key") String key);

    @Insert("""
        INSERT INTO alarm (level, alarm_type, source, rule_code, rule_version, dedupe_key, metric_value,
                           lon, lat, occurred_at, last_seen_at, occurrence_count, evidence,
                           mission_id, device_id, message, status, created_at)
        VALUES (#{level}, #{alarmType}, #{source}, #{ruleCode}, #{ruleVersion}, #{dedupeKey}, #{metricValue},
                #{lon}, #{lat}, #{occurredAt}, #{lastSeenAt}, #{occurrenceCount}, #{evidence},
                #{missionId}, #{deviceId}, #{message}, #{status}, #{createdAt})
        """)
    int insertAnomaly(MagAlarm alarm);

    /** 同一事件再次命中：累加次数、推进最近命中时间、保留更大的触发值。 */
    @Update("""
        UPDATE alarm
        SET occurrence_count = occurrence_count + 1,
            last_seen_at = GREATEST(COALESCE(last_seen_at, #{lastSeenAt}), #{lastSeenAt}),
            metric_value = GREATEST(COALESCE(metric_value, #{metricValue}), #{metricValue}),
            level = #{level},
            evidence = #{evidence}
        WHERE id = #{id}
        """)
    int touchAnomaly(@Param("id") Long id, @Param("lastSeenAt") LocalDateTime lastSeenAt,
                     @Param("metricValue") Double metricValue, @Param("level") String level,
                     @Param("evidence") String evidence);

    /** 长时间未再命中的自动恢复（只处理规则产生的告警，手工告警不动）。 */
    @Update("""
        UPDATE alarm
        SET status = 'resolved', handled_at = #{now}
        WHERE rule_code IS NOT NULL AND status = 'open'
          AND (last_seen_at IS NULL OR last_seen_at < #{cutoff})
        """)
    int resolveStale(@Param("cutoff") LocalDateTime cutoff, @Param("now") LocalDateTime now);

    /** 地图/列表用：按时间窗取异常点。 */
    @Select("""
        SELECT * FROM alarm
        WHERE rule_code IS NOT NULL AND occurred_at >= #{from} AND occurred_at <= #{to}
        ORDER BY occurred_at DESC
        LIMIT #{limit}
        """)
    List<MagAlarm> selectAnomalies(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to,
                                   @Param("limit") int limit);

    /** 规则分布统计：rule_code × level 命中数。 */
    @Select("""
        SELECT rule_code AS rule_code, level, COUNT(*) AS total
        FROM alarm
        WHERE rule_code IS NOT NULL AND occurred_at >= #{from}
        GROUP BY rule_code, level
        """)
    List<Map<String, Object>> countByRule(@Param("from") LocalDateTime from);
}
