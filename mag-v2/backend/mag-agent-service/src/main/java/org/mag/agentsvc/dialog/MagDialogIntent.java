package org.mag.agentsvc.dialog;

/**
 * 对话意图（规则分类，生产可解释、不依赖二次 LLM）。
 */
public enum MagDialogIntent {
    UNKNOWN,
    CHITCHAT,
    DEVICE_QUERY,
    MISSION_QUERY,
    KNOWLEDGE_QUERY,
    DISPATCH_PREPARE,
    CANCEL
}
