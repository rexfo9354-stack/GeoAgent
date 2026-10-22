package org.mag.biz.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.mag.common.core.PageResult;
import org.mag.common.core.R;
import org.mag.common.core.StringUtils;
import org.mag.domain.entity.MagMission;
import org.mag.domain.entity.MagMissionPlan;
import org.mag.domain.entity.MagSpatialObject;
import org.mag.domain.mapper.MagMissionMapper;
import org.mag.domain.mapper.MagMissionPlanMapper;
import org.mag.domain.mapper.MagSpatialObjectMapper;
import org.mag.domain.page.PageQuery;
import org.mag.domain.vo.MagPlanValidateVo;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 航线规划域（移植旧栈 MagController 规划段 + 校验/生成/提交流程；契约 /mag/plan/*）。
 *
 * @author mag-v2
 */
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/mag/plan")
public class MagPlanController {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private final MagMissionPlanMapper missionPlanMapper;
    private final MagMissionMapper missionMapper;
    private final MagSpatialObjectMapper spatialObjectMapper;

    @GetMapping("/list")
    public R<PageResult<MagMissionPlan>> list(MagMissionPlan query, @Validated PageQuery pageQuery) {
        Page<MagMissionPlan> page = pageQuery.build();
        missionPlanMapper.selectPage(page, condition(query));
        return R.ok(PageResult.build(page.getRecords(), page.getTotal()));
    }

    @GetMapping("/latest")
    public R<MagMissionPlan> latest() {
        MagMissionPlan draft = missionPlanMapper.selectOne(new LambdaQueryWrapper<MagMissionPlan>()
            .eq(MagMissionPlan::getStatus, "DRAFT")
            .orderByDesc(MagMissionPlan::getUpdatedAt).last("LIMIT 1"));
        if (draft == null) {
            draft = missionPlanMapper.selectOne(new LambdaQueryWrapper<MagMissionPlan>()
                .orderByDesc(MagMissionPlan::getUpdatedAt).last("LIMIT 1"));
        }
        return R.ok(draft);
    }

    @GetMapping("/{id}")
    public R<MagMissionPlan> info(@PathVariable Long id) {
        return R.ok(missionPlanMapper.selectById(id));
    }

    @PostMapping
    public R<MagMissionPlan> add(@Valid @RequestBody MagMissionPlan bo) {
        if (bo.getStatus() == null) {
            bo.setStatus("DRAFT");
        }
        if (bo.getCreatedAt() == null) {
            bo.setCreatedAt(LocalDateTime.now());
        }
        bo.setUpdatedAt(LocalDateTime.now());
        if (bo.getCreatedBy() == null) {
            bo.setCreatedBy("admin");
        }
        if (StringUtils.isBlank(bo.getRouteJson())) {
            int wp = bo.getWaypoints() != null && bo.getWaypoints() > 0 ? bo.getWaypoints() : 16;
            bo.setWaypoints(wp);
            bo.setRouteJson(buildRouteGeoJson(bo.getProjectId(), wp, bo.getScanPattern()));
        }
        missionPlanMapper.insert(bo);
        return R.ok(bo);
    }

    @PutMapping
    public R<Void> edit(@Valid @RequestBody MagMissionPlan bo) {
        bo.setUpdatedAt(LocalDateTime.now());
        missionPlanMapper.updateById(bo);
        return R.ok();
    }

    @DeleteMapping("/{ids}")
    public R<Void> remove(@PathVariable Long[] ids) {
        missionPlanMapper.deleteByIds(Arrays.stream(ids).toList());
        return R.ok();
    }

    /** 重新生成航线坐标并入库。 */
    @PostMapping("/{id}/generate-route")
    public R<MagMissionPlan> generateRoute(@PathVariable Long id) {
        MagMissionPlan plan = missionPlanMapper.selectById(id);
        if (plan == null) {
            return R.fail("规划不存在: " + id);
        }
        int wp = plan.getWaypoints() != null && plan.getWaypoints() > 0 ? plan.getWaypoints() : 16;
        plan.setWaypoints(wp);
        plan.setRouteJson(buildRouteGeoJson(plan.getProjectId(), wp, plan.getScanPattern()));
        plan.setUpdatedAt(LocalDateTime.now());
        missionPlanMapper.updateById(plan);
        return R.ok(plan);
    }

    @PostMapping("/{id}/validate")
    public R<MagPlanValidateVo> validate(@PathVariable Long id) {
        MagMissionPlan plan = missionPlanMapper.selectById(id);
        if (plan == null) {
            return R.fail("规划不存在: " + id);
        }
        MagPlanValidateVo vo = runPlanValidation(plan);
        plan.setRouteValid(vo.getRouteValid());
        plan.setNfzConflict(vo.getNfzConflict());
        try {
            Map<String, Object> vjson = new LinkedHashMap<>();
            vjson.put("coord", vo.getCoord());
            vjson.put("nfz", vo.getNfz());
            vjson.put("clearance", vo.getClearance());
            plan.setValidationJson(OBJECT_MAPPER.writeValueAsString(vjson));
        } catch (Exception ignored) {
            /* keep previous validation_json */
        }
        plan.setUpdatedAt(LocalDateTime.now());
        missionPlanMapper.updateById(plan);
        return R.ok(vo);
    }

    @PostMapping("/{id}/submit")
    public R<MagMission> submit(@PathVariable Long id) {
        MagMissionPlan plan = missionPlanMapper.selectById(id);
        if (plan == null) {
            return R.fail("规划草稿不存在: " + id);
        }
        if ("SUBMITTED".equals(plan.getStatus())) {
            return R.fail("该规划已提交，missionId=" + plan.getMissionId());
        }
        String type = plan.getMissionType() == null ? "mapping" : plan.getMissionType();
        String prefix = switch (type) {
            case "calibration" -> "CAL";
            case "recheck" -> "RET";
            case "gnss_denied_nav" -> "GNSS";
            default -> "MAP";
        };
        LocalDateTime now = LocalDateTime.now();
        MagMission mission = new MagMission();
        mission.setMissionType(type);
        mission.setName(plan.getPlanName());
        mission.setProjectId(plan.getProjectId());
        mission.setHeightLayer(plan.getHeightLayer());
        mission.setPriority("normal");
        mission.setStatus("PENDING_REVIEW");
        mission.setProgress(0);
        mission.setVersion(1);
        mission.setCreatedBy(plan.getCreatedBy() == null ? org.mag.biz.security.MagOperatorContext.current() : plan.getCreatedBy());
        org.mag.biz.security.MagOperatorContext.stamp(mission);
        mission.setCreatedAt(now);
        mission.setUpdatedAt(now);
        mission.setParamsSnapshot(buildPlanSnapshot(plan));
        mission.setRoute(plan.getRouteJson());
        mission.setCode(genMissionCode(prefix));
        missionMapper.insert(mission);

        plan.setStatus("SUBMITTED");
        plan.setMissionId(mission.getId());
        plan.setUpdatedAt(now);
        missionPlanMapper.updateById(plan);
        return R.ok(mission);
    }

    private String buildPlanSnapshot(MagMissionPlan plan) {
        try {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("pattern", plan.getScanPattern());
            map.put("weightPoints", plan.getWaypoints());
            map.put("sampleRateHz", plan.getSampleRateHz());
            map.put("overlapPct", plan.getOverlapPct());
            map.put("speedMs", plan.getSpeedMs());
            map.put("heightLayer", plan.getHeightLayer());
            map.put("sensors", StringUtils.isNotBlank(plan.getSensorsJson())
                ? OBJECT_MAPPER.readTree(plan.getSensorsJson()) : null);
            map.put("validation", StringUtils.isNotBlank(plan.getValidationJson())
                ? OBJECT_MAPPER.readTree(plan.getValidationJson()) : null);
            map.put("routeValid", plan.getRouteValid());
            map.put("nfzConflict", plan.getNfzConflict());
            return OBJECT_MAPPER.writeValueAsString(map);
        } catch (Exception e) {
            return "{\"pattern\":\"" + plan.getScanPattern() + "\"}";
        }
    }

    private String genMissionCode(String prefix) {
        int year = java.time.LocalDate.now().getYear();
        for (int i = 0; i < 5; i++) {
            String code = prefix + "-" + year + "-" + String.format("%04d", (int) (Math.random() * 9000 + 1000));
            Long exists = missionMapper.selectCount(new LambdaQueryWrapper<MagMission>().eq(MagMission::getCode, code));
            if (exists == null || exists == 0) {
                return code;
            }
        }
        return prefix + "-" + year + "-" + (System.currentTimeMillis() % 10000);
    }

    private MagPlanValidateVo runPlanValidation(MagMissionPlan plan) {
        MagPlanValidateVo vo = new MagPlanValidateVo();
        List<double[]> coords = parseRouteCoords(plan.getRouteJson());
        boolean coordOk = coords.size() >= 4;
        vo.setCoord(coordOk);

        boolean nfzHit = checkRouteNfzConflict(plan.getProjectId(), coords);
        vo.setNfzConflict(nfzHit);
        vo.setNfz(!nfzHit);

        int overlap = plan.getOverlapPct() != null ? plan.getOverlapPct() : 0;
        String layer = plan.getHeightLayer() != null ? plan.getHeightLayer() : "";
        boolean clearanceOk = overlap >= 20 && (layer.contains("100") || layer.contains("L80") || layer.contains("80"));
        vo.setClearance(clearanceOk);

        boolean valid = coordOk && !nfzHit && clearanceOk;
        vo.setRouteValid(valid);
        vo.setMessage(valid ? "三重校验通过" : "校验未通过，请修正航线或参数");
        return vo;
    }

    private String buildRouteGeoJson(Long projectId, int waypoints, String pattern) {
        double baseLon = projectId != null && projectId == 2 ? 117.28 : (projectId != null && projectId == 3 ? 116.40 : 121.44);
        double baseLat = projectId != null && projectId == 2 ? 32.06 : (projectId != null && projectId == 3 ? 39.90 : 31.22);
        double stepLon = "corridor".equals(pattern) ? 0.002 : 0.0015;
        double stepLat = "bow".equals(pattern) ? 0.0022 : 0.0018;
        int n = Math.max(waypoints, 4);
        int rows = Math.max(1, (int) Math.round(Math.sqrt(n)));
        List<List<Double>> coords = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            int r = i / rows;
            int c = i % rows;
            double lat = baseLat + (r % 2 == 1 ? (rows - 1 - c) * stepLat : c * stepLat);
            List<Double> pt = new ArrayList<>();
            pt.add(Math.round((baseLon + r * stepLon) * 1_000_000d) / 1_000_000d);
            pt.add(Math.round(lat * 1_000_000d) / 1_000_000d);
            coords.add(pt);
        }
        try {
            Map<String, Object> geo = new LinkedHashMap<>();
            geo.put("type", "LineString");
            geo.put("coordinates", coords);
            return OBJECT_MAPPER.writeValueAsString(geo);
        } catch (Exception e) {
            return "{\"type\":\"LineString\",\"coordinates\":[[121.44,31.22],[121.46,31.24]]}";
        }
    }

    private List<double[]> parseRouteCoords(String routeJson) {
        List<double[]> out = new ArrayList<>();
        if (StringUtils.isBlank(routeJson)) {
            return out;
        }
        try {
            JsonNode root = OBJECT_MAPPER.readTree(routeJson);
            JsonNode coords = root.get("coordinates");
            if (coords == null || !coords.isArray()) {
                return out;
            }
            for (JsonNode pt : coords) {
                if (pt.isArray() && pt.size() >= 2) {
                    out.add(new double[] { pt.get(0).asDouble(), pt.get(1).asDouble() });
                }
            }
        } catch (Exception ignored) {
            /* empty */
        }
        return out;
    }

    private boolean checkRouteNfzConflict(Long projectId, List<double[]> route) {
        if (route.isEmpty()) {
            return false;
        }
        LambdaQueryWrapper<MagSpatialObject> q = new LambdaQueryWrapper<MagSpatialObject>()
            .in(MagSpatialObject::getObjType, "restricted_zone", "temp_restricted_zone", "military_zone", "geo_fence");
        if (projectId != null) {
            q.eq(MagSpatialObject::getProjectId, projectId);
        }
        List<MagSpatialObject> zones = spatialObjectMapper.selectList(q);
        for (MagSpatialObject zone : zones) {
            List<double[]> ring = parsePolygonRing(zone.getGeometry());
            if (ring.isEmpty()) {
                continue;
            }
            for (double[] pt : route) {
                if (pointInPolygon(pt[0], pt[1], ring)) {
                    return true;
                }
            }
        }
        return false;
    }

    private List<double[]> parsePolygonRing(String geometryJson) {
        List<double[]> ring = new ArrayList<>();
        if (StringUtils.isBlank(geometryJson)) {
            return ring;
        }
        try {
            JsonNode root = OBJECT_MAPPER.readTree(geometryJson);
            JsonNode coords = root.get("coordinates");
            if (coords == null) {
                return ring;
            }
            JsonNode ringNode = "Polygon".equals(root.path("type").asText()) && coords.isArray() && coords.size() > 0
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
            double xi = ring.get(i)[0];
            double yi = ring.get(i)[1];
            double xj = ring.get(j)[0];
            double yj = ring.get(j)[1];
            boolean intersect = ((yi > y) != (yj > y)) && (x < (xj - xi) * (y - yi) / (yj - yi) + xi);
            if (intersect) {
                inside = !inside;
            }
        }
        return inside;
    }

    private LambdaQueryWrapper<MagMissionPlan> condition(MagMissionPlan q) {
        return new LambdaQueryWrapper<MagMissionPlan>()
            .eq(StringUtils.isNotBlank(q.getMissionType()), MagMissionPlan::getMissionType, q.getMissionType())
            .eq(StringUtils.isNotBlank(q.getStatus()), MagMissionPlan::getStatus, q.getStatus())
            .eq(q.getProjectId() != null, MagMissionPlan::getProjectId, q.getProjectId())
            .like(StringUtils.isNotBlank(q.getPlanName()), MagMissionPlan::getPlanName, q.getPlanName())
            .orderByDesc(MagMissionPlan::getUpdatedAt);
    }
}
