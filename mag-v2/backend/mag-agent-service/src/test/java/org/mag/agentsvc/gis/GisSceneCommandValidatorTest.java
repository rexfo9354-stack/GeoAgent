package org.mag.agentsvc.gis;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * fail-closed 校验用例：未知命令 / 非法键 / 类型错误 / 越界 zoom / 合法命令。
 */
class GisSceneCommandValidatorTest {

    private final GisSceneCommandValidator validator = new GisSceneCommandValidator();

    /** 构造 payload：参数按 key, value 成对传入 */
    private static Map<String, Object> payload(Object... kv) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            map.put(String.valueOf(kv[i]), kv[i + 1]);
        }
        return map;
    }

    @Test
    void rejectsUnknownCommand() {
        var result = validator.validate("DROP_TABLE", payload("layerId", "a"));
        assertFalse(result.ok());
        assertTrue(result.reason().contains("未知命令"), result.reason());
        assertNull(result.type());
        assertNull(result.normalizedPayload());
    }

    @Test
    void rejectsIllegalPayloadKey() {
        var result = validator.validate("SET_MAP_LAYER", payload("layerId", "a", "eval", "alert(1)"));
        assertFalse(result.ok());
        assertTrue(result.reason().contains("未授权字段"), result.reason());
    }

    @Test
    void rejectsWrongValueTypes() {
        // visible 必须是 boolean，不接受字符串 "true"
        var visible = validator.validate("SET_MAP_LAYER", payload("layerId", "a", "visible", "true"));
        assertFalse(visible.ok());
        assertTrue(visible.reason().contains("visible"), visible.reason());

        // center 必须是 2 元数值数组
        var center = validator.validate("SET_MAP_VIEW", payload("center", List.of(121.47)));
        assertFalse(center.ok());
        assertTrue(center.reason().contains("center"), center.reason());

        // bbox 必须是 4 元数值数组，元素不能是字符串
        var bbox = validator.validate("SET_MAP_VIEW", payload("bbox", List.of(120, 30, "122", 32)));
        assertFalse(bbox.ok());
        assertTrue(bbox.reason().contains("bbox"), bbox.reason());

        // payload 必须是对象
        var notObject = validator.validate("SET_MAP_VIEW", List.of("x"));
        assertFalse(notObject.ok());
        assertTrue(notObject.reason().contains("payload"), notObject.reason());

        // 字段值不允许 null
        var nullValue = validator.validate("LOCATE_DEVICE", payload("deviceId", null));
        assertFalse(nullValue.ok());
        assertTrue(nullValue.reason().contains("deviceId"), nullValue.reason());
    }

    @Test
    void rejectsOutOfRangeZoom() {
        assertFalse(validator.validate("SET_MAP_VIEW", payload("zoom", -1)).ok());
        assertFalse(validator.validate("SET_MAP_VIEW", payload("zoom", 29)).ok());
        // 字符串数字不是数值类型，同样拒绝
        assertFalse(validator.validate("SET_MAP_VIEW", payload("zoom", "12")).ok());
    }

    @Test
    void acceptsValidCommandsAndNormalizesPayload() {
        var view = validator.validate("SET_MAP_VIEW",
            payload("zoom", 12, "center", List.of(121.47, 31.23)));
        assertTrue(view.ok(), view.reason());
        assertEquals(GisSceneCommandType.SET_MAP_VIEW, view.type());
        // 规范化后按白名单顺序输出：center 在 zoom 之前
        assertEquals(List.of("center", "zoom"), List.copyOf(view.normalizedPayload().keySet()));

        var layer = validator.validate("SET_MAP_LAYER", payload("visible", true, "layerId", "track"));
        assertTrue(layer.ok(), layer.reason());
        assertEquals(GisSceneCommandType.SET_MAP_LAYER, layer.type());
        assertEquals(List.of("layerId", "visible"), List.copyOf(layer.normalizedPayload().keySet()));

        var clear = validator.validate("CLEAR_SELECTION", Map.of());
        assertTrue(clear.ok());
        assertEquals(GisSceneCommandType.CLEAR_SELECTION, clear.type());

        var device = validator.validate("LOCATE_DEVICE", payload("deviceId", 12));
        assertTrue(device.ok(), device.reason());

        var pose = validator.validate("SET_TWIN_POSE", payload("deviceId", 4, "pose", List.of(121.5, 31.2, 80)));
        assertTrue(pose.ok(), pose.reason());
        assertEquals(GisSceneCommandType.SET_TWIN_POSE, pose.type());
        assertFalse(validator.validate("SET_TWIN_POSE", payload("pose", List.of(200.0, 0.0, 0.0))).ok());
        assertFalse(validator.validate("SET_SCENE_CLOCK", payload("sceneTime", "now")).ok());

        var spatial = validator.validate("QUERY_SPATIAL_OBJECT",
            payload("objectId", "sp-1", "bbox", List.of(120, 30, 121, 31)));
        assertTrue(spatial.ok(), spatial.reason());
    }
}
