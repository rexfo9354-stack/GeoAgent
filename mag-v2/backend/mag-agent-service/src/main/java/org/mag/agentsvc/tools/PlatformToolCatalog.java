package org.mag.agentsvc.tools;

import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 每个平台工具单独一个对象，应用配置里的工具名可以逐个挂载。
 */
@Component
@ConditionalOnProperty(name = "mag.agent.ai.enabled", havingValue = "true")
public class PlatformToolCatalog {

    private final Map<String, Object> byName = new LinkedHashMap<>();

    public PlatformToolCatalog(PlatformTools tools) {
        byName.put("listDevices", new ListDevicesTool(tools));
        byName.put("inspectDevice", new InspectDeviceTool(tools));
        byName.put("listMissions", new ListMissionsTool(tools));
        byName.put("getMission", new GetMissionTool(tools));
        byName.put("prepareDispatch", new PrepareDispatchTool(tools));
        byName.put("querySpatial", new QuerySpatialTool(tools));
        byName.put("gisSceneCommand", new GisSceneCommandTool(tools));
    }

    public Object[] all() {
        return byName.values().toArray();
    }

    public List<Object> select(Collection<String> names) {
        List<Object> out = new ArrayList<>();
        if (names == null) {
            return out;
        }
        for (String name : names) {
            Object tool = byName.get(name);
            if (tool != null && !out.contains(tool)) {
                out.add(tool);
            }
        }
        return out;
    }

    public static final class ListDevicesTool {
        private final PlatformTools tools;

        ListDevicesTool(PlatformTools tools) {
            this.tools = tools;
        }

        @Tool("查询地磁设备列表，含设备ID、脱敏后的序列号、在线状态、电量。定位请用设备ID，不要依赖明文序列号。")
        public List<Map<String, Object>> listDevices(@P("最多返回条数") int limit) {
            return tools.listDevices(limit);
        }
    }

    public static final class InspectDeviceTool {
        private final PlatformTools tools;

        InspectDeviceTool(PlatformTools tools) {
            this.tools = tools;
        }

        @Tool("查询单台设备状态：在线、电量、告警、当前任务和能否放飞。deviceId 与 sn 至少填一项；返回的序列号已脱敏。")
        public Map<String, Object> inspectDevice(@P("设备ID，未知填 0") long deviceId,
                                                 @P("设备序列号，未知留空") String sn) {
            Long id = deviceId <= 0 ? null : deviceId;
            String serial = sn == null || sn.isBlank() ? null : sn;
            return tools.inspectDevice(id, serial);
        }
    }

    public static final class ListMissionsTool {
        private final PlatformTools tools;

        ListMissionsTool(PlatformTools tools) {
            this.tools = tools;
        }

        @Tool("查询地磁飞行任务列表")
        public List<Map<String, Object>> listMissions(@P("最多返回条数") int limit) {
            return tools.listMissions(limit);
        }
    }

    public static final class GetMissionTool {
        private final PlatformTools tools;

        GetMissionTool(PlatformTools tools) {
            this.tools = tools;
        }

        @Tool("按ID查询单个地磁飞行任务详情")
        public Map<String, Object> getMission(@P("任务ID") long missionId) {
            return tools.getMission(missionId);
        }
    }

    public static final class PrepareDispatchTool {
        private final PlatformTools tools;

        PrepareDispatchTool(PlatformTools tools) {
            this.tools = tools;
        }

        @Tool("为已发布的飞行任务生成下发确认单；只准备不执行，必须提示用户到飞行任务页人工确认后才会真正下发到设备")
        public Map<String, Object> prepareDispatch(@P("任务ID") long missionId) {
            return tools.prepareDispatch(missionId);
        }
    }

    public static final class QuerySpatialTool {
        private final PlatformTools tools;

        QuerySpatialTool(PlatformTools tools) {
            this.tools = tools;
        }

        @Tool("查询场景中的空间对象（空域、禁飞区、航线等）。objectId 未知填 0；keyword 可写名称或「禁飞」「航线」。")
        public List<Map<String, Object>> querySpatial(@P("空间对象ID，未知填 0") long objectId,
                                                      @P("名称、编码或类型关键字，可空") String keyword,
                                                      @P("最多返回条数") int limit) {
            Long id = objectId <= 0 ? null : objectId;
            return tools.querySpatial(id, keyword, limit);
        }
    }

    public static final class GisSceneCommandTool {
        private final PlatformTools tools;

        GisSceneCommandTool(PlatformTools tools) {
            this.tools = tools;
        }

        @Tool("""
            只生成受控地图命令，不执行任意脚本。
            command 必须是白名单命令名（LOCATE_DEVICE / LOCATE_MISSION / SET_MAP_LAYER / SWITCH_BASEMAP /
            SET_MAP_VIEW / QUERY_SPATIAL_OBJECT / CLEAR_SELECTION / SELECT_TWIN / SET_SCENE_CLOCK / SET_TWIN_POSE）；
            payloadJson 为 JSON 对象字符串，键仅限 deviceId/missionId/layerId/visible/basemap/center/zoom/bbox/objectId/sceneTime/pose。
            SELECT_TWIN 与 SET_TWIN_POSE 只作用于当前用户已授权的设备。SET_TWIN_POSE 写的是三维预览位姿，不下发飞行指令。
            SET_SCENE_CLOCK 的 sceneTime 是毫秒时间戳，直播、回放和磁图生效共用这一时刻。
            返回规范化 {"command":"...","payload":{...}}，由三维前端二次校验后执行切换场景、定位和高亮。
            校验失败返回 {"ok":false,"reason":"..."}，绝不返回可执行命令。
            """)
        public String gisSceneCommand(@P("白名单命令名，如 LOCATE_DEVICE") String command,
                                      @P("payload 的 JSON 对象字符串，可空") String payloadJson) {
            return tools.gisSceneCommand(command, payloadJson);
        }
    }
}
