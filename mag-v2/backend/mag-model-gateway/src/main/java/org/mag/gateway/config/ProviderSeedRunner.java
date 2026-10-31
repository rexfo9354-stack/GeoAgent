package org.mag.gateway.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.mag.gateway.entity.ModelProvider;
import org.mag.gateway.mapper.ModelProviderMapper;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Provider 播种（阶段4-E）：启动时把 yml 静态 providers 以 INSERT-if-absent 写入 DB，
 * 不覆盖 DB 已有配置（DB 为运行时事实源，yml 仅首次兜底）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ProviderSeedRunner implements ApplicationRunner {

    private final MagModelProps props;
    private final ModelProviderMapper mapper;

    @Override
    public void run(ApplicationArguments args) {
        props.getProviders().forEach((name, p) -> {
            try {
                if (mapper.findByName(name).isPresent()) {
                    return;
                }
                ModelProvider row = new ModelProvider();
                row.setName(name);
                row.setType(p.getType());
                row.setBaseUrl(p.getBaseUrl());
                row.setApiKey(p.getApiKey());
                row.setDefaultModel(p.getDefaultModel());
                row.setTimeoutSeconds(p.getTimeoutSeconds());
                row.setEnabled(p.isEnabled());
                row.setTenantId(0L);
                row.setCreatedBy("yml-seed");
                mapper.insert(row);
                log.info("model provider seeded from yml: {}", name);
            } catch (Exception e) {
                // 播种失败不阻断启动（表可能尚未迁移完成时由 flyway 顺序保证，此处仅兜底）
                log.warn("model provider seed fail {}: {}", name, e.getMessage());
            }
        });
    }
}
