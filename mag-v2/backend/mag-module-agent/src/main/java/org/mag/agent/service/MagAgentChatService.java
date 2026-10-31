package org.mag.agent.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.mag.agent.entity.MagAgentRun;
import org.mag.agent.entity.MagAgentToolCall;
import org.mag.agent.knowledge.MagKnowledgeProvider;
import org.mag.agent.knowledge.MagKnowledgeResult;
import org.mag.agent.mapper.MagAgentRunMapper;
import org.mag.agent.mapper.MagAgentToolCallMapper;
import org.mag.agent.plan.MagAgentIntent;
import org.mag.agent.plan.MagAgentPlan;
import org.mag.agent.plan.MagAgentPlanner;
import org.mag.agent.plan.MagChatTurn;
import org.mag.common.core.exception.ServiceException;
import org.mag.security.MagOperatorContext;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 提问 → 意图 JSON → 地磁工具 / 澄清 / 知识(KnowledgeProvider) → 汇总 + 审计。
 * 阶段2：知识检索经 MagKnowledgeProvider 隔离（dify 对照 / http=mag-knowledge-service），配置切换。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MagAgentChatService {

    private final MagAgentPlanner planner;
    private final MagAgentToolService toolService;
    private final MagKnowledgeProvider knowledgeProvider;
    private final MagAgentRunMapper runMapper;
    private final MagAgentToolCallMapper toolCallMapper;
    private final ObjectMapper objectMapper;

    public Map<String, Object> chat(String question, Long tenantId, Long userId, String operator) {
        return chat(question, tenantId, userId, operator, null);
    }

    public Map<String, Object> chat(String question, Long tenantId, Long userId, String operator,
                                    List<MagChatTurn> history) {
        if (question == null || question.isBlank()) {
            throw new ServiceException("question 不能为空");
        }
        String q = question.trim();
        if (q.length() > 1800) {
            throw new ServiceException("question 过长");
        }
        String runId = "ar_" + UUID.randomUUID().toString().replace("-", "");
        long t0 = System.currentTimeMillis();

        MagAgentRun run = new MagAgentRun();
        run.setRunId(runId);
        run.setTenantId(tenantId);
        run.setUserId(userId);
        run.setOperator(operator != null ? operator : MagOperatorContext.current());
        run.setQuestion(q);
        run.setStatus("RUNNING");
        run.setPlanner("rule");
        run.setDifyStatus("SKIPPED");
        run.setCreatedAt(LocalDateTime.now());
        runMapper.insert(run);

        List<Map<String, Object>> observations = new ArrayList<>();
        try {
            MagAgentPlan plan = planner.plan(q, null, history);
            MagAgentIntent intent = plan.getIntent() == null ? new MagAgentIntent() : plan.getIntent();
            String retrievalQ = q;
            if (plan.getEffectiveQuestion() != null && !plan.getEffectiveQuestion().isBlank()) {
                retrievalQ = plan.getEffectiveQuestion().trim();
                if (retrievalQ.length() > 1800) {
                    retrievalQ = retrievalQ.substring(0, 1800);
                }
            }
            run.setPlanner(plan.getPlanner());
            run.setPlanJson(objectMapper.writeValueAsString(plan));
            runMapper.updateById(run);

            String intentName = intent.getIntent() == null ? "unsupported" : intent.getIntent();

            // 1) 澄清 / 下发引导 / 不支持：不调工具
            if (intent.isNeedClarify() || "clarify".equals(intentName)) {
                String answer = intent.getClarifyQuestion() != null && !intent.getClarifyQuestion().isBlank()
                    ? intent.getClarifyQuestion()
                    : "请补充关键信息后再问（例如任务编号）。";
                return finish(run, runId, t0, plan, intent, observations, skippedKnowledge(), answer, q, null);
            }
            if ("dispatch".equals(intentName)) {
                String answer = "出于安全考虑，对话侧不直接下发任务。\n"
                    + "请到 MAG【飞行任务】页面确认：http://127.0.0.1:8092/pp/tasks\n"
                    + "或使用两段确认（prepare → 人工确认 → execute）。我可以先帮你查询任务状态。";
                return finish(run, runId, t0, plan, intent, observations, skippedKnowledge(), answer, q, null);
            }
            if ("unsupported".equals(intentName)) {
                String answer = intent.getClarifyQuestion() != null && !intent.getClarifyQuestion().isBlank()
                    ? intent.getClarifyQuestion()
                    : "当前支持：查设备、查任务、地磁知识库问答。请换一种与业务相关的问法。";
                return finish(run, runId, t0, plan, intent, observations, skippedKnowledge(), answer, q, null);
            }

            // 2) 业务工具
            int seq = 0;
            for (MagAgentPlan.Step step : plan.getSteps()) {
                seq++;
                observations.add(execTool(runId, seq, step));
            }

            // 3) 知识：仅 knowledge 意图调 Provider；业务问数默认跳过以降低延迟
            MagKnowledgeResult knowledge;
            if ("knowledge".equals(intentName)) {
                knowledge = knowledgeProvider.retrieve(retrievalQ, runId, tenantId, userId);
            } else {
                knowledge = skippedKnowledge();
                knowledge.setNote("业务意图 " + intentName + "，未调用知识检索");
            }
            run.setDifyStatus(knowledge.getStatus());

            String priorUser = plan.getEffectiveQuestion() == null ? null : lastUserQuestion(history);
            String answer = summarize(q, plan, intent, observations, knowledge, priorUser);
            return finish(run, runId, t0, plan, intent, observations, knowledge, answer, q, knowledge);
        } catch (Exception e) {
            log.warn("agent chat failed runId={}: {}", runId, e.getMessage());
            run.setStatus("FAILED");
            run.setErrorMsg(trim(e.getMessage(), 900));
            run.setDurationMs((int) (System.currentTimeMillis() - t0));
            run.setFinishedAt(LocalDateTime.now());
            runMapper.updateById(run);
            if (e instanceof ServiceException se) {
                throw se;
            }
            throw new ServiceException("Agent 执行失败: " + e.getMessage());
        }
    }

    private Map<String, Object> finish(
        MagAgentRun run,
        String runId,
        long t0,
        MagAgentPlan plan,
        MagAgentIntent intent,
        List<Map<String, Object>> observations,
        MagKnowledgeResult knowledge,
        String answer,
        String q,
        MagKnowledgeResult knowledgeForBubble
    ) throws Exception {
        run.setDifyStatus(knowledge.getStatus());
        run.setAnswer(answer);
        run.setStatus("SUCCEEDED");
        run.setDurationMs((int) (System.currentTimeMillis() - t0));
        run.setFinishedAt(LocalDateTime.now());
        runMapper.updateById(run);

        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("runId", runId);
        vo.put("status", run.getStatus());
        vo.put("planner", run.getPlanner());
        vo.put("intent", intent);
        vo.put("plan", plan);
        vo.put("observations", observations);
        Map<String, Object> difyVo = new LinkedHashMap<>();
        difyVo.put("status", knowledge.getStatus());
        difyVo.put("note", knowledge.getNote() == null ? "" : knowledge.getNote());
        if (knowledge.getSnippet() != null && !knowledge.getSnippet().isBlank()) {
            difyVo.put("snippet", knowledge.getSnippet());
        }
        vo.put("dify", difyVo);
        vo.put("answer", answer);
        vo.put("durationMs", run.getDurationMs());

        List<Map<String, Object>> messages = new ArrayList<>();
        messages.add(Map.of("role", "user", "content", q));
        MagKnowledgeResult bubbleSrc = knowledgeForBubble != null ? knowledgeForBubble : knowledge;
        if (bubbleSrc.getSnippet() != null && !bubbleSrc.getSnippet().isBlank()
            && "OK".equalsIgnoreCase(bubbleSrc.getStatus())) {
            messages.add(Map.of(
                "role", "assistant",
                "source", bubbleSrc.getProvider() == null ? "knowledge" : bubbleSrc.getProvider(),
                "content", bubbleSrc.getSnippet()));
        }
        messages.add(Map.of(
            "role", "assistant",
            "source", "mag",
            "content", answer));
        vo.put("messages", messages);
        return vo;
    }

    private MagKnowledgeResult skippedKnowledge() {
        MagKnowledgeResult r = new MagKnowledgeResult();
        r.setStatus("SKIPPED");
        r.setNote("skipped");
        r.setProvider(knowledgeProvider.name());
        return r;
    }

    public Map<String, Object> getRun(String runId) {
        MagAgentRun run = runMapper.selectOne(
            new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<MagAgentRun>()
                .eq(MagAgentRun::getRunId, runId).last("LIMIT 1"));
        if (run == null) {
            throw new ServiceException("run 不存在");
        }
        List<MagAgentToolCall> calls = toolCallMapper.selectList(
            new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<MagAgentToolCall>()
                .eq(MagAgentToolCall::getRunId, runId)
                .orderByAsc(MagAgentToolCall::getSeqNo));
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("run", run);
        vo.put("toolCalls", calls);
        return vo;
    }

    public List<MagAgentRun> recent(int limit) {
        int lim = Math.min(Math.max(limit, 1), 50);
        return runMapper.selectList(
            new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<MagAgentRun>()
                .orderByDesc(MagAgentRun::getCreatedAt)
                .last("LIMIT " + lim));
    }

    private Map<String, Object> execTool(String runId, int seq, MagAgentPlan.Step step) {
        long t0 = System.currentTimeMillis();
        MagAgentToolCall row = new MagAgentToolCall();
        row.setRunId(runId);
        row.setSeqNo(seq);
        row.setToolName(step.getTool());
        row.setCreatedAt(LocalDateTime.now());
        Map<String, Object> obs = new LinkedHashMap<>();
        obs.put("seq", seq);
        obs.put("tool", step.getTool());
        try {
            Object args = Map.of(
                "missionId", step.getMissionId() == null ? "" : step.getMissionId(),
                "limit", step.getLimit());
            row.setArgsJson(objectMapper.writeValueAsString(args));
            Object data;
            switch (step.getTool()) {
                case "device.list" -> data = toolService.listDevices(step.getLimit());
                case "mission.list" -> data = toolService.listMissions(step.getLimit());
                case "mission.get" -> {
                    if (step.getMissionId() == null) {
                        throw new ServiceException("mission.get 需要 missionId");
                    }
                    data = toolService.getMission(step.getMissionId());
                }
                case "kpi.snapshot" -> data = toolService.kpiSnapshot(true);
                case "alarm.list" -> data = toolService.listOpenAlarms(step.getLimit(), true);
                default -> throw new ServiceException("不支持的工具: " + step.getTool());
            }
            String json = objectMapper.writeValueAsString(data);
            if (json.length() > 60000) {
                json = json.substring(0, 60000) + "...";
            }
            row.setResultJson(json);
            row.setOk(true);
            row.setDurationMs((int) (System.currentTimeMillis() - t0));
            toolCallMapper.insert(row);
            obs.put("ok", true);
            obs.put("data", data);
            return obs;
        } catch (Exception e) {
            row.setOk(false);
            row.setErrorMsg(trim(e.getMessage(), 900));
            row.setDurationMs((int) (System.currentTimeMillis() - t0));
            toolCallMapper.insert(row);
            obs.put("ok", false);
            obs.put("error", e.getMessage());
            return obs;
        }
    }

    private static String lastUserQuestion(List<MagChatTurn> history) {
        if (history == null) {
            return null;
        }
        for (int i = history.size() - 1; i >= 0; i--) {
            MagChatTurn t = history.get(i);
            if (t != null && "user".equalsIgnoreCase(t.getRole())
                && t.getContent() != null && !t.getContent().isBlank()) {
                return t.getContent().trim();
            }
        }
        return null;
    }

    private static final java.util.regex.Pattern ORDINAL = java.util.regex.Pattern.compile("第\\s*([1-5一二三四五])");

    private static Integer followUpOrdinal(String q) {
        if (q == null) {
            return null;
        }
        java.util.regex.Matcher m = ORDINAL.matcher(q);
        if (!m.find()) {
            return null;
        }
        return switch (m.group(1)) {
            case "1", "一" -> 1;
            case "2", "二" -> 2;
            case "3", "三" -> 3;
            case "4", "四" -> 4;
            case "5", "五" -> 5;
            default -> null;
        };
    }

    private static String briefItem(Map<?, ?> m) {
        Object sn = m.get("sn");
        Object id = m.get("id");
        Object status = m.get("onlineStatus") != null ? m.get("onlineStatus") : m.get("status");
        Object name = m.get("name") != null ? m.get("name") : m.get("missionName");
        StringBuilder one = new StringBuilder();
        if (sn != null) {
            one.append(sn);
        } else if (id != null) {
            one.append("id=").append(id);
        }
        if (name != null) {
            if (!one.isEmpty()) {
                one.append(' ');
            }
            one.append(name);
        }
        if (status != null) {
            one.append(" [").append(status).append(']');
        }
        return one.isEmpty() ? "已列出" : one.toString();
    }

    private static String summarize(String q, MagAgentPlan plan, MagAgentIntent intent,
                                    List<Map<String, Object>> observations,
                                    MagKnowledgeResult knowledge, String priorUser) {
        StringBuilder sb = new StringBuilder();
        sb.append("针对「").append(q).append("」：\n");
        if (priorUser != null && !priorUser.isBlank()) {
            String brief = priorUser.length() > 80 ? priorUser.substring(0, 80) + "…" : priorUser;
            sb.append("- 承接上一问：「").append(brief).append("」\n");
        }
        sb.append("- 意图：").append(intent.getIntent())
            .append("（置信度 ").append(String.format(java.util.Locale.ROOT, "%.2f", intent.getConfidence()))
            .append("，规划 ").append(plan.getPlanner()).append("）\n");
        if (intent.getRationale() != null && !intent.getRationale().isBlank()) {
            sb.append("- 说明：").append(intent.getRationale()).append('\n');
        }
        if (observations.isEmpty() && "knowledge".equals(intent.getIntent())) {
            sb.append("- 知识检索（Dify）：").append(knowledge.getStatus());
            if (knowledge.getNote() != null && !knowledge.getNote().isBlank()) {
                sb.append(" — ").append(knowledge.getNote());
            }
            sb.append('\n');
            if (knowledge.getSnippet() != null && !knowledge.getSnippet().isBlank()) {
                sb.append("- 回答要点：\n").append(knowledge.getSnippet()).append('\n');
            }
            return sb.toString();
        }
        for (Map<String, Object> o : observations) {
            sb.append("- 工具 ").append(o.get("tool")).append(": ");
            if (Boolean.TRUE.equals(o.get("ok"))) {
                Object data = o.get("data");
                if (data instanceof List<?> list) {
                    sb.append("返回 ").append(list.size()).append(" 条");
                    Integer nth = followUpOrdinal(q);
                    if (nth != null && nth >= 1 && nth <= list.size() && list.get(nth - 1) instanceof Map<?, ?> picked) {
                        sb.append("\n  · 第 ").append(nth).append(" 个：").append(briefItem(picked));
                    }
                    // 设备/任务简表
                    int shown = 0;
                    for (Object item : list) {
                        if (shown >= 5) {
                            sb.append(" …");
                            break;
                        }
                        if (item instanceof Map<?, ?> m) {
                            Object sn = m.get("sn");
                            Object id = m.get("id");
                            Object status = m.get("onlineStatus") != null ? m.get("onlineStatus") : m.get("status");
                            Object name = m.get("name") != null ? m.get("name") : m.get("missionName");
                            sb.append("\n  · ");
                            if (sn != null) {
                                sb.append(sn);
                            } else if (id != null) {
                                sb.append("id=").append(id);
                            }
                            if (name != null) {
                                sb.append(" ").append(name);
                            }
                            if (status != null) {
                                sb.append(" [").append(status).append("]");
                            }
                            shown++;
                        }
                    }
                } else if (data instanceof Map<?, ?> m) {
                    if (m.containsKey("onlineDevices")) {
                        sb.append("在线 ").append(m.get("onlineDevices"))
                            .append(" / 执行中任务 ").append(m.get("executingMissions"))
                            .append(" / 待审核 ").append(m.get("pendingReview"))
                            .append(" / 未处理告警 ").append(m.get("openAlarms"));
                    } else {
                        sb.append("已获取详情");
                        Object id = m.get("id");
                        Object status = m.get("status");
                        if (id != null) {
                            sb.append(" id=").append(id);
                        }
                        if (status != null) {
                            sb.append(" status=").append(status);
                        }
                    }
                } else {
                    sb.append("已获取");
                }
            } else {
                sb.append("失败 — ").append(o.get("error"));
            }
            sb.append('\n');
        }
        if (!"SKIPPED".equalsIgnoreCase(knowledge.getStatus())) {
            sb.append("- 知识检索（Dify）：").append(knowledge.getStatus());
            if (knowledge.getNote() != null && !knowledge.getNote().isBlank()) {
                sb.append(" — ").append(knowledge.getNote());
            }
            sb.append('\n');
        }
        sb.append("说明：任务下发与设备控制不会在对话中自动执行。");
        return sb.toString();
    }

    private static String trim(String s, int max) {
        if (s == null) {
            return null;
        }
        return s.length() <= max ? s : s.substring(0, max);
    }
}
