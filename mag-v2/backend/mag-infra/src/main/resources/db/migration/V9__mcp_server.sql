-- 阶段7：MCP Server 持久化登记（替代 agent-service 静态 YAML 配置，支持运行时增删改）
CREATE TABLE IF NOT EXISTS mag_mcp_server (
    id              BIGINT PRIMARY KEY AUTO_INCREMENT,
    name            VARCHAR(64)  NOT NULL,
    url             VARCHAR(512) NOT NULL,
    enabled         TINYINT(1)   NOT NULL DEFAULT 1,
    auth_type       VARCHAR(16)  NOT NULL DEFAULT 'none',
    header_name     VARCHAR(64)  NULL,
    secret          VARCHAR(512) NULL,
    description     VARCHAR(512) NULL,
    tool_count      INT          NOT NULL DEFAULT 0,
    status          VARCHAR(16)  NOT NULL DEFAULT 'UNKNOWN',
    last_error      VARCHAR(1000) NULL,
    last_sync_at    DATETIME(3)  NULL,
    created_by      VARCHAR(64)  NULL,
    created_at      DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at      DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    UNIQUE KEY uk_mag_mcp_server_name (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
