package org.mag.stream.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 平台遥测实时落库（既有表 sys_device_telemetry，旧栈零写入的空表）。
 *
 * <p>mag-v2 流模块 /mag/stream/ingest 的唯一持久化目标：旧系统既定的
 * 实时遥测表结构（device_id / data_type / data_json / ts），零 DDL。</p>
 *
 * @author mag-v2
 */
@Data
@TableName("sys_device_telemetry")
public class SysDeviceTelemetry {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /** 设备标识（MQTT deviceId，如 sn 或网关 deviceID） */
    private String deviceId;

    /** 消息类型：telemetry / magnetic / gnss / heartbeat ... */
    private String dataType;

    /** 消息原文 JSON（pointCode/value/timestamp/unit/quality/type 等） */
    private String dataJson;

    /** 消息时间（ms epoch 换算，datetime(3)） */
    private LocalDateTime ts;

    /** 入库时间（DB 默认 CURRENT_TIMESTAMP，插入时不携带） */
    private LocalDateTime createTime;
}
