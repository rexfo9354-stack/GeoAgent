package org.mag.agentsvc.knowledge;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.langchain4j.model.chat.ChatModel;
import lombok.extern.slf4j.Slf4j;
import org.mag.agentsvc.client.MagKnowledgeClient.Hit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 阶段7：LLM 重排（rerank）。
 * 召回 candidate-k 条 → 模型按相关性打 0-10 分 → 降序截取 final-k 条。
 * 降级红线：模型不可用或输出解析失败时原序返回，不中断检索链路。
 */
@Slf4j
@Component
@ConditionalOnExpression("'${mag.agent.mode:platform}' == 'local' and ${mag.agent.ai.enabled:false}")
public class MagKnowledgeReranker {

    private final ChatModel chatModel;
    private final ObjectMapper objectMapper;

    @Value("${mag.agent.knowledge.rerank-final-k:5}")
    private int finalK;

    public MagKnowledgeReranker(ChatModel chatModel, ObjectMapper objectMapper) {
        this.chatModel = chatModel;
        this.objectMapper = objectMapper;
    }

    /**
     * 重排：返回按相关性降序的前 final-k 条；异常时原样返回（fail-open，检索链路不中断）。
     */
    public List<Hit> rerank(String query, List<Hit> hits) {
        if (hits == null || hits.size() <= 1) {
            return hits;
        }
        try {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < hits.size(); i++) {
                Hit h = hits.get(i);
                String content = h.getContent() == null ? "" : h.getContent();
                if (content.length() > 400) {
                    content = content.substring(0, 400);
                }
                sb.append(i).append(". 【").append(h.getTitle()).append("】");
                if (h.getSource() != null && !h.getSource().isBlank()) {
                    sb.append("(").append(h.getSource()).append(")");
                }
                sb.append('\n').append(content.replace('\n', ' ')).append('\n');
            }
            String prompt = "对以下知识片段与问题的相关性打0-10分（整数），只返回JSON数组，格式 [{\"i\":0,\"s\":9}]，不要任何其他文字。\n"
                    + "问题：" + (query == null ? "" : query) + "\n片段：\n" + sb;
            String out = chatModel.chat(prompt);
            JsonNode arr = objectMapper.readTree(extractJsonArray(out));
            if (!arr.isArray()) {
                log.warn("rerank 输出非数组，原序返回");
                return hits;
            }
            double[] scores = new double[hits.size()];
            Arrays.fill(scores, -1);
            for (JsonNode node : arr) {
                int i = node.path("i").asInt(-1);
                if (i >= 0 && i < scores.length) {
                    scores[i] = node.path("s").asDouble(0);
                }
            }
            // 下标稳定排序：分数降序，同分保持原序
            Integer[] idx = new Integer[hits.size()];
            for (int i = 0; i < idx.length; i++) {
                idx[i] = i;
            }
            Arrays.sort(idx, (x, y) -> {
                int c = Double.compare(scores[y], scores[x]);
                return c != 0 ? c : Integer.compare(x, y);
            });
            List<Hit> out2 = new ArrayList<>();
            int take = finalK > 0 ? Math.min(finalK, hits.size()) : hits.size();
            for (int i = 0; i < take; i++) {
                Hit h = hits.get(idx[i]);
                h.setRerankScore(scores[idx[i]]);
                out2.add(h);
            }
            return out2;
        } catch (Exception e) {
            log.warn("rerank 降级（原序返回）: {}", e.getMessage());
            return hits;
        }
    }

    /** 从模型输出中提取 JSON 数组文本（容忍前后缀说明文字） */
    private static String extractJsonArray(String s) {
        if (s == null) {
            return "[]";
        }
        int l = s.indexOf('[');
        int r = s.lastIndexOf(']');
        if (l < 0 || r <= l) {
            return "[]";
        }
        return s.substring(l, r + 1);
    }
}
