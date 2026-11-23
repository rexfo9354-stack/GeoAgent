package org.mag.agent.gis;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 白名单场景命令（仅视图/定位，不下发改库指令）。
 */
@Data
public class GisSceneCommand {
    private String op;
    private String view;
    private Double lon;
    private Double lat;
    private Double height;
    private List<Double> bbox;
    private Long id;
    /** 设备主键。序列号脱敏后仍可用它在地图上定位。 */
    private Long deviceId;
    /** 钉住的场景时刻，毫秒。直播、回放和磁图生效共用。 */
    private Long sceneTime;
    private String sn;
    private String layer;
    private Boolean visible;

    public Map<String, Object> toMap() {
        java.util.LinkedHashMap<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("op", op);
        if (view != null) m.put("view", view);
        if (lon != null) m.put("lon", lon);
        if (lat != null) m.put("lat", lat);
        if (height != null) m.put("height", height);
        if (bbox != null) m.put("bbox", bbox);
        if (id != null) m.put("id", id);
        if (deviceId != null) m.put("deviceId", deviceId);
        if (sceneTime != null) m.put("sceneTime", sceneTime);
        if (sn != null) m.put("sn", sn);
        if (layer != null) m.put("layer", layer);
        if (visible != null) m.put("visible", visible);
        return m;
    }

    public static List<Map<String, Object>> toMaps(List<GisSceneCommand> cmds) {
        List<Map<String, Object>> out = new ArrayList<>();
        if (cmds == null) return out;
        for (GisSceneCommand c : cmds) {
            if (c != null && c.getOp() != null) out.add(c.toMap());
        }
        return out;
    }
}
