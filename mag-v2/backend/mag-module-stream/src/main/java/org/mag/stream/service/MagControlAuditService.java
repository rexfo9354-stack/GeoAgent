package org.mag.stream.service;

import org.mag.stream.model.MagControlResult;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;

@Service
@ConditionalOnProperty(prefix = "mag.stream", name = "api-enabled", havingValue = "true", matchIfMissing = true)
public class MagControlAuditService {

    private static final int MAX = 500;
    private final Deque<Map<String, Object>> rows = new ArrayDeque<>();

    public synchronized void record(MagControlResult result, String operator) {
        rows.addLast(Map.of(
            "at", result.getAt(),
            "bizNo", result.getBizNo(),
            "deviceId", result.getDeviceId(),
            "pointCode", result.getPointCode(),
            "operator", operator,
            "status", result.getStatus().name(),
            "message", result.getMessage() == null ? "" : result.getMessage(),
            "elapsedMs", result.getElapsedMs()
        ));
        while (rows.size() > MAX) {
            rows.pollFirst();
        }
    }

    public synchronized List<Map<String, Object>> list() {
        return new ArrayList<>(rows);
    }
}
