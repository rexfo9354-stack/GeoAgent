package org.mag.spatial.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 磁图覆盖格点（覆盖率热力渲染）
 */
@Data
@TableName("mag_coverage_cell")
public class MagCoverageCell {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private Long magMapId;
    private Integer cellX;
    private Integer cellY;
    private BigDecimal lonMin;
    private BigDecimal lonMax;
    private BigDecimal latMin;
    private BigDecimal latMax;
    /** 1=已覆盖 0=未覆盖 */
    private Integer covered;
    /** 不确定度 nT */
    @TableField("sigma_nT")
    private BigDecimal sigmaNt;
    private String quality;
    private LocalDateTime updatedAt;
}