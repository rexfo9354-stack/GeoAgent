package org.mag.mission.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 任务下发投递记录（阶段0 Outbox 雏形）。
 *
 * <p>DISPATCH 流转在同一事务内落本表（与 mission 行一起提交），投递器在事务外
 * 读取并调用网关。跨进程引入消息总线后，本表直接升级为 Outbox，表结构不再变。</p>
 *
 * <p>状态机：PENDING →(网关 HTTP 成功) GATEWAY_ACCEPTED →(设备回执 ACK) ACKED；
 * 重试超限 → FAILED；超过 expireAt → TIMEOUT；任务取消时取消 → CANCELLED。
 * 禁止把「HTTP 发送成功」写成业务完成——GATEWAY_ACCEPTED 只代表网关已接收。</p>
 */
@Data
@TableName("mission_dispatch_item")
public class MagMissionDispatchItem {

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_GATEWAY_ACCEPTED = "GATEWAY_ACCEPTED";
    public static final String STATUS_ACKED = "ACKED";
    public static final String STATUS_FAILED = "FAILED";
    public static final String STATUS_TIMEOUT = "TIMEOUT";
    public static final String STATUS_CANCELLED = "CANCELLED";

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    /** 幂等键（重试与回执对账均按 commandId），格式 cmd-<uuid> */
    private String commandId;
    private Long missionId;
    private String missionCode;
    /** 下发时解析到的设备 SN（任务模块经设备查询接口取得） */
    private String deviceSn;
    private LocalDateTime expireAt;
    private String status;
    private Integer retryCount;
    /** 下次投递时间（退避调度） */
    private LocalDateTime nextAttemptAt;
    private LocalDateTime dispatchedAt;
    private String lastError;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
