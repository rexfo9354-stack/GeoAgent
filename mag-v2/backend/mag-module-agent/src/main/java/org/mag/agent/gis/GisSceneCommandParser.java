package org.mag.agent.gis;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 规则解析场景操控白名单命令。
 */
@Component
public class GisSceneCommandParser {

    private static final Pattern LON_LAT = Pattern.compile(
        "(?:经度|lon|lng)?\\s*[:=]?\\s*(-?\\d{1,3}\\.\\d+)\\s*[,，\\s]+\\s*(?:纬度|lat)?\\s*[:=]?\\s*(-?\\d{1,2}\\.\\d+)",
        Pattern.CASE_INSENSITIVE);
    private static final Pattern DEVICE_SN = Pattern.compile(
        "(?:UAV|DEVICE|SN)[-_]?\\w+", Pattern.CASE_INSENSITIVE);
    private static final Pattern SPATIAL_ID = Pattern.compile(
        "(?:空间|对象|图层|要素)\\s*(?:id|编号|#)?\\s*[:=]?\\s*(\\d{1,8})", Pattern.CASE_INSENSITIVE);

    public boolean looksLikeScene(String question) {
        if (question == null || question.isBlank()) return false;
        String q = question.toLowerCase(Locale.ROOT);
        return containsAny(question,
            "飞到", "定位到", "聚焦", "对准", "切换", "切到", "打开双屏", "三维", "3d", "俯视",
            "显示图层", "隐藏图层", "高亮", "相机", "场景", "地图上", "zoom")
            || q.contains("flyto") || LON_LAT.matcher(question).find();
    }

    public List<GisSceneCommand> parse(String question) {
        List<GisSceneCommand> cmds = new ArrayList<>();
        if (question == null || question.isBlank()) return cmds;
        String raw = question.trim();

        GisSceneCommand viewCmd = parseSwitchView(raw);
        if (viewCmd != null) cmds.add(viewCmd);

        Matcher lonLat = LON_LAT.matcher(raw);
        if (lonLat.find()) {
            double lon = Double.parseDouble(lonLat.group(1));
            double lat = Double.parseDouble(lonLat.group(2));
            if (validLonLat(lon, lat)) {
                GisSceneCommand fly = new GisSceneCommand();
                fly.setOp("flyToLonLat");
                fly.setLon(lon);
                fly.setLat(lat);
                fly.setHeight(800.0);
                cmds.add(fly);
            }
        }

        Matcher sn = DEVICE_SN.matcher(raw);
        String deviceSn = sn.find() ? sn.group() : null;
        if (deviceSn == null && containsAny(raw, "聚焦", "定位设备", "设备位置")) {
            deviceSn = extractLooseSn(raw);
        }
        if (deviceSn != null && !deviceSn.isBlank()) {
            GisSceneCommand fly = new GisSceneCommand();
            fly.setOp("flyToDevice");
            fly.setSn(deviceSn.toUpperCase(Locale.ROOT));
            fly.setHeight(800.0);
            cmds.add(fly);
        }

        Matcher sid = SPATIAL_ID.matcher(raw);
        if (sid.find()) {
            GisSceneCommand fly = new GisSceneCommand();
            fly.setOp("flyToSpatial");
            fly.setId(Long.parseLong(sid.group(1)));
            cmds.add(fly);
            GisSceneCommand hl = new GisSceneCommand();
            hl.setOp("highlightSpatial");
            hl.setId(Long.parseLong(sid.group(1)));
            cmds.add(hl);
        } else if (containsAny(raw, "高亮选中", "高亮当前")) {
            GisSceneCommand hl = new GisSceneCommand();
            hl.setOp("highlightSpatial");
            cmds.add(hl);
        }

        if (containsAny(raw, "清除聚焦", "取消跟踪", "取消聚焦")) {
            GisSceneCommand c = new GisSceneCommand();
            c.setOp("clearFocus");
            cmds.add(c);
        }

        return sanitize(cmds);
    }

    private static GisSceneCommand parseSwitchView(String raw) {
        String view = null;
        if (containsAny(raw, "双屏", "2d+3d", "二三维", "gis双屏")) view = "dual";
        else if (containsAny(raw, "回放", "replay", "轨迹回放")) view = "replay";
        else if (containsAny(raw, "实时监控", "监控地图", "monitor")) view = "monitor";
        else if (containsAny(raw, "工作台地图", "总览地图", "dash")) view = "dash";
        else if (containsAny(raw, "业务图层", "二维图层", "2d图层", "layers")) view = "layers";
        else if (containsAny(raw, "切到三维", "打开三维", "三维场景") && !containsAny(raw, "双屏")) view = "dual";
        if (view == null) return null;
        GisSceneCommand c = new GisSceneCommand();
        c.setOp("switchView");
        c.setView(view);
        return c;
    }

    private static List<GisSceneCommand> sanitize(List<GisSceneCommand> cmds) {
        List<GisSceneCommand> out = new ArrayList<>();
        for (GisSceneCommand c : cmds) {
            if (c == null || c.getOp() == null) continue;
            switch (c.getOp()) {
                case "switchView" -> {
                    if (c.getView() != null && List.of("layers", "dual", "monitor", "replay", "dash").contains(c.getView())) {
                        out.add(c);
                    }
                }
                case "flyToLonLat" -> {
                    if (c.getLon() != null && c.getLat() != null && validLonLat(c.getLon(), c.getLat())) out.add(c);
                }
                case "flyToBbox" -> {
                    if (c.getBbox() != null && c.getBbox().size() == 4) out.add(c);
                }
                case "flyToSpatial", "highlightSpatial" -> out.add(c);
                case "flyToDevice" -> {
                    if (c.getSn() != null && !c.getSn().isBlank()) out.add(c);
                }
                case "focusEntity", "clearFocus", "setLayerVisible" -> out.add(c);
                default -> { /* drop */ }
            }
        }
        return out;
    }

    private static boolean validLonLat(double lon, double lat) {
        return lon >= -180 && lon <= 180 && lat >= -90 && lat <= 90;
    }

    private static String extractLooseSn(String raw) {
        Matcher m = Pattern.compile("\\b([A-Za-z]{2,}[-_]?\\d{2,})\\b").matcher(raw);
        return m.find() ? m.group(1) : null;
    }

    private static boolean containsAny(String text, String... keys) {
        if (text == null) return false;
        String lower = text.toLowerCase(Locale.ROOT);
        for (String k : keys) {
            if (k != null && lower.contains(k.toLowerCase(Locale.ROOT))) return true;
        }
        return false;
    }
}
