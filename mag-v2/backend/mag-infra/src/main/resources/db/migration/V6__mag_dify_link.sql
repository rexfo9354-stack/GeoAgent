-- MAG ↔ Dify console SSO identity mapping
CREATE TABLE IF NOT EXISTS mag_dify_link (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    tenant_id     BIGINT       NOT NULL COMMENT 'MAG tenant_id',
    user_id       BIGINT       NOT NULL COMMENT 'MAG user_id',
    dify_tenant_id VARCHAR(64) NOT NULL COMMENT 'Dify workspace/tenant UUID',
    dify_account_id VARCHAR(64) NOT NULL COMMENT 'Dify account UUID',
    dify_role     VARCHAR(32)  NOT NULL DEFAULT 'normal',
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_mag_dify_user (tenant_id, user_id),
    KEY idx_mag_dify_tenant (dify_tenant_id),
    KEY idx_mag_dify_account (dify_account_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='MAG user/tenant to Dify account/workspace';
