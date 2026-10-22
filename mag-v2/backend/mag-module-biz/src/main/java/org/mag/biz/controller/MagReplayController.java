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
 * 回放域（移植旧栈 MagController replay 段；契约 /mag/replay/{meta,nav,series}）。
 *
 * @author mag-v2
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/mag/replay")
public class MagReplayController {

    private final MagSeriesService seriesService;

    @GetMapping("/meta")
    public R<Map<String, Object>> meta(@RequestParam(required = false) Long missionId,
                                       @RequestParam(required = false) String missionCode) {
        return R.ok(seriesService.replayMeta(missionId, missionCode));
    }

    @GetMapping("/nav")
    public R<Map<String, Object>> nav(
        @RequestParam(required = false) Long missionId,
        @RequestParam(required = false) String missionCode,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to,
        @RequestParam(defaultValue = "500") int limit) {
        return R.ok(seriesService.replayNav(missionId, missionCode, from, to, limit));
    }

    @GetMapping("/series")
    public R<Map<String, Object>> series(
        @RequestParam(required = false) Long missionId,
        @RequestParam(required = false) String missionCode,
        @RequestParam(required = false) String type,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to,
        @RequestParam(defaultValue = "200") int downsample) {
        return R.ok(seriesService.curveSeries(missionId, null, missionCode, null, null, type, from, to, downsample));
    }
}
