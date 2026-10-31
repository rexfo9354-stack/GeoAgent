package org.mag.agent.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * LLM 工作流执行审计：input/output 为 JSON，node_trace 为 [{nodeId,type,status,ms,output}]。
 */
@Data
@TableName("mag_llm_workflow_run")
public class MagLlmWorkflowRun {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String runId;
    private String workflowKey;
    private Long tenantId;
    private Long userId;
    private String status;
    private String inputJson;
    private String outputJson;
    private String nodeTrace;
    /** 运行时图快照（工作流后续被修改也能复原本次执行） */
    private String graphJson;
    private String errorMsg;
    private Integer durationMs;
    private LocalDateTime createdAt;
    private LocalDateTime finishedAt;
}
