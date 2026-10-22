package org.mag.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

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
}