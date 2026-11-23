package org.mag.agent.gis;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 把业务查询和 LangChain4j 白名单命令编排成地图可执行的场景操作。
 * 只追加受控字段，不执行脚本。
 */
public final class MagSceneWorkflow {

    private MagSceneWorkflow() {
    }

    public static void flyFirstOnline(List<GisSceneCommand> commands, List<Map<String, Object>> observations) {
        if (commands == null || observations == null) {
            return;
        }
        for (Map<String, Object> observation : observations) {
            if (!"device.list".equals(String.valueOf(observation.get("tool")))
                || !Boolean.TRUE.equals(observation.get("ok"))) {
                continue;
            }
            Object data = observation.get("data");
            if (!(data instanceof List<?> list)) {
                continue;
            }
            for (Object item : list) {
                if (!(item instanceof Map<?, ?> row)) {
                    continue;
                }
                Object status = row.get("onlineStatus");
                if (status != null && "ONLINE".equalsIgnoreCase(String.valueOf(status))) {
                    addDevice(commands, longVal(row.get("id")), str(row.get("sn")));
                    return;
                }
            }
        }
    }

    public static void locateSpatial(List<GisSceneCommand> commands, List<Map<String, Object>> rows) {
        if (commands == null || rows == null || rows.isEmpty()) {
            return;
        }
        Map<String, Object> first = rows.get(0);
        Long id = longVal(first.get("id"));
        if (id == null) {
            return;
        }
        GisSceneCommand fly = new GisSceneCommand();
        fly.setOp("flyToSpatial");
        fly.setId(id);
        applyCenter(fly, first.get("center"));
        commands.add(fly);
        GisSceneCommand highlight = new GisSceneCommand();
        highlight.setOp("highlightSpatial");
        highlight.setId(id);
        commands.add(highlight);
    }

    @SuppressWarnings("unchecked")
    public static void mergeLc4j(List<GisSceneCommand> commands, List<?> raw) {
        if (commands == null || raw == null) {
            return;
        }
        for (Object item : raw) {
            if (!(item instanceof Map<?, ?> map)) {
                continue;
            }
            String command = str(map.get("command"));
            Object payloadObj = map.get("payload");
            Map<String, Object> payload = payloadObj instanceof Map<?, ?> m
                ? (Map<String, Object>) m
                : Map.of();
            switch (command == null ? "" : command) {
                case "LOCATE_DEVICE" -> addDevice(commands, longVal(payload.get("deviceId")), null);
                case "LOCATE_MISSION" -> {
                    Long id = longVal(payload.get("missionId"));
                    if (id != null) {
                        GisSceneCommand focus = new GisSceneCommand();
                        focus.setOp("focusMission");
                        focus.setId(id);
                        commands.add(focus);
                    }
                }
                case "QUERY_SPATIAL_OBJECT" -> {
                    Long id = longVal(payload.get("objectId"));
                    if (id != null) {
                        GisSceneCommand fly = new GisSceneCommand();
                        fly.setOp("flyToSpatial");
                        fly.setId(id);
                        applyCenter(fly, payload.get("center"));
                        commands.add(fly);
                        GisSceneCommand highlight = new GisSceneCommand();
                        highlight.setOp("highlightSpatial");
                        highlight.setId(id);
                        commands.add(highlight);
                    }
                }
                case "SET_MAP_VIEW" -> addView(commands, payload);
                case "SET_MAP_LAYER" -> {
                    Object layer = payload.get("layerId");
                    Object visible = payload.get("visible");
                    if (layer != null && visible instanceof Boolean flag) {
                        GisSceneCommand layerCmd = new GisSceneCommand();
                        layerCmd.setOp("setLayerVisible");
                        layerCmd.setLayer(String.valueOf(layer));
                        layerCmd.setVisible(flag);
                        commands.add(layerCmd);
                    }
                }
                case "SWITCH_BASEMAP" -> {
                    String basemap = str(payload.get("basemap"));
                    if (basemap != null) {
                        GisSceneCommand base = new GisSceneCommand();
                        base.setOp("switchBasemap");
                        base.setView(basemap);
                        commands.add(base);
                    }
                }
                case "CLEAR_SELECTION" -> {
                    GisSceneCommand clear = new GisSceneCommand();
                    clear.setOp("clearFocus");
                    commands.add(clear);
                }
                case "SELECT_TWIN" -> addTwin(commands, longVal(payload.get("deviceId")));
                case "SET_SCENE_CLOCK" -> addSceneClock(commands, payload.get("sceneTime"));
                case "SET_TWIN_POSE" -> addTwinPose(commands, longVal(payload.get("deviceId")), payload.get("pose"));
                default -> {
                }
            }
        }
    }

    private static final long SCENE_TIME_MIN = 946_684_800_000L;
    private static final long SCENE_TIME_MAX = 4_102_444_800_000L;

    private static void addTwin(List<GisSceneCommand> commands, Long deviceId) {
        if (deviceId == null) {
            return;
        }
        GisSceneCommand select = new GisSceneCommand();
        select.setOp("selectTwin");
        select.setDeviceId(deviceId);
        commands.add(select);
    }

    private static void addSceneClock(List<GisSceneCommand> commands, Object sceneTime) {
        Long time = longVal(sceneTime);
        if (time == null || time < SCENE_TIME_MIN || time > SCENE_TIME_MAX) {
            return;
        }
        GisSceneCommand clock = new GisSceneCommand();
        clock.setOp("setSceneClock");
        clock.setSceneTime(time);
        commands.add(clock);
    }

    private static void addTwinPose(List<GisSceneCommand> commands, Long deviceId, Object pose) {
        if (deviceId == null || !(pose instanceof List<?> list) || list.size() != 3) {
            return;
        }
        List<Double> numbers = numbers(list);
        if (numbers == null) {
            return;
        }
        double lon = numbers.get(0);
        double lat = numbers.get(1);
        double alt = numbers.get(2);
        if (lon < -180 || lon > 180 || lat < -90 || lat > 90 || alt < -500 || alt > 100_000) {
            return;
        }
        GisSceneCommand write = new GisSceneCommand();
        write.setOp("setTwinPose");
        write.setDeviceId(deviceId);
        write.setLon(lon);
        write.setLat(lat);
        write.setHeight(alt);
        commands.add(write);
    }

    private static void addDevice(List<GisSceneCommand> commands, Long deviceId, String sn) {
        if (deviceId == null && (sn == null || sn.isBlank())) {
            return;
        }
        GisSceneCommand fly = new GisSceneCommand();
        fly.setOp("flyToDevice");
        fly.setDeviceId(deviceId);
        if (sn != null && !sn.isBlank() && !sn.contains("*")) {
            fly.setSn(sn.toUpperCase(Locale.ROOT));
        }
        fly.setHeight(800.0);
        commands.add(fly);
    }

    @SuppressWarnings("unchecked")
    private static void addView(List<GisSceneCommand> commands, Map<String, Object> payload) {
        Object bbox = payload.get("bbox");
        if (bbox instanceof List<?> list && list.size() == 4) {
            List<Double> box = numbers(list);
            if (box != null) {
                GisSceneCommand fly = new GisSceneCommand();
                fly.setOp("flyToBbox");
                fly.setBbox(box);
                commands.add(fly);
                return;
            }
        }
        Object center = payload.get("center");
        if (center instanceof List<?> list && list.size() >= 2
            && list.get(0) instanceof Number lon && list.get(1) instanceof Number lat) {
            GisSceneCommand fly = new GisSceneCommand();
            fly.setOp("flyToLonLat");
            fly.setLon(lon.doubleValue());
            fly.setLat(lat.doubleValue());
            Object zoom = payload.get("zoom");
            if (zoom instanceof Number z) {
                fly.setHeight(Math.max(200.0, 1200.0 / Math.max(1.0, z.doubleValue() / 12.0)));
            } else {
                fly.setHeight(1200.0);
            }
            commands.add(fly);
        }
    }

    private static void applyCenter(GisSceneCommand fly, Object center) {
        if (center instanceof List<?> list && list.size() >= 2
            && list.get(0) instanceof Number lon && list.get(1) instanceof Number lat) {
            fly.setLon(lon.doubleValue());
            fly.setLat(lat.doubleValue());
            fly.setHeight(1200.0);
        }
    }

    private static List<Double> numbers(List<?> list) {
        List<Double> out = new java.util.ArrayList<>();
        for (Object item : list) {
            if (!(item instanceof Number n)) {
                return null;
            }
            out.add(n.doubleValue());
        }
        return out;
    }

    private static Long longVal(Object value) {
        if (value instanceof Number n) {
            return n.longValue();
        }
        if (value instanceof String s && !s.isBlank()) {
            try {
                return Long.parseLong(s.trim());
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private static String str(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() || "null".equals(text) ? null : text;
    }
}
