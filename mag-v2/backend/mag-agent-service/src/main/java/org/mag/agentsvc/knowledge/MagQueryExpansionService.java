package org.mag.agentsvc.knowledge;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.langchain4j.model.chat.ChatModel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * RAG 查询增强：改写 / 多查询扩展 / HyDE（假想答案）。
 * 失败 fail-open：返回原 query，不阻断检索。
 */
@Slf4j
@Component
@ConditionalOnExpression("'${mag.agent.mode:platform}' == 'local' and ${mag.agent.ai.enabled:false}")
public class MagQueryExpansionService {

    private final ChatModel chatModel;
    private final ObjectMapper objectMapper;

    @Value("${mag.agent.knowledge.query-rewrite:true}")
    private boolean rewriteEnabled;

    @Value("${mag.agent.knowledge.multi-query:true}")
    private boolean multiQueryEnabled;

    @Value("${mag.agent.knowledge.multi-query-n:3}")
    private int multiQueryN;

    @Value("${mag.agent.knowledge.hyde:true}")
    private boolean hydeEnabled;

    public MagQueryExpansionService(ChatModel chatModel, ObjectMapper objectMapper) {
        this.chatModel = chatModel;
        this.objectMapper = objectMapper;
    }

    public Expansion expand(String rawQuery) {
        String q = rawQuery == null ? "" : rawQuery.trim();
        Expansion e = new Expansion();
        e.setOriginal(q);
        e.setRewritten(q);
        if (q.isBlank()) {
            return e;
        }
        try {
            if (rewriteEnabled) {
                String rw = oneLine(chatModel.chat("""
                    将下列用户问题改写成更适合知识库检索的简洁中文查询（保留关键实体与数字，去掉口语客套）。
                    只输出改写后的查询，不要解释。
                    问题：%s
                    """.formatted(q)));
                if (rw != null && !rw.isBlank()) {
                    e.setRewritten(rw);
                }
            }
            String seed = e.getRewritten();
            if (multiQueryEnabled && multiQueryN > 0) {
                String out = chatModel.chat("""
                    为知识库检索生成 %d 条互补的中文查询变体（同义改写/换角度/补全术语），覆盖原问题不同侧面。
                    只返回 JSON 字符串数组，例如 ["q1","q2"]，不要其他文字。
                    原问题：%s
                    """.formatted(Math.min(multiQueryN, 5), seed));
                e.setVariants(parseStringArray(out, seed));
            }
            if (hydeEnabled) {
                String hypo = chatModel.chat("""
                    假设你是地磁/运维知识库中的规范文档，针对问题写一段 80~150 字的假想答案段落（可含数字与术语）。
                    只输出段落正文，不要标题或解释。若问题与领域无关，输出空字符串。
                    问题：%s
                    """.formatted(seed));
                if (hypo != null && !hypo.isBlank() && hypo.length() >= 20) {
                    e.setHydePassage(hypo.trim());
                }
            }
        } catch (Exception ex) {
            log.warn("query expansion degraded: {}", ex.getMessage());
        }
        return e;
    }

    private List<String> parseStringArray(String out, String seed) {
        Set<String> set = new LinkedHashSet<>();
        try {
            JsonNode arr = objectMapper.readTree(extractJsonArray(out));
            if (arr.isArray()) {
                for (JsonNode n : arr) {
                    if (n.isTextual()) {
                        String s = n.asText().trim();
                        if (!s.isBlank() && !s.equalsIgnoreCase(seed)) {
                            set.add(s);
                        }
                    }
                }
            }
        } catch (Exception e) {
            log.debug("multi-query parse fail: {}", e.getMessage());
        }
        return new ArrayList<>(set);
    }

    private static String oneLine(String s) {
        if (s == null) {
            return "";
        }
        return s.replace('\n', ' ').trim();
    }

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

    @lombok.Data
    public static class Expansion {
        private String original;
        private String rewritten;
        private List<String> variants = List.of();
        private String hydePassage;
    }
}
