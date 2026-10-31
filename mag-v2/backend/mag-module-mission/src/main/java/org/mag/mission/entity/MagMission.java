package org.mag.mission.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 飞行任务 SM-1(14态)
 */
@Data
@TableName("mission")
public class MagMission {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    /** 归属部门，控制台查询按数据权限过滤 */
    private Long deptId;
    private String missionType;
    private String name;
    private String code;
    private Long projectId;
    /** GeoJSON Polygon */
    private String region;
    /** GeoJSON LineString */
    private String route;
    private String heightLayer;
    private String priority;
    /** 任务参数快照 */
    private String paramsSnapshot;
    private String status;
    private Integer version;
    private String reviewer;
    private String reviewerComment;
    private LocalDateTime reviewTime;
    private LocalDateTime publishTime;
    private Integer progress;
    private BigDecimal backfillRatio;
    private String createdBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}