package org.mag.agentsvc.dialog;

/**
 * 对话状态持久化抽象（生产 Redis；单测内存实现）。
 */
public interface MagDialogStore {

    MagDialogSnapshot load(String runId);

    void save(String runId, MagDialogSnapshot snap);

    void delete(String runId);
}
