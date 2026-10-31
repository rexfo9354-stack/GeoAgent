package org.mag.agent.workflow.node.impl;

import org.mag.agent.knowledge.MagKnowledgeProvider;
import org.mag.agent.knowledge.MagKnowledgeResult;
import org.mag.agent.workflow.node.WorkflowNodeExecutor;
import org.mag.common.core.exception.ServiceException;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * knowledge 节点：复用 MagKnowledgeProvider（不自行发起 HTTP），输出召回摘要与引用。
 * 输出：result / status / provider / citations；outputVar 非空时同时写全局别名。
 */
@Component
public class KnowledgeNodeExecutor implements WorkflowNodeExecutor {

    private final MagKnowledgeProvider knowledgeProvider;

    public KnowledgeNodeExecutor(MagKnowledgeProvider knowledgeProvider) {
        this.knowledgeProvider = knowledgeProvider;
    }

    @Override
    public String type() {
        return "knowledge";
    }

    @Override
    public NodeResult execute(NodeContext ctx) {
        String query = ctx.vars().render(ctx.text("query"));
        if (query.isBlank()) {
            throw new ServiceException("knowledge 节点检索语句不能为空");
        }
        MagKnowledgeResult kr = knowledgeProvider.retrieve(
            query, ctx.runId(), ctx.tenantId(), ctx.userId());
        if (kr == null) {
            throw new ServiceException("知识检索无返回");
        }
        String snippet = kr.getSnippet() == null ? "" : kr.getSnippet();
        List<Map<String, Object>> citations = kr.getCitations() == null ? List.of() : kr.getCitations();

        Map<String, Object> outputs = new LinkedHashMap<>();
        outputs.put("result", snippet);
        outputs.put("status", kr.getStatus());
        outputs.put("provider", kr.getProvider());
        outputs.put("citations", citations);
        outputs.put("text", snippet);

        String alias = ctx.text("outputVar");
        if (!alias.isBlank()) {
            ctx.vars().putAlias(alias, snippet);
        }
        ctx.vars().putAlias("knowledge", snippet);

        Map<String, Object> trace = new LinkedHashMap<>();
        trace.put("query", query);
        trace.put("topK", ctx.intValue("topK", 5));
        trace.put("provider", kr.getProvider());
        trace.put("status", kr.getStatus());
        return new NodeResult(outputs, null, trace);
    }
}
