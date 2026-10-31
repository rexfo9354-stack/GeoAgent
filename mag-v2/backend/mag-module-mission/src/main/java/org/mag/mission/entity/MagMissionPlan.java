package org.mag.mission.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 航线规划草稿（/pp/tasks#/mission/plan 页面全部交互数据）
 */
@Data
@TableName("mission_plan")
public class MagMissionPlan {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    /** 任务名称 */
    private String planName;
    /** mapping / recheck / gnss_denied_nav / calibration */
    private String missionType;
    private Long projectId;
    /** grid / bow / corridor / manual */
    private String scanPattern;
    /** 高度层，如 100m / 50m */
    private String heightLayer;
    private Integer overlapPct;
    private Integer sampleRateHz;
    private Integer speedMs;
    /** {"mag":true,"imu":true,"gnss":true,"camera":false} */
    private String sensorsJson;
    private Integer waypoints;
    /** 生成航线 GeoJSON LineString 坐标数组 */
    private String routeJson;
    /** 规划页面临时空间对象（项目区域/禁飞区/起降点等）JSON 数组 */
    private String regionsJson;
    private Boolean nfzConflict;
    private Boolean routeValid;
    /** {"coord":true,"nfz":true,"clearance":true} */
    private String validationJson;
    /** DRAFT / SUBMITTED */
    private String status;
    private Long missionId;
    private String createdBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}