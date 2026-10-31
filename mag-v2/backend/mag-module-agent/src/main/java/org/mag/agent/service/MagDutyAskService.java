package org.mag.agent.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.mag.agent.dify.MagDifyKnowledgeClient;
import org.mag.agent.plan.MagAgentIntent;
import org.mag.agent.plan.MagAgentPlan;
import org.mag.agent.plan.MagAgentPlanner;
import org.mag.common.core.exception.ServiceException;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 全局值班浮层：规则路由问数 / 问答 / 混合；任务下发只引导到飞行任务页。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MagDutyAskService {

    private final MagAgentPlanner planner;
    private final MagAgentToolService toolService;
    private final MagDifyKnowledgeClient dify;

    public MagDifyKnowledgeClient.ChatTurn ask(String question, String conversationId, Long tenantId, Long userId) {
        if (question == null || question.isBlank()) {
            throw new ServiceException("问题不能为空");
        }
        String q = question.trim();
        if (q.length() > 1800) {
            throw new ServiceException("问题过长");
        }

        MagAgentPlan plan = planner.plan(q);
        MagAgentIntent intent = plan.getIntent() == null ? new MagAgentIntent() : plan.getIntent();
        String name = intent.getIntent() == null ? "unsupported" : intent.getIntent();

        MagDifyKnowledgeClient.ChatTurn turn = new MagDifyKnowledgeClient.ChatTurn();
        turn.setConversationId(conversationId);

        if (intent.isNeedClarify() || "clarify".equals(name)) {
            turn.setStatus("OK");
            turn.setNote("clarify");
            turn.setAnswer(intent.getClarifyQuestion() != null && !intent.getClarifyQuestion().isBlank()
                ? intent.getClarifyQuestion()
                : "请补充任务编号后再问。");
            return turn;
        }
        if ("dispatch".equals(name)) {
            turn.setStatus("OK");
            turn.setNote("dispatch");
            turn.setAnswer("对话侧不能直接下发任务。请到【飞行任务】页确认后再执行（/pp/tasks）。"
                + "我可以先帮你查任务状态或值班指标。");
            return turn;
        }

        List<Map<String, Object>> observations = new ArrayList<>();
        if (plan.getSteps() != null) {
            for (MagAgentPlan.Step step : plan.getSteps()) {
                observations.add(exec(step));
            }
        }

        boolean needKnowledge = "knowledge".equals(name) || "mix".equals(name) || "unsupported".equals(name);
        String facts = formatFacts(q, name, observations);

        if (!needKnowledge) {
            turn.setStatus("OK");
            turn.setNote("metric:" + name);
            turn.setAnswer(facts);
            return turn;
        }

        String query = q;
        if ("mix".equals(name) && facts != null && !facts.isBlank()) {
            query = "已知 MAG 系统事实（请结合事实回答，不要编造台账数字）：\n" + facts + "\n\n用户问题：" + q;
        }
        MagDifyKnowledgeClient.ChatTurn knowledge = dify.dashboardChat(query, conversationId, tenantId, userId);
        if ("mix".equals(name) && "OK".equalsIgnoreCase(knowledge.getStatus())
            && knowledge.getAnswer() != null && !knowledge.getAnswer().isBlank()) {
            knowledge.setNote("mix:" + name);
            knowledge.setAnswer(facts + "\n——\n" + knowledge.getAnswer());
            return knowledge;
        }
        if ("unsupported".equals(name) && !"OK".equalsIgnoreCase(knowledge.getStatus())) {
            knowledge.setStatus("OK");
            knowledge.setAnswer(intent.getClarifyQuestion() != null && !intent.getClarifyQuestion().isBlank()
                ? intent.getClarifyQuestion()
                : "我可以查在线设备、飞行任务、未处理告警、待审核，或回答地磁知识库问题。请换一种问法。");
        }
        if (knowledge.getNote() == null || knowledge.getNote().isBlank()) {
            knowledge.setNote("knowledge:" + name);
        }
        return knowledge;
    }

    private Map<String, Object> exec(MagAgentPlan.Step step) {
        Map<String, Object> obs = new LinkedHashMap<>();
        obs.put("tool", step.getTool());
        try {
            Object data = switch (step.getTool()) {
                case "device.list" -> toolService.listDevices(step.getLimit(), false);
                case "mission.list" -> toolService.listMissions(step.getLimit(), false);
                case "mission.get" -> toolService.getMission(step.getMissionId(), false);
                case "kpi.snapshot" -> toolService.kpiSnapshot(false);
                case "alarm.list" -> toolService.listOpenAlarms(step.getLimit(), false);
                default -> throw new ServiceException("不支持的工具: " + step.getTool());
            };
            obs.put("ok", true);
            obs.put("data", data);
        } catch (Exception e) {
            log.warn("duty tool {} fail: {}", step.getTool(), e.getMessage());
            obs.put("ok", false);
            obs.put("error", e.getMessage());
        }
        return obs;
    }

    @SuppressWarnings("unchecked")
    private static String formatFacts(String q, String intent, List<Map<String, Object>> observations) {
        StringBuilder sb = new StringBuilder();
        if ("kpi.snapshot".equals(intent) || "overview".equals(intent) || "mix".equals(intent)
            || "device.list".equals(intent) || "alarm.list".equals(intent) || "mission.list".equals(intent)
            || "mission.get".equals(intent)) {
            sb.append("针对「").append(q).append("」的系统数据：\n");
        }
        for (Map<String, Object> o : observations) {
            if (!Boolean.TRUE.equals(o.get("ok"))) {
                sb.append("- ").append(o.get("tool")).append(" 失败：").append(o.get("error")).append('\n');
                continue;
            }
            Object data = o.get("data");
            String tool = String.valueOf(o.get("tool"));
            if ("kpi.snapshot".equals(tool) && data instanceof Map<?, ?> m) {
                sb.append("- 在线设备：").append(n(m, "onlineDevices")).append(" 台\n");
                sb.append("- 执行中任务：").append(n(m, "executingMissions")).append(" 项\n");
                sb.append("- 待审核：").append(n(m, "pendingReview")).append(" 项\n");
                sb.append("- 未处理告警：").append(n(m, "openAlarms")).append(" 条\n");
            } else if (data instanceof List<?> list) {
                if ("device.list".equals(tool)) {
                    int online = 0;
                    for (Object item : list) {
                        if (item instanceof Map<?, ?> row && isOnline(row.get("onlineStatus"))) {
                            online++;
                        }
                    }
                    sb.append("- 终端抽样 ").append(list.size()).append(" 台，其中在线态 ").append(online).append(" 台：\n");
                    appendRows(sb, list, 8);
                } else if ("alarm.list".equals(tool)) {
                    sb.append("- 未处理告警 ").append(list.size()).append(" 条：\n");
                    appendAlarms(sb, list, 8);
                } else if ("mission.list".equals(tool)) {
                    sb.append("- 最近任务 ").append(list.size()).append(" 项：\n");
                    appendRows(sb, list, 8);
                }
            } else if (data instanceof Map<?, ?> m && "mission.get".equals(tool)) {
                sb.append("- 任务 ").append(m.get("id"));
                if (m.get("code") != null) {
                    sb.append(" / ").append(m.get("code"));
                }
                if (m.get("name") != null) {
                    sb.append(" ").append(m.get("name"));
                }
                sb.append(" 状态 ").append(m.get("status"));
                if (m.get("progress") != null) {
                    sb.append(" 进度 ").append(m.get("progress"));
                }
                sb.append('\n');
            }
        }
        if (sb.isEmpty()) {
            return "";
        }
        sb.append("说明：任务下发与设备控制不会在对话中自动执行。");
        return sb.toString();
    }

    private static void appendRows(StringBuilder sb, List<?> list, int max) {
        int n = 0;
        for (Object item : list) {
            if (n >= max) {
                sb.append("  · …\n");
                break;
            }
            if (item instanceof Map<?, ?> m) {
                Object sn = m.get("sn");
                Object id = m.get("id");
                Object status = m.get("onlineStatus") != null ? m.get("onlineStatus") : m.get("status");
                Object name = m.get("name") != null ? m.get("name") : m.get("model");
                sb.append("  · ");
                if (sn != null) {
                    sb.append(sn);
                } else if (id != null) {
                    sb.append("id=").append(id);
                }
                if (name != null) {
                    sb.append(' ').append(name);
                }
                if (status != null) {
                    sb.append(" [").append(status).append(']');
                }
                sb.append('\n');
                n++;
            }
        }
    }

    private static void appendAlarms(StringBuilder sb, List<?> list, int max) {
        int n = 0;
        for (Object item : list) {
            if (n >= max) {
                sb.append("  · …\n");
                break;
            }
            if (item instanceof Map<?, ?> m) {
                sb.append("  · #").append(m.get("id"));
                if (m.get("level") != null) {
                    sb.append(' ').append(m.get("level"));
                }
                if (m.get("message") != null) {
                    sb.append(" ").append(m.get("message"));
                }
                sb.append('\n');
                n++;
            }
        }
    }

    private static boolean isOnline(Object status) {
        if (status == null) {
            return false;
        }
        String s = String.valueOf(status).toUpperCase();
        return "ONLINE".equals(s) || "BUSY".equals(s) || "UPDATING".equals(s) || "FAULT".equals(s);
    }

    private static Object n(Map<?, ?> m, String k) {
        Object v = m.get(k);
        return v == null ? 0 : v;
    }
}
