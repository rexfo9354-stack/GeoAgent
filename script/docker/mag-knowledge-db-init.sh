#!/bin/bash
# ============================================================
# mag-knowledge-db 首次初始化（docker-entrypoint-initdb.d，
# 仅数据卷 mag-knowledge-db-data 首次创建时执行，幂等性依赖此前提）。
#
# 职责：
#   1. 启用 pgvector 扩展（POSTGRES_USER=mag_knowledge_m 为本实例超级用户/库 owner）
#   2. 创建运行时账号 mag_knowledge_w（仅 DML；DDL 归 mag_knowledge_m/Flyway，
#      表级授权在 Flyway V1 迁移中 GRANT，见 mag-knowledge-service/src/main/resources/db/migration）
#
# 密码经 compose environment 透传（docker-compose.mag-stack.yml mag-knowledge-db）。
# 注意：本文件必须保持 LF 行尾（容器内 bash 执行，CRLF 会报错）。
# ============================================================
set -e

psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" <<'EOSQL'
CREATE EXTENSION IF NOT EXISTS vector;
EOSQL

if [ -z "$MAG_KNOWLEDGE_PASSWORD" ]; then
  echo "FATAL: MAG_KNOWLEDGE_PASSWORD 未注入，拒绝创建运行时账号（fail-closed）" >&2
  exit 1
fi

psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" -c \
  "CREATE ROLE mag_knowledge_w LOGIN PASSWORD '$MAG_KNOWLEDGE_PASSWORD';"

echo "mag-knowledge-db init done: extension=vector role=mag_knowledge_w"
