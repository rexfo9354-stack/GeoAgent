package org.mag.agent.knowledge;

import lombok.RequiredArgsConstructor;
import org.mag.agent.dify.MagDifyKnowledgeClient;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Dify 对照实现（§8.9 阶段2 保留）：包装既有 MagDifyKnowledgeClient，行为与阶段0 一致。
 * 默认装配（mag.agent.knowledge.provider=dify 或未配置）——部署零行为变化。
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "mag.agent.knowledge.provider", havingValue = "dify")
public class MagDifyKnowledgeProvider implements MagKnowledgeProvider {

    private final MagDifyKnowledgeClient dify;

    @Override
    public String name() {
        return "dify";
    }

    @Override
    public MagKnowledgeResult retrieve(String question, String runId, Long tenantId, Long userId) {
        MagDifyKnowledgeClient.Result r = dify.retrieve(question, runId, tenantId, userId);
        MagKnowledgeResult out = new MagKnowledgeResult();
        out.setStatus(r.getStatus());
        out.setNote(r.getNote());
        out.setSnippet(r.getSnippet());
        out.setProvider(name());
        return out;
    }
}
