package org.mag.agent.knowledge;

import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * 知识检索结果。status ∈ OK / SKIPPED / FAILED；FAILED/SKIPPED 时 chat 仍返回业务结果（§8.4 降级）。
 */
@Data
public class MagKnowledgeResult {

    private String status;
    private String note;
    /** 汇总文本：Dify=answer；http=命中片段拼接（含标题/出处） */
    private String snippet;
    /** 供应商标识（dify / http / none） */
    private String provider;
    /** 引用列表（http 实现填充：documentId/title/source/page/score；Dify 无结构化引用） */
    private List<Map<String, Object>> citations;
}
