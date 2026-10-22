package org.mag.biz.controller;

import lombok.RequiredArgsConstructor;
import org.mag.biz.service.MagSeriesService;
import org.mag.common.core.R;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * 遥测时序曲线（移植旧栈 MagController /telemetry/series；契约 /mag/telemetry/series）。
 *
 * @author mag-v2
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/mag/telemetry")
public class MagTelemetryController {

    private final MagSeriesService seriesService;

    @GetMapping("/series")
    public R<Map<String, Object>> series(
        @RequestParam(required = false) Long missionId,
        @RequestParam(required = false) Long taskId,
        @RequestParam(required = false) String missionCode,
        @RequestParam(required = false) Long deviceId,
        @RequestParam(required = false) String deviceSn,
        @RequestParam(required = false) String type,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to,
        @RequestParam(defaultValue = "150") int downsample) {
        return R.ok(seriesService.curveSeries(missionId, taskId, missionCode, deviceId, deviceSn, type, from, to, downsample));
    }
}
