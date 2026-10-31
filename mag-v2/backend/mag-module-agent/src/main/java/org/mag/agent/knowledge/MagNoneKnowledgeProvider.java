package org.mag.agent.knowledge;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * 显式关闭知识检索（provider=none）：固定返回 SKIPPED，用于验收/排障。
 */
@Component
@ConditionalOnProperty(name = "mag.agent.knowledge.provider", havingValue = "none")
public class MagNoneKnowledgeProvider implements MagKnowledgeProvider {

    @Override
    public String name() {
        return "none";
    }

    @Override
    public MagKnowledgeResult retrieve(String question, String runId, Long tenantId, Long userId) {
        MagKnowledgeResult r = new MagKnowledgeResult();
        r.setStatus("SKIPPED");
        r.setNote("provider=none，知识检索已显式关闭");
        r.setProvider(name());
        return r;
    }
}
