package org.mag.agent.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("mag_agent_tool_call")
public class MagAgentToolCall {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String runId;
    private Integer seqNo;
    private String toolName;
    private String argsJson;
    private String resultJson;
    private Boolean ok;
    private String errorMsg;
    private Integer durationMs;
    private LocalDateTime createdAt;
}
