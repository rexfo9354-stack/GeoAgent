package org.mag.agentsvc.tools;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.mag.agentsvc.client.MagPlatformToolClient;
import org.mag.agentsvc.dialog.MagDialogStateMachine;
import org.mag.agentsvc.gis.GisSceneCommandContext;
import org.mag.agentsvc.gis.GisSceneCommandService;
import org.mag.agentsvc.gis.GisSceneCommandType;
import org.mag.agentsvc.security.MagUntrusted;
import org.mag.agentsvc.service.MagAgentBudgetService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 平台工具实现。{@code @Tool} 挂在 {@link PlatformToolCatalog} 的单个方法对象上，
 * 应用白名单可以按方法名挂载，而不是整类暴露。
 * list 类 limit 服务端钳制；返回值包 {@code <untrusted_data>} 后再交给模型。
 */
@Component
public class PlatformTools {

    private final MagPlatformToolClient platform;
    private final ObjectProvider<MagDialogStateMachine> dialogProvider;
    private final GisSceneCommandService gisSceneCommandService;
    private final MagAgentBudgetService budget;
    private final ObjectMapper objectMapper;
    private final int maxListLimit;

    public PlatformTools(MagPlatformToolClient platform,
                         ObjectProvider<MagDialogStateMachine> dialogProvider,
                         GisSceneCommandService gisSceneCommandService,
                         MagAgentBudgetService budget,
                         ObjectMapper objectMapper,
                         @Value("${mag.agent.tools.max-list-limit:50}") int maxListLimit) {
        this.platform = platform;
        this.dialogProvider = dialogProvider;
        this.gisSceneCommandService = gisSceneCommandService;
        this.budget = budget;
        this.objectMapper = objectMapper;
        this.maxListLimit = Math.max(1, maxListLimit);
    }

    public int clampLimit(int limit) {
        if (limit <= 0) {
            return Math.min(20, maxListLimit);
        }
        return Math.min(limit, maxListLimit);
    }

    /** LC4j @Tool 用：JSON + 不可信边界 */
    public String listDevicesForModel(int limit) {
        return wrapJson(listDevices(limit));
    }

    public String inspectDeviceForModel(Long deviceId, String sn) {
        return wrapJson(inspectDevice(deviceId, sn));
    }

    public String listMissionsForModel(int limit) {
        return wrapJson(listMissions(limit));
    }

    public String getMissionForModel(long missionId) {
        return wrapJson(getMission(missionId));
    }

    public String prepareDispatchForModel(long missionId) {
        return wrapJson(prepareDispatch(missionId));
    }

    public String querySpatialForModel(Long objectId, String keyword, int limit) {
        return wrapJson(querySpatial(objectId, keyword, limit));
    }

    public List<Map<String, Object>> listDevices(int limit) {
        int n = clampLimit(limit);
        List<Map<String, Object>> rows = platform.listDevices(n);
        notifyTool("listDevices", Map.of("limit", n, "size", rows == null ? 0 : rows.size()));
        if (rows != null && rows.size() == 1) {
            bind(GisSceneCommandType.LOCATE_DEVICE, devicePayload(rows.get(0)));
        }
        return rows;
    }

    public Map<String, Object> inspectDevice(Long deviceId, String sn) {
        Map<String, Object> row = platform.inspectDevice(deviceId, sn);
        notifyTool("inspectDevice", Map.of("deviceId", deviceId == null ? 0 : deviceId));
        if (row != null) {
            Object device = row.get("device");
            if (device instanceof Map<?, ?> map) {
                bind(GisSceneCommandType.LOCATE_DEVICE, devicePayload(map));
            }
        }
        return row;
    }

    public List<Map<String, Object>> listMissions(int limit) {
        int n = clampLimit(limit);
        List<Map<String, Object>> rows = platform.listMissions(n);
        notifyTool("listMissions", Map.of("limit", n, "size", rows == null ? 0 : rows.size()));
        return rows;
    }

    public Map<String, Object> getMission(long missionId) {
        Map<String, Object> row = platform.getMission(missionId);
        notifyTool("getMission", Map.of("missionId", missionId));
        if (row != null && row.get("id") != null) {
            bind(GisSceneCommandType.LOCATE_MISSION, Map.of("missionId", row.get("id")));
        }
        return row;
    }

    public Map<String, Object> prepareDispatch(long missionId) {
        Map<String, Object> result = platform.prepareDispatch(missionId);
        notifyTool("prepareDispatch", Map.of("missionId", missionId, "result", result == null ? Map.of() : result));
        return result;
    }

    public List<Map<String, Object>> querySpatial(Long objectId, String keyword, int limit) {
        int n = clampLimit(limit);
        List<Map<String, Object>> rows = platform.querySpatial(objectId, keyword, n);
        notifyTool("querySpatial", Map.of("size", rows == null ? 0 : rows.size()));
        if (rows != null && !rows.isEmpty()) {
            Map<String, Object> first = rows.get(0);
            if (first.get("id") != null) {
                Map<String, Object> payload = new LinkedHashMap<>();
                payload.put("objectId", first.get("id"));
                bind(GisSceneCommandType.QUERY_SPATIAL_OBJECT, payload);
            }
            Object center = first.get("center");
            if (center instanceof List<?> list && list.size() == 2) {
                bind(GisSceneCommandType.SET_MAP_VIEW, Map.of("center", center));
            }
        }
        return rows;
    }

    public String gisSceneCommand(String command, String payloadJson) {
        budget.countToolFromContext();
        String raw = gisSceneCommandService.buildFromTool(command, payloadJson);
        return MagUntrusted.wrap(raw);
    }

    private String wrapJson(Object data) {
        try {
            String json = objectMapper.writeValueAsString(data == null ? Map.of() : data);
            return MagUntrusted.wrap(json);
        } catch (Exception e) {
            return MagUntrusted.wrap(String.valueOf(data));
        }
    }

    private void bind(GisSceneCommandType type, Map<String, Object> payload) {
        if (payload == null || payload.isEmpty()) {
            return;
        }
        try {
            GisSceneCommandContext.add(gisSceneCommandService.build(type, payload));
        } catch (RuntimeException ignored) {
            // 查询结果不足以生成合法场景命令时，对话仍返回数据
        }
    }

    private static Map<String, Object> devicePayload(Map<?, ?> row) {
        if (row == null || row.get("id") == null) {
            return Map.of();
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("deviceId", row.get("id"));
        return payload;
    }

    private void notifyTool(String name, Map<String, ?> detail) {
        budget.countToolFromContext();
        MagDialogStateMachine dialog = dialogProvider.getIfAvailable();
        if (dialog != null) {
            dialog.onToolExecuted(name, detail);
        }
    }
}
