package org.mag.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 告警
 */
@Data
@TableName("alarm")
public class MagAlarm {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private String level;
    private String alarmType;
    private String source;
    private Long missionId;
    private Long deviceId;
    private String message;
    /** open/acknowledged/resolved */
    private String status;
    private String handler;
    private LocalDateTime handledAt;
    private LocalDateTime createdAt;

    /** 判定规则编码（MAG_AMP / MAG_RATE / MAG_GRADIENT），手工告警为空 */
    private String ruleCode;
    /** 规则版本，配合 evidence 回溯当时阈值 */
    private String ruleVersion;
    /** 抑制窗口去重键 */
    private String dedupeKey;
    /** 规则触发值 */
    private Double metricValue;
    private BigDecimal lon;
    private BigDecimal lat;
    /** 首次判定时间 */
    private LocalDateTime occurredAt;
    /** 最近一次命中时间 */
    private LocalDateTime lastSeenAt;
    private Integer occurrenceCount;
    /** 判定证据 JSON 字符串（基线/σ/得分/阈值/样本/邻近佐证） */
    private String evidence;
}