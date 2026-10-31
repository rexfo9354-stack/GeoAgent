package org.mag.gateway.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.mag.gateway.mapper.ModelUsageMapper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

/**
 * 计量异步落库（阶段4-D）：写库失败仅记日志，不影响模型调用主链路。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ModelUsageRecorder {

    private final ModelUsageMapper mapper;

    @Async
    public void record(String caller, String provider, String model,
                       int promptTokens, int completionTokens, int totalTokens) {
        try {
            mapper.insert(caller, provider, model, promptTokens, completionTokens, totalTokens);
        } catch (Exception e) {
            log.warn("model usage persist fail caller={} model={}: {}", caller, model, e.getMessage());
        }
    }
}
