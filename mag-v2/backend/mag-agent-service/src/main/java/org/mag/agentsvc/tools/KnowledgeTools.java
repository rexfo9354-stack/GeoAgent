package org.mag.agentsvc.tools;

import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.mag.agentsvc.client.MagKnowledgeClient;
import org.mag.agentsvc.client.MagKnowledgeClient.Hit;
import org.mag.agentsvc.dialog.MagDialogStateMachine;
import org.mag.agentsvc.knowledge.MagAppKnowledgeContext;
import org.mag.agentsvc.knowledge.MagCitationContext;
import org.mag.agentsvc.knowledge.MagKnowledgeTopics;
import org.mag.agentsvc.knowledge.MagKnowledgeReranker;
import org.mag.agentsvc.knowledge.MagQueryExpansionService;
import org.mag.agentsvc.security.MagUntrusted;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * LC4j @Tool：默认仅 query 改写 + hybrid 检索；multi-query/HyDE/LLM 重排可配置开启。
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "mag.agent.ai.enabled", havingValue = "true")
public class KnowledgeTools {

    private final MagKnowledgeClient knowledge;
    private final ObjectProvider<MagKnowledgeReranker> rerankerProvider;
    private final ObjectProvider<MagQueryExpansionService> expansionProvider;
    private final ObjectProvider<MagDialogStateMachine> dialogProvider;
    private final org.mag.agentsvc.service.MagAgentBudgetService budget;

    @Value("${mag.agent.knowledge.rerank-enabled:false}")
    private boolean rerankEnabled;

    @Value("${mag.agent.knowledge.rerank-mode:none}")
    private String defaultRerankMode;

    @Value("${mag.agent.knowledge.rerank-final-k:5}")
    private int rerankFinalK;

    @Value("${mag.agent.knowledge.top-k:5}")
    private int topK;

    @Value("${mag.agent.knowledge.graph-expand:true}")
    private boolean graphExpand;

    @Tool("在地磁平台知识库中检索：地磁探测原理、设备使用说明、IGRF 参考场、地磁异常、标定规程。"
        + "返回带 [1][2]… 编号的片段；回答时必须引用这些编号，禁止无引用编造。")
    public String knowledgeSearch(@P("检索问题") String query) {
        try {
            budget.countToolFromContext();
            // 工具线程必须与请求线程一致：否则租户会回落到配置默认值（多租户下等于串库），
            // 而且 MagCitationContext 写在了别的线程上，引用校验会永远拿不到片段。
            org.mag.agentsvc.knowledge.MagAgentRequestContext.Ctx reqCtx =
                org.mag.agentsvc.knowledge.MagAgentRequestContext.get();
            if (reqCtx == null) {
                log.warn("knowledgeSearch: 工具执行线程无请求上下文（thread={}），租户将回落到默认配置 —— "
                    + "多租户部署下会跨租户检索，引用校验也会失效", Thread.currentThread().getName());
            }
            MagAppKnowledgeContext.Scope scope = MagAppKnowledgeContext.get();
            String mode = scope == null ? null : scope.mode();
            String rerankMode = scope != null && scope.rerankMode() != null && !scope.rerankMode().isBlank()
                ? scope.rerankMode()
                : (defaultRerankMode == null || defaultRerankMode.isBlank() ? "none" : defaultRerankMode);

            String searchQuery = query == null ? "" : query.trim();
            List<String> extraQueries = List.of();
            String hyde = null;
            MagQueryExpansionService expansion = expansionProvider.getIfAvailable();
            if (expansion != null && !searchQuery.isBlank()) {
                MagQueryExpansionService.Expansion ex = expansion.expand(searchQuery);
                if (ex.getRewritten() != null && !ex.getRewritten().isBlank()) {
                    searchQuery = ex.getRewritten();
                }
                extraQueries = ex.getVariants() == null ? List.of() : ex.getVariants();
                hyde = ex.getHydePassage();
            }

            List<String> cols = MagKnowledgeTopics.collectionsFor(
                searchQuery, scope == null ? null : scope.collectionCodes());

            boolean llmRerank = rerankEnabled
                && !"none".equalsIgnoreCase(rerankMode)
                && !"cross_encoder".equalsIgnoreCase(rerankMode)
                && rerankerProvider.getIfAvailable() != null;
            boolean serverRerank = rerankEnabled && "cross_encoder".equalsIgnoreCase(rerankMode);

            MagKnowledgeClient.SearchOut out = (llmRerank || serverRerank)
                ? knowledge.searchHits(searchQuery, 0, cols, mode, serverRerank,
                    extraQueries, hyde, graphExpand)
                : knowledge.searchHits(searchQuery, topK, cols, mode, false,
                    extraQueries, hyde, graphExpand);
            if (!"OK".equals(out.getStatus())) {
                MagCitationContext.set(List.of());
                String note = out.getNote() == null ? "" : out.getNote();
                log.warn("knowledge tool degraded: {} {}", out.getStatus(), note);
                return "知识检索不可用（" + out.getStatus() + (note.isBlank() ? "" : "：" + note) + "），"
                    + "请明确告知用户知识库暂不可用，禁止编造规范内容。";
            }
            List<Hit> hits = out.getHits();
            if (llmRerank) {
                hits = rerankerProvider.getIfAvailable().rerank(searchQuery, hits);
            }
            if (hits.isEmpty()) {
                MagCitationContext.set(List.of());
                notifyTool(0);
                return "知识库未命中相关内容。请明确回答「未命中」，禁止编造。";
            }
            int take = (llmRerank || serverRerank) ? rerankFinalK : hits.size();
            take = Math.min(take, hits.size());
            List<MagCitationContext.Cite> cites = new ArrayList<>();
            StringBuilder sb = new StringBuilder();
            sb.append("检索查询：").append(searchQuery);
            if (extraQueries != null && !extraQueries.isEmpty()) {
                sb.append("；扩展：").append(String.join(" | ", extraQueries));
            }
            if (hyde != null && !hyde.isBlank()) {
                sb.append("；已启用 HyDE");
            }
            sb.append('\n');
            sb.append("以下片段按编号引用；回答中必须使用 [n] 标注依据，禁止无引用编造。\n\n");
            for (int i = 0; i < take; i++) {
                Hit h = hits.get(i);
                int idx = i + 1;
                String content = h.getContent() == null ? "" : h.getContent();
                if (content.length() > 600) {
                    content = content.substring(0, 600) + "…";
                }
                cites.add(new MagCitationContext.Cite(idx, h.getTitle(), h.getSource(), content));
                if (i > 0) {
                    sb.append("\n\n");
                }
                sb.append('[').append(idx).append("] 【").append(h.getTitle()).append("】");
                if (h.getSource() != null && !h.getSource().isBlank()) {
                    sb.append("(").append(h.getSource()).append(")");
                }
                if (h.getRerankScore() != null) {
                    sb.append("[相关度").append(String.format("%.1f", h.getRerankScore())).append("/10]");
                }
                sb.append('\n').append(content);
            }
            MagCitationContext.set(cites);
            notifyTool(take);
            // 命中日志：线上排查"这句回答到底查没查知识库"只有这里看得到
            log.info("knowledgeSearch ok: hits={} topK={} mode={} rerank={} query={}",
                take, topK, mode, llmRerank || serverRerank, searchQuery);
            // 间接注入防护：文档正文属不可信数据，加边界标记（配合系统提示红线，二者缺一不可）
            return MagUntrusted.wrap(sb.toString());
        } catch (Exception e) {
            MagCitationContext.set(List.of());
            log.warn("knowledge tool error: {}", e.getMessage());
            return "知识检索出现异常。请告知用户稍后重试，禁止编造。";
        }
    }

    private void notifyTool(int hitCount) {
        MagDialogStateMachine dialog = dialogProvider.getIfAvailable();
        if (dialog != null) {
            dialog.onToolExecuted("knowledgeSearch", Map.of("hits", hitCount));
        }
    }
}
