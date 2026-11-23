package org.mag.agentsvc.gis;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 受控 GIS 场景命令服务：build 生成规范化命令，catalog 暴露命令目录与 payload Schema。
 * 只生成命令、不执行任何地图操作；校验失败绝不返回可执行命令。
 */
@Service
public class GisSceneCommandService {

    private final GisSceneCommandValidator validator;
    private final ObjectMapper mapper = new ObjectMapper();

    public GisSceneCommandService(GisSceneCommandValidator validator) {
        this.validator = validator;
    }

    /**
     * build(type, payload)：先校验，再返回规范化 {"command":"...","payload":{...}}。
     * 校验失败抛 IllegalArgumentException（含可读原因）。
     */
    public Map<String, Object> build(GisSceneCommandType type, Map<String, Object> payload) {
        GisSceneCommandValidator.Result result = validator.validate(type.name(), payload);
        if (!result.ok()) {
            throw new IllegalArgumentException(result.reason());
        }
        return new GisSceneCommand(result.type(), result.normalizedPayload()).toMap();
    }

    /**
     * 供 @Tool 调用：解析 payloadJson → 校验 → 成功返回规范化命令 JSON 字符串；
     * 失败只返回 {"ok":false,"reason":"..."}，绝不返回可执行命令。
     */
    public String buildFromTool(String command, String payloadJson) {
        Object raw;
        try {
            if (payloadJson == null || payloadJson.isBlank()) {
                // 无参命令（如 CLEAR_SELECTION）允许空 payload，按空对象处理，不放宽任何校验
                raw = new LinkedHashMap<String, Object>();
            } else {
                raw = mapper.readValue(payloadJson, Object.class);
            }
        } catch (JsonProcessingException e) {
            return failJson("payloadJson 不是合法 JSON：" + e.getOriginalMessage());
        }
        GisSceneCommandValidator.Result result = validator.validate(command, raw);
        if (!result.ok()) {
            return failJson(result.reason());
        }
        try {
            Map<String, Object> built = new GisSceneCommand(result.type(), result.normalizedPayload()).toMap();
            GisSceneCommandContext.add(built);
            return mapper.writeValueAsString(built);
        } catch (JsonProcessingException e) {
            return failJson("命令序列化失败：" + e.getOriginalMessage());
        }
    }

    /** 命令目录：允许的命令、各自的 payload Schema、字段白名单（供前端/文档使用） */
    public Map<String, Object> catalog() {
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("allowedPayloadKeys", new ArrayList<>(GisSceneCommandValidator.ALLOWED_KEYS));
        vo.put("zoomRange", List.of(GisSceneCommandValidator.ZOOM_MIN, GisSceneCommandValidator.ZOOM_MAX));
        List<Map<String, Object>> commands = new ArrayList<>();
        for (GisSceneCommandType type : GisSceneCommandType.values()) {
            Map<String, Object> one = new LinkedHashMap<>();
            one.put("command", type.name());
            one.put("description", type.description());
            one.put("payloadSchema", schemaFor(type));
            commands.add(one);
        }
        vo.put("commands", commands);
        vo.put("note", "Agent 只输出受白名单约束的地图命令；前端桥接器独立二次校验后执行，绝不执行任意脚本");
        return vo;
    }

    /** 每个命令建议的 payload 字段与类型说明，仅用于文档展示，不参与校验 */
    private static Map<String, Object> schemaFor(GisSceneCommandType type) {
        Map<String, Object> schema = new LinkedHashMap<>();
        switch (type) {
            case LOCATE_DEVICE -> {
                schema.put("deviceId", "string|number（必填）");
                schema.put("bbox", "number[4]（可选，无法定位到对象时按范围缩放）");
                schema.put("center", "number[2]（可选）");
                schema.put("zoom", "number 0-28（可选）");
            }
            case LOCATE_MISSION -> {
                schema.put("missionId", "string|number（必填）");
                schema.put("bbox", "number[4]（可选）");
                schema.put("center", "number[2]（可选）");
                schema.put("zoom", "number 0-28（可选）");
            }
            case SET_MAP_LAYER -> {
                schema.put("layerId", "string|number（必填）");
                schema.put("visible", "boolean（必填）");
            }
            case SWITCH_BASEMAP -> schema.put("basemap", "string（必填）");
            case SET_MAP_VIEW -> {
                schema.put("center", "number[2]（可选）");
                schema.put("zoom", "number 0-28（可选）");
                schema.put("bbox", "number[4]（可选）");
            }
            case QUERY_SPATIAL_OBJECT -> {
                schema.put("objectId", "string|number（必填）");
                schema.put("bbox", "number[4]（可选）");
                schema.put("center", "number[2]（可选）");
                schema.put("zoom", "number 0-28（可选）");
            }
            case CLEAR_SELECTION -> schema.put("note", "无需 payload");
            case SELECT_TWIN -> schema.put("deviceId", "string|number（必填，须在当前授权清单内）");
            case SET_SCENE_CLOCK -> schema.put("sceneTime", "number（必填，2000–2100 年的毫秒时间戳）");
            case SET_TWIN_POSE -> {
                schema.put("deviceId", "string|number（必填，须在当前授权清单内）");
                schema.put("pose", "number[3]（必填，经度、纬度、椭球高米；只改三维预览，不下发飞行）");
            }
        }
        return schema;
    }

    private String failJson(String reason) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("ok", false);
        out.put("reason", reason);
        try {
            return mapper.writeValueAsString(out);
        } catch (JsonProcessingException e) {
            // 兜底：仍只返回失败标记，不含任何可执行命令
            return "{\"ok\":false,\"reason\":\"命令生成失败\"}";
        }
    }
}
