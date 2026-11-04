#!/usr/bin/env bash
# 在 Ubuntu WSL 自己的 Docker Engine 里跑完整生产栈。
# 不编译。镜像须已经由 Windows 侧 docker save | docker load 进来。
# 宿主端口整体错开，避免和正在运行的 Docker Desktop 栈抢同一端口。
set -euo pipefail

DOCKER=(/usr/bin/docker)
if ! "${DOCKER[@]}" info >/dev/null 2>&1; then
  DOCKER=(sudo -n /usr/bin/docker)
fi
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"
COMPOSE_FILE=script/docker/docker-compose.mag-stack.yml
ENV_SRC="${MAG_ENV_FILE:-/mnt/c/ProgramData/mag-act-runner/env/mag-stack.env}"
ENV_RUN="${TMPDIR:-/tmp}/mag-stack.linux.env.$(id -u)"   # 带 uid：root/ubuntu 交替运行互不冲突

"${DOCKER[@]}" info >/dev/null
[ -f "$ENV_SRC" ] || { echo "ERR: 找不到 env: $ENV_SRC"; exit 1; }
sed 's/\r$//' "$ENV_SRC" \
  | grep -v -E '^(MAG_FRONT_PORT|MAG_FRONT_HTTPS_PORT|MAG_MQTT_PORT|MAG_MQTT_WS_PORT|MAG_N8N_PORT|MAG_GRAFANA_PORT|MAG_GITEA_PORT|MAG_GITEA_SSH_PORT|MAG_REGISTRY_PORT|MAG_REGISTRY_UI_PORT|MAG_BIND_HOST|SPRING_FLYWAY_BASELINE_VERSION)=' \
  > "$ENV_RUN"
# 写进 env 文件：sudo docker 会丢掉 shell export，--env-file 才是实际生效的来源
cat >> "$ENV_RUN" <<'EOF'
MAG_FRONT_PORT=18092
MAG_FRONT_HTTPS_PORT=18443
MAG_MQTT_PORT=28831
MAG_MQTT_WS_PORT=29001
MAG_N8N_PORT=15678
MAG_GRAFANA_PORT=13000
MAG_GITEA_PORT=13300
MAG_GITEA_SSH_PORT=12222
MAG_REGISTRY_PORT=15000
MAG_REGISTRY_UI_PORT=15001
MAG_MINIO_PORT=29000
MAG_MINIO_CONSOLE_PORT=29002
SPRING_FLYWAY_BASELINE_VERSION=0
MAG_BIND_HOST=0.0.0.0
EOF
# WSL 原生 Docker 里 host.docker.internal 指向 WSL 自身(172.17.0.1)而非 Windows，
# 所有走宿主 Ollama 的 LLM/Embedding 地址须改为 Windows 宿主网关 IP（每次启动动态计算）
WIN_GW=$(ip route | awk '/default/{print $3; exit}')
if [ -n "${WIN_GW:-}" ] && curl -s -m 3 "http://${WIN_GW}:11434/api/tags" >/dev/null 2>&1; then
  cat >> "$ENV_RUN" <<EOF
MAG_MODEL_DEFAULT_BASE_URL=http://${WIN_GW}:11434/v1
MAG_KNOWLEDGE_EMBEDDING_BASE_URL=http://${WIN_GW}:11434/v1
EOF
  # model-gateway 的上游以 DB model_provider 表为准（yml-seed 写死 host.docker.internal），同步改写
  "${DOCKER[@]}" exec mag-model-gateway env >/dev/null 2>&1 || true
  if "${DOCKER[@]}" ps --format '{{.Names}}' | grep -q '^mag-knowledge-db$'; then
    "${DOCKER[@]}" exec mag-knowledge-db psql -U mag_knowledge_w -d mag_knowledge -c \
      "UPDATE model_provider SET base_url='http://${WIN_GW}:11434/v1', updated_at=now() WHERE base_url LIKE '%host.docker.internal%';" >/dev/null 2>&1 \
      && echo "model_provider.base_url 已改写为 ${WIN_GW}:11434" \
      || echo "WARN: model_provider 改写失败（权限？），网关将无法连 Ollama" >&2
  fi
  echo "LLM 上游指向 Windows 宿主 Ollama: ${WIN_GW}:11434"
else
  echo "WARN: Windows 宿主 Ollama(${WIN_GW:-?}:11434) 不可达，LLM 网关保持 env 原值" >&2
fi
chmod 600 "$ENV_RUN"

SERVICES=(
  ruoyi-mysql ruoyi-redis mqtt-broker mag-postgis mag-knowledge-db geoserver
  mag-server mag-product-worker mag-telemetry-worker
  mag-mission-service mag-device-service mag-spatial-service mag-alarm-service
  mag-product-service mag-stream-service mag-algo-ppigrf
  mag-agent-service mag-mcp-server mag-knowledge-service mag-model-gateway
  device-gateway mag-front
  mag-n8n-db mag-n8n prometheus grafana
  mag-minio
)

# devops 镜像齐全才起；缺镜像时主栈仍可起来
DEVOPS_IMAGES=(gitea/gitea:1.24 gitea/act_runner:latest registry:2.8.3 joxit/docker-registry-ui:main)
DEVOPS_OK=1
for img in "${DEVOPS_IMAGES[@]}"; do
  "${DOCKER[@]}" image inspect "$img" >/dev/null 2>&1 || DEVOPS_OK=0
done
if [ "$DEVOPS_OK" = 1 ]; then
  SERVICES+=(mag-gitea mag-gitea-runner mag-registry mag-registry-ui)
  COMPOSE_PROFILES=(--profile devops)
else
  COMPOSE_PROFILES=()
  echo "WARN: devops 镜像未齐，跳过 Gitea / registry"
fi

echo "== Linux Docker 起生产模拟栈（--no-build）=="
# 前端 dist 外置：显式传入，或该目录已存在（本机投过包）时自动沿用。
# 不自动沿用的话，compose 重建 mag-front 会丢掉 bind 挂载，退回镜像内置的旧 dist——
# CI 每次同步都会 up 一次，等于每跑一次就把 WSL 前端回退一版。
if [ -z "${MAG_FRONT_DIST_DIR:-}" ] && [ -d /opt/mag-stack/frontend/dist ]; then
  MAG_FRONT_DIST_DIR=/opt/mag-stack/frontend/dist
fi
COMPOSE_EXTRAS=()
if [ "$DEVOPS_OK" = 1 ]; then
  # 摘除 devops 服务宿主端口：防 WSL 侧 Gitea/registry 经 wslrelay 抢占
  # Windows 宿主 3300/2222/5000/5001（2026-11-04 抢端口导致 CI 推送 404 复盘）
  COMPOSE_EXTRAS+=(-f script/docker/compose.wsl-devops-noports.yml)
fi
if [ -n "${MAG_FRONT_DIST_DIR:-}" ]; then
  COMPOSE_EXTRAS+=(-f script/docker/compose.front-dist.yml)
  echo "INFO: mag-front 静态目录外置 -> $MAG_FRONT_DIST_DIR"
fi
"${DOCKER[@]}" compose --env-file "$ENV_RUN" -f "$COMPOSE_FILE" "${COMPOSE_EXTRAS[@]}" "${COMPOSE_PROFILES[@]}" up -d --no-build "${SERVICES[@]}"
"${DOCKER[@]}" compose --env-file "$ENV_RUN" -f "$COMPOSE_FILE" "${COMPOSE_EXTRAS[@]}" "${COMPOSE_PROFILES[@]}" ps

# —— LLM 上游收尾：起栈后再改写一次 model_provider（首次部署此时库才可用），若发生改写则重启网关使其生效 ——
if [ -n "${WIN_GW:-}" ]; then
  UPDATED=$("${DOCKER[@]}" exec mag-knowledge-db psql -U mag_knowledge_w -d mag_knowledge -tAc \
    "UPDATE model_provider SET base_url='http://${WIN_GW}:11434/v1', updated_at=now() WHERE base_url LIKE '%host.docker.internal%'; SELECT count(*) FROM model_provider WHERE base_url='http://${WIN_GW}:11434/v1';" 2>/dev/null | tail -1 || echo 0)
  if [ "${UPDATED:-0}" -gt 0 ] 2>/dev/null; then
    "${DOCKER[@]}" restart mag-model-gateway >/dev/null 2>&1 && echo "model-gateway 已重启（LLM 上游 ${WIN_GW}:11434）"
  fi
fi

echo ""
echo "Linux 入口: http://127.0.0.1:18092/pp/agent-chat"
echo "Grafana http://127.0.0.1:13000  n8n http://127.0.0.1:15678  Gitea http://127.0.0.1:13300"
echo "现有 Windows 栈仍在 http://127.0.0.1:8092"
