package org.mag.agent.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * LLM 工作流定义（graph = {nodes:[...], edges:[...]}，节点类型 start/llm/knowledge/condition/end）。
 */
@Data
@TableName("mag_llm_workflow")
public class MagLlmWorkflow {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String workflowKey;
    private String name;
    private String description;
    private String graph;
    private String status;
    /** 是否发布为 MCP 工具（1=已发布） */
    private Boolean published;
    private Long tenantId;
    private String createdBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
