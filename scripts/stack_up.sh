#!/usr/bin/env bash
# mag-stack · Linux 一键起栈
# 用法（仓库根目录）: bash scripts/stack_up.sh [--no-build] [--skip-ui] [--skip-jar]
# 产物覆盖所有 compose 服务; 监控面另起: 见 DEPLOY_LINUX_OPS.md 第 5 节
set -euo pipefail

NO_BUILD=0; SKIP_UI=0; SKIP_JAR=0
for a in "$@"; do
  case "$a" in
    --no-build) NO_BUILD=1 ;;
    --skip-ui)  SKIP_UI=1 ;;
    --skip-jar) SKIP_JAR=1 ;;
    *) echo "unknown arg: $a"; exit 2 ;;
  esac
done

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"
COMPOSE_FILE=script/docker/docker-compose.mag-stack.yml
ENV_SRC=script/docker/.env.dev
ENV_RUN=script/docker/.env.run          # 清洗后的运行用 env(.gitignore 已挡 .env.*)
COMPOSE_CMD=(docker compose --env-file "$ENV_RUN" -f "$COMPOSE_FILE")

# ---- 0. 前置 ----
docker info >/dev/null || { echo "ERR: docker daemon 不可达"; exit 1; }
[ -f "$ENV_SRC" ] || { echo "ERR: 缺 $ENV_SRC"; exit 1; }

# ---- 1. env CRLF 清洗(Windows 仓库切出的 .env 常带 \r,docker compose --env-file 吞下会污染口令) ----
sed 's/\r$//' "$ENV_SRC" > "$ENV_RUN"
echo "== env sanitized: $ENV_SRC -> $ENV_RUN =="

# ---- 2. 后端 jar(缺则 mvnw 构建;需 JDK 17+) ----
JAR=mag-v2/backend/mag-boot/target/mag-server.jar
DEVICE_JAR=mag-v2/backend/mag-device-service/target/mag-device-service.jar
SPATIAL_JAR=mag-v2/backend/mag-spatial-service/target/mag-spatial-service.jar
ALARM_JAR=mag-v2/backend/mag-alarm-service/target/mag-alarm-service.jar
if { [ ! -f "$JAR" ] || [ ! -f "$DEVICE_JAR" ] || [ ! -f "$SPATIAL_JAR" ] || [ ! -f "$ALARM_JAR" ]; } && [ "$SKIP_JAR" -eq 0 ]; then
  echo "== jar 缺失, mvnw 构建(deploy 免构建通道可 --skip-jar 跳过须先用镜像 load/pull)=="
  pkill -f 'java .*mag-server.jar' 2>/dev/null || true
  (cd mag-v2/backend && chmod +x mvnw && ./mvnw -pl mag-boot,mag-device-service,mag-spatial-service,mag-alarm-service -am package -DskipTests)
fi
[ -f "$JAR" ] || { echo "WARN: $JAR 仍缺失—— mag-server 镜像 build 将失败(需先 load 镜像或本机构建)"; }
[ -f "$DEVICE_JAR" ] || { echo "WARN: $DEVICE_JAR 仍缺失—— mag-device-service 镜像 build 将失败"; }
[ -f "$SPATIAL_JAR" ] || { echo "WARN: $SPATIAL_JAR 仍缺失—— mag-spatial-service 镜像 build 将失败"; }
[ -f "$ALARM_JAR" ] || { echo "WARN: $ALARM_JAR 仍缺失—— mag-alarm-service 镜像 build 将失败"; }

# ---- 3. 前端 dist(缺则 npm 构建;需 Node 18+) ----
WEB=mag-v2/web
if [ ! -f "$WEB/dist/index.html" ] && [ "$SKIP_UI" -eq 0 ]; then
  echo "== dist 缺失, npm 构建 mag-web =="
  (cd "$WEB" && { [ -d node_modules ] || npm ci; } && npm run build)
fi
[ -f "$WEB/dist/index.html" ] || echo "WARN: mag-v2/web/dist 缺失—— mag-front 镜像 build 将失败"

# ---- 4. 起栈 ----
UP_ARGS=(up -d)
[ "$NO_BUILD" -eq 0 ] && UP_ARGS+=(--build)
echo "== docker compose ${UP_ARGS[*]} =="
"${COMPOSE_CMD[@]}" "${UP_ARGS[@]}"

# ---- 5. 状态 ----
"${COMPOSE_CMD[@]}" ps
echo ""
echo "入口: http://127.0.0.1:8092  API:8083  gw:8000  MQTT:18831"
echo "体检: bash scripts/stack_health.sh"
