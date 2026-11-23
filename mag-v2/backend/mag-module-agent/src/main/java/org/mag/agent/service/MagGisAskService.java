package org.mag.agent.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.mag.agent.dify.MagDifyKnowledgeClient;
import org.mag.agent.gis.GisSceneCommand;
import org.mag.agent.gis.GisSceneCommandParser;
import org.mag.agent.gis.MagSceneWorkflow;
import org.mag.agent.plan.MagAgentIntent;
import org.mag.agent.plan.MagAgentPlan;
import org.mag.agent.plan.MagAgentPlanner;
import org.mag.common.core.exception.ServiceException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * gis-map「地磁智航」：知识 / 业务 / 场景命令统一入口。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MagGisAskService {

    private final MagAgentPlanner planner;
    private final MagAgentToolService toolService;
    private final MagDifyKnowledgeClient dify;
    private final GisSceneCommandParser sceneParser;
    private final ObjectMapper objectMapper;
    private final RestTemplate knowledgeRestTemplate = createKnowledgeRestTemplate();
    private final RestTemplate agentRestTemplate = createAgentRestTemplate();

    private static RestTemplate createKnowledgeRestTemplate() {
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(5000);
        f.setReadTimeout(30000);
        return new RestTemplate(f);
    }

    private static RestTemplate createAgentRestTemplate() {
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(3000);
        // LangChain4j 本地编排调用本地小模型推理（可达分钟级），放宽读超时
        f.setReadTimeout(180000);
        return new RestTemplate(f);
    }

    @Value("${mag.agent.knowledge.base-url:}")
    private String knowledgeBaseUrl;

    @Value("${mag.agent.knowledge.key:}")
    private String knowledgeKey;

    @Value("${mag.agent.mcp.base-url:}")
    private String agentBaseUrl;

    @Value("${mag.agent.tool-key:}")
    private String toolKey;

    public Map<String, Object> ask(
        String question,
        String conversationId,
        String forceMode,
        Map<String, Object> mapContext,
        Long tenantId,
        Long userId
    ) {
        if (question == null || question.isBlank()) {
            throw new ServiceException("问题不能为空");
        }
        String q = question.trim();
        if (q.length() > 1800) {
            throw new ServiceException("问题过长");
        }

        String mode = forceMode == null ? "" : forceMode.trim().toLowerCase(Locale.ROOT);
        List<GisSceneCommand> sceneCommands = sceneParser.parse(q);
        boolean sceneHint = !sceneCommands.isEmpty() || sceneParser.looksLikeScene(q);

        MagAgentPlan plan = planner.plan(q, mapContext);
        MagAgentIntent intent = plan.getIntent() == null ? new MagAgentIntent() : plan.getIntent();
        String bizName = intent.getIntent() == null ? "unsupported" : intent.getIntent();

        String route = resolveRoute(mode, sceneHint, sceneCommands, bizName, intent);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("conversationId", conversationId);
        out.put("intent", route);
        out.put("channel", "gis-map");
        out.put("mapContext", mapContext == null ? Map.of() : mapContext);
        out.put("citations", List.of());
        out.put("business", Map.of());
        out.put("sceneCommands", List.of());

        // 接入大模型：自动模式下「识别不了」或「知识类」问题（且非场景操控），交给 LangChain4j 编排。
        // 知识类走 agent-service 的 knowledgeSearch 工具（检索+重排+引用+生成），识别不了则自由回答。
        // 失败（未配置/调用异常）则静默降级，继续走下方原有的知识检索兜底。
        boolean autoMode = mode == null || mode.isBlank();
        boolean llmCandidate = "unsupported".equals(bizName) || "knowledge".equals(bizName);
        if (autoMode && llmCandidate && sceneCommands.isEmpty() && !sceneHint) {
            Lc4jTurn ai = callLc4jTurn(q, conversationId, tenantId);
            if (ai != null && ai.answer != null && !ai.answer.isBlank()) {
                out.put("intent", "llm");
                out.put("answer", ai.answer);
                List<GisSceneCommand> fromModel = new ArrayList<>();
                MagSceneWorkflow.mergeLc4j(fromModel, ai.sceneCommands);
                out.put("sceneCommands", GisSceneCommand.toMaps(fromModel));
                return out;
            }
        }

        if ("clarify".equals(route)) {
            out.put("answer", intent.getClarifyQuestion() != null && !intent.getClarifyQuestion().isBlank()
                ? intent.getClarifyQuestion()
                : "请补充设备 SN、坐标或目标视图（如双屏/监控）后再试。");
            return out;
        }

        if ("dispatch".equals(bizName) && !"scene".equals(mode)) {
            out.put("intent", "clarify");
            out.put("answer", "对话侧不能下发任务。请到【飞行任务】页确认（/pp/tasks）。地图助手可帮你定位设备或切换视图。");
            return out;
        }

        StringBuilder answer = new StringBuilder();
        Map<String, Object> business = new LinkedHashMap<>();
        List<Map<String, Object>> citations = new ArrayList<>();

        if ("business".equals(route) || "mixed".equals(route)) {
            List<Map<String, Object>> observations = execPlan(plan);
            business.put("observations", observations);
            enrichBusinessPayload(business, observations);
            // mixed: 在线设备 → 自动补 flyToDevice（取首个在线）
            if ("mixed".equals(route) && sceneCommands.isEmpty()) {
                MagSceneWorkflow.flyFirstOnline(sceneCommands, observations);
            }
            // 业务查询结果也交给大模型做自然语言汇总；失败/未配置则降级回结构化拼接。
            String summary = autoMode ? summarizeBusiness(q, observations, conversationId, tenantId) : null;
            answer.append(summary != null && !summary.isBlank() ? summary : formatBusiness(q, observations));
        }

        if ("knowledge".equals(route) || "mixed".equals(route)) {
            String knowledgeQuery = q;
            if (mapContext != null && mapContext.get("bbox") instanceof List<?> bbox && bbox.size() == 4) {
                knowledgeQuery = q + "（地图视野 bbox=" + bbox + "）";
            }
            Map<String, Object> kn = searchKnowledge(knowledgeQuery, tenantId);
            if (kn != null) {
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> hits = (List<Map<String, Object>>) kn.get("hits");
                if (hits != null && !hits.isEmpty()) {
                    for (Map<String, Object> hit : hits) {
                        Map<String, Object> cite = new LinkedHashMap<>();
                        cite.put("title", hit.get("title"));
                        cite.put("source", hit.get("source"));
                        cite.put("score", hit.get("score"));
                        cite.put("snippet", abbreviate(String.valueOf(hit.get("content")), 180));
                        cite.put("link", "/pp/knowledge");
                        citations.add(cite);
                    }
                    if (!answer.isEmpty()) answer.append("\n——\n");
                    answer.append(formatKnowledge(hits));
                }
            }
            if (citations.isEmpty()) {
                // 回退 Dify；planner 在 MAG_AGENT_LLM_ENABLED 时已走 intent-json
                MagDifyKnowledgeClient.ChatTurn turn = dify.dashboardChat(
                    knowledgeQuery, conversationId, tenantId, userId);
                if (turn.getConversationId() != null) {
                    out.put("conversationId", turn.getConversationId());
                }
                if (turn.getAnswer() != null && !turn.getAnswer().isBlank()) {
                    if (!answer.isEmpty()) answer.append("\n——\n");
                    answer.append(turn.getAnswer().trim());
                    answer.append("\n（可在【地磁知识库】继续检索）");
                }
            }
        }

        if ("scene".equals(route) || "mixed".equals(route)) {
            if (wantsSpatialQuery(q, sceneCommands)) {
                List<Map<String, Object>> spatial = toolService.querySpatial(null, spatialKeyword(q), 5);
                business.put("spatial", spatial);
                MagSceneWorkflow.locateSpatial(sceneCommands, spatial);
            }
            if (autoMode) {
                Lc4jTurn ai = callLc4jTurn(q, conversationId, tenantId);
                if (ai != null) {
                    MagSceneWorkflow.mergeLc4j(sceneCommands, ai.sceneCommands);
                    if (answer.isEmpty() && ai.answer != null && !ai.answer.isBlank()) {
                        answer.append(ai.answer.trim());
                    }
                }
            }
            if (sceneCommands.isEmpty() && "scene".equals(route)) {
                out.put("intent", "clarify");
                out.put("answer", "可以这样说：切到双屏 / 飞到 121.47, 31.23 / 聚焦 UAV-001 / 选中设备 4 的孪生。");
                return out;
            }
            // fill highlightSpatial id from mapContext.selectedId
            fillSelectedId(sceneCommands, mapContext);
            out.put("sceneCommands", GisSceneCommand.toMaps(sceneCommands));
            if (answer.isEmpty()) {
                answer.append(describeScene(sceneCommands));
            } else {
                answer.append("\n\n").append(describeScene(sceneCommands));
            }
        }

        if (answer.isEmpty()) {
            answer.append("我可以做知识检索、查设备/任务，或操控地图视图。试试：「切到双屏」「现在有哪些设备」「磁扰日方法」。");
        }

        out.put("answer", answer.toString().trim());
        out.put("citations", citations);
        out.put("business", business);
        if (!"scene".equals(route) && !"mixed".equals(route)) {
            out.put("sceneCommands", List.of());
        } else {
            out.put("sceneCommands", GisSceneCommand.toMaps(sceneCommands));
        }
        return out;
    }

    private String resolveRoute(
        String mode,
        boolean sceneHint,
        List<GisSceneCommand> sceneCommands,
        String bizName,
        MagAgentIntent intent
    ) {
        if ("knowledge".equals(mode) || "business".equals(mode) || "scene".equals(mode)) {
            return mode;
        }
        if (intent.isNeedClarify() || "clarify".equals(bizName)) {
            return "clarify";
        }
        boolean biz = List.of(
            "device.list", "mission.list", "mission.get", "overview", "kpi.snapshot",
            "alarm.list", "mix"
        ).contains(bizName);
        boolean knowledge = "knowledge".equals(bizName) || "unsupported".equals(bizName);
        if (sceneHint && biz) return "mixed";
        if (sceneHint || !sceneCommands.isEmpty()) return "scene";
        if (biz && ("mix".equals(bizName) || knowledge)) return "mixed";
        if (biz) return "business";
        if ("knowledge".equals(bizName)) return "knowledge";
        // unsupported → try knowledge, but if scene words already handled
        return "knowledge";
    }

    private List<Map<String, Object>> execPlan(MagAgentPlan plan) {
        List<Map<String, Object>> observations = new ArrayList<>();
        if (plan.getSteps() == null) return observations;
        for (MagAgentPlan.Step step : plan.getSteps()) {
            Map<String, Object> obs = new LinkedHashMap<>();
            obs.put("tool", step.getTool());
            try {
                Object data = switch (step.getTool()) {
                    case "device.list" -> toolService.listDevices(step.getLimit(), false);
                    case "mission.list" -> toolService.listMissions(step.getLimit(), false);
                    case "mission.get" -> toolService.getMission(step.getMissionId(), false);
                    case "kpi.snapshot" -> toolService.kpiSnapshot(false);
                    case "alarm.list" -> toolService.listOpenAlarms(step.getLimit(), false);
                    default -> null;
                };
                obs.put("ok", data != null);
                obs.put("data", data);
            } catch (Exception e) {
                log.warn("gis-ask tool {} fail: {}", step.getTool(), e.getMessage());
                obs.put("ok", false);
                obs.put("error", e.getMessage());
            }
            observations.add(obs);
        }
        return observations;
    }

    @SuppressWarnings("unchecked")
    private void enrichBusinessPayload(Map<String, Object> business, List<Map<String, Object>> observations) {
        for (Map<String, Object> o : observations) {
            if (!Boolean.TRUE.equals(o.get("ok"))) continue;
            Object data = o.get("data");
            String tool = String.valueOf(o.get("tool"));
            if ("device.list".equals(tool) && data instanceof List<?> list) {
                business.put("devices", list);
            } else if ("mission.list".equals(tool) && data instanceof List<?> list) {
                business.put("missions", list);
            } else if ("mission.get".equals(tool) && data instanceof Map<?, ?> m) {
                business.put("mission", m);
            }
        }
    }

    private static boolean wantsSpatialQuery(String question, List<GisSceneCommand> commands) {
        if (commands != null) {
            for (GisSceneCommand command : commands) {
                if ("flyToSpatial".equals(command.getOp()) || "highlightSpatial".equals(command.getOp())) {
                    return false;
                }
            }
        }
        return containsAny(question, "空间对象", "空域", "禁飞", "航线", "航路", "走廊", "要素");
    }

    private static String spatialKeyword(String question) {
        String text = question == null ? "" : question;
        for (String word : List.of("请", "帮我", "查询", "搜索", "定位", "高亮", "一下", "空间对象", "场景")) {
            text = text.replace(word, " ");
        }
        text = text.replaceAll("\\s+", " ").trim();
        if (text.length() > 40) {
            text = text.substring(0, 40);
        }
        return text.isBlank() ? question : text;
    }

    private static boolean containsAny(String text, String... keys) {
        if (text == null) {
            return false;
        }
        for (String key : keys) {
            if (key != null && text.contains(key)) {
                return true;
            }
        }
        return false;
    }

    private void fillSelectedId(List<GisSceneCommand> cmds, Map<String, Object> mapContext) {
        if (mapContext == null) return;
        Object sel = mapContext.get("selectedId");
        Long selectedId = null;
        if (sel instanceof Number n) selectedId = n.longValue();
        else if (sel != null && !String.valueOf(sel).isBlank()) {
            try {
                selectedId = Long.parseLong(String.valueOf(sel));
            } catch (NumberFormatException ignored) {
            }
        }
        if (selectedId == null) return;
        for (GisSceneCommand c : cmds) {
            if (("highlightSpatial".equals(c.getOp()) || "flyToSpatial".equals(c.getOp())) && c.getId() == null) {
                c.setId(selectedId);
            }
        }
    }

    /**
     * 识别不了的问题转发给 mag-agent-service 的 LangChain4j 编排（/agent/v1/chat）。
     * 返回大模型作答文本；失败返回 null 交由调用方降级。
     */
    private record Lc4jTurn(String answer, List<Map<String, Object>> sceneCommands) {
    }

    @SuppressWarnings("unchecked")
    private String callLc4j(String question, String conversationId, Long tenantId) {
        Lc4jTurn turn = callLc4jTurn(question, conversationId, tenantId);
        return turn == null ? null : turn.answer;
    }

    @SuppressWarnings("unchecked")
    private Lc4jTurn callLc4jTurn(String question, String conversationId, Long tenantId) {
        if (agentBaseUrl == null || agentBaseUrl.isBlank()) {
            return null;
        }
        try {
            String url = agentBaseUrl.replaceAll("/$", "") + "/agent/v1/chat";
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            String memoryId = (conversationId == null || conversationId.isBlank())
                ? "gis-" + UUID.randomUUID()
                : "gis-" + conversationId.trim();
            headers.set("X-Mag-Run-Id", memoryId);
            if (tenantId != null) {
                headers.set("X-Mag-Tenant-Id", String.valueOf(tenantId));
            }
            if (toolKey != null && !toolKey.isBlank()) {
                headers.set("X-Mag-Agent-Key", toolKey);
            }
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("question", question);
            ResponseEntity<Map> resp = agentRestTemplate.exchange(
                url, HttpMethod.POST, new HttpEntity<>(body, headers), Map.class);
            Map<String, Object> map = resp.getBody();
            if (map == null) {
                return null;
            }
            Object code = map.get("code");
            Object data = map.get("data");
            if (!(code instanceof Number) || ((Number) code).intValue() != 200 || !(data instanceof Map<?, ?> raw)) {
                return null;
            }
            Object answer = raw.get("answer");
            String text = answer == null ? "" : String.valueOf(answer).trim();
            List<Map<String, Object>> scenes = new ArrayList<>();
            Object rawScenes = raw.get("sceneCommands");
            if (rawScenes instanceof List<?> list) {
                for (Object item : list) {
                    if (item instanceof Map<?, ?> scene) {
                        Map<String, Object> copy = new LinkedHashMap<>();
                        scene.forEach((k, v) -> copy.put(String.valueOf(k), v));
                        scenes.add(copy);
                    }
                }
            }
            if (text.isBlank() && scenes.isEmpty()) {
                return null;
            }
            return new Lc4jTurn(text, scenes);
        } catch (Exception e) {
            log.warn("gis-ask lc4j fallback fail: {}", e.getMessage());
            return null;
        }
    }

    /**
     * 把业务查询的结构化结果交给大模型做自然语言汇总。
     * 返回汇总文本；失败返回 null 交由调用方降级回 formatBusiness。
     */
    private String summarizeBusiness(String q, List<Map<String, Object>> observations,
                                     String conversationId, Long tenantId) {
        if (observations == null || observations.isEmpty()) {
            return null;
        }
        try {
            List<Map<String, Object>> slim = new ArrayList<>();
            for (Map<String, Object> o : observations) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("tool", o.get("tool"));
                row.put("ok", o.get("ok"));
                if (Boolean.TRUE.equals(o.get("ok"))) {
                    Object data = o.get("data");
                    if (data instanceof List<?> list && list.size() > 10) {
                        row.put("data", new ArrayList<>(list.subList(0, 10)));
                    } else {
                        row.put("data", data);
                    }
                } else {
                    row.put("error", o.get("error"));
                }
                slim.add(row);
            }
            String json = objectMapper.writeValueAsString(slim);
            if (json.length() > 6000) {
                json = json.substring(0, 6000);
            }
            String prompt = "以下是已查询到的地磁平台业务数据（JSON）。请基于这些数据，"
                + "对用户的问题做一段简洁、自然、准确的中文汇总回答。"
                + "不要再次调用工具查询，直接基于下面的数据回答，并说明数据来源。\n\n"
                + "用户问题：" + q + "\n\n"
                + "业务数据（JSON）：\n" + json;
            return callLc4j(prompt, conversationId, tenantId);
        } catch (Exception e) {
            log.warn("gis-ask business summarize fail: {}", e.getMessage());
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> searchKnowledge(String query, Long tenantId) {
        if (knowledgeBaseUrl == null || knowledgeBaseUrl.isBlank() || knowledgeKey == null || knowledgeKey.isBlank()) {
            return null;
        }
        try {
            String url = knowledgeBaseUrl.replaceAll("/$", "") + "/knowledge/v1/search";
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.set("X-Mag-Knowledge-Key", knowledgeKey);
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("query", query);
            body.put("topK", 5);
            body.put("tenantId", tenantId);
            ResponseEntity<Map> resp = knowledgeRestTemplate.exchange(
                url, HttpMethod.POST, new HttpEntity<>(body, headers), Map.class);
            Map<String, Object> data = resp.getBody();
            if (data == null) return null;
            Object inner = data.get("data");
            if (inner instanceof Map<?, ?> m) {
                return (Map<String, Object>) m;
            }
            return data;
        } catch (Exception e) {
            log.warn("gis-ask knowledge search fail: {}", e.getMessage());
            return null;
        }
    }

    private static String formatBusiness(String q, List<Map<String, Object>> observations) {
        StringBuilder sb = new StringBuilder();
        sb.append("针对「").append(q).append("」的业务数据：\n");
        for (Map<String, Object> o : observations) {
            if (!Boolean.TRUE.equals(o.get("ok"))) {
                sb.append("- ").append(o.get("tool")).append(" 失败：").append(o.get("error")).append('\n');
                continue;
            }
            Object data = o.get("data");
            String tool = String.valueOf(o.get("tool"));
            if (data instanceof List<?> list) {
                sb.append("- ").append(tool).append("：").append(list.size()).append(" 条");
                if ("device.list".equals(tool)) {
                    int online = 0;
                    for (Object item : list) {
                        if (item instanceof Map<?, ?> row) {
                            Object st = row.get("onlineStatus");
                            if (st != null && "ONLINE".equalsIgnoreCase(String.valueOf(st))) online++;
                        }
                    }
                    sb.append("（在线 ").append(online).append("）");
                    int n = 0;
                    for (Object item : list) {
                        if (n >= 5) break;
                        if (item instanceof Map<?, ?> row) {
                            sb.append("\n  · ").append(row.get("sn")).append(" ")
                                .append(row.get("onlineStatus"));
                            n++;
                        }
                    }
                }
                sb.append('\n');
            } else if (data instanceof Map<?, ?> m) {
                sb.append("- ").append(tool).append("：").append(m).append('\n');
            }
        }
        return sb.toString().trim();
    }

    private static String formatKnowledge(List<Map<String, Object>> hits) {
        StringBuilder sb = new StringBuilder("地磁知识库检索结果：\n");
        int i = 1;
        for (Map<String, Object> hit : hits) {
            if (i > 3) break;
            sb.append(i++).append(". ").append(hit.get("title"));
            Object score = hit.get("score");
            if (score != null) sb.append("（相关度 ").append(score).append("）");
            sb.append('\n');
            sb.append("   ").append(abbreviate(String.valueOf(hit.get("content")), 160)).append('\n');
        }
        sb.append("更多可在【地磁知识库】页继续检索。");
        return sb.toString().trim();
    }

    private static String describeScene(List<GisSceneCommand> cmds) {
        if (cmds == null || cmds.isEmpty()) return "";
        StringBuilder sb = new StringBuilder("已生成场景指令：");
        List<String> parts = new ArrayList<>();
        for (GisSceneCommand c : cmds) {
            parts.add(switch (c.getOp()) {
                case "switchView" -> "切换视图→" + c.getView();
                case "flyToLonLat" -> "飞到 " + c.getLon() + "," + c.getLat();
                case "flyToDevice" -> "聚焦设备 " + (c.getDeviceId() != null ? "#" + c.getDeviceId() : c.getSn());
                case "focusMission" -> "聚焦任务 #" + c.getId();
                case "switchBasemap" -> "切换底图→" + c.getView();
                case "flyToBbox" -> "缩放到范围";
                case "flyToSpatial" -> "定位空间对象 #" + c.getId();
                case "highlightSpatial" -> "高亮 #" + c.getId();
                case "clearFocus" -> "清除聚焦";
                case "selectTwin" -> "选中孪生 #" + c.getDeviceId();
                case "setSceneClock" -> "场景时钟 " + c.getSceneTime();
                case "setTwinPose" -> "场景位姿 #" + c.getDeviceId();
                default -> c.getOp();
            });
        }
        sb.append(String.join(" · ", parts));
        return sb.toString();
    }

    private static String abbreviate(String s, int max) {
        if (s == null) return "";
        String t = s.replace('\n', ' ').trim();
        return t.length() <= max ? t : t.substring(0, max) + "…";
    }
}
