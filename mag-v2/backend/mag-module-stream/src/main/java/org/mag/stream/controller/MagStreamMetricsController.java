package org.mag.stream.controller;

import lombok.RequiredArgsConstructor;
import org.mag.common.core.R;
import org.mag.stream.service.MagStreamIngestService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 流指标观测端点（路径沿旧栈 MagStreamMonitorController /mag/monitor/metrics，
 * 字段为 v2 语义：ingest* 计数 + dbRows 实时 COUNT + last* 最近一条）。
 * 旧容器未部署该端点（NEW_ONLY，黄金 diff 判定同 dashboard/infra 本批）。
 *
 * @author mag-v2
 */
@RestController
@RequestMapping("/mag/monitor")
@ConditionalOnProperty(prefix = "mag.stream", name = "api-enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
public class MagStreamMetricsController {

    private final MagStreamIngestService ingestService;

    @GetMapping("/metrics")
    public R<Map<String, Object>> metrics() {
        return R.ok(ingestService.metrics());
    }
}
