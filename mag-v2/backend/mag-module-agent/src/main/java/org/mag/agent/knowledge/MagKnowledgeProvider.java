package org.mag.agent.knowledge;

/**
 * 知识检索供应商抽象（§8.9 阶段2）：隔离 Dify 与自建 mag-knowledge-service。
 * 实现按 mag.agent.knowledge.provider 装配：dify（默认对照）| http | none。
 * 约定：实现内部必须自捕获异常，降级为 SKIPPED/FAILED，不允许中断 chat 链路。
 */
public interface MagKnowledgeProvider {

    /** 供应商标识：dify / http / none（写入审计与回答气泡 source） */
    String name();

    /**
     * 知识检索。
     *
     * @param question 用户问题
     * @param runId    本次运行 ID（审计/追踪）
     * @param tenantId 租户（mag-server 会话签发；http 实现强制过滤，Dify 仅用于 user 标识）
     * @param userId   用户（同上）
     */
    MagKnowledgeResult retrieve(String question, String runId, Long tenantId, Long userId);
}
