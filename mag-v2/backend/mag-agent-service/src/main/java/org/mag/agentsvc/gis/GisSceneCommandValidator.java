package org.mag.agentsvc.gis;

import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * fail-closed 校验：未知命令、payload 未在白名单内的键、类型不符一律拒绝并给出可读原因。
 * 规则与前端 web/src/composables/gisSceneCommandSchema.ts 保持一致；前端独立实现、不信任后端返回值。
 */
@Component
public class GisSceneCommandValidator {

    /** payload 字段名白名单（顺序即规范化输出顺序） */
    public static final Set<String> ALLOWED_KEYS = new LinkedHashSet<>(List.of(
        "deviceId", "missionId", "layerId", "visible", "basemap",
        "center", "zoom", "bbox", "objectId", "sceneTime", "pose"));

    /** zoom 合理范围（与 OpenLayers 在线底图常用层级对齐） */
    public static final double ZOOM_MIN = 0;

    public static final double ZOOM_MAX = 28;

    /**
     * 校验结果：ok=false 时 reason 为可读拒绝原因；
     * ok=true 时携带命中的命令类型与按白名单顺序规范化后的 payload。
     */
    public record Result(boolean ok, String reason, GisSceneCommandType type,
                         Map<String, Object> normalizedPayload) {

        public static Result fail(String reason) {
            return new Result(false, reason, null, null);
        }

        public static Result ok(GisSceneCommandType type, Map<String, Object> payload) {
            return new Result(true, null, type, payload);
        }
    }

    /**
     * 校验命令与 payload。
     *
     * @param command 命令名（大小写敏感，必须是 {@link GisSceneCommandType} 之一）
     * @param payload 原始 payload，必须是 Map；其它类型一律拒绝
     */
    public Result validate(String command, Object payload) {
        if (command == null || command.isBlank()) {
            return Result.fail("命令为空");
        }
        GisSceneCommandType type;
        try {
            type = GisSceneCommandType.valueOf(command.trim());
        } catch (IllegalArgumentException e) {
            return Result.fail("未知命令「" + command + "」，仅允许：" + allowedCommands());
        }
        if (!(payload instanceof Map<?, ?> raw)) {
            return Result.fail("payload 必须是 JSON 对象（Map<String,Object>）");
        }

        // 1) 先拦截所有未授权键，避免任何额外字段透传
        for (Object key : raw.keySet()) {
            String name = String.valueOf(key);
            if (!ALLOWED_KEYS.contains(name)) {
                return Result.fail("payload 含未授权字段「" + name + "」，仅允许：" + String.join("/", ALLOWED_KEYS));
            }
        }

        // 2) 按白名单顺序校验类型并组装规范化 payload
        Map<String, Object> normalized = new LinkedHashMap<>();
        for (String key : ALLOWED_KEYS) {
            if (!raw.containsKey(key)) {
                continue;
            }
            Object value = raw.get(key);
            String error = checkValue(key, value);
            if (error != null) {
                return Result.fail(error);
            }
            normalized.put(key, value);
        }
        return Result.ok(type, normalized);
    }

    private static String checkValue(String key, Object value) {
        if (value == null) {
            return "字段「" + key + "」不允许为 null";
        }
        return switch (key) {
            case "visible" -> value instanceof Boolean
                ? null : "字段「visible」必须是 boolean（true/false），实际为 " + typeName(value);
            case "zoom" -> checkZoom(value);
            case "center" -> checkNumberArray(key, value, 2);
            case "bbox" -> checkNumberArray(key, value, 4);
            case "sceneTime" -> checkSceneTime(value);
            case "pose" -> checkPose(value);
            case "basemap" -> value instanceof String s && !s.isBlank()
                ? null : "字段「basemap」必须是非空字符串，实际为 " + typeName(value);
            // deviceId / missionId / layerId / objectId：字符串或数值 ID
            default -> checkId(key, value);
        };
    }

    private static String checkSceneTime(Object value) {
        if (!isFiniteNumber(value)) {
            return "字段「sceneTime」必须是数值，实际为 " + typeName(value);
        }
        double time = ((Number) value).doubleValue();
        if (time < 946684800000L || time > 4102444800000L) {
            return "字段「sceneTime」必须是 2000–2100 年的毫秒时间戳，实际为 " + time;
        }
        return null;
    }

    private static String checkPose(Object value) {
        String shape = checkNumberArray("pose", value, 3);
        if (shape != null) {
            return "字段「pose」必须是经度、纬度、椭球高";
        }
        List<?> pose = (List<?>) value;
        double lon = ((Number) pose.get(0)).doubleValue();
        double lat = ((Number) pose.get(1)).doubleValue();
        double alt = ((Number) pose.get(2)).doubleValue();
        if (lon < -180 || lon > 180 || lat < -90 || lat > 90) {
            return "字段「pose」经纬度超出范围";
        }
        if (alt < -500 || alt > 100000) {
            return "字段「pose」高度超出范围";
        }
        return null;
    }

    private static String checkZoom(Object value) {
        if (!isFiniteNumber(value)) {
            return "字段「zoom」必须是数值，实际为 " + typeName(value);
        }
        double zoom = ((Number) value).doubleValue();
        if (zoom < ZOOM_MIN || zoom > ZOOM_MAX) {
            return "字段「zoom」超出合理范围 [" + ZOOM_MIN + ", " + ZOOM_MAX + "]，实际为 " + zoom;
        }
        return null;
    }

    private static String checkNumberArray(String key, Object value, int size) {
        if (!(value instanceof List<?> list)) {
            return "字段「" + key + "」必须是 " + size + " 元数值数组，实际为 " + typeName(value);
        }
        if (list.size() != size) {
            return "字段「" + key + "」必须是 " + size + " 元数组，实际长度 " + list.size();
        }
        for (Object item : list) {
            if (!isFiniteNumber(item)) {
                return "字段「" + key + "」数组元素必须是数值，发现 " + typeName(item);
            }
        }
        return null;
    }

    private static String checkId(String key, Object value) {
        if (value instanceof String s && !s.isBlank()) {
            return null;
        }
        if (isFiniteNumber(value)) {
            return null;
        }
        return "字段「" + key + "」必须是字符串或数值 ID，实际为 " + typeName(value);
    }

    private static boolean isFiniteNumber(Object value) {
        return value instanceof Number n && Double.isFinite(n.doubleValue());
    }

    private static String typeName(Object value) {
        if (value == null) {
            return "null";
        }
        if (value instanceof String) {
            return "字符串";
        }
        if (value instanceof Boolean) {
            return "布尔值";
        }
        if (value instanceof Number) {
            return "数值";
        }
        if (value instanceof List<?>) {
            return "数组";
        }
        if (value instanceof Map<?, ?>) {
            return "对象";
        }
        return value.getClass().getSimpleName();
    }

    private static String allowedCommands() {
        return Arrays.stream(GisSceneCommandType.values())
            .map(Enum::name)
            .collect(Collectors.joining("/"));
    }
}
