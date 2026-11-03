package org.mag.agentsvc.tools;

import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import org.mag.agentsvc.client.MagPlatformToolClient;
import org.mag.agentsvc.dialog.MagDialogStateMachine;
import org.mag.agentsvc.gis.GisSceneCommandService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * 平台工具面 → LangChain4j @Tool 包装。
 * 红线：executeDispatch 故意不暴露 —— 任务下发只能走人工确认接口（prepare → 人工确认 → execute）。
 * 工具成功后推进对话状态机（prepareDispatch → AWAITING_CONFIRM）。
 *
 * GIS 场景：gisSceneCommand 只生成受白名单约束的地图命令，不执行脚本、不推进对话状态机。
 * 放在本类是为了随现有 AiServices.tools(platformTools, ...) 一起被装配扫描到（本仓不做 @Tool 自动扫描）。
 */
@Component
@ConditionalOnProperty(name = "mag.agent.ai.enabled", havingValue = "true")
public class PlatformTools {

    private final MagPlatformToolClient platform;
    private final ObjectProvider<MagDialogStateMachine> dialogProvider;
    private final GisSceneCommandService gisSceneCommandService;

    public PlatformTools(MagPlatformToolClient platform,
                         ObjectProvider<MagDialogStateMachine> dialogProvider,
                         GisSceneCommandService gisSceneCommandService) {
        this.platform = platform;
        this.dialogProvider = dialogProvider;
        this.gisSceneCommandService = gisSceneCommandService;
    }

    @Tool("查询地磁设备列表，包含设备ID、名称、在线状态")
    public List<Map<String, Object>> listDevices(@P("最多返回条数") int limit) {
        List<Map<String, Object>> rows = platform.listDevices(limit);
        notifyTool("listDevices", Map.of("limit", limit, "size", rows == null ? 0 : rows.size()));
        return rows;
    }

    @Tool("查询地磁任务列表")
    public List<Map<String, Object>> listMissions(@P("最多返回条数") int limit) {
        List<Map<String, Object>> rows = platform.listMissions(limit);
        notifyTool("listMissions", Map.of("limit", limit, "size", rows == null ? 0 : rows.size()));
        return rows;
    }

    @Tool("按ID查询单个地磁任务详情")
    public Map<String, Object> getMission(@P("任务ID") long missionId) {
        Map<String, Object> row = platform.getMission(missionId);
        notifyTool("getMission", Map.of("missionId", missionId));
        return row;
    }

    @Tool("为已发布的飞行任务生成下发确认单；只准备不执行，必须提示用户到飞行任务页人工确认后才会真正下发到设备")
    public Map<String, Object> prepareDispatch(@P("任务ID") long missionId) {
        Map<String, Object> result = platform.prepareDispatch(missionId);
        notifyTool("prepareDispatch", Map.of("missionId", missionId, "result", result == null ? Map.of() : result));
        return result;
    }

    @Tool("""
        只生成受控地图命令，不执行任意脚本。
        command 必须是白名单命令名（LOCATE_DEVICE / LOCATE_MISSION / SET_MAP_LAYER / SWITCH_BASEMAP /
        SET_MAP_VIEW / QUERY_SPATIAL_OBJECT / CLEAR_SELECTION）；
        payloadJson 为 JSON 对象字符串，键仅限 deviceId/missionId/layerId/visible/basemap/center/zoom/bbox/objectId。
        返回规范化 {"command":"...","payload":{...}}，由前端桥接器二次校验后执行；
        校验失败返回 {"ok":false,"reason":"..."}，绝不返回可执行命令。
        """)
    public String gisSceneCommand(@P("白名单命令名，如 SET_MAP_VIEW") String command,
                                  @P("payload 的 JSON 对象字符串，可空") String payloadJson) {
        return gisSceneCommandService.buildFromTool(command, payloadJson);
    }

    private void notifyTool(String name, Map<String, ?> detail) {
        MagDialogStateMachine dialog = dialogProvider.getIfAvailable();
        if (dialog != null) {
            dialog.onToolExecuted(name, detail);
        }
    }
}
