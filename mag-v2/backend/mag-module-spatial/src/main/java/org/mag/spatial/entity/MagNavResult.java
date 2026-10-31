package org.mag.spatial.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 导航结果（PL 保护级）
 */
@Data
@TableName("nav_result")
public class MagNavResult {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private Long taskId;
    private Long deviceId;
    private LocalDateTime ts;
    private Double lat;
    private Double lon;
    private Double altitude;
    private Double heading;
    /** PL 保护级(米) */
    private Double protectionLevel;
    private Double confidence;
    private String navState;
    private String fusionMode;
}