package org.mag.mission.support;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.mag.common.core.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 航线坐标解析。禁飞判定本身在空间服务，解析留在任务进程。
 */
public final class MagRouteGeometry {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private MagRouteGeometry() {
    }

    public static List<double[]> fromGeometry(Map<String, Object> geometry) {
        List<double[]> out = new ArrayList<>();
        if (geometry == null || geometry.isEmpty()) {
            return out;
        }
        try {
            append(out, MAPPER.valueToTree(geometry).get("coordinates"));
        } catch (Exception ignored) {
            /* empty */
        }
        return out;
    }

    public static List<double[]> fromGeoJson(String routeJson) {
        List<double[]> out = new ArrayList<>();
        if (StringUtils.isBlank(routeJson)) {
            return out;
        }
        try {
            append(out, MAPPER.readTree(routeJson).get("coordinates"));
        } catch (Exception ignored) {
            /* empty */
        }
        return out;
    }

    private static void append(List<double[]> out, JsonNode coords) {
        if (coords == null || !coords.isArray()) {
            return;
        }
        if (coords.size() > 0 && coords.get(0).isArray() && coords.get(0).size() >= 2
            && coords.get(0).get(0).isNumber()) {
            for (JsonNode pt : coords) {
                if (pt.isArray() && pt.size() >= 2) {
                    out.add(new double[] {pt.get(0).asDouble(), pt.get(1).asDouble()});
                }
            }
            return;
        }
        if (coords.size() > 0 && coords.get(0).isArray()) {
            append(out, coords.get(0));
        }
    }
}
