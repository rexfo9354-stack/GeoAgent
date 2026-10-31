package org.mag.stream.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.mag.common.core.R;
import org.mag.stream.domain.entity.SysDeviceTelemetry;
import org.mag.stream.domain.mapper.SysDeviceTelemetryMapper;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 设备实时快照（契约 /mag/devices/{id}/snapshot；v2 读 sys_device_telemetry 最近点位）。
 */
@RestController
@RequestMapping("/mag/devices")
@RequiredArgsConstructor
public class MagStreamSnapshotController {

    private static final int SCAN = 800;

    private final SysDeviceTelemetryMapper telemetryMapper;
    private final ObjectMapper objectMapper;

    @GetMapping("/{deviceId}/snapshot")
    public R<Map<String, Object>> snapshot(@PathVariable String deviceId) {
        Map<String, Object> points = new LinkedHashMap<>();
        for (SysDeviceTelemetry row : telemetryMapper.selectRecentDesc(SCAN)) {
            if (!deviceId.equals(row.getDeviceId())) {
                continue;
            }
            Map<String, Object> parsed = parseJson(row.getDataJson());
            String pointCode = parsed != null && parsed.get("pointCode") != null
                ? String.valueOf(parsed.get("pointCode")) : row.getDataType();
            if (pointCode != null && !points.containsKey(pointCode)) {
                points.put(pointCode, parsed != null ? parsed : row.getDataJson());
            }
        }
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("deviceId", deviceId);
        vo.put("pointCount", points.size());
        vo.put("points", points);
        return R.ok(vo);
    }

    private Map<String, Object> parseJson(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(json, Map.class);
        } catch (Exception e) {
            return null;
        }
    }
}
