package org.mag.product.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 数据源台账
 */
@Data
@TableName("data_source")
public class MagDataSource {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private String name;
    /** terminal/external/manual */
    private String sourceType;
    private Long deviceId;
    private Long taskId;
    private String batchNo;
    private Long recordCount;
    private Long totalSize;
    private String status;
    private LocalDateTime createdAt;
}