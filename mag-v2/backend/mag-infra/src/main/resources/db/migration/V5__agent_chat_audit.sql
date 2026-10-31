-- 阶段3+：Agent 提问链路审计（会话 run + 工具调用步进）
CREATE TABLE IF NOT EXISTS mag_agent_run (
    id              BIGINT PRIMARY KEY AUTO_INCREMENT,
    run_id          VARCHAR(64)  NOT NULL,
    tenant_id       BIGINT       NULL,
    user_id         BIGINT       NULL,
    operator        VARCHAR(64)  NULL,
    question        VARCHAR(2000) NOT NULL,
    plan_json       TEXT         NULL,
    answer          MEDIUMTEXT   NULL,
    status          VARCHAR(32)  NOT NULL DEFAULT 'RUNNING',
    planner         VARCHAR(32)  NOT NULL DEFAULT 'rule',
    dify_status     VARCHAR(32)  NOT NULL DEFAULT 'SKIPPED',
    error_msg       VARCHAR(1000) NULL,
    duration_ms     INT          NULL,
    created_at      DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    finished_at     DATETIME(3)  NULL,
    UNIQUE KEY uk_mag_agent_run_id (run_id),
    KEY idx_mag_agent_run_created (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS mag_agent_tool_call (
    id              BIGINT PRIMARY KEY AUTO_INCREMENT,
    run_id          VARCHAR(64)  NOT NULL,
    seq_no          INT          NOT NULL,
    tool_name       VARCHAR(64)  NOT NULL,
    args_json       VARCHAR(1000) NULL,
    result_json     MEDIUMTEXT   NULL,
    ok              TINYINT(1)   NOT NULL DEFAULT 1,
    error_msg       VARCHAR(1000) NULL,
    duration_ms     INT          NULL,
    created_at      DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    KEY idx_mag_agent_tool_run (run_id),
    KEY idx_mag_agent_tool_created (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
