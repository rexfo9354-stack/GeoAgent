package org.mag.stream.controller;

import lombok.RequiredArgsConstructor;
import org.mag.common.core.R;
import org.mag.device.api.DeviceLookup;
import org.mag.device.api.DeviceRef;
import org.mag.stream.model.AlignedMagFrame;
import org.mag.stream.service.MagFrameAlignService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * 磁测帧查询：按设备与时间范围返回磁场分量，并对齐最近的 GNSS 位置。
 *
 * <p>GET /mag/stream/mag-frames/magnetic?sn=&amp;start=&amp;end=&amp;toleranceMs=&amp;limit=</p>
 */
@RestController
@RequestMapping("/mag/stream/mag-frames")
@ConditionalOnProperty(prefix = "mag.stream", name = "api-enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
public class MagFrameController {

    private static final Duration MAX_RANGE = Duration.ofHours(24);
    private static final long MAX_TOLERANCE_MS = 5_000L;
    private static final int MAX_LIMIT = 2_000;

    private final DeviceLookup deviceQuery;
    private final MagFrameAlignService alignService;

    @GetMapping("/magnetic")
    public R<List<AlignedMagFrame>> magnetic(
            @RequestParam String sn,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime end,
            @RequestParam(defaultValue = "500") long toleranceMs,
            @RequestParam(defaultValue = "500") int limit) {
        if (!start.isBefore(end)) {
            return R.fail("start must be before end");
        }
        if (Duration.between(start, end).compareTo(MAX_RANGE) > 0) {
            return R.fail("time range must not exceed 24h");
        }
        Optional<DeviceRef> device = deviceQuery.findBySn(sn);
        if (device.isEmpty()) {
            return R.fail("device not found");
        }
        long tol = Math.max(0L, Math.min(toleranceMs, MAX_TOLERANCE_MS));
        int size = Math.max(1, Math.min(limit, MAX_LIMIT));
        return R.ok(alignService.align(device.get().id(), start, end, tol, size));
    }
}
