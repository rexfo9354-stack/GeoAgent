package org.mag.domain.vo;

import lombok.Data;

@Data
public class MagDashboardKpiVo {

    private Integer onlineDevices;
    private Integer executingMissions;
    private Integer pendingReview;
    private Integer openAlarms;
    private Long projectId;
}
