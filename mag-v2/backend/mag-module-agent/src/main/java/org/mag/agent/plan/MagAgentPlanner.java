package org.mag.agent.plan;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 开放提问：先产出结构化意图 JSON，再映射为只读工具步骤。
 * 高风险 mission.dispatch 永不自动纳入计划。
 */
@Slf4j
@Component
public class MagAgentPlanner {

    private static final Pattern MISSION_ID = Pattern.compile(
        "(?:任务|mission|id)\\s*[#编号:]?\\s*(\\d+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern MISSION_ID_LOOSE = Pattern.compile("\\b(\\d{1,8})\\b");
    private static final Pattern THINK_BLOCK = Pattern.compile("(?is)<think>.*?</think>");

    private final ObjectMapper objectMapper;
    private final RestTemplate magRestTemplate;

    public MagAgentPlanner(ObjectMapper objectMapper, @Qualifier("magRestTemplate") RestTemplate magRestTemplate) {
        this.objectMapper = objectMapper;
        this.magRestTemplate = magRestTemplate;
    }

    @Value("${mag.agent.llm.enabled:false}")
    private boolean llmEnabled;

    @Value("${mag.agent.llm.base-url:}")
    private String llmBaseUrl;

    @Value("${mag.agent.llm.api-key:}")
    private String llmApiKey;

    @Value("${mag.agent.llm.model:gpt-4o-mini}")
    private String llmModel;

    public MagAgentPlan plan(String question) {
        return plan(question, null, null);
    }

    /** @param mapContext 可选 GIS 地图上下文（view/bbox/projectId），参与 LLM intent 提示 */
    public MagAgentPlan plan(String question, Map<String, Object> mapContext) {
        return plan(question, mapContext, null);
    }

    /**
     * @param history 本页已完成的问答（不含当前句）。追问且本轮没有新话题时，用上一轮问题补全指代。
     */
    public MagAgentPlan plan(String question, Map<String, Object> mapContext, List<MagChatTurn> history) {
        List<MagChatTurn> turns = sanitizeHistory(history);
        String effective = contextualQuestion(question, turns);
        if (llmEnabled && llmBaseUrl != null && !llmBaseUrl.isBlank()) {
            try {
                MagAgentPlan llmPlan = planWithLlmIntent(question, mapContext, turns);
                if (llmPlan != null && llmPlan.getIntent() != null
                    && llmPlan.getIntent().getIntent() != null
                    && !llmPlan.getIntent().getIntent().isBlank()) {
                    llmPlan.setPlanner("intent-json");
                    applyIntentToSteps(llmPlan);
                    sanitize(llmPlan);
                    markContext(llmPlan, question, effective);
                    return llmPlan;
                }
            } catch (Exception e) {
                log.warn("llm intent failed, fallback to rule: {}", e.getMessage());
            }
        }
        MagAgentPlan p = planWithRules(effective);
        p.setPlanner("rule");
        applyIntentToSteps(p);
        markContext(p, question, effective);
        return p;
    }

    MagAgentPlan planWithRules(String question) {
        String raw = question == null ? "" : question.trim();
        String q = raw.toLowerCase(Locale.ROOT);
        MagAgentIntent intent = new MagAgentIntent();
        MagAgentPlan plan = new MagAgentPlan();

        Long missionId = extractMissionId(raw);
        if (missionId != null) {
            intent.setMissionId(missionId);
        }

        boolean wantDispatch = containsAny(raw, "下发", "派发", "执行任务", "dispatch");
        boolean wantDevice = containsAny(raw, "设备", "终端", "无人机", "在线", "device", "uav");
        boolean wantMissionList = containsAny(raw, "任务列表", "最近任务", "飞行任务", "有哪些任务", "mission");
        boolean wantMissionWord = containsAny(raw, "任务", "mission", "飞行", "派单");
        boolean wantKnowledge = containsAny(raw, "磁扰", "重构", "深度学习", "论文", "知识", "方法", "地磁", "规范", "原理", "SOP", "流程");
        boolean wantOverview = containsAny(raw, "概况", "总览", "怎么样", "情况如何", "值班");
        boolean wantAlarm = containsAny(raw, "告警", "报警", "alarm");
        boolean wantCount = containsAny(raw, "几台", "多少", "几个", "数量", "kpi", "指标", "待审核");

        if (wantDispatch) {
            intent.setIntent("dispatch");
            intent.setConfidence(0.9);
            intent.setRationale("识别到下发/派发意图，需人工确认，不自动执行");
        } else if (wantKnowledge && (wantDevice || wantMissionWord || wantAlarm || wantCount)) {
            intent.setIntent("mix");
            intent.setConfidence(0.8);
            intent.setRationale("先问数再结合知识库解释");
        } else if (wantAlarm && !wantMissionWord) {
            intent.setIntent("alarm.list");
            intent.setConfidence(0.85);
            intent.setRationale("查询未处理告警");
        } else if (wantCount || (wantOverview && wantCount)) {
            intent.setIntent("kpi.snapshot");
            intent.setConfidence(0.9);
            intent.setRationale("值班指标快照（在线/任务/待审/告警）");
        } else if (missionId != null && wantMissionWord) {
            intent.setIntent("mission.get");
            intent.setConfidence(0.85);
            intent.setRationale("检测到任务 ID，查询任务详情");
        } else if (wantMissionWord && missionId == null
            && containsAny(raw, "详情", "具体", "编号", "那个任务")
            && !wantMissionList) {
            intent.setIntent("clarify");
            intent.setNeedClarify(true);
            intent.setClarifyQuestion("请提供要查询的任务编号（例如：任务 12 怎么样了？）");
            intent.setConfidence(0.7);
            intent.setRationale("要查任务详情但缺少 missionId");
        } else if (wantOverview || (wantDevice && (wantMissionList || wantMissionWord))) {
            intent.setIntent("overview");
            intent.setConfidence(0.75);
            intent.setRationale("同时关心设备与任务，给出值班概览");
        } else if (wantDevice) {
            intent.setIntent("device.list");
            intent.setConfidence(0.85);
            intent.setRationale("查询终端/设备");
        } else if (wantMissionList || (wantMissionWord && !wantKnowledge)) {
            intent.setIntent("mission.list");
            intent.setConfidence(0.8);
            intent.setRationale("查询飞行任务列表");
        } else if (wantKnowledge) {
            intent.setIntent("knowledge");
            intent.setConfidence(0.85);
            intent.setRationale("知识/方法类问题，走 Dify 知识库");
        } else {
            intent.setIntent("unsupported");
            intent.setConfidence(0.4);
            intent.setRationale("未匹配已知业务意图");
            intent.setClarifyQuestion(
                "我目前可以：①查设备/终端 ②查飞行任务列表或任务详情 ③回答地磁知识库问题。"
                    + "下发任务请到飞行任务页确认。请换一种问法试试。");
        }

        plan.setIntent(intent);
        plan.setRationale(intent.getRationale());
        return plan;
    }

    /**
     * 本轮已点明新话题时保持原句。
     * 只有「它 / 刚才 / 第一个 / 呢」这类承接，才把上一轮用户问题拼进来，并尽量补上历史里的任务编号。
     */
    String contextualQuestion(String question, List<MagChatTurn> history) {
        String raw = question == null ? "" : question.trim();
        if (history == null || history.isEmpty() || raw.isEmpty()) {
            return raw;
        }
        String lastUser = lastByRole(history, "user");
        if (lastUser == null || lastUser.isBlank()) {
            return raw;
        }
        boolean follow = isFollowUp(raw);
        if (!follow) {
            return raw;
        }
        Long inheritedId = extractMissionId(raw);
        if (inheritedId == null && (mentionsMission(raw) || !hasDomain(raw))) {
            inheritedId = extractMissionId(lastUser);
        }
        if (!hasDomain(raw)) {
            String merged = lastUser + "\n" + raw;
            if (inheritedId != null && extractMissionId(merged) == null) {
                merged = merged + " 任务 " + inheritedId;
            }
            return merged;
        }
        if (extractMissionId(raw) == null && inheritedId != null && mentionsMission(raw)) {
            return raw + " 任务 " + inheritedId;
        }
        return raw;
    }

    private static void markContext(MagAgentPlan plan, String question, String effective) {
        String raw = question == null ? "" : question.trim();
        if (effective == null || effective.isBlank() || effective.equals(raw)) {
            return;
        }
        plan.setEffectiveQuestion(effective);
        MagAgentIntent intent = plan.getIntent();
        if (intent == null) {
            return;
        }
        String why = intent.getRationale() == null ? "" : intent.getRationale();
        if (!why.startsWith("结合上一轮")) {
            intent.setRationale(why.isBlank() ? "结合上一轮对话。" : "结合上一轮对话。" + why);
        }
    }

    private static List<MagChatTurn> sanitizeHistory(List<MagChatTurn> history) {
        if (history == null || history.isEmpty()) {
            return List.of();
        }
        int from = Math.max(0, history.size() - 8);
        List<MagChatTurn> out = new ArrayList<>();
        for (int i = from; i < history.size(); i++) {
            MagChatTurn t = history.get(i);
            if (t == null || t.getContent() == null || t.getContent().isBlank()) {
                continue;
            }
            String role = t.getRole() == null ? "" : t.getRole().trim().toLowerCase(Locale.ROOT);
            if (!"user".equals(role) && !"assistant".equals(role)) {
                continue;
            }
            String content = t.getContent().trim();
            if (content.length() > 1000) {
                content = content.substring(0, 1000);
            }
            out.add(new MagChatTurn(role, content));
        }
        return out;
    }

    private static String lastByRole(List<MagChatTurn> history, String role) {
        for (int i = history.size() - 1; i >= 0; i--) {
            MagChatTurn t = history.get(i);
            if (t != null && role.equals(t.getRole()) && t.getContent() != null && !t.getContent().isBlank()) {
                return t.getContent().trim();
            }
        }
        return null;
    }

    private static boolean mentionsMission(String raw) {
        return containsAny(raw, "任务", "mission", "飞行", "派单");
    }

    private static boolean hasDomain(String raw) {
        return containsAny(raw,
            "下发", "派发", "执行任务", "dispatch",
            "设备", "终端", "无人机", "在线", "device", "uav",
            "任务", "mission", "飞行", "派单",
            "磁扰", "重构", "深度学习", "论文", "知识", "方法", "地磁", "规范", "原理", "sop", "流程",
            "概况", "总览", "值班",
            "告警", "报警", "alarm",
            "几台", "多少", "几个", "数量", "kpi", "指标", "待审核");
    }

    private static final Pattern FOLLOW_UP = Pattern.compile(
        "它|这个|那个|上述|上面|刚才|之前|继续|再详细|详细说|展开|然后呢|还有呢|第一个|第二个|第三个|其中|同上|接着");

    private static boolean isFollowUp(String raw) {
        if (raw == null || raw.isBlank()) {
            return false;
        }
        if (FOLLOW_UP.matcher(raw).find()) {
            return true;
        }
        String t = raw.trim();
        if (t.endsWith("呢") && t.length() <= 16) {
            return true;
        }
        return t.length() <= 8 && !hasDomain(t);
    }

    private MagAgentPlan planWithLlmIntent(String question, Map<String, Object> mapContext,
                                            List<MagChatTurn> history) throws Exception {
        String url = llmBaseUrl.replaceAll("/$", "") + "/chat/completions";
        StringBuilder user = new StringBuilder(question == null ? "" : question);
        if (mapContext != null && !mapContext.isEmpty()) {
            user.append("\n[mapContext]");
            if (mapContext.get("view") != null) {
                user.append(" view=").append(mapContext.get("view"));
            }
            if (mapContext.get("projectId") != null) {
                user.append(" projectId=").append(mapContext.get("projectId"));
            }
            if (mapContext.get("bbox") != null) {
                user.append(" bbox=").append(mapContext.get("bbox"));
            }
            if (mapContext.get("selectedId") != null) {
                user.append(" selectedId=").append(mapContext.get("selectedId"));
            }
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", llmModel);
        body.put("temperature", 0);
        // Ollama qwen3：尽量关思考；不支持时忽略
        body.put("think", false);
        List<Map<String, Object>> messages = new ArrayList<>();
        messages.add(Map.of("role", "system", "content",
            "你是 MAG 地磁智航（GIS/值班）意图分析器。只输出一个 JSON 对象，不要 markdown，不要解释。字段：\n"
                + "{\"intent\":\"device.list|mission.list|mission.get|kpi.snapshot|alarm.list|mix|knowledge|dispatch|clarify|overview|unsupported\","
                + "\"missionId\":null,\"deviceSn\":null,\"timeRange\":null,"
                + "\"needClarify\":false,\"clarifyQuestion\":\"\",\"confidence\":0.0,\"rationale\":\"...\"}\n"
                + "规则：查设备/终端→device.list；任务列表→mission.list；带任务数字ID的详情→mission.get；"
                + "方法/论文/磁扰/地磁知识→knowledge；下发派发→dispatch；缺槽位→clarify；"
                + "设备+任务概况→overview；先查数再解释→mix；无法支持→unsupported。禁止编造 missionId。"
                + "若附带 mapContext，可结合当前视图/视野理解问题，但仍只输出业务 intent（场景操控由前端规则另解析）。"
                + "若有对话历史：它/这个/刚才/继续/第一个/呢 要承接上一轮的话题、设备和任务编号；"
                + "本轮已经明确换了话题时，以本轮为准，不要把旧话题的 missionId 套过来。"));
        if (history != null) {
            for (MagChatTurn turn : history) {
                if (turn == null || turn.getContent() == null || turn.getContent().isBlank()) {
                    continue;
                }
                String role = "assistant".equalsIgnoreCase(turn.getRole()) ? "assistant" : "user";
                String content = turn.getContent().trim();
                if (content.length() > 500) {
                    content = content.substring(0, 500);
                }
                messages.add(Map.of("role", role, "content", content));
            }
        }
        messages.add(Map.of("role", "user", "content", user.toString()));
        body.put("messages", messages);
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        if (llmApiKey != null && !llmApiKey.isBlank()) {
            h.setBearerAuth(llmApiKey);
        }
        ResponseEntity<String> resp = magRestTemplate.postForEntity(url, new HttpEntity<>(body, h), String.class);
        JsonNode root = objectMapper.readTree(resp.getBody());
        String content = root.path("choices").path(0).path("message").path("content").asText("");
        content = THINK_BLOCK.matcher(content).replaceAll("").trim();
        if (content.startsWith("```")) {
            content = content.replaceAll("^```(?:json)?", "").replaceAll("```$", "").trim();
        }
        int l = content.indexOf('{');
        int r = content.lastIndexOf('}');
        if (l >= 0 && r > l) {
            content = content.substring(l, r + 1);
        }
        JsonNode n = objectMapper.readTree(content);
        MagAgentIntent intent = new MagAgentIntent();
        intent.setIntent(n.path("intent").asText("unsupported"));
        if (n.has("missionId") && !n.path("missionId").isNull()) {
            intent.setMissionId(n.path("missionId").asLong());
        }
        if (intent.getMissionId() == null) {
            intent.setMissionId(extractMissionId(question));
        }
        if (intent.getMissionId() == null && history != null && isFollowUp(question)) {
            String lastUser = lastByRole(history, "user");
            if (lastUser != null && (mentionsMission(question) || !hasDomain(question))) {
                intent.setMissionId(extractMissionId(lastUser));
            }
        }
        intent.setDeviceSn(textOrNull(n, "deviceSn"));
        intent.setTimeRange(textOrNull(n, "timeRange"));
        intent.setNeedClarify(n.path("needClarify").asBoolean(false));
        intent.setClarifyQuestion(textOrNull(n, "clarifyQuestion"));
        intent.setConfidence(n.path("confidence").asDouble(0.6));
        intent.setRationale(textOrNull(n, "rationale"));

        MagAgentPlan plan = new MagAgentPlan();
        plan.setIntent(intent);
        plan.setRationale(intent.getRationale());
        return plan;
    }

    /** 将 intent 映射为可执行只读工具步骤（dispatch/clarify/knowledge/unsupported → 无步骤）。 */
    void applyIntentToSteps(MagAgentPlan plan) {
        MagAgentIntent intent = plan.getIntent() == null ? new MagAgentIntent() : plan.getIntent();
        plan.setIntent(intent);
        List<MagAgentPlan.Step> steps = new ArrayList<>();
        String name = intent.getIntent() == null ? "unsupported" : intent.getIntent().trim();

        if (intent.isNeedClarify() || "clarify".equals(name)) {
            intent.setIntent("clarify");
            intent.setNeedClarify(true);
            if (intent.getClarifyQuestion() == null || intent.getClarifyQuestion().isBlank()) {
                intent.setClarifyQuestion("请补充关键信息后再查询（例如任务编号）。");
            }
            plan.setSteps(steps);
            plan.setRationale(intent.getRationale());
            return;
        }

        switch (name) {
            case "device.list" -> steps.add(step("device.list", null, 20));
            case "mission.list" -> steps.add(step("mission.list", null, 20));
            case "mission.get" -> {
                if (intent.getMissionId() == null) {
                    intent.setIntent("clarify");
                    intent.setNeedClarify(true);
                    intent.setClarifyQuestion("请提供任务编号，例如：任务 12 的状态？");
                } else {
                    steps.add(step("mission.get", intent.getMissionId(), 10));
                }
            }
            case "overview" -> {
                steps.add(step("kpi.snapshot", null, 1));
                steps.add(step("device.list", null, 8));
                steps.add(step("mission.list", null, 8));
                steps.add(step("alarm.list", null, 5));
            }
            case "kpi.snapshot" -> steps.add(step("kpi.snapshot", null, 1));
            case "alarm.list" -> steps.add(step("alarm.list", null, 10));
            case "mix" -> {
                steps.add(step("kpi.snapshot", null, 1));
                steps.add(step("device.list", null, 8));
                steps.add(step("mission.list", null, 8));
            }
            case "knowledge", "dispatch", "unsupported" -> {
                /* no tools */
            }
            default -> intent.setIntent("unsupported");
        }
        plan.setSteps(steps);
        if (plan.getRationale() == null || plan.getRationale().isBlank()) {
            plan.setRationale(intent.getRationale());
        }
    }

    private static MagAgentPlan.Step step(String tool, Long missionId, int limit) {
        MagAgentPlan.Step s = new MagAgentPlan.Step();
        s.setTool(tool);
        s.setMissionId(missionId);
        s.setLimit(limit);
        return s;
    }

    private static Long extractMissionId(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        Matcher m = MISSION_ID.matcher(raw);
        if (m.find()) {
            return Long.parseLong(m.group(1));
        }
        if (raw.contains("任务") || raw.toLowerCase(Locale.ROOT).contains("mission")) {
            Matcher loose = MISSION_ID_LOOSE.matcher(raw);
            if (loose.find()) {
                return Long.parseLong(loose.group(1));
            }
        }
        return null;
    }

    private static boolean containsAny(String text, String... keys) {
        if (text == null) {
            return false;
        }
        String lower = text.toLowerCase(Locale.ROOT);
        for (String k : keys) {
            if (k == null) {
                continue;
            }
            if (text.contains(k) || lower.contains(k.toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }

    private static String textOrNull(JsonNode n, String field) {
        JsonNode v = n.path(field);
        if (v.isMissingNode() || v.isNull()) {
            return null;
        }
        String s = v.asText();
        return s == null || s.isBlank() ? null : s;
    }

    private static void sanitize(MagAgentPlan plan) {
        plan.getSteps().removeIf(s ->
            s.getTool() == null
                || s.getTool().isBlank()
                || s.getTool().toLowerCase(Locale.ROOT).contains("dispatch"));
    }
}
