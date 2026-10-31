package org.mag.mission.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 航点照片：飞行任务现场照片，文件落本地卷（mag.upload.waypoint-dir），元数据落库。
 */
@Data
@TableName("mag_waypoint_photo")
public class MagWaypointPhoto {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private Long missionId;
    /** 航点序号（0 起） */
    private Integer waypointIndex;
    private Long deviceId;
    private String fileName;
    /** 存储相对路径：{missionId}/{uuid}.{ext} */
    private String objectKey;
    private String contentType;
    private Long fileSize;
    private String sha256;
    private LocalDateTime capturedAt;
    private BigDecimal lon;
    private BigDecimal lat;
    private Double altitude;
    private String remark;
    private String createdBy;
    private LocalDateTime createdAt;
}
