package org.mag.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 磁图产品 SM-3(7态)
 */
@Data
@TableName("mag_map_product")
public class MagMapProduct {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private String mapCode;
    private String name;
    private Long projectId;
    private String version;
    private String status;
    /** GeoJSON Polygon */
    private String coverageGeom;
    private BigDecimal coverageRatio;
    /** ->spatial_object(flight_level) */
    private Long heightLayerId;
    private BigDecimal resolutionM;
    private BigDecimal uncertaintyM;
    private LocalDateTime validFrom;
    private LocalDateTime validTo;
    /** {model,offsets,rate,base_version} */
    private String driftParams;
    private LocalDateTime driftUpdatedAt;
    private String objectKey;
    private String fileSha256;
    private Long fileSize;
    private Long sourceTaskId;
    private Long recheckFromId;
    private String metaJson;
    private LocalDateTime publishedAt;
    private String publishedBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}