package org.mag.mission.vo;

import lombok.Data;

/**
 * 航线规划三重校验结果
 */
@Data
public class MagPlanValidateVo {

    private Boolean coord;
    private Boolean nfz;
    private Boolean clearance;
    private Boolean routeValid;
    private Boolean nfzConflict;
    private String message;
}
