package org.mag.device.controller;

import lombok.RequiredArgsConstructor;
import org.mag.common.core.QueryArgs;
import org.mag.common.core.R;
import org.mag.common.core.exception.ServiceException;
import org.mag.device.api.MagDeviceQueryService;
import org.mag.device.mapper.MagDeviceMapper;
import org.mag.framework.mybatis.helper.InternalReads;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.Optional;

/**
 * mag-server / 流服务的设备只读口。浏览器写面仍走 /mag/device。
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/internal/device")
public class DeviceInternalQueryController {

    private final MagDeviceQueryService queries;
    private final MagDeviceMapper deviceMapper;

    @PostMapping("/query")
    public R<Object> query(@RequestBody Map<String, Object> body) {
        String op = QueryArgs.str(body, "op");
        return R.ok(InternalReads.call(() -> dispatch(op, body)));
    }

    private Object dispatch(String op, Map<String, Object> body) {
        int limit = QueryArgs.limit(body, 100);
        return switch (op == null ? "" : op) {
            case "findBySn" -> unwrap(queries.findBySn(QueryArgs.str(body, "sn")));
            case "findById" -> unwrap(queries.findById(QueryArgs.lng(body, "id")));
            case "findBySns" -> queries.findBySns(QueryArgs.strings(body, "sns"));
            case "listScopedRecent" -> queries.listScopedRecent(QueryArgs.lng(body, "tenantId"), limit);
            case "listActiveScoped" -> queries.listActiveScoped(limit);
            case "listScopedByOnlineStatus" ->
                queries.listScopedByOnlineStatus(QueryArgs.strings(body, "onlineStatuses"), limit);
            case "findScopedBySn" -> unwrap(queries.findScopedBySn(QueryArgs.str(body, "sn")));
            case "findScopedById" -> unwrap(queries.findScopedById(QueryArgs.lng(body, "id")));
            case "listRecentConnections" -> queries.listRecentConnections(limit);
            case "listConnectionsByHeartbeat" -> queries.listConnectionsByHeartbeat(limit);
            case "listCerts" -> queries.listCerts(limit);
            case "listGroupsWithMembers" -> queries.listGroupsWithMembers(limit);
            case "countOnlineScoped" -> queries.countOnlineScoped(QueryArgs.lng(body, "tenantId"),
                new java.util.LinkedHashSet<>(QueryArgs.strings(body, "onlineStatuses")));
            case "countByOnlineStatus" -> deviceMapper.countByOnlineStatus();
            default -> throw new ServiceException("未知设备查询: " + op);
        };
    }

    private static Object unwrap(Optional<?> value) {
        return value.orElse(null);
    }
}
