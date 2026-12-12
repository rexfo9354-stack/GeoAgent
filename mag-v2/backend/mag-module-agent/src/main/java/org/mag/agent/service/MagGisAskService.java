package org.mag.agent.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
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
 * gis-map「地磁智航」薄 BFF：本地只做场景解析 / 澄清 / 派发拦截；
 * 知识与业务问答统一转发 mag-agent-service LangChain4j（/agent/v1/chat）。
 * 不再直调 knowledge-service 或 Dify，避免与 agent-service 记忆/引用/工具环分裂。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MagGisAskService {

    private final MagAgentPlanner planner;
    private final MagAgentToolService toolService;
    private final GisSceneCommandParser sceneParser;
    private final ObjectMapper objectMapper;
    private final RestTemplate agentRestTemplate = createAgentRestTemplate();

    private static RestTemplate createAgentRestTemplate() {
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(3000);
        // LangChain4j 本地编排调用本地小模型推理（可达分钟级），放宽读超时
        f.setReadTimeout(180000);
        return new RestTemplate(f);
    }

    @Value("${mag.agent.mcp.base-url:}")
    private String agentBaseUrl;

    @Value("${mag.agent.tool-key:}")
    private String toolKey;

    /** 可选：GIS 专用 agent_app；空则走默认助手 */
    @Value("${mag.agent.gis.app-key:}")
    private String gisAppKey;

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

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("conversationId", conversationId);
        out.put("intent", "llm");
        out.put("channel", "gis-map");
        out.put("mapContext", mapContext == null ? Map.of() : mapContext);
        out.put("citations", List.of());
        out.put("business", Map.of());
        out.put("sceneCommands", List.of());

        if (intent.isNeedClarify() || "clarify".equals(bizName)) {
            out.put("intent", "clarify");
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

        // 强制 scene 且本地已解析出命令：直接执行，不经 LLM
        if ("scene".equals(mode) && !sceneCommands.isEmpty()) {
            fillSelectedId(sceneCommands, mapContext);
            out.put("intent", "scene");
            out.put("sceneCommands", GisSceneCommand.toMaps(sceneCommands));
            out.put("answer", describeScene(sceneCommands));
            return out;
        }

        // 主路径：统一走 agent-service LC4j
        String agentQuestion = enrichQuestion(q, mode, mapContext, sceneHint);
        Lc4jTurn ai = callLc4jTurn(agentQuestion, conversationId, tenantId);
        if (ai != null && (ai.answer != null && !ai.answer.isBlank() || ai.sceneCommands != null && !ai.sceneCommands.isEmpty())) {
            List<GisSceneCommand> fromModel = new ArrayList<>(sceneCommands);
            MagSceneWorkflow.mergeLc4j(fromModel, ai.sceneCommands);
            fillSelectedId(fromModel, mapContext);
            out.put("intent", sceneHint || !fromModel.isEmpty() ? "mixed" : "llm");
            out.put("answer", ai.answer == null || ai.answer.isBlank()
                ? describeScene(fromModel)
                : ai.answer.trim());
            out.put("sceneCommands", GisSceneCommand.toMaps(fromModel));
            return out;
        }

        // 降级：agent 不可用时，仅本地场景解析 + 业务工具（无知识直调 / 无 Dify）
        log.warn("gis-ask agent-service 不可用，降级本地 planner/场景");
        return fallbackLocal(q, mode, sceneHint, sceneCommands, plan, bizName, intent, mapContext, out);
    }

    private Map<String, Object> fallbackLocal(
        String q,
        String mode,
        boolean sceneHint,
        List<GisSceneCommand> sceneCommands,
        MagAgentPlan plan,
        String bizName,
        MagAgentIntent intent,
        Map<String, Object> mapContext,
        Map<String, Object> out
    ) {
        String route = resolveRoute(mode, sceneHint, sceneCommands, bizName, intent);
        out.put("intent", route);
        StringBuilder answer = new StringBuilder();
        Map<String, Object> business = new LinkedHashMap<>();

        if ("business".equals(route) || "mixed".equals(route)) {
            List<Map<String, Object>> observations = execPlan(plan);
            business.put("observations", observations);
            enrichBusinessPayload(business, observations);
            if ("mixed".equals(route) && sceneCommands.isEmpty()) {
                MagSceneWorkflow.flyFirstOnline(sceneCommands, observations);
            }
            answer.append(formatBusiness(q, observations));
        }

        if ("scene".equals(route) || "mixed".equals(route)) {
            if (wantsSpatialQuery(q, sceneCommands)) {
                List<Map<String, Object>> spatial = toolService.querySpatial(null, spatialKeyword(q), 5);
                business.put("spatial", spatial);
                MagSceneWorkflow.locateSpatial(sceneCommands, spatial);
            }
            fillSelectedId(sceneCommands, mapContext);
            out.put("sceneCommands", GisSceneCommand.toMaps(sceneCommands));
            if (answer.isEmpty()) {
                answer.append(describeScene(sceneCommands));
            } else {
                answer.append("\n\n").append(describeScene(sceneCommands));
            }
        }

        if (answer.isEmpty()) {
            answer.append("智能编排暂不可用。可直接说：「切到双屏」「飞到设备」；或稍后重试知识/业务问答。");
        }
        out.put("answer", answer.toString().trim());
        out.put("business", business);
        if (!"scene".equals(route) && !"mixed".equals(route)) {
            out.put("sceneCommands", List.of());
        }
        return out;
    }

    private String enrichQuestion(String q, String mode, Map<String, Object> mapContext, boolean sceneHint) {
        StringBuilder sb = new StringBuilder(q);
        if (mode != null && !mode.isBlank()) {
            sb.append("\n[forceMode=").append(mode).append(']');
        }
        if (sceneHint) {
            sb.append("\n[hint=用户可能想操控地图场景，优先生成 gisSceneCommand]");
        }
        if (mapContext != null && !mapContext.isEmpty()) {
            try {
                String json = objectMapper.writeValueAsString(mapContext);
                if (json.length() > 1200) {
                    json = json.substring(0, 1200) + "…";
                }
                sb.append("\n[mapContext=").append(json).append(']');
            } catch (Exception e) {
                log.debug("mapContext serialize skip: {}", e.getMessage());
            }
        }
        return sb.toString();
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

    private record Lc4jTurn(String answer, List<Map<String, Object>> sceneCommands) {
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
            if (gisAppKey != null && !gisAppKey.isBlank()) {
                body.put("appKey", gisAppKey.trim());
            }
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
            log.warn("gis-ask lc4j fail: {}", e.getMessage());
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
}
