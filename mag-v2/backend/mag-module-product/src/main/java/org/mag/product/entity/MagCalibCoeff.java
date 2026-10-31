package org.mag.product.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("calib_coeff")
public class MagCalibCoeff {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private Long deviceId;
    private Long missionId;
    private Long projectId;
    private String version;
    private String status;
    private String method;
    private String coefficient;
    private BigDecimal residualRms;
    private BigDecimal maxResidual;
    private LocalDateTime validFrom;
    private LocalDateTime validTo;
    private String reviewedBy;
    private LocalDateTime reviewedAt;
    private String rejectReason;
    private String createdBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
