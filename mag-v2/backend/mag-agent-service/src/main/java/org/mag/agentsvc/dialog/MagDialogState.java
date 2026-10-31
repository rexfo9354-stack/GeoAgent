package org.mag.agentsvc.dialog;

/**
 * 对话侧多轮状态机状态。
 * <pre>
 * IDLE → CLARIFY / GATHERING → ANSWERED → IDLE
 *      ↘ AWAITING_CONFIRM（prepareDispatch 后）→ IDLE（取消）或保持至 HITL
 * 任意 → FAILED（本轮 Agent 失败，下一轮可恢复）
 * </pre>
 */
public enum MagDialogState {
    IDLE,
    CLARIFY,
    GATHERING,
    ANSWERED,
    AWAITING_CONFIRM,
    FAILED
}
