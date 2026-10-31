package org.mag.spatial.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 空间对象（7类统一主表）
 */
@Data
@TableName("spatial_object")
public class MagSpatialObject {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private String objType;
    private Long projectId;
    private String name;
    private String code;
    private String description;
    /** GeoJSON Geometry(4326) */
    private String geometry;
    private BigDecimal altitudeMin;
    private BigDecimal altitudeMax;
    /** 类型特有属性 JSON */
    private String attrs;
    private String status;
    private Integer version;
    private LocalDateTime validFrom;
    private LocalDateTime validTo;
    private String createdBy;
    private String updatedBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}