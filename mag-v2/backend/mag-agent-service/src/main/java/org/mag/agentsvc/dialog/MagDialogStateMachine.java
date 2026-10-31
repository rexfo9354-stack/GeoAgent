package org.mag.agentsvc.dialog;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.mag.agentsvc.knowledge.MagAgentRequestContext;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 对话侧多轮意图状态机：规则分类 + Redis 持久化 + 系统提示约束 + 工具事件推进。
 * 与 HITL 派发管线正交：chat 进入 AWAITING_CONFIRM 后引导走平台/HITL，不在模型环内执行副作用。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MagDialogStateMachine {

    private static final Pattern MISSION_ID = Pattern.compile("(?:任务\\s*|mission\\s*(?:id)?\\s*[=:：]?\\s*)?(\\d{1,12})",
        Pattern.CASE_INSENSITIVE);

    private final ObjectProvider<MagDialogStore> storeProvider;

    @Value("${mag.agent.dialog.enabled:true}")
    private boolean enabled = true;

    public boolean enabled() {
        return enabled && storeProvider.getIfAvailable() != null;
    }

    public MagDialogSnapshot get(String runId) {
        MagDialogStore store = storeProvider.getIfAvailable();
        if (!enabled || store == null) {
            return MagDialogSnapshot.idle();
        }
        return store.load(effectiveRunId(runId));
    }

    public void reset(String runId) {
        MagDialogStore store = storeProvider.getIfAvailable();
        if (store != null) {
            store.delete(effectiveRunId(runId));
        }
    }

    /**
     * 用户开口：分类意图、补槽、转移状态。返回本轮开始时快照（已落库）。
     */
    public MagDialogSnapshot onUserTurn(String runId, String question) {
        if (!enabled()) {
            return MagDialogSnapshot.idle();
        }
        String id = effectiveRunId(runId);
        MagDialogStore store = storeProvider.getObject();
        MagDialogSnapshot cur = store.load(id).bumpedTurn();
        MagDialogIntent intent = classify(question);
        Map<String, String> slots = new HashMap<>(cur.slots() == null ? Map.of() : cur.slots());
        fillSlots(question, intent, slots);

        MagDialogState nextState;
        if (intent == MagDialogIntent.CANCEL
            || (cur.state() == MagDialogState.AWAITING_CONFIRM && isCancel(question))) {
            nextState = MagDialogState.IDLE;
            intent = MagDialogIntent.CANCEL;
            slots.remove("confirmId");
            slots.remove("pendingMissionId");
        } else if (cur.state() == MagDialogState.AWAITING_CONFIRM) {
            // 确认态：保持，直至取消或 HITL 闭环；仍允许知识/闲聊意图旁路查询
            if (intent == MagDialogIntent.KNOWLEDGE_QUERY || intent == MagDialogIntent.CHITCHAT
                || intent == MagDialogIntent.DEVICE_QUERY || intent == MagDialogIntent.MISSION_QUERY) {
                nextState = MagDialogState.GATHERING;
            } else {
                nextState = MagDialogState.AWAITING_CONFIRM;
                intent = MagDialogIntent.DISPATCH_PREPARE;
            }
        } else if (intent == MagDialogIntent.DISPATCH_PREPARE) {
            if (!slots.containsKey("missionId") && !slots.containsKey("pendingMissionId")) {
                nextState = MagDialogState.CLARIFY;
            } else {
                nextState = MagDialogState.GATHERING;
                if (slots.containsKey("missionId")) {
                    slots.put("pendingMissionId", slots.get("missionId"));
                }
            }
        } else if (intent == MagDialogIntent.DEVICE_QUERY
            || intent == MagDialogIntent.MISSION_QUERY
            || intent == MagDialogIntent.KNOWLEDGE_QUERY) {
            nextState = MagDialogState.GATHERING;
        } else if (intent == MagDialogIntent.CHITCHAT) {
            nextState = MagDialogState.IDLE;
        } else if (cur.state() == MagDialogState.FAILED) {
            nextState = MagDialogState.GATHERING;
        } else {
            nextState = MagDialogState.GATHERING;
        }

        MagDialogSnapshot next = new MagDialogSnapshot(nextState, intent, Map.copyOf(slots),
            null, System.currentTimeMillis(), cur.turnCount());
        store.save(id, next);
        log.debug("dialog userTurn runId={} {}/{} → {}/{}", id, cur.state(), cur.intent(), nextState, intent);
        return next;
    }

    public MagDialogSnapshot onTurnSuccess(String runId, String answer) {
        if (!enabled()) {
            return MagDialogSnapshot.idle();
        }
        String id = effectiveRunId(runId);
        MagDialogStore store = storeProvider.getObject();
        MagDialogSnapshot cur = store.load(id);
        MagDialogState state = cur.state();
        if (cur.intent() == MagDialogIntent.CANCEL || state == MagDialogState.IDLE) {
            // 取消/空闲回合成功后保持 IDLE，不抬升为 ANSWERED
            state = MagDialogState.IDLE;
        } else if (state == MagDialogState.AWAITING_CONFIRM) {
            // 保持确认态
        } else if (state == MagDialogState.CLARIFY) {
            // 若本轮回答仍像在要任务号，保持 CLARIFY
            if (answer != null && (answer.contains("任务") && (answer.contains("编号") || answer.contains("ID")
                || answer.contains("id")))) {
                state = MagDialogState.CLARIFY;
            } else if (cur.slots() != null && cur.slots().containsKey("missionId")) {
                state = MagDialogState.ANSWERED;
            } else {
                state = MagDialogState.CLARIFY;
            }
        } else if (state == MagDialogState.GATHERING || state == MagDialogState.FAILED) {
            state = MagDialogState.ANSWERED;
        }
        MagDialogSnapshot next = cur.withState(state).withError(null);
        store.save(id, next);
        return next;
    }

    public MagDialogSnapshot onTurnFailed(String runId, String error) {
        if (!enabled()) {
            return MagDialogSnapshot.idle();
        }
        String id = effectiveRunId(runId);
        MagDialogStore store = storeProvider.getObject();
        MagDialogSnapshot cur = store.load(id);
        String brief = error == null ? "unknown" : (error.length() > 200 ? error.substring(0, 200) : error);
        MagDialogSnapshot next = cur.withState(MagDialogState.FAILED).withError(brief);
        store.save(id, next);
        return next;
    }

    /**
     * 工具执行成功后推进（由 PlatformTools / 知识工具回调）。
     * prepareDispatch → AWAITING_CONFIRM。
     */
    public void onToolExecuted(String toolName, Map<String, ?> detail) {
        if (!enabled() || toolName == null || toolName.isBlank()) {
            return;
        }
        MagAgentRequestContext.Ctx ctx = MagAgentRequestContext.get();
        if (ctx == null || ctx.runId() == null || ctx.runId().isBlank()) {
            return;
        }
        String id = ctx.runId();
        MagDialogStore store = storeProvider.getObject();
        MagDialogSnapshot cur = store.load(id);
        Map<String, String> slots = new HashMap<>(cur.slots() == null ? Map.of() : cur.slots());
        MagDialogState state = cur.state();
        MagDialogIntent intent = cur.intent();

        String name = toolName.trim();
        if ("prepareDispatch".equals(name)) {
            state = MagDialogState.AWAITING_CONFIRM;
            intent = MagDialogIntent.DISPATCH_PREPARE;
            if (detail != null) {
                Object mid = detail.get("missionId");
                if (mid != null) {
                    slots.put("pendingMissionId", String.valueOf(mid));
                }
                Object result = detail.get("result");
                if (result instanceof Map<?, ?> m) {
                    Object cid = m.get("confirmId");
                    if (cid == null) {
                        cid = m.get("confirm_id");
                    }
                    if (cid != null) {
                        slots.put("confirmId", String.valueOf(cid));
                    }
                }
            }
        } else if ("listDevices".equals(name) || "listMissions".equals(name)
            || "getMission".equals(name) || "knowledgeSearch".equals(name)) {
            if (state != MagDialogState.AWAITING_CONFIRM) {
                state = MagDialogState.GATHERING;
            }
            if ("listDevices".equals(name)) {
                intent = MagDialogIntent.DEVICE_QUERY;
            } else if ("knowledgeSearch".equals(name)) {
                intent = MagDialogIntent.KNOWLEDGE_QUERY;
            } else {
                intent = MagDialogIntent.MISSION_QUERY;
            }
        }

        MagDialogSnapshot next = new MagDialogSnapshot(state, intent, Map.copyOf(slots),
            null, System.currentTimeMillis(), cur.turnCount());
        store.save(id, next);
    }

    /** 注入系统提示的状态约束（按 memoryId 或请求上下文 runId）。 */
    public String systemHintForMemory(String memoryId) {
        if (!enabled()) {
            return "";
        }
        MagDialogSnapshot snap = get(resolveRunIdForHint(memoryId));
        return systemHint(snap);
    }

    public String systemHint(MagDialogSnapshot snap) {
        if (snap == null || snap.state() == null || snap.state() == MagDialogState.IDLE
            && (snap.intent() == null || snap.intent() == MagDialogIntent.UNKNOWN
            || snap.intent() == MagDialogIntent.CHITCHAT)) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        sb.append("\n\n[对话状态机]\n");
        sb.append("- 当前状态: ").append(snap.state().name()).append('\n');
        sb.append("- 当前意图: ").append(snap.intent() == null ? "UNKNOWN" : snap.intent().name()).append('\n');
        if (snap.slots() != null && !snap.slots().isEmpty()) {
            sb.append("- 已填槽位: ").append(snap.slots()).append('\n');
        }
        switch (snap.state()) {
            case CLARIFY -> sb.append("- 约束: 缺少关键槽位（如任务 ID）。先简洁追问必填项，不要臆造 ID，不要调用 prepareDispatch。\n");
            case GATHERING -> sb.append("- 约束: 优先调用白名单工具取数，再汇总；禁止编造设备/任务数据。\n");
            case AWAITING_CONFIRM -> sb.append("- 约束: 任务下发确认单已生成，等待人工确认。不要再次 prepareDispatch；"
                + "引导用户到飞行任务页人工确认；若用户说取消则确认已取消并停止下发话术。\n");
            case FAILED -> sb.append("- 约束: 上一轮失败").append(snap.lastError() == null ? "" : ("：" + snap.lastError()))
                .append("。本轮可重试工具/换表述，向用户说明可再试一次。\n");
            case ANSWERED -> sb.append("- 约束: 承接上文简洁回答；新意图再开工具。\n");
            default -> {
            }
        }
        return sb.toString();
    }

    static MagDialogIntent classify(String question) {
        if (question == null || question.isBlank()) {
            return MagDialogIntent.UNKNOWN;
        }
        String q = question.toLowerCase(Locale.ROOT);
        if (isCancel(question)) {
            return MagDialogIntent.CANCEL;
        }
        if (containsAny(q, "派发", "下发", "派单", "dispatch", "执行任务", "下发任务")) {
            return MagDialogIntent.DISPATCH_PREPARE;
        }
        if (containsAny(q, "设备", "在线", "无人机", "device", "传感器", "探头")) {
            return MagDialogIntent.DEVICE_QUERY;
        }
        if (containsAny(q, "任务列表", "任务详情", "mission", "作业", "航线")) {
            return MagDialogIntent.MISSION_QUERY;
        }
        if (containsAny(q, "原理", "知识", "手册", "怎么用", "如何", "规范", "说明", "faq")) {
            return MagDialogIntent.KNOWLEDGE_QUERY;
        }
        if (containsAny(q, "你好", "您好", "谢谢", "再见", "hello", "hi", "帮忙")) {
            return MagDialogIntent.CHITCHAT;
        }
        // 「任务」单独出现偏 mission
        if (q.contains("任务")) {
            return MagDialogIntent.MISSION_QUERY;
        }
        return MagDialogIntent.UNKNOWN;
    }

    private static void fillSlots(String question, MagDialogIntent intent, Map<String, String> slots) {
        if (question == null || question.isBlank()) {
            return;
        }
        if (intent == MagDialogIntent.DISPATCH_PREPARE || intent == MagDialogIntent.MISSION_QUERY) {
            Matcher m = MISSION_ID.matcher(question);
            // 取最后一个较长数字，避免误伤「帮我查下 2 台」
            String found = null;
            while (m.find()) {
                String g = m.group(1);
                if (g != null && g.length() >= 1) {
                    found = g;
                }
            }
            if (found != null && found.length() >= 2) {
                slots.put("missionId", found);
            } else if (found != null && intent == MagDialogIntent.DISPATCH_PREPARE) {
                slots.put("missionId", found);
            }
        }
    }

    private static boolean isCancel(String question) {
        if (question == null) {
            return false;
        }
        String q = question.toLowerCase(Locale.ROOT);
        return containsAny(q, "取消", "算了", "不要了", "停止派发", "cancel", "abort");
    }

    private static boolean containsAny(String haystack, String... needles) {
        for (String n : needles) {
            if (haystack.contains(n.toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }

    private static String effectiveRunId(String runId) {
        if (runId != null && !runId.isBlank()) {
            return runId.trim();
        }
        MagAgentRequestContext.Ctx ctx = MagAgentRequestContext.get();
        if (ctx != null && ctx.runId() != null && !ctx.runId().isBlank()) {
            return ctx.runId().trim();
        }
        return "anon";
    }

    /** app 装配 memoryId 可能是 appKey:runId，提示注入优先用请求上下文 runId */
    private static String resolveRunIdForHint(String memoryId) {
        MagAgentRequestContext.Ctx ctx = MagAgentRequestContext.get();
        if (ctx != null && ctx.runId() != null && !ctx.runId().isBlank()) {
            return ctx.runId().trim();
        }
        if (memoryId == null) {
            return "anon";
        }
        int idx = memoryId.indexOf(':');
        if (idx > 0 && idx < memoryId.length() - 1) {
            return memoryId.substring(idx + 1);
        }
        return memoryId;
    }
}
