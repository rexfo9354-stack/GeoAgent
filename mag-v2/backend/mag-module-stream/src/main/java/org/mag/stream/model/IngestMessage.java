package org.mag.stream.model;

import lombok.Data;

/**
 * 单条归一化点位消息（与 device-gateway model.DeviceMessage 的 JSON 键逐一对齐：
 * deviceId/pointCode/pointName/value/timestamp/quality/type/unit）。
 *
 * @author mag-v2
 */
@Data
public class IngestMessage {

    /** 单条消息级设备标识（优先于请求体 deviceId，缺省回退请求体） */
    private String deviceId;

    /** 点位编码（points.yml：mag-bx / gnss-lat / battery ...） */
    private String pointCode;

    /** 点位名称 */
    private String pointName;

    /** 点位值 */
    private Object value;

    /** 消息时间（ms epoch） */
    private long timestamp;

    /** 质量标记：GOOD / BAD ...（缺省 GOOD） */
    private String quality;

    /** 消息类型：telemetry / magnetic / gnss / heartbeat ... */
    private String type;

    /** 单位（nT / % / dBm ...） */
    private String unit;
}
