package org.mag.system.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import org.mag.remote.DomainReadClient;
import org.mag.system.api.GisSysDictSync;
import org.mag.system.api.GisSysDictSyncResult;
import org.mag.system.mapper.GisSysDictSyncMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

/**
 * 身份域执行 GIS 字典刷写。类型目录向空间进程读取，只写 sys_dict_*。
 */
@Service
@RequiredArgsConstructor
public class GisSysDictSyncImpl implements GisSysDictSync {

    private static final int CATEGORY_COUNT = 7;

    private final GisSysDictSyncMapper gisSysDictSyncMapper;
    private final DomainReadClient reads;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public GisSysDictSyncResult replaceFromGisCatalog() {
        var rows = reads.list("spatial", "listEnabledGisTypes", Map.of());
        if (rows.isEmpty()) {
            throw new IllegalStateException("gis_type_dict 无数据，请先执行 sql/patch-gis-type-sys-dict.sql");
        }

        gisSysDictSyncMapper.deleteGisDictData();
        gisSysDictSyncMapper.deleteGisDictTypes();
        gisSysDictSyncMapper.insertGisDictTypes();
        int dataRows = 0;
        for (JsonNode row : rows) {
            long id = row.path("id").asLong();
            String category = text(row, "category");
            int restrict = row.path("isRestrict").asInt(0);
            int demo = row.path("isDemo").asInt(0);
            gisSysDictSyncMapper.insertGisDictRow(
                1773000000000010000L + id,
                row.path("sortNo").asInt(0),
                text(row, "label"),
                text(row, "objType"),
                "mag_gis_" + category,
                text(row, "color"),
                restrict == 1 ? "danger" : demo == 1 ? "success" : "default",
                remark(row, demo == 1, restrict == 1));
            dataRows++;
        }

        GisSysDictSyncResult result = new GisSysDictSyncResult();
        result.setCategories(CATEGORY_COUNT);
        result.setDataRows(dataRows);
        result.setSourceRows(rows.size());
        return result;
    }

    private static String remark(JsonNode row, boolean demo, boolean restrict) {
        StringBuilder out = new StringBuilder();
        out.append("{\"geom\":\"").append(escape(text(row, "geom"))).append("\",\"demo\":")
            .append(demo).append(",\"restrict\":").append(restrict);
        append(out, "color", text(row, "color"));
        append(out, "icon", text(row, "icon"));
        append(out, "categoryCn", text(row, "categoryCn"));
        out.append('}');
        return out.toString();
    }

    private static void append(StringBuilder out, String key, String value) {
        if (value.isEmpty()) {
            return;
        }
        out.append(",\"").append(key).append("\":\"").append(escape(value)).append('"');
    }

    private static String text(JsonNode row, String field) {
        JsonNode node = row.get(field);
        return node == null || node.isNull() ? "" : node.asText();
    }

    private static String escape(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
