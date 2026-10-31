package org.mag.agent.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("mag_agent_run")
public class MagAgentRun {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String runId;
    private Long tenantId;
    private Long userId;
    private String operator;
    private String question;
    private String planJson;
    private String answer;
    private String status;
    private String planner;
    private String difyStatus;
    private String errorMsg;
    private Integer durationMs;
    private LocalDateTime createdAt;
    private LocalDateTime finishedAt;
}
