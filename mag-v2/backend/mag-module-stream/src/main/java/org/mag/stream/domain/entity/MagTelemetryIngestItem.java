package org.mag.stream.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 遥测 ingest Outbox 行（阶段1：API 投递 / Worker 落库）。
 */
@Data
@TableName("telemetry_ingest_item")
public class MagTelemetryIngestItem {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String deviceId;
    private String dataType;
    private String dataJson;
    private LocalDateTime ts;
    private String status;
    private LocalDateTime nextAttemptAt;
    private LocalDateTime lockedUntil;
    private String workerId;
    private Integer retryCount;
    private String errorMsg;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
