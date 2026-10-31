package org.mag.mission.vo;

import lombok.Data;

import java.util.Map;

@Data
public class MagMissionValidateRouteRequest {

    private Long projectId;
    private Long missionId;
    /** GeoJSON LineString */
    private Map<String, Object> route;
    private String heightLayer;
    private Integer overlapPct;
}
