package org.mag.spatial.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * GIS 行政区划树（移植 ruoyi-mag MagGisTreeService，与原型 gis-hierarchy.js 对齐）。
 *
 * <p>旧系统两处种子存在叶子键差异且必须分别保留（黄金 diff 按键集比对）：
 * GET /mag/gis/tree 的 exp_area 叶子键为 description；
 * GET /mag/gis/bootstrap 的 hierarchy 叶子键为 desc（旧 MagController.gisHierarchySeed）。</p>
 *
 * @author mag-v2
 */
@Service
@ConditionalOnProperty(prefix = "mag.spatial", name = "api-enabled", havingValue = "true", matchIfMissing = true)
public class MagGisTreeService {

    /**
     * GET /mag/gis/tree：行政区划树（exp_area 叶子键 description）。
     */
    public List<Map<String, Object>> buildHierarchy() {
        List<Map<String, Object>> tree = new ArrayList<>();
        tree.add(geoProvince("prov-sh", "上海市", "proj-east", List.of(
            geoCity("city-sh", "上海市", List.of(
                geoDistrict("dist-pudong", "浦东新区", List.of(
                    geoExpArea("ea-east-a", "A区实验区域", "EA-A", "主建图试验段", false),
                    geoExpArea("ea-east-b", "B区补测区", "EA-B", "空白格补测段", false)
                ))
            ))
        )));
        tree.add(geoProvince("prov-gs", "甘肃省", "proj-nw", List.of(
            geoCity("city-lz", "兰州市", List.of(
                geoDistrict("dist-qlh", "七里河区", List.of(
                    geoExpArea("ea-nw-pipe", "管廊实验段", "EA-NW", "西北管廊磁图试验", false)
                ))
            ))
        )));
        tree.add(geoProvince("prov-demo", "演示省", "proj-demo", List.of(
            geoCity("city-demo", "演示市", List.of(
                geoDistrict("dist-demo", "演示区", List.of(
                    geoExpArea("ea-demo-1", "培训实验区域", "EA-DEMO", "内部培训用", false)
                ))
            ))
        )));
        tree.add(geoProvince("prov-ah", "安徽省", "proj-ds", List.of(
            geoCity("city-hf", "合肥市", List.of(
                geoDistrict("dist-sx", "蜀山区", List.of(
                    geoExpArea("ea-ds-main", "大蜀山地磁采集区", "EA-DS", "117.18–117.20°E / 31.85–31.86°N", false)
                ))
            ))
        )));
        return tree;
    }

    /**
     * GET /mag/gis/bootstrap 的 hierarchy 种子（exp_area 叶子键 desc）。
     */
    public List<Map<String, Object>> buildBootstrapSeed() {
        List<Map<String, Object>> tree = new ArrayList<>();
        tree.add(geoProvince("prov-sh", "上海市", "proj-east", List.of(
            geoCity("city-sh", "上海市", List.of(
                geoDistrict("dist-pudong", "浦东新区", List.of(
                    geoExpArea("ea-east-a", "A区实验区域", "EA-A", "主建图试验段", true),
                    geoExpArea("ea-east-b", "B区补测区", "EA-B", "空白格补测段", true)
                ))
            ))
        )));
        tree.add(geoProvince("prov-gs", "甘肃省", "proj-nw", List.of(
            geoCity("city-lz", "兰州市", List.of(
                geoDistrict("dist-qlh", "七里河区", List.of(
                    geoExpArea("ea-nw-pipe", "管廊实验段", "EA-NW", "西北管廊磁图试验", true)
                ))
            ))
        )));
        tree.add(geoProvince("prov-demo", "演示省", "proj-demo", List.of(
            geoCity("city-demo", "演示市", List.of(
                geoDistrict("dist-demo", "演示区", List.of(
                    geoExpArea("ea-demo-1", "培训实验区域", "EA-DEMO", "内部培训用", true)
                ))
            ))
        )));
        tree.add(geoProvince("prov-ah", "安徽省", "proj-ds", List.of(
            geoCity("city-hf", "合肥市", List.of(
                geoDistrict("dist-sx", "蜀山区", List.of(
                    geoExpArea("ea-ds-main", "大蜀山地磁采集区", "EA-DS", "117.18–117.20°E / 31.85–31.86°N", true)
                ))
            ))
        )));
        return tree;
    }

    private Map<String, Object> geoProvince(String id, String name, String projectId, List<Map<String, Object>> children) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("type", "province");
        m.put("name", name);
        m.put("projectId", projectId);
        m.put("children", children);
        return m;
    }

    private Map<String, Object> geoCity(String id, String name, List<Map<String, Object>> children) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("type", "city");
        m.put("name", name);
        m.put("children", children);
        return m;
    }

    private Map<String, Object> geoDistrict(String id, String name, List<Map<String, Object>> children) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("type", "district");
        m.put("name", name);
        m.put("children", children);
        return m;
    }

    /**
     * @param legacyDescKey true=旧 bootstrap 种子的 desc 键；false=tree 的 description 键
     */
    private Map<String, Object> geoExpArea(String id, String name, String code, String desc, boolean legacyDescKey) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("type", "exp_area");
        m.put("name", name);
        m.put("code", code);
        m.put(legacyDescKey ? "desc" : "description", desc);
        return m;
    }
}
