package org.mag.spatial.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;

/**
 * POST /mag/spatial/conflict-check 请求体
 */
@Data
public class MagSpatialConflictRequest {

    private Long projectId;
    /** GeoJSON Geometry，如 LineString / Polygon */
    private Map<String, Object> geometry;
    private BigDecimal altitudeMin;
    private BigDecimal altitudeMax;
    private LocalDateTime validFrom;
    private LocalDateTime validTo;
}
