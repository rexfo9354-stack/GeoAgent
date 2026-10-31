package org.mag.spatial.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.mag.common.core.StringUtils;
import org.mag.spatial.entity.MagSpatialObject;
import org.mag.spatial.mapper.MagSpatialObjectMapper;
import org.mag.spatial.api.SpatialConflictClient;
import org.mag.spatial.vo.MagSpatialConflictItemVo;
import org.mag.spatial.vo.MagSpatialConflictRequest;
import org.mag.spatial.vo.MagSpatialConflictVo;
import org.springframework.boot.autoconfigure.condition.AnyNestedCondition;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.ConfigurationCondition;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 禁飞/净空冲突检测（Phase 1 · ST_Intersects 简化版：点在多边形内）。
 * 移植 ruoyi-mag MagSpatialConflictService，逻辑逐行一致。
 *
 * @author mag-v2
 */
@Service
@RequiredArgsConstructor
@Conditional(MagSpatialConflictService.WhenMissionOrSpatialApi.class)
public class MagSpatialConflictService implements SpatialConflictClient {

    private static final List<String> RESTRICT_TYPES = List.of(
        "restricted_zone", "temp_restricted_zone", "military_zone", "geo_fence"
    );

    private final MagSpatialObjectMapper spatialObjectMapper;
    private final ObjectMapper objectMapper;

    public MagSpatialConflictVo checkConflict(MagSpatialConflictRequest req) {
        MagSpatialConflictVo vo = new MagSpatialConflictVo();
        List<double[]> probePoints = extractProbePoints(req != null ? req.getGeometry() : null);
        if (probePoints.isEmpty()) {
            vo.setHasConflict(false);
            return vo;
        }

        LambdaQueryWrapper<MagSpatialObject> q = new LambdaQueryWrapper<MagSpatialObject>()
            .in(MagSpatialObject::getObjType, RESTRICT_TYPES)
            .ne(MagSpatialObject::getStatus, "deleted");
        if (req != null && req.getProjectId() != null) {
            q.eq(MagSpatialObject::getProjectId, req.getProjectId());
        }

        List<MagSpatialConflictItemVo> conflicts = new ArrayList<>();
        for (MagSpatialObject zone : spatialObjectMapper.selectList(q)) {
            List<double[]> ring = parsePolygonRing(zone.getGeometry());
            if (ring.isEmpty()) {
                continue;
            }
            for (double[] pt : probePoints) {
                if (pointInPolygon(pt[0], pt[1], ring)) {
                    MagSpatialConflictItemVo item = new MagSpatialConflictItemVo();
                    item.setObjectId(zone.getId());
                    item.setObjType(zone.getObjType());
                    item.setName(zone.getName());
                    item.setIntersectType("ST_Intersects");
                    conflicts.add(item);
                    break;
                }
            }
        }
        vo.setConflicts(conflicts);
        vo.setHasConflict(!conflicts.isEmpty());
        return vo;
    }

    public boolean routeHasNfzConflict(Long projectId, List<double[]> route) {
        if (route == null || route.isEmpty()) {
            return false;
        }
        MagSpatialConflictRequest req = new MagSpatialConflictRequest();
        req.setProjectId(projectId);
        Map<String, Object> geometry = new java.util.LinkedHashMap<>();
        geometry.put("type", "LineString");
        List<List<Double>> coords = new ArrayList<>();
        for (double[] pt : route) {
            coords.add(List.of(pt[0], pt[1]));
        }
        geometry.put("coordinates", coords);
        req.setGeometry(geometry);
        return Boolean.TRUE.equals(checkConflict(req).getHasConflict());
    }

    public List<double[]> parseRouteFromGeoJson(String routeJson) {
        List<double[]> out = new ArrayList<>();
        if (StringUtils.isBlank(routeJson)) {
            return out;
        }
        try {
            JsonNode root = objectMapper.readTree(routeJson);
            appendCoords(out, root.get("coordinates"));
        } catch (Exception ignored) {
            /* empty */
        }
        return out;
    }

    public List<double[]> parseRouteFromGeometry(Map<String, Object> geometry) {
        List<double[]> out = new ArrayList<>();
        if (geometry == null || geometry.isEmpty()) {
            return out;
        }
        try {
            JsonNode root = objectMapper.valueToTree(geometry);
            appendCoords(out, root.get("coordinates"));
        } catch (Exception ignored) {
            /* empty */
        }
        return out;
    }

    private List<double[]> extractProbePoints(Map<String, Object> geometry) {
        List<double[]> points = parseRouteFromGeometry(geometry);
        if (!points.isEmpty()) {
            return points;
        }
        return points;
    }

    private void appendCoords(List<double[]> out, JsonNode coords) {
        if (coords == null || !coords.isArray()) {
            return;
        }
        if (coords.size() > 0 && coords.get(0).isArray() && coords.get(0).size() >= 2
            && coords.get(0).get(0).isNumber()) {
            for (JsonNode pt : coords) {
                if (pt.isArray() && pt.size() >= 2) {
                    out.add(new double[] { pt.get(0).asDouble(), pt.get(1).asDouble() });
                }
            }
            return;
        }
        if (coords.size() > 0 && coords.get(0).isArray()) {
            appendCoords(out, coords.get(0));
        }
    }

    private List<double[]> parsePolygonRing(String geometryJson) {
        List<double[]> ring = new ArrayList<>();
        if (StringUtils.isBlank(geometryJson)) {
            return ring;
        }
        try {
            JsonNode root = objectMapper.readTree(geometryJson);
            JsonNode coords = root.get("coordinates");
            if (coords == null) {
                return ring;
            }
            JsonNode ringNode = "Polygon".equals(root.path("type").asText()) && coords.isArray() && !coords.isEmpty()
                ? coords.get(0) : coords;
            if (ringNode != null && ringNode.isArray()) {
                for (JsonNode pt : ringNode) {
                    if (pt.isArray() && pt.size() >= 2) {
                        ring.add(new double[] { pt.get(0).asDouble(), pt.get(1).asDouble() });
                    }
                }
            }
        } catch (Exception ignored) {
            /* empty */
        }
        return ring;
    }

    private static boolean pointInPolygon(double x, double y, List<double[]> ring) {
        boolean inside = false;
        for (int i = 0, j = ring.size() - 1; i < ring.size(); j = i++) {
            double xi = ring.get(i)[0], yi = ring.get(i)[1];
            double xj = ring.get(j)[0], yj = ring.get(j)[1];
            boolean intersect = ((yi > y) != (yj > y))
                && (x < (xj - xi) * (y - yi) / (yj - yi + 1e-12) + xi);
            if (intersect) {
                inside = !inside;
            }
        }
        return inside;
    }

    /** 任务写面或空间写面任一开启时才装载。两边都关时 mag-server 不再保留禁飞检查。 */
    static class WhenMissionOrSpatialApi extends AnyNestedCondition {

        WhenMissionOrSpatialApi() {
            super(ConfigurationCondition.ConfigurationPhase.REGISTER_BEAN);
        }

        @ConditionalOnProperty(prefix = "mag.mission", name = "api-enabled", havingValue = "true", matchIfMissing = true)
        static class MissionApi {
        }

        @ConditionalOnProperty(prefix = "mag.spatial", name = "api-enabled", havingValue = "true", matchIfMissing = true)
        static class SpatialApi {
        }
    }
}
