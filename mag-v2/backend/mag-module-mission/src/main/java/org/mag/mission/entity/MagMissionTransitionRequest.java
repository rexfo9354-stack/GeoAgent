package org.mag.mission.entity;

import lombok.Data;

/**
 * 任务状态流转请求体（驳回原因等）
 */
@Data
public class MagMissionTransitionRequest {

    private String comment;
}
