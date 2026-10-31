package org.mag.agent.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * MCP Server 登记（运行时配置，替代 agent-service 静态 YAML）。
 * authType：none / bearer / header；secret 仅在服务端使用，不回传前端。
 */
@Data
@TableName("mag_mcp_server")
public class MagMcpServer {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String name;
    private String url;
    private Boolean enabled;
    private String authType;
    private String headerName;
    private String secret;
    private String description;
    private Integer toolCount;
    private String status;
    private String lastError;
    private LocalDateTime lastSyncAt;
    private String createdBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
