package org.mag.stream.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@TableName("transfer_job")
public class MagTransferJob {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private String jobCode;
    private Long deviceId;
    private Long missionId;
    private String transferType;
    private Integer totalChunks;
    private Integer doneChunks;
    private Long totalBytes;
    private Long doneBytes;
    private Integer progress;
    private String status;
    private String errorMsg;
    private LocalDateTime createdAt;
    private LocalDateTime startedAt;
    private LocalDateTime finishedAt;
}
