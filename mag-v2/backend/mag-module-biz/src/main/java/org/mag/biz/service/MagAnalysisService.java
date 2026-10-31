package org.mag.biz.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.mag.biz.support.Jsons;
import org.mag.common.core.StringUtils;
import org.mag.remote.DomainReadClient;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 数据分析聚合（只读）：覆盖率 / 高度分布 / 航迹偏差。
 *
 * <p>覆盖率、航迹和规划折线来自任务、产品和空间进程。</p>
 */
@Service
@RequiredArgsConstructor
public class MagAnalysisService {

    /** 单次分析最多读取的航迹点（超出按等距抽样，避免大任务拖垮接口）。 */
    private static final int NAV_LIMIT = 2000;
    /** 前端绘制航迹对比时最多返回的点数。 */
    private static final int TRACK_POINTS = 500;
    private static final int ALTITUDE_BINS = 10;
    private static final double METERS_PER_DEG_LAT = 111_320.0;
    /** 规划折线中心与实际航迹中心超过该距离，判定为“规划数据与执行任务不匹配”，不再输出偏差数值。 */
    private static final double PLAN_TRACK_TOLERANCE_M = 50_000.0;

    private final DomainReadClient reads;
    private final ObjectMapper objectMapper;

    /** 任务下拉：任务基础信息 + 航迹点数/时间范围（单条聚合 SQL，避免逐任务 count）。 */
    public Map<String, Object> missionOptions(int limit) {
        List<JsonNode> missions = reads.list("mission", "listScopedRecent",
            Jsons.args("projectId", null, "limit", clamp(limit, 1, 500)));
        Map<Long, JsonNode> stats = new LinkedHashMap<>();
        for (JsonNode row : reads.list("spatial", "listNavTaskStats", Jsons.args())) {
            Long taskId = Jsons.lng(row, "taskId");
            if (taskId != null) {
                stats.put(taskId, row);
            }
        }
        java.util.Set<Long> plannedMissionIds = new java.util.HashSet<>();
        Map<Long, String> planRoutes = new LinkedHashMap<>();
        for (JsonNode plan : reads.list("mission", "listPlansRecent", Jsons.args("limit", 500))) {
            Long planMissionId = Jsons.lng(plan, "missionId");
            if (planMissionId == null) {
                continue;
            }
            plannedMissionIds.add(planMissionId);
            String routeJson = Jsons.text(plan, "routeJson");
            if (StringUtils.isNotBlank(routeJson)) {
                planRoutes.putIfAbsent(planMissionId, routeJson);
            }
        }
        List<Map<String, Object>> rows = new ArrayList<>(missions.size());
        for (JsonNode mission : missions) {
            Long id = Jsons.lng(mission, "id");
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", id);
            row.put("code", Jsons.text(mission, "code"));
            row.put("name", Jsons.text(mission, "name"));
            row.put("status", Jsons.text(mission, "status"));
            row.put("missionType", Jsons.text(mission, "missionType"));
            row.put("projectId", Jsons.lng(mission, "projectId"));
            JsonNode stat = id == null ? null : stats.get(id);
            row.put("navPointCount", stat == null ? 0L : longOrZero(stat, "pointCount"));
            row.put("startTs", stat == null ? null : Jsons.text(stat, "minTs"));
            row.put("endTs", stat == null ? null : Jsons.text(stat, "maxTs"));
            String route = Jsons.text(mission, "route");
            boolean hasRoute = StringUtils.isNotBlank(route);
            String plannedJson = hasRoute ? route : planRoutes.get(id);
            row.put("hasRoute", hasRoute);
            row.put("hasPlannedRoute", hasRoute || (id != null && plannedMissionIds.contains(id)));
            row.put("geoMatchWithTrack", isPlanNearTrack(plannedJson, stat));
            rows.add(row);
        }
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("missions", rows);
        vo.put("total", rows.size());
        return vo;
    }

    /** 单任务分析聚合。 */
    public Map<String, Object> overview(Long missionId, Double deviationThresholdM) {
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("generatedAt", LocalDateTime.now());
        if (missionId == null) {
            vo.put("available", false);
            vo.put("reason", "未选择任务");
            return vo;
        }
        JsonNode mission = reads.one("mission", "findScopedById", Jsons.args("id", missionId));
        if (mission == null || !mission.isObject()) {
            vo.put("available", false);
            vo.put("reason", "任务不存在或无权访问");
            return vo;
        }
        double threshold = deviationThresholdM == null ? 25.0 : Math.max(1.0, Math.min(500.0, deviationThresholdM));
        List<JsonNode> navPoints = reads.list("spatial", "listNavByTask",
            Jsons.args("taskId", missionId, "from", null, "to", null, "limit", NAV_LIMIT));
        vo.put("available", true);
        vo.put("mission", missionBrief(mission));
        vo.put("coverage", buildCoverage(mission));
        vo.put("altitude", buildAltitude(navPoints));
        vo.put("track", buildTrack(mission, navPoints, threshold));
        return vo;
    }

    private Map<String, Object> missionBrief(JsonNode mission) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", Jsons.lng(mission, "id"));
        row.put("code", Jsons.text(mission, "code"));
        row.put("name", Jsons.text(mission, "name"));
        row.put("status", Jsons.text(mission, "status"));
        row.put("missionType", Jsons.text(mission, "missionType"));
        row.put("projectId", Jsons.lng(mission, "projectId"));
        row.put("heightLayer", Jsons.text(mission, "heightLayer"));
        row.put("progress", Jsons.integer(mission, "progress"));
        return row;
    }

    private Map<String, Object> buildCoverage(JsonNode mission) {
        Map<String, Object> vo = new LinkedHashMap<>();
        Long projectId = Jsons.lng(mission, "projectId");
        if (projectId == null) {
            vo.put("available", false);
            vo.put("reason", "任务未关联项目，无法聚合磁图覆盖率");
            return vo;
        }
        List<JsonNode> products = reads.list("product", "listMapProductsRecent", Jsons.args("limit", 2000)).stream()
            .filter(p -> projectId.equals(Jsons.lng(p, "projectId")))
            .toList();
        if (products.isEmpty()) {
            vo.put("available", false);
            vo.put("projectId", projectId);
            vo.put("reason", "该项目暂无磁图产品");
            return vo;
        }
        List<Long> mapIds = products.stream().map(p -> Jsons.lng(p, "id")).filter(id -> id != null).toList();
        List<JsonNode> cells = mapIds.isEmpty()
            ? List.of()
            : reads.list("spatial", "listCoverageCellsByMapIds", Jsons.args("magMapIds", mapIds));
        Map<Long, List<JsonNode>> byMap = new LinkedHashMap<>();
        for (JsonNode cell : cells) {
            Long magMapId = Jsons.lng(cell, "magMapId");
            if (magMapId != null) {
                byMap.computeIfAbsent(magMapId, k -> new ArrayList<>()).add(cell);
            }
        }

        long cellTotal = 0;
        long coveredCells = 0;
        double coveredAreaM2 = 0;
        List<Map<String, Object>> items = new ArrayList<>(products.size());
        for (JsonNode product : products) {
            Long productId = Jsons.lng(product, "id");
            List<JsonNode> own = productId == null ? List.of() : byMap.getOrDefault(productId, List.of());
            long covered = own.stream().filter(c -> {
                Integer flag = Jsons.integer(c, "covered");
                return flag != null && flag == 1;
            }).count();
            double area = own.stream()
                .filter(c -> {
                    Integer flag = Jsons.integer(c, "covered");
                    return flag != null && flag == 1;
                })
                .mapToDouble(this::cellAreaM2)
                .sum();
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", productId);
            item.put("mapCode", Jsons.text(product, "mapCode"));
            item.put("name", Jsons.text(product, "name"));
            item.put("version", Jsons.text(product, "version"));
            item.put("status", Jsons.text(product, "status"));
            item.put("resolutionM", Jsons.dbl(product, "resolutionM"));
            item.put("declaredRatio", Jsons.dbl(product, "coverageRatio"));
            item.put("cellTotal", own.size());
            item.put("cellCovered", covered);
            item.put("computedRatio", own.isEmpty() ? null : round(covered / (double) own.size(), 4));
            item.put("coveredAreaKm2", round(area / 1_000_000.0, 3));
            items.add(item);
            cellTotal += own.size();
            coveredCells += covered;
            coveredAreaM2 += area;
        }
        vo.put("available", cellTotal > 0);
        vo.put("projectId", projectId);
        vo.put("mapProductCount", products.size());
        vo.put("cellTotal", cellTotal);
        vo.put("cellCovered", coveredCells);
        vo.put("computedRatio", cellTotal == 0 ? null : round(coveredCells / (double) cellTotal, 4));
        vo.put("coveredAreaKm2", round(coveredAreaM2 / 1_000_000.0, 3));
        vo.put("mapProducts", items);
        if (cellTotal == 0) {
            vo.put("reason", "项目磁图产品暂无覆盖格点");
        }
        return vo;
    }

    private double cellAreaM2(JsonNode cell) {
        double latMin = doubleOrZero(cell, "latMin");
        double latMax = doubleOrZero(cell, "latMax");
        double lonMin = doubleOrZero(cell, "lonMin");
        double lonMax = doubleOrZero(cell, "lonMax");
        double centerLat = (latMin + latMax) / 2.0;
        double h = Math.abs(latMax - latMin) * METERS_PER_DEG_LAT;
        double w = Math.abs(lonMax - lonMin) * METERS_PER_DEG_LAT * Math.cos(Math.toRadians(centerLat));
        return h * w;
    }

    private Map<String, Object> buildAltitude(List<JsonNode> navPoints) {
        List<Double> alts = navPoints.stream()
            .map(p -> Jsons.dbl(p, "altitude"))
            .filter(v -> v != null)
            .sorted(Comparator.naturalOrder())
            .toList();
        Map<String, Object> vo = new LinkedHashMap<>();
        if (alts.isEmpty()) {
            vo.put("available", false);
            vo.put("reason", "该任务暂无高度数据（nav_result.altitude 为空）");
            return vo;
        }
        double min = alts.get(0);
        double max = alts.get(alts.size() - 1);
        double avg = alts.stream().mapToDouble(Double::doubleValue).average().orElse(0);
        vo.put("available", true);
        vo.put("count", alts.size());
        vo.put("min", round(min, 2));
        vo.put("max", round(max, 2));
        vo.put("avg", round(avg, 2));
        vo.put("p50", round(percentile(alts, 0.5), 2));
        vo.put("p95", round(percentile(alts, 0.95), 2));

        List<Map<String, Object>> bins = new ArrayList<>();
        if (max - min < 1e-6) {
            Map<String, Object> only = new LinkedHashMap<>();
            only.put("from", round(min, 2));
            only.put("to", round(max, 2));
            only.put("label", String.format("%.1f", min));
            only.put("count", alts.size());
            bins.add(only);
        } else {
            double width = (max - min) / ALTITUDE_BINS;
            int[] counts = new int[ALTITUDE_BINS];
            for (double alt : alts) {
                int idx = (int) ((alt - min) / width);
                if (idx >= ALTITUDE_BINS) {
                    idx = ALTITUDE_BINS - 1;
                }
                counts[idx]++;
            }
            for (int i = 0; i < ALTITUDE_BINS; i++) {
                double from = min + width * i;
                double to = i == ALTITUDE_BINS - 1 ? max : min + width * (i + 1);
                Map<String, Object> bin = new LinkedHashMap<>();
                bin.put("from", round(from, 2));
                bin.put("to", round(to, 2));
                bin.put("label", String.format("%.1f–%.1f", from, to));
                bin.put("count", counts[i]);
                bins.add(bin);
            }
        }
        vo.put("bins", bins);
        return vo;
    }

    private Map<String, Object> buildTrack(JsonNode mission, List<JsonNode> navPoints, double thresholdM) {
        Map<String, Object> vo = new LinkedHashMap<>();
        List<JsonNode> pts = navPoints.stream()
            .filter(p -> Jsons.dbl(p, "lat") != null && Jsons.dbl(p, "lon") != null)
            .toList();
        if (pts.isEmpty()) {
            vo.put("available", false);
            vo.put("reason", "该任务暂无有效航迹坐标（nav_result.lat/lon 为空）");
            return vo;
        }
        double lengthM = 0;
        for (int i = 1; i < pts.size(); i++) {
            lengthM += haversine(pts.get(i - 1), pts.get(i));
        }
        LocalDateTime start = Jsons.time(pts.get(0), "ts");
        LocalDateTime end = Jsons.time(pts.get(pts.size() - 1), "ts");
        Long durationSec = start != null && end != null ? Duration.between(start, end).getSeconds() : null;

        List<double[]> planned = resolvePlannedRoute(mission);
        vo.put("available", true);
        vo.put("pointCount", pts.size());
        vo.put("lengthM", round(lengthM, 1));
        vo.put("durationSec", durationSec);
        vo.put("startTs", start);
        vo.put("endTs", end);
        vo.put("plannedSource", planned.isEmpty() ? null : "mission.route/mission_plan.route_json");
        vo.put("planned", toCoordList(planned));
        vo.put("actual", toCoordList(sampleNav(pts, TRACK_POINTS)));
        if (planned.size() < 2) {
            vo.put("deviation", null);
            vo.put("deviationReason", "任务无规划航线（mission.route 与 mission_plan.route_json 均为空）");
        } else {
            double gapM = centerGapM(pts, planned);
            if (gapM > PLAN_TRACK_TOLERANCE_M) {
                vo.put("plannedMismatch", true);
                vo.put("plannedGapM", round(gapM, 1));
                vo.put("deviation", null);
                vo.put("deviationReason", "规划航线与实际航迹不在同一区域（中心相距约 "
                    + Math.round(gapM / 1000.0) + " km），疑似规划数据与执行任务不匹配，请核对航线规划");
            } else {
                vo.put("plannedMismatch", false);
                vo.put("deviation", computeDeviation(pts, planned, thresholdM));
            }
        }
        return vo;
    }

    private boolean isPlanNearTrack(String plannedJson, JsonNode stat) {
        List<double[]> planned = parseLineString(plannedJson);
        if (planned.size() < 2 || stat == null) {
            return false;
        }
        double navLat = (doubleOrZero(stat, "minLat") + doubleOrZero(stat, "maxLat")) / 2.0;
        double navLon = (doubleOrZero(stat, "minLon") + doubleOrZero(stat, "maxLon")) / 2.0;
        double[] planCenter = bboxCenter(planned);
        return distanceMeters(navLat, navLon, planCenter[1], planCenter[0]) <= PLAN_TRACK_TOLERANCE_M;
    }

    private double centerGapM(List<JsonNode> pts, List<double[]> planned) {
        double minLat = Double.MAX_VALUE;
        double maxLat = -Double.MAX_VALUE;
        double minLon = Double.MAX_VALUE;
        double maxLon = -Double.MAX_VALUE;
        for (JsonNode p : pts) {
            double lat = doubleOrZero(p, "lat");
            double lon = doubleOrZero(p, "lon");
            minLat = Math.min(minLat, lat);
            maxLat = Math.max(maxLat, lat);
            minLon = Math.min(minLon, lon);
            maxLon = Math.max(maxLon, lon);
        }
        double[] planCenter = bboxCenter(planned);
        return distanceMeters((minLat + maxLat) / 2.0, (minLon + maxLon) / 2.0, planCenter[1], planCenter[0]);
    }

    private static double[] bboxCenter(List<double[]> coords) {
        double minLon = Double.MAX_VALUE;
        double maxLon = -Double.MAX_VALUE;
        double minLat = Double.MAX_VALUE;
        double maxLat = -Double.MAX_VALUE;
        for (double[] c : coords) {
            minLon = Math.min(minLon, c[0]);
            maxLon = Math.max(maxLon, c[0]);
            minLat = Math.min(minLat, c[1]);
            maxLat = Math.max(maxLat, c[1]);
        }
        return new double[] {(minLon + maxLon) / 2.0, (minLat + maxLat) / 2.0};
    }

    private static double distanceMeters(double lat1, double lon1, double lat2, double lon2) {
        double p1 = Math.toRadians(lat1);
        double p2 = Math.toRadians(lat2);
        double dLat = p2 - p1;
        double dLon = Math.toRadians(lon2 - lon1);
        double h = Math.sin(dLat / 2) * Math.sin(dLat / 2)
            + Math.cos(p1) * Math.cos(p2) * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * 6_371_000.0 * Math.asin(Math.min(1, Math.sqrt(h)));
    }

    private List<double[]> resolvePlannedRoute(JsonNode mission) {
        List<double[]> coords = parseLineString(Jsons.text(mission, "route"));
        if (coords.size() >= 2) {
            return coords;
        }
        JsonNode plan = reads.one("mission", "findPlanByMissionId", Jsons.args("missionId", Jsons.lng(mission, "id")));
        if (plan == null || !plan.isObject()) {
            return List.of();
        }
        List<double[]> fromPlan = parseLineString(Jsons.text(plan, "routeJson"));
        return fromPlan.size() >= 2 ? fromPlan : List.of();
    }

    private Map<String, Object> computeDeviation(List<JsonNode> pts, List<double[]> planned, double thresholdM) {
        List<Double> distances = new ArrayList<>(pts.size());
        int overLimit = 0;
        double sum = 0;
        double max = 0;
        for (JsonNode p : pts) {
            double d = distanceToPolyline(doubleOrZero(p, "lat"), doubleOrZero(p, "lon"), planned);
            distances.add(d);
            sum += d;
            max = Math.max(max, d);
            if (d > thresholdM) {
                overLimit++;
            }
        }
        distances.sort(Comparator.naturalOrder());
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("thresholdM", round(thresholdM, 1));
        vo.put("sampleCount", distances.size());
        vo.put("maxM", round(max, 1));
        vo.put("meanM", round(sum / distances.size(), 1));
        vo.put("p95M", round(percentile(distances, 0.95), 1));
        vo.put("overLimitCount", overLimit);
        vo.put("overLimitRatio", round(overLimit / (double) distances.size(), 4));
        return vo;
    }

    private double distanceToPolyline(double lat, double lon, List<double[]> line) {
        double mPerLat = METERS_PER_DEG_LAT;
        double mPerLon = METERS_PER_DEG_LAT * Math.cos(Math.toRadians(lat));
        double best = Double.MAX_VALUE;
        for (int i = 1; i < line.size(); i++) {
            double[] a = line.get(i - 1);
            double[] b = line.get(i);
            double ax = (a[0] - lon) * mPerLon;
            double ay = (a[1] - lat) * mPerLat;
            double bx = (b[0] - lon) * mPerLon;
            double by = (b[1] - lat) * mPerLat;
            double dx = bx - ax;
            double dy = by - ay;
            double len2 = dx * dx + dy * dy;
            double t = len2 <= 0 ? 0 : Math.max(0, Math.min(1, -(ax * dx + ay * dy) / len2));
            double px = ax + t * dx;
            double py = ay + t * dy;
            best = Math.min(best, Math.sqrt(px * px + py * py));
        }
        return best == Double.MAX_VALUE ? 0 : best;
    }

    private List<double[]> parseLineString(String geojson) {
        if (StringUtils.isBlank(geojson)) {
            return List.of();
        }
        try {
            JsonNode root = objectMapper.readTree(geojson);
            JsonNode coordinates = root.path("coordinates");
            if (!coordinates.isArray()) {
                return List.of();
            }
            List<double[]> out = new ArrayList<>(coordinates.size());
            for (JsonNode node : coordinates) {
                if (node.isArray() && node.size() >= 2 && node.get(0).isNumber() && node.get(1).isNumber()) {
                    out.add(new double[] {node.get(0).asDouble(), node.get(1).asDouble()});
                }
            }
            return out;
        } catch (Exception e) {
            return List.of();
        }
    }

    private List<JsonNode> sampleNav(List<JsonNode> pts, int max) {
        if (pts.size() <= max) {
            return pts;
        }
        int step = Math.max(1, (int) Math.ceil(pts.size() / (double) max));
        List<JsonNode> out = new ArrayList<>(max);
        for (int i = 0; i < pts.size(); i += step) {
            out.add(pts.get(i));
        }
        JsonNode last = pts.get(pts.size() - 1);
        if (out.get(out.size() - 1) != last) {
            out.add(last);
        }
        return out;
    }

    private List<List<Double>> toCoordList(List<?> raw) {
        List<List<Double>> out = new ArrayList<>(raw.size());
        for (Object item : raw) {
            if (item instanceof JsonNode p) {
                Double lon = Jsons.dbl(p, "lon");
                Double lat = Jsons.dbl(p, "lat");
                if (lon != null && lat != null) {
                    out.add(List.of(round(lon, 6), round(lat, 6)));
                }
            } else if (item instanceof double[] arr && arr.length >= 2) {
                out.add(List.of(round(arr[0], 6), round(arr[1], 6)));
            }
        }
        return out;
    }

    private static double haversine(JsonNode a, JsonNode b) {
        double lat1 = Math.toRadians(doubleOrZero(a, "lat"));
        double lat2 = Math.toRadians(doubleOrZero(b, "lat"));
        double dLat = lat2 - lat1;
        double dLon = Math.toRadians(doubleOrZero(b, "lon") - doubleOrZero(a, "lon"));
        double h = Math.sin(dLat / 2) * Math.sin(dLat / 2)
            + Math.cos(lat1) * Math.cos(lat2) * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * 6_371_000.0 * Math.asin(Math.min(1, Math.sqrt(h)));
    }

    private static double percentile(List<Double> sorted, double p) {
        if (sorted.isEmpty()) {
            return 0;
        }
        int idx = (int) Math.ceil(p * sorted.size()) - 1;
        return sorted.get(Math.max(0, Math.min(sorted.size() - 1, idx)));
    }

    private static double doubleOrZero(JsonNode node, String field) {
        Double value = Jsons.dbl(node, field);
        return value == null ? 0 : value;
    }

    private static long longOrZero(JsonNode node, String field) {
        Long value = Jsons.lng(node, field);
        return value == null ? 0L : value;
    }

    private static double round(double v, int scale) {
        if (!Double.isFinite(v)) {
            return 0;
        }
        double factor = Math.pow(10, scale);
        return Math.round(v * factor) / factor;
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(v, max));
    }
}
