package org.mag.product.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("algo_task")
public class MagAlgoTask {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private String taskType;
    private Long prodJobId;
    private Long missionId;
    private String params;
    private Integer priority;
    private String status;
    private Integer progress;
    private Integer shardTotal;
    private Integer shardDone;
    private String resultKey;
    private String qualityReport;
    private Integer retryCount;
    private String errorMsg;
    private String createdBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
