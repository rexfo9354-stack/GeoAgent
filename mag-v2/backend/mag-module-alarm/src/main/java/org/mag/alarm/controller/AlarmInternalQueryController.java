package org.mag.alarm.controller;

import lombok.RequiredArgsConstructor;
import org.mag.common.core.QueryArgs;
import org.mag.common.core.R;
import org.mag.common.core.exception.ServiceException;
import org.mag.alarm.api.MagAlarmQueryService;
import org.mag.framework.mybatis.helper.InternalReads;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequiredArgsConstructor
@RequestMapping("/internal/alarm")
public class AlarmInternalQueryController {

    private final MagAlarmQueryService queries;

    @PostMapping("/query")
    public R<Object> query(@RequestBody Map<String, Object> body) {
        String op = QueryArgs.str(body, "op");
        return R.ok(InternalReads.call(() -> dispatch(op, body)));
    }

    private Object dispatch(String op, Map<String, Object> body) {
        int limit = QueryArgs.limit(body, 100);
        return switch (op == null ? "" : op) {
            case "listRecent" -> queries.listRecent(limit);
            case "countOpen" -> queries.countOpen();
            case "listOpenRecent" -> queries.listOpenRecent(limit);
            case "listOpenByDevice" -> queries.listOpenByDevice(QueryArgs.lng(body, "deviceId"), limit);
            case "listRecentAudit" -> queries.listRecentAudit(limit);
            default -> throw new ServiceException("未知告警查询: " + op);
        };
    }
}
