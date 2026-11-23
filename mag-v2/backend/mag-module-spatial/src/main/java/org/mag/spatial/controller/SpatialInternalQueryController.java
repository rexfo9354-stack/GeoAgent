package org.mag.spatial.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.mag.common.core.QueryArgs;
import org.mag.common.core.R;
import org.mag.common.core.exception.ServiceException;
import org.mag.framework.mybatis.helper.InternalReads;
import org.mag.spatial.api.MagSpatialQueryService;
import org.mag.spatial.entity.MagGisTypeDict;
import org.mag.spatial.infra.MagPostgisSpatialService;
import org.mag.spatial.mapper.MagGisTypeDictMapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequiredArgsConstructor
@RequestMapping("/internal/spatial")
public class SpatialInternalQueryController {

    private final MagSpatialQueryService queries;
    private final MagGisTypeDictMapper gisTypes;
    private final ObjectProvider<MagPostgisSpatialService> postgis;

    @PostMapping("/query")
    public R<Object> query(@RequestBody Map<String, Object> body) {
        String op = QueryArgs.str(body, "op");
        return R.ok(InternalReads.call(() -> dispatch(op, body)));
    }

    private Object dispatch(String op, Map<String, Object> body) {
        int limit = QueryArgs.limit(body, 100);
        Long taskId = QueryArgs.lng(body, "taskId");
        LocalDateTime from = QueryArgs.time(body, "from");
        LocalDateTime to = QueryArgs.time(body, "to");
        return switch (op == null ? "" : op) {
            case "listRecent" -> queries.listRecent(limit);
            case "listActiveByProject" -> queries.listActiveByProject(QueryArgs.lng(body, "projectId"), limit);
            case "findById" -> queries.findById(QueryArgs.lng(body, "id")).orElse(null);
            case "search" -> queries.search(QueryArgs.str(body, "keyword"), limit);
            case "listCoverageCells" -> queries.listCoverageCells(limit);
            case "listCoverageCellsByMapIds" -> queries.listCoverageCellsByMapIds(QueryArgs.longs(body, "magMapIds"));
            case "countNavByTaskId" -> queries.countNavByTaskId(taskId);
            case "listNavByTask" -> queries.listNavByTask(taskId, from, to, limit);
            case "listNavTaskStats" -> queries.listNavTaskStats();
            case "probePostgis" -> probePostgis();
            case "listEnabledGisTypes" -> gisTypes.selectList(new LambdaQueryWrapper<MagGisTypeDict>()
                .eq(MagGisTypeDict::getEnabled, 1)
                .orderByAsc(MagGisTypeDict::getSortNo)
                .orderByAsc(MagGisTypeDict::getId));
            default -> throw new ServiceException("未知空间查询: " + op);
        };
    }

    private Map<String, Object> probePostgis() {
        Map<String, Object> out = new LinkedHashMap<>();
        MagPostgisSpatialService pg = postgis.getIfAvailable();
        if (pg == null) {
            out.put("ok", false);
            out.put("message", "数据源未装配");
            return out;
        }
        try {
            out.put("ok", true);
            out.put("sample", pg.listFeatures(1).size());
        } catch (RuntimeException ex) {
            out.put("ok", false);
            out.put("message", ex.getMessage());
        }
        return out;
    }
}
