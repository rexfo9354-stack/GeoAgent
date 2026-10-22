package org.mag.stream.model;

import lombok.Data;

import java.util.List;

/**
 * 网关回传 ingest 请求体（与 device-gateway forward.PublishAsync 的
 * ingestBody {deviceId, messages[]} 逐字段对齐，旧栈 MagStreamIngestController 同形）。
 *
 * @author mag-v2
 */
@Data
public class IngestRequest {

    /** 设备标识（缺省时回退到单条消息的 deviceId） */
    private String deviceId;

    /** 归一化点位消息批量 */
    private List<IngestMessage> messages;
}
