-- 阶段6：LLM 工作流（DAG 定义 + 执行审计）
CREATE TABLE IF NOT EXISTS mag_llm_workflow (
    id              BIGINT PRIMARY KEY AUTO_INCREMENT,
    workflow_key    VARCHAR(64)  NOT NULL,
    name            VARCHAR(128) NOT NULL,
    description     VARCHAR(512) NULL,
    graph           MEDIUMTEXT   NULL,
    status          VARCHAR(16)  NOT NULL DEFAULT 'ACTIVE',
    tenant_id       BIGINT       NULL,
    created_by      VARCHAR(64)  NULL,
    created_at      DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at      DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    UNIQUE KEY uk_mag_llm_workflow_key (workflow_key),
    KEY idx_mag_llm_workflow_tenant (tenant_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS mag_llm_workflow_run (
    id              BIGINT PRIMARY KEY AUTO_INCREMENT,
    run_id          VARCHAR(64)  NOT NULL,
    workflow_key    VARCHAR(64)  NOT NULL,
    tenant_id       BIGINT       NULL,
    user_id         BIGINT       NULL,
    status          VARCHAR(16)  NOT NULL DEFAULT 'RUNNING',
    input_json      MEDIUMTEXT   NULL,
    output_json     MEDIUMTEXT   NULL,
    node_trace      LONGTEXT     NULL,
    error_msg       VARCHAR(1000) NULL,
    duration_ms     INT          NULL,
    created_at      DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    finished_at     DATETIME(3)  NULL,
    UNIQUE KEY uk_mag_llm_workflow_run_id (run_id),
    KEY idx_mag_llm_workflow_run_wf (workflow_key),
    KEY idx_mag_llm_workflow_run_tenant_created (tenant_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
