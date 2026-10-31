package org.mag.infra.reliability;

import lombok.RequiredArgsConstructor;
import org.mag.common.core.R;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 阶段2 可靠事件运维面：Outbox 积压 / 死信 / commandId 对账快照。
 */
@RestController
@RequestMapping("/mag/infra/outbox")
@RequiredArgsConstructor
@ConditionalOnBean(MagOutboxMetricsSampler.class)
public class MagOutboxReliabilityController {

    private final MagOutboxMetricsSampler sampler;

    @GetMapping("/stats")
    public R<Map<String, Object>> stats() {
        return R.ok(sampler.latest().toMap());
    }

    @GetMapping("/sample")
    public R<Map<String, Object>> sampleNow() {
        return R.ok(sampler.collect().toMap());
    }
}
