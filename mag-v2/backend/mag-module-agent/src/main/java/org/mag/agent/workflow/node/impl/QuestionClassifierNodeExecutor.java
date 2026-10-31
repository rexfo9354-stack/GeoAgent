package org.mag.agent.workflow.node.impl;

import com.fasterxml.jackson.databind.JsonNode;
import org.mag.agent.workflow.WorkflowModelClient;
import org.mag.agent.workflow.node.WorkflowNodeExecutor;
import org.mag.common.core.exception.ServiceException;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 问题分类节点：LLM 按给定类别返回 class_id，出边按 class_id 选择。
 * 输出：class_id、class_name、raw。
 */
@Component
public class QuestionClassifierNodeExecutor implements WorkflowNodeExecutor {

    private final WorkflowModelClient modelClient;

    public QuestionClassifierNodeExecutor(WorkflowModelClient modelClient) {
        this.modelClient = modelClient;
    }

    @Override
    public String type() {
        return "question-classifier";
    }

    @Override
    public NodeResult execute(NodeContext ctx) {
        JsonNode classesNode = ctx.node("classes");
        if (classesNode == null || !classesNode.isArray() || classesNode.isEmpty()) {
            throw new ServiceException("问题分类节点至少需要一个类别");
        }
        String input = ctx.vars().render(ctx.text("input"));
        if (input.isBlank()) {
            throw new ServiceException("问题分类节点输入为空");
        }
        String instruction = ctx.text("instruction");

        List<Map<String, Object>> classes = new ArrayList<>();
        StringBuilder catalog = new StringBuilder();
        for (JsonNode c : classesNode) {
            String id = c.path("id").asText("");
            String name = c.path("name").asText("");
            String desc = c.path("description").asText("");
            if (id.isBlank()) {
                continue;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", id);
            item.put("name", name);
            item.put("description", desc);
            classes.add(item);
            catalog.append("- id=").append(id).append("，名称=").append(name);
            if (!desc.isBlank()) {
                catalog.append("，说明=").append(desc);
            }
            catalog.append('\n');
        }
        if (classes.isEmpty()) {
            throw new ServiceException("问题分类节点类别缺少 id");
        }

        String system = "你是文本分类器。只输出 JSON：{\"class_id\":\"<类别id>\"}，不要输出任何解释。";
        String prompt = (instruction.isBlank() ? "" : instruction + "\n\n")
            + "可选类别：\n" + catalog
            + "\n待分类内容：\n" + input;

        WorkflowModelClient.ChatResponse resp = modelClient.chat(
            List.of(Map.of("role", "system", "content", system),
                Map.of("role", "user", "content", prompt)),
            ctx.text("model"), 0.0, 64);

        String raw = resp.content() == null ? "" : resp.content();
        String classId = matchClass(raw, classes);
        if (classId == null) {
            throw new ServiceException("问题分类结果无法识别: " + raw);
        }
        String className = classes.stream()
            .filter(c -> classId.equals(c.get("id")))
            .map(c -> String.valueOf(c.get("name")))
            .findFirst().orElse(classId);

        Map<String, Object> outputs = new LinkedHashMap<>();
        outputs.put("class_id", classId);
        outputs.put("class_name", className);
        outputs.put("raw", raw);

        Map<String, Object> trace = new LinkedHashMap<>();
        trace.put("input", input);
        trace.put("classId", classId);
        trace.put("raw", raw);
        return new NodeResult(outputs, classId, trace);
    }

    private String matchClass(String raw, List<Map<String, Object>> classes) {
        String lower = raw.toLowerCase(Locale.ROOT);
        // 1) 优先 JSON 里的 class_id
        int idx = lower.indexOf("\"class_id\"");
        if (idx >= 0) {
            String rest = lower.substring(idx + 10);
            String id = rest.replaceFirst("^[\\s:=\"]*", "").replaceAll("[\"',}].*$", "").trim();
            for (Map<String, Object> c : classes) {
                if (String.valueOf(c.get("id")).equalsIgnoreCase(id)) {
                    return String.valueOf(c.get("id"));
                }
            }
        }
        // 2) 退化为命中类别 id / 名称
        for (Map<String, Object> c : classes) {
            String id = String.valueOf(c.get("id"));
            String name = String.valueOf(c.get("name"));
            if (!id.isBlank() && lower.contains(id.toLowerCase(Locale.ROOT))) {
                return id;
            }
            if (!name.isBlank() && lower.contains(name.toLowerCase(Locale.ROOT))) {
                return id;
            }
        }
        return null;
    }
}
