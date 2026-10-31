package org.mag.mission.controller;

import lombok.RequiredArgsConstructor;
import org.mag.common.core.QueryArgs;
import org.mag.common.core.R;
import org.mag.common.core.exception.ServiceException;
import org.mag.framework.mybatis.helper.InternalReads;
import org.mag.mission.api.MagMissionQueryService;
import org.mag.mission.mapper.MagMissionMapper;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.Optional;

@RestController
@RequiredArgsConstructor
@RequestMapping("/internal/mission")
public class MissionInternalQueryController {

    private final MagMissionQueryService queries;
    private final MagMissionMapper missionMapper;

    @PostMapping("/query")
    public R<Object> query(@RequestBody Map<String, Object> body) {
        String op = QueryArgs.str(body, "op");
        return R.ok(InternalReads.call(() -> dispatch(op, body)));
    }

    private Object dispatch(String op, Map<String, Object> body) {
        int limit = QueryArgs.limit(body, 100);
        Long projectId = QueryArgs.lng(body, "projectId");
        return switch (op == null ? "" : op) {
            case "listScopedRecent" -> queries.listScopedRecent(projectId, limit);
            case "listPlansRecent" -> queries.listPlansRecent(limit);
            case "findPlanByMissionId" -> unwrap(queries.findPlanByMissionId(QueryArgs.lng(body, "missionId")));
            case "findScopedById" -> unwrap(queries.findScopedById(QueryArgs.lng(body, "id")));
            case "resolveScopedByCode" -> unwrap(queries.resolveScopedByCode(QueryArgs.str(body, "missionCode")));
            case "listScopedByStatus" -> queries.listScopedByStatus(projectId, QueryArgs.str(body, "status"), limit);
            case "listScopedActiveRoutes" ->
                queries.listScopedActiveRoutes(projectId, QueryArgs.strings(body, "statuses"), limit);
            case "countScopedByStatus" -> queries.countScopedByStatus(projectId, QueryArgs.str(body, "status"));
            case "mapActiveDeviceTaskCodes" -> queries.mapActiveDeviceTaskCodes();
            case "mapMissionCodes" -> queries.mapMissionCodes(limit);
            case "countByStatus" -> missionMapper.countByStatus();
            default -> throw new ServiceException("未知任务查询: " + op);
        };
    }

    private static Object unwrap(Optional<?> value) {
        return value.orElse(null);
    }
}
