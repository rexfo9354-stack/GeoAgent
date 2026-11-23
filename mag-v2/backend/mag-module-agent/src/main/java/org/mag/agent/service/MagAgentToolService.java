package org.mag.agent.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.mag.agent.gis.GeoJsonAnchor;
import org.mag.biz.service.MagDashboardService;
import org.mag.biz.support.Jsons;
import org.mag.common.core.exception.ServiceException;
import org.mag.common.sensitive.MagSnMask;
import org.mag.domain.vo.MagDashboardKpiVo;
import org.mag.remote.DomainReadClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Agent 工具实现。只读走领域进程。确认票留在本进程，下发打到 mag-mission-service。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MagAgentToolService {

    private static final Set<String> ONLINE = Set.of("ONLINE", "BUSY", "UPDATING", "FAULT");
    private static final String MISSION_KEY_HEADER = "X-Mag-Mission-Key";

    private final DomainReadClient reads;
    private final MagAgentConfirmStore confirmStore;
    private final MagDashboardService dashboardService;
    private final RestTemplate magRestTemplate;
    private final ObjectMapper objectMapper;

    @Value("${mag.mission.base-url:http://127.0.0.1:8087}")
    private String missionBaseUrl;

    @Value("${mag.mission.internal-key:}")
    private String missionInternalKey;

    public List<Map<String, Object>> listDevices(int limit) {
        return listDevices(limit, true);
    }

    public List<Map<String, Object>> listDevices(int limit, boolean bypassAcl) {
        int lim = clamp(limit);
        List<Map<String, Object>> out = new ArrayList<>();
        for (JsonNode d : reads.list("device", "listActiveScoped", Jsons.args("limit", lim, "bypassAcl", bypassAcl))) {
            out.add(summarizeDevice(d));
        }
        return out;
    }

    public List<Map<String, Object>> listMissions(int limit) {
        return listMissions(limit, true);
    }

    public List<Map<String, Object>> listMissions(int limit, boolean bypassAcl) {
        int lim = clamp(limit);
        List<Map<String, Object>> out = new ArrayList<>();
        for (JsonNode miss : reads.list("mission", "listScopedRecent",
            Jsons.args("projectId", null, "limit", lim, "bypassAcl", bypassAcl))) {
            out.add(summarize(miss));
        }
        return out;
    }

    public Map<String, Object> getMission(Long id) {
        return getMission(id, true);
    }

    public Map<String, Object> getMission(Long id, boolean bypassAcl) {
        JsonNode miss = reads.one("mission", "findScopedById", Jsons.args("id", id, "bypassAcl", bypassAcl));
        if (miss == null || !miss.isObject()) {
            throw new ServiceException("任务不存在: " + id);
        }
        return summarize(miss);
    }

    public Map<String, Object> prepareDispatch(Long missionId) {
        JsonNode miss = reads.one("mission", "findScopedById", Jsons.args("id", missionId));
        if (miss == null || !miss.isObject()) {
            throw new ServiceException("任务不存在: " + missionId);
        }
        String status = Jsons.text(miss, "status");
        if (!"PUBLISHED".equals(status)) {
            throw new ServiceException("仅已发布（PUBLISHED）的飞行任务可申请下发，当前=" + status);
        }
        String confirmId = confirmStore.issue("DISPATCH", missionId);
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("confirmId", confirmId);
        vo.put("action", "DISPATCH");
        vo.put("expiresInSec", confirmStore.ttlSec());
        vo.put("mission", summarize(miss));
        vo.put("humanConfirmRequired", true);
        vo.put("hint", "调用 executeDispatch 时必须 confirmed=true 且携带本 confirmId");
        log.info("agent prepare dispatch missionId={} confirmId={}", missionId, confirmId);
        return vo;
    }

    public Map<String, Object> executeDispatch(String confirmId, boolean confirmed) {
        if (!confirmed) {
            throw new ServiceException("高风险动作需要 confirmed=true");
        }
        Long missionId = confirmStore.consume(confirmId, "DISPATCH");
        if (missionId == null) {
            throw new ServiceException("确认票无效或已过期");
        }
        JsonNode after = dispatchRemote(missionId);
        log.info("agent execute dispatch missionId={} -> {} via mission-service", missionId, Jsons.text(after, "status"));
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("ok", true);
        vo.put("mission", summarize(after));
        return vo;
    }

    private JsonNode dispatchRemote(Long missionId) {
        if (!StringUtils.hasText(missionInternalKey)) {
            throw new ServiceException("任务下发未配置 mag.mission.internal-key");
        }
        String base = missionBaseUrl.endsWith("/")
            ? missionBaseUrl.substring(0, missionBaseUrl.length() - 1)
            : missionBaseUrl;
        String url = base + "/mag/mission/" + missionId + "/dispatch";
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set(MISSION_KEY_HEADER, missionInternalKey);
        try {
            ResponseEntity<String> response = magRestTemplate.postForEntity(url, new HttpEntity<>("{}", headers), String.class);
            JsonNode root = objectMapper.readTree(response.getBody() == null ? "" : response.getBody());
            int code = root.path("code").asInt(500);
            if (code != 200) {
                String msg = root.path("msg").asText("");
                throw new ServiceException(StringUtils.hasText(msg) ? msg : "任务下发失败");
            }
        } catch (ServiceException e) {
            throw e;
        } catch (RestClientException e) {
            log.warn("mission dispatch call failed missionId={} : {}", missionId, e.toString());
            throw new ServiceException("任务服务不可用");
        } catch (Exception e) {
            log.warn("mission dispatch response unreadable missionId={}", missionId);
            throw new ServiceException("任务下发失败");
        }
        JsonNode after = reads.one("mission", "findScopedById", Jsons.args("id", missionId));
        if (after == null || !after.isObject()) {
            throw new ServiceException("任务不存在: " + missionId);
        }
        return after;
    }

    public Map<String, Object> kpiSnapshot(boolean bypassAcl) {
        MagDashboardKpiVo k = dashboardService.loadKpi(null);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("onlineDevices", k.getOnlineDevices() == null ? 0 : k.getOnlineDevices());
        m.put("executingMissions", k.getExecutingMissions() == null ? 0 : k.getExecutingMissions());
        m.put("pendingReview", k.getPendingReview() == null ? 0 : k.getPendingReview());
        m.put("openAlarms", k.getOpenAlarms() == null ? 0 : k.getOpenAlarms());
        return m;
    }

    /**
     * 值班研判快照：KPI + 非在线设备 + 开告警 + 待审/执行中任务。只读聚合，不下发任务。
     */
    public Map<String, Object> dutyBriefing(int limit, boolean bypassAcl) {
        int lim = clamp(limit);
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("generatedAt", OffsetDateTime.now().toString());
        vo.put("kpi", kpiSnapshot(bypassAcl));

        List<Map<String, Object>> attention = new ArrayList<>();
        for (JsonNode d : reads.list("device", "listActiveScoped", Jsons.args("limit", 200))) {
            if (isOnline(d)) {
                continue;
            }
            attention.add(summarizeDevice(d));
            if (attention.size() >= lim) {
                break;
            }
        }
        vo.put("attentionDevices", attention);
        vo.put("openAlarms", listOpenAlarms(lim, bypassAcl));
        vo.put("pendingReviewMissions", listMissionsByStatus("PENDING_REVIEW", lim));
        vo.put("executingMissions", listMissionsByStatus("EXECUTING", lim));
        vo.put("humanConfirmRequired", true);
        vo.put("hint", "数字均来自 MAG 台账。对话侧不能下发，请到 http://127.0.0.1:8092/pp/tasks 人工确认。");
        return vo;
    }

    /**
     * 单台设备研判：台账 + 在线判定 + 开告警 + 当前任务码 + 放飞阻断原因。只读。
     */
    public Map<String, Object> deviceInspect(Long deviceId, String sn, boolean bypassAcl) {
        JsonNode d = resolveDevice(deviceId, sn);
        Long id = Jsons.lng(d, "id");
        List<Map<String, Object>> alarms = openAlarmsForDevice(id);
        JsonNode active = reads.one("mission", "mapActiveDeviceTaskCodes", Jsons.args());
        String missionCode = null;
        if (active != null && id != null) {
            JsonNode code = active.get(String.valueOf(id));
            if (code != null && !code.isNull()) {
                missionCode = code.asText();
            }
        }
        boolean online = isOnline(d);
        List<String> blockers = new ArrayList<>();
        if (!online) {
            blockers.add("offline");
        }
        if (!alarms.isEmpty()) {
            blockers.add("open_alarm");
        }
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("device", summarizeDevice(d));
        vo.put("online", online);
        vo.put("activeMissionCode", missionCode);
        vo.put("openAlarms", alarms);
        vo.put("flyEligible", blockers.isEmpty());
        vo.put("blockers", blockers);
        vo.put("hint", "不可放飞时只列原因；下发请到 http://127.0.0.1:8092/pp/tasks 人工确认。");
        return vo;
    }

    /**
     * 空间对象查询。objectId 优先；否则按关键字（名称/编码/类型/禁飞、航线等别名）检索。
     * 返回不含原始几何大字段，只给前端定位用的中心与范围。
     */
    public List<Map<String, Object>> querySpatial(Long objectId, String keyword, int limit) {
        List<Map<String, Object>> out = new ArrayList<>();
        if (objectId != null) {
            JsonNode one = reads.one("spatial", "findById", Jsons.args("id", objectId));
            if (one != null && one.isObject()) {
                out.add(summarizeSpatial(one));
            }
            return out;
        }
        String kw = keyword == null ? "" : keyword.trim();
        for (JsonNode row : reads.list("spatial", "search", Jsons.args("keyword", kw, "limit", clamp(limit)))) {
            out.add(summarizeSpatial(row));
        }
        return out;
    }

    public List<Map<String, Object>> listOpenAlarms(int limit, boolean bypassAcl) {
        int lim = clamp(limit);
        List<Map<String, Object>> out = new ArrayList<>();
        for (JsonNode a : reads.list("alarm", "listOpenRecent", Jsons.args("limit", lim, "bypassAcl", bypassAcl))) {
            out.add(summarizeAlarm(a));
        }
        return out;
    }

    private static Map<String, Object> summarize(JsonNode miss) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", Jsons.lng(miss, "id"));
        m.put("code", Jsons.text(miss, "code"));
        m.put("name", Jsons.text(miss, "name"));
        m.put("status", Jsons.text(miss, "status"));
        m.put("missionType", Jsons.text(miss, "missionType"));
        m.put("progress", Jsons.integer(miss, "progress"));
        return m;
    }

    private List<Map<String, Object>> listMissionsByStatus(String status, int limit) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (JsonNode miss : reads.list("mission", "listScopedByStatus",
            Jsons.args("projectId", null, "status", status, "limit", limit))) {
            out.add(summarize(miss));
        }
        return out;
    }

    private JsonNode resolveDevice(Long deviceId, String sn) {
        JsonNode d;
        if (deviceId != null) {
            d = reads.one("device", "findScopedById", Jsons.args("id", deviceId));
        } else if (sn != null && !sn.isBlank()) {
            d = reads.one("device", "findScopedBySn", Jsons.args("sn", sn.trim()));
        } else {
            throw new ServiceException("deviceId 或 sn 至少填一项");
        }
        if (d == null || !d.isObject()) {
            throw new ServiceException("设备不存在: " + (deviceId != null ? deviceId : sn));
        }
        return d;
    }

    private List<Map<String, Object>> openAlarmsForDevice(Long deviceId) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (JsonNode a : reads.list("alarm", "listOpenByDevice", Jsons.args("deviceId", deviceId, "limit", 20))) {
            out.add(summarizeAlarm(a));
        }
        return out;
    }

    private static boolean isOnline(JsonNode d) {
        String status = Jsons.text(d, "onlineStatus");
        return status != null && ONLINE.contains(status);
    }

    private static Map<String, Object> summarizeDevice(JsonNode d) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", Jsons.lng(d, "id"));
        m.put("sn", MagSnMask.mask(Jsons.text(d, "sn")));
        m.put("model", Jsons.text(d, "model"));
        m.put("onlineStatus", Jsons.text(d, "onlineStatus"));
        m.put("status", Jsons.text(d, "status"));
        m.put("lastSeen", Jsons.text(d, "lastSeen"));
        m.put("battery", Jsons.dbl(d, "battery"));
        m.put("signalQuality", Jsons.integer(d, "signalQuality"));
        return m;
    }

    private static Map<String, Object> summarizeSpatial(JsonNode row) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", Jsons.lng(row, "id"));
        m.put("name", Jsons.text(row, "name"));
        m.put("code", Jsons.text(row, "code"));
        m.put("objType", Jsons.text(row, "objType"));
        m.put("status", Jsons.text(row, "status"));
        GeoJsonAnchor.Anchor anchor = GeoJsonAnchor.fromGeoJson(Jsons.text(row, "geometry"));
        if (anchor != null) {
            m.put("center", List.of(anchor.lon(), anchor.lat()));
            m.put("bbox", anchor.bbox());
        }
        return m;
    }

    private static Map<String, Object> summarizeAlarm(JsonNode a) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", Jsons.lng(a, "id"));
        m.put("level", Jsons.text(a, "level"));
        m.put("alarmType", Jsons.text(a, "alarmType"));
        m.put("message", Jsons.text(a, "message"));
        m.put("status", Jsons.text(a, "status"));
        m.put("deviceId", Jsons.lng(a, "deviceId"));
        m.put("missionId", Jsons.lng(a, "missionId"));
        return m;
    }

    private static int clamp(int limit) {
        if (limit <= 0) {
            return 20;
        }
        return Math.min(limit, 100);
    }
}
