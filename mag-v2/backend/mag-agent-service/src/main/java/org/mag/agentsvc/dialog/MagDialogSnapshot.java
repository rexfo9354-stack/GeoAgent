package org.mag.agentsvc.dialog;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 单会话对话状态快照（Redis JSON）。
 */
public record MagDialogSnapshot(
    MagDialogState state,
    MagDialogIntent intent,
    Map<String, String> slots,
    String lastError,
    long updatedAtEpochMs,
    int turnCount
) {
    public static MagDialogSnapshot idle() {
        return new MagDialogSnapshot(MagDialogState.IDLE, MagDialogIntent.UNKNOWN,
            Map.of(), null, System.currentTimeMillis(), 0);
    }

    public MagDialogSnapshot withState(MagDialogState s) {
        return new MagDialogSnapshot(s, intent, slots, lastError, System.currentTimeMillis(), turnCount);
    }

    public MagDialogSnapshot withIntent(MagDialogIntent i) {
        return new MagDialogSnapshot(state, i, slots, lastError, System.currentTimeMillis(), turnCount);
    }

    public MagDialogSnapshot withSlots(Map<String, String> next) {
        return new MagDialogSnapshot(state, intent, next == null ? Map.of() : Map.copyOf(next),
            lastError, System.currentTimeMillis(), turnCount);
    }

    public MagDialogSnapshot withError(String err) {
        return new MagDialogSnapshot(state, intent, slots, err, System.currentTimeMillis(), turnCount);
    }

    public MagDialogSnapshot bumpedTurn() {
        return new MagDialogSnapshot(state, intent, slots, lastError, System.currentTimeMillis(), turnCount + 1);
    }

    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("state", state == null ? MagDialogState.IDLE.name() : state.name());
        m.put("intent", intent == null ? MagDialogIntent.UNKNOWN.name() : intent.name());
        m.put("slots", slots == null ? Map.of() : slots);
        if (lastError != null && !lastError.isBlank()) {
            m.put("lastError", lastError);
        }
        m.put("updatedAtEpochMs", updatedAtEpochMs);
        m.put("turnCount", turnCount);
        return m;
    }
}
