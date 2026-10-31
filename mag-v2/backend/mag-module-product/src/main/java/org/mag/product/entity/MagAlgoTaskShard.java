package org.mag.product.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("algo_task_shard")
public class MagAlgoTaskShard {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private Long taskId;
    private String shardKey;
    private String status;
    private String inputPath;
    private String outputPath;
    private Integer retryCount;
}
