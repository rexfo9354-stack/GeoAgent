package org.mag.product.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@TableName("prod_job")
public class MagProdJob {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private String sourceBatch;
    private Long missionId;
    private Long magMapId;
    private Long nodeId;
    private Integer priority;
    private String stage;
    private Integer progress;
    private String status;
    private Integer retryCount;
    private String errorMsg;
    /** Worker 可认领时间（阶段1 产品 Worker）。 */
    private LocalDateTime nextAttemptAt;
    /** 认领租约截止。 */
    private LocalDateTime lockedUntil;
    /** 当前认领 Worker 标识。 */
    private String workerId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
