package org.mag.biz.service;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import org.mag.biz.support.Jsons;
import org.mag.domain.vo.MagDashboardKpiVo;
import org.mag.domain.vo.MagDashboardSituationVo;
import org.mag.domain.vo.MagDashboardTodoVo;
import org.mag.framework.mybatis.mapper.MagPageMapper;
import org.mag.remote.DomainReadClient;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 工作台指标/待办/地图叠加。计数和列表都向领域进程查询。
 */
@Service
@RequiredArgsConstructor
public class MagDashboardService {

    private static final List<String> ONLINE = List.of("ONLINE", "BUSY", "UPDATING", "FAULT");
    /** 在线可用：不含 FAULT —— 故障设备不应出现在「可用」口径里 */
    private static final Set<String> USABLE = Set.of("ONLINE", "BUSY", "UPDATING");
    private static final List<String> ACTIVE_ROUTE_STATUS =
        List.of("EXECUTING", "PUBLISHED", "DISPATCHING", "PAUSED");

    /** 状态分布按业务流转顺序展示，而不是按计数排序 —— 顺序本身就是业务语义 */
    private static final List<String> MISSION_ORDER = List.of(
        "DRAFT", "PENDING_REVIEW", "APPROVED", "PUBLISHED", "DISPATCHED", "ACKED",
        "EXECUTING", "SAMPLING", "PAUSED", "COMPLETED", "REJECTED", "CANCELLED", "FAILED");
    private static final List<String> DEVICE_ORDER = List.of(
        "ONLINE", "BUSY", "UPDATING", "FAULT", "OFFLINE", "REGISTERED");
    private static final List<String> JOB_ORDER = List.of(
        "PENDING", "QUEUED", "RUNNING", "RETRYING", "SUCCEEDED", "FAILED", "ABORTED");

    private static final int TREND_DAYS = 7;

    private final DomainReadClient reads;
    private final MagPageMapper pageMapper;

    public MagDashboardKpiVo loadKpi(Long projectId) {
        MagDashboardKpiVo vo = new MagDashboardKpiVo();
        vo.setProjectId(projectId);
        vo.setOnlineDevices(reads.integer("device", "countOnlineScoped",
            Jsons.args("tenantId", projectId, "onlineStatuses", ONLINE)));
        vo.setExecutingMissions(reads.integer("mission", "countScopedByStatus",
            Jsons.args("projectId", projectId, "status", "EXECUTING")));
        vo.setPendingReview(reads.integer("mission", "countScopedByStatus",
            Jsons.args("projectId", projectId, "status", "PENDING_REVIEW")));
        vo.setOpenAlarms(reads.integer("alarm", "countOpen", Jsons.args()));
        return vo;
    }

    /**
     * 首页作业态势：一次请求聚合今日态势、当前态 KPI、三类状态分布、近 7 日趋势、
     * 最近出图产品、失败作业与待办。
     */
    public MagDashboardSituationVo loadSituation(Long projectId) {
        MagDashboardSituationVo vo = new MagDashboardSituationVo();
        vo.setProjectId(projectId);
        vo.setGeneratedAt(LocalDateTime.now());

        List<MagDashboardSituationVo.CodeCount> missionStatus = counts("mission", "countByStatus");
        List<MagDashboardSituationVo.CodeCount> deviceStatus = counts("device", "countByOnlineStatus");
        List<MagDashboardSituationVo.CodeCount> jobStatus = counts("product", "countJobByStatus");
        List<MagDashboardSituationVo.CodeCount> mapStatus = counts("product", "countMapByStatus");

        vo.setMissionStatus(order(missionStatus, MISSION_ORDER));
        vo.setDeviceStatus(order(deviceStatus, DEVICE_ORDER));
        vo.setProdJobStatus(order(jobStatus, JOB_ORDER));

        LocalDateTime dayStart = LocalDate.now().atStartOfDay();
        String from = dayStart.toString();

        MagDashboardSituationVo.Today today = vo.getToday();
        today.setSorties(reads.integer("stream", "countSortiesSince", Jsons.args("from", from)));
        today.setFrames(reads.integer("stream", "countFramesSince", Jsons.args("from", from)));
        today.setJobsDone(reads.integer("product", "countJobsDoneSince", Jsons.args("from", from)));
        LocalDateTime last = Jsons.time(reads.one("stream", "findLastFrameAt", Jsons.args()));
        today.setLastTelemetryAt(last);
        today.setMinutesSinceTelemetry(
            last == null ? -1L : Duration.between(last, LocalDateTime.now()).toMinutes());

        vo.setTrend(buildTrend(TREND_DAYS));

        MagDashboardSituationVo.Kpi kpi = vo.getKpi();
        kpi.setDeviceTotal(total(deviceStatus));
        kpi.setDeviceOnline(sum(deviceStatus, USABLE));
        kpi.setDeviceBusy(count(deviceStatus, "BUSY"));
        kpi.setDeviceFault(count(deviceStatus, "FAULT"));
        kpi.setMissionTotal(total(missionStatus));
        kpi.setMissionExecuting(count(missionStatus, "EXECUTING"));
        kpi.setMissionPendingReview(count(missionStatus, "PENDING_REVIEW"));
        kpi.setJobFailed(count(jobStatus, "FAILED") + count(jobStatus, "ABORTED"));
        kpi.setJobRunning(count(jobStatus, "RUNNING") + count(jobStatus, "RETRYING"));
        kpi.setMapProductTotal(total(mapStatus));
        kpi.setMapProductCurrent(count(mapStatus, "CURRENT") + count(mapStatus, "RELEASED"));
        kpi.setOpenAlarms(reads.integer("alarm", "countOpen", Jsons.args()));

        vo.setRecentProducts(reads.list("product", "listMapProductsRecent", Jsons.args("limit", 6)).stream()
            .map(this::toProductBrief).collect(Collectors.toList()));
        vo.setFailedJobs(reads.list("product", "listFailedRecent", Jsons.args("limit", 5)).stream()
            .map(this::toJobBrief).collect(Collectors.toList()));
        vo.setTodos(loadTodos(projectId));
        return vo;
    }

    /** 补齐无数据日：趋势图不能因为某天没飞就把轴压短，缺口本身是要看见的信息 */
    private List<MagDashboardSituationVo.DayPoint> buildTrend(int days) {
        LocalDate from = LocalDate.now().minusDays(days - 1L);
        Map<String, Integer> byDay = new LinkedHashMap<>();
        for (JsonNode row : reads.list("stream", "countFramesByDay", Jsons.args("from", from.atStartOfDay().toString()))) {
            String day = Jsons.text(row, "day");
            if (day != null) {
                Integer frames = Jsons.integer(row, "frames");
                byDay.put(day, frames == null ? 0 : frames);
            }
        }

        List<MagDashboardSituationVo.DayPoint> trend = new ArrayList<>(days);
        for (int i = 0; i < days; i++) {
            String day = from.plusDays(i).toString();
            MagDashboardSituationVo.DayPoint p = new MagDashboardSituationVo.DayPoint();
            p.setDay(day);
            p.setFrames(byDay.getOrDefault(day, 0));
            trend.add(p);
        }
        return trend;
    }

    private List<MagDashboardSituationVo.CodeCount> counts(String domain, String op) {
        List<MagDashboardSituationVo.CodeCount> out = new ArrayList<>();
        for (JsonNode row : reads.list(domain, op, Jsons.args())) {
            MagDashboardSituationVo.CodeCount item = new MagDashboardSituationVo.CodeCount();
            item.setCode(Jsons.text(row, "code"));
            Integer cnt = Jsons.integer(row, "cnt");
            item.setCnt(cnt == null ? 0 : cnt);
            out.add(item);
        }
        return out;
    }

    private List<MagDashboardSituationVo.CodeCount> order(
        List<MagDashboardSituationVo.CodeCount> rows, List<String> preferred) {
        Map<String, MagDashboardSituationVo.CodeCount> byCode = rows.stream()
            .filter(r -> r.getCode() != null)
            .collect(Collectors.toMap(MagDashboardSituationVo.CodeCount::getCode,
                Function.identity(), (a, b) -> a, LinkedHashMap::new));
        List<MagDashboardSituationVo.CodeCount> ordered = new ArrayList<>();
        for (String code : preferred) {
            MagDashboardSituationVo.CodeCount row = byCode.remove(code);
            if (row != null) {
                ordered.add(row);
            }
        }
        ordered.addAll(byCode.values());
        return ordered;
    }

    private int count(List<MagDashboardSituationVo.CodeCount> rows, String code) {
        return rows.stream().filter(r -> code.equals(r.getCode()))
            .mapToInt(r -> r.getCnt() == null ? 0 : r.getCnt()).sum();
    }

    private int sum(List<MagDashboardSituationVo.CodeCount> rows, Set<String> codes) {
        return rows.stream().filter(r -> codes.contains(r.getCode()))
            .mapToInt(r -> r.getCnt() == null ? 0 : r.getCnt()).sum();
    }

    private int total(List<MagDashboardSituationVo.CodeCount> rows) {
        return rows.stream().mapToInt(r -> r.getCnt() == null ? 0 : r.getCnt()).sum();
    }

    private MagDashboardSituationVo.ProductBrief toProductBrief(JsonNode p) {
        MagDashboardSituationVo.ProductBrief b = new MagDashboardSituationVo.ProductBrief();
        b.setId(Jsons.lng(p, "id"));
        b.setMapCode(Jsons.text(p, "mapCode"));
        b.setName(Jsons.text(p, "name"));
        b.setVersion(Jsons.text(p, "version"));
        b.setStatus(Jsons.text(p, "status"));
        b.setCoverageRatio(Jsons.dbl(p, "coverageRatio"));
        b.setResolutionM(Jsons.dbl(p, "resolutionM"));
        b.setPublishedAt(Jsons.time(p, "publishedAt"));
        b.setCreatedAt(Jsons.time(p, "createdAt"));
        return b;
    }

    private MagDashboardSituationVo.JobBrief toJobBrief(JsonNode job) {
        MagDashboardSituationVo.JobBrief b = new MagDashboardSituationVo.JobBrief();
        b.setId(Jsons.lng(job, "id"));
        b.setSourceBatch(Jsons.text(job, "sourceBatch"));
        b.setStage(Jsons.text(job, "stage"));
        b.setStatus(Jsons.text(job, "status"));
        b.setProgress(Jsons.integer(job, "progress"));
        b.setRetryCount(Jsons.integer(job, "retryCount"));
        b.setErrorMsg(Jsons.text(job, "errorMsg"));
        b.setUpdatedAt(Jsons.time(job, "updatedAt"));
        return b;
    }

    public List<MagDashboardTodoVo> loadTodos(Long projectId) {
        List<MagDashboardTodoVo> todos = new ArrayList<>();

        for (JsonNode m : reads.list("mission", "listScopedByStatus",
            Jsons.args("projectId", projectId, "status", "PENDING_REVIEW", "limit", 5))) {
            MagDashboardTodoVo t = new MagDashboardTodoVo();
            t.setId("review-" + Jsons.lng(m, "id"));
            t.setText("审核任务 " + Jsons.text(m, "code") + " · " + Jsons.text(m, "name"));
            t.setColor("var(--yellow)");
            t.setActionView("tasks");
            t.setActionFilter("待审核");
            t.setDone(false);
            todos.add(t);
        }

        for (JsonNode job : reads.list("product", "listFailedRecent", Jsons.args("limit", 3))) {
            MagDashboardTodoVo t = new MagDashboardTodoVo();
            String batch = Jsons.text(job, "sourceBatch");
            t.setId("prod-" + Jsons.lng(job, "id"));
            t.setText("生产任务 " + (batch != null ? batch : Jsons.lng(job, "id")) + " 处理失败");
            t.setColor("var(--red)");
            t.setActionView("production");
            t.setDone(false);
            todos.add(t);
        }

        for (JsonNode a : reads.list("alarm", "listOpenRecent", Jsons.args("limit", 3))) {
            MagDashboardTodoVo t = new MagDashboardTodoVo();
            t.setId("alarm-" + Jsons.lng(a, "id"));
            t.setText("处理告警 · " + Jsons.text(a, "message"));
            t.setColor("critical".equals(Jsons.text(a, "level")) ? "var(--red)" : "var(--yellow)");
            t.setActionView("alerts");
            t.setDone(false);
            todos.add(t);
        }
        return todos;
    }

    public Map<String, Object> loadMapOverlay(Long projectId) {
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("spatials", reads.list("spatial", "listActiveByProject", Jsons.args("projectId", projectId, "limit", 500)));
        vo.put("activeRoutes", reads.list("mission", "listScopedActiveRoutes",
            Jsons.args("projectId", projectId, "statuses", ACTIVE_ROUTE_STATUS, "limit", 100)));
        vo.put("onlineDevices", reads.list("device", "listScopedByOnlineStatus",
            Jsons.args("onlineStatuses", ONLINE, "limit", 100)));
        vo.put("coverageCells", reads.list("spatial", "listCoverageCells", Jsons.args("limit", 2000)));
        return vo;
    }

    public Map<String, Object> throughputTrend() {
        List<Map<String, Object>> ops = pageMapper.selectOpsMetrics();
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("telemetry", seriesByMetricType(ops, "cpu", 24));
        vo.put("gateway", seriesByMetricType(ops, "health", 24));
        return vo;
    }

    private static List<Double> seriesByMetricType(List<Map<String, Object>> ops, String metricType, int n) {
        List<Double> raw = new ArrayList<>();
        if (ops != null) {
            for (Map<String, Object> row : ops) {
                if (!metricType.equalsIgnoreCase(String.valueOf(row.get("metric_type")))) {
                    continue;
                }
                raw.add(toDouble(row.get("value")) / 100.0);
            }
        }
        List<Double> out = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            out.add(raw.isEmpty() ? 0.25 : raw.get(i % raw.size()));
        }
        return out;
    }

    private static double toDouble(Object v) {
        if (v instanceof Number num) {
            return num.doubleValue();
        }
        try {
            return v == null ? 0.0 : Double.parseDouble(String.valueOf(v));
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }
}
