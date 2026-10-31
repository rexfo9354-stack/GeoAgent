package org.mag.mission.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 任务审核记录 mission_review
 */
@Data
@TableName("mission_review")
public class MagMissionReview {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long missionId;
    /** submit / approve / reject / publish / dispatch / pause / resume / cancel */
    private String action;
    private String operator;
    private String comment;
    private LocalDateTime createdAt;
}
