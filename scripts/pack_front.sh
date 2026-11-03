#!/usr/bin/env bash
# 前端打包 + 投递脚本（mag-v2/web -> mag-front 容器静态目录）
#
# 用法：
#   ./scripts/pack_front.sh                        # 仅构建并产出 tar.gz
#   ./scripts/pack_front.sh --local-dir /opt/mag-stack/frontend/dist   # 构建 + 解压到本机目录（WSL/同一台机）
#   ./scripts/pack_front.sh --deploy user@host     # 构建 + 上传解压到远端默认目录
#   ./scripts/pack_front.sh --deploy user@host --remote-dir /opt/mag-stack/frontend/dist
#   ./scripts/pack_front.sh --skip-build --deploy user@host   # 复用已有 dist 只传包
#
# 前置：本机 node >= 20 + npm；远端目录需 ssh 可写（推荐 nginx 容器以只读方式挂载该目录）
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
WEB="$ROOT/mag-v2/web"
DIST="$WEB/dist"
OUT_DIR="${PACK_OUT_DIR:-$ROOT/dist-pkg}"
REMOTE_DIR="/opt/mag-stack/frontend/dist"
DEPLOY=""
LOCAL_DIR=""
SKIP_BUILD=0

while [ $# -gt 0 ]; do
  case "$1" in
    --deploy)      DEPLOY="${2:-}"; shift 2 ;;
    --remote-dir)  REMOTE_DIR="${2:-}"; shift 2 ;;
    --local-dir)   LOCAL_DIR="${2:-}"; shift 2 ;;
    --out)         OUT_DIR="${2:-}"; shift 2 ;;
    --skip-build)  SKIP_BUILD=1; shift ;;
    -h|--help)     sed -n '2,11p' "$0"; exit 0 ;;
    *) echo "未知参数: $1"; exit 2 ;;
  esac
done

log() { printf '\033[36m[front]\033[0m %s\n' "$*"; }
die() { printf '\033[31m[front] 失败:\033[0m %s\n' "$*" >&2; exit 1; }

# ---------- 1. 构建 ----------
if [ "$SKIP_BUILD" -eq 0 ]; then
  command -v npm >/dev/null || die "未找到 npm，请先装 Node.js >= 20"
  if [ ! -d "$WEB/node_modules" ]; then
    log "node_modules 缺失，执行 npm ci"
    ( cd "$WEB" && npm ci )
  fi
  log "构建 mag-v2/web（npm run build = vue-tsc --noEmit && vite build）"
  ( cd "$WEB" && npm run build ) || die "vite build 失败，检查上面的 TS/打包报错"
else
  log "--skip-build：复用现有 dist"
fi

[ -f "$DIST/index.html" ] || die "缺少 $DIST/index.html，构建没有产出有效包"
[ -d "$DIST/assets" ]     || die "缺少 $DIST/assets，构建产物不完整"

SIZE="$(du -sh "$DIST" | cut -f1)"
ENTRY="$(grep -oE 'assets/[^"]+\.js' "$DIST/index.html" | head -1 || true)"
log "dist 就绪：$SIZE，入口 ${ENTRY:-未知}"

# ---------- 2. 打包 ----------
mkdir -p "$OUT_DIR"
PKG="$OUT_DIR/mag-front-$(date +%Y%m%d-%H%M%S).tar.gz"
log "打包 -> $PKG"
# -C dist . 保证解压后是 index.html 直接落在目标目录，不带 dist/ 前缀
tar -czf "$PKG" -C "$DIST" .

SUMFILE="$PKG.sha256"
if command -v sha256sum >/dev/null; then
  ( cd "$OUT_DIR" && sha256sum "$(basename "$PKG")" > "$SUMFILE" )
elif command -v shasum >/dev/null; then
  ( cd "$OUT_DIR" && shasum -a 256 "$(basename "$PKG")" > "$SUMFILE" )
fi
log "包大小 $(du -h "$PKG" | cut -f1)${SUMFILE:+，校验文件 $(basename "$SUMFILE")}"

# ---------- 3a. 本机目录（WSL / 同机部署） ----------
if [ -n "$LOCAL_DIR" ]; then
  # 后面会清空目标目录内容，先挡住危险路径
  case "${LOCAL_DIR%/}" in
    ""|/|/root|/home|/opt|/usr|/var|/etc|"$HOME") die "拒绝写入 ${LOCAL_DIR}（过于宽泛），请指定具体子目录，如 /opt/mag-stack/frontend/dist" ;;
  esac
  log "解压到本机目录 $LOCAL_DIR"
  SUDO=""
  if ! mkdir -p "$LOCAL_DIR" 2>/dev/null; then
    sudo -n true 2>/dev/null || die "无权限创建 $LOCAL_DIR 且 sudo 需要密码，请手动 mkdir 或换用户目录"
    sudo -n mkdir -p "$LOCAL_DIR"
  fi
  # 目录已存在但属 root 时（mkdir -p 对已存在目录也返回 0），必须按写权限而不是 mkdir 结果判断
  if [ ! -w "$LOCAL_DIR" ]; then
    sudo -n true 2>/dev/null || die "$LOCAL_DIR 不可写且 sudo 需要密码，请 chown 或换目录"
    SUDO="sudo -n"
    log "目标目录不可写，改用 sudo 解压"
  fi
  # 先清内容再解压：Vite 每次 build 换 hash 文件名，不清会持续堆积旧 chunk
  $SUDO sh -c "rm -rf '${LOCAL_DIR:?}/'* '${LOCAL_DIR:?}/.[!.]*' 2>/dev/null || true"
  # --no-same-owner: 避免以 root 解压后在 /mnt 等文件系统上因属主/utime 报错中断
  $SUDO tar -xzf "$PKG" -C "$LOCAL_DIR" --no-same-owner 2>/dev/null \
    || $SUDO tar -xzf "$PKG" -C "$LOCAL_DIR" --no-same-owner
  $SUDO chmod -R a+rX "$LOCAL_DIR" 2>/dev/null || true
  echo "  文件数: $($SUDO find "$LOCAL_DIR" -type f | wc -l)  大小: $($SUDO du -sh "$LOCAL_DIR" | cut -f1)"
  echo "  入口:   $($SUDO grep -oE 'assets/[^"]+\.js' "$LOCAL_DIR/index.html" | head -1)"
  [ "$($SUDO grep -oE 'assets/[^"]+\.js' "$LOCAL_DIR/index.html" | head -1)" = "$ENTRY" ] \
    && log "✅ 目录内容与本次构建一致" || log "⚠ 入口不一致，请核对 $LOCAL_DIR"
  cat <<EOF

下一步（让 mag-front 读该目录）：
  MAG_FRONT_DIST_DIR=$LOCAL_DIR \\
  docker compose --env-file script/docker/.env \\
    -f script/docker/docker-compose.mag-stack.yml \\
    -f script/docker/compose.front-dist.yml up -d --no-deps mag-front
EOF
  exit 0
fi

# ---------- 3b. 投递 ----------
if [ -z "$DEPLOY" ]; then
  cat <<EOF

本地产物已就绪，三种上车方式（任选）：

  A. 挂载宿主目录（推荐，改前端不用重建镜像）
     上传：  ./scripts/pack_front.sh --deploy <user@host> --remote-dir $REMOTE_DIR
     启动：  MAG_FRONT_DIST_DIR=$REMOTE_DIR \\
             docker compose --env-file script/docker/.env \\
               -f script/docker/docker-compose.mag-stack.yml \\
               -f script/docker/compose.front-dist.yml up -d --no-deps mag-front

  B. 直接覆盖运行中容器（最快，容器重建后失效）
     tar -xzf $(basename "$PKG") -C /tmp/front && \\
     docker cp /tmp/front/. mag-front:/usr/share/nginx/html/ && \\
     docker exec mag-front nginx -s reload

  C. 重建镜像（正式发版，包进镜像可离线分发）
     docker compose --env-file script/docker/.env \\
       -f script/docker/docker-compose.mag-stack.yml build mag-front
EOF
  exit 0
fi

command -v ssh >/dev/null || die "未找到 ssh 客户端"
log "投递到 $DEPLOY:$REMOTE_DIR"

if command -v rsync >/dev/null; then
  # --delete 清掉上一版 hash 命名的旧 chunk，避免目录持续膨胀
  ssh "$DEPLOY" "mkdir -p '$REMOTE_DIR'"
  rsync -az --delete --info=progress2 "$DIST/" "$DEPLOY:$REMOTE_DIR/"
else
  log "本机无 rsync，改用 ssh + tar 流（不会删除远端旧文件，旧 chunk 会累积）"
  ssh "$DEPLOY" "mkdir -p '$REMOTE_DIR'"
  tar -czf - -C "$DIST" . | ssh "$DEPLOY" "tar -xzf - -C '$REMOTE_DIR'"
fi

REMOTE_ENTRY="$(ssh "$DEPLOY" "grep -oE 'assets/[^\"]+\\.js' '$REMOTE_DIR/index.html' | head -1" || true)"
log "远端入口文件：${REMOTE_ENTRY:-读取失败}"
[ -n "$REMOTE_ENTRY" ] && [ "$REMOTE_ENTRY" = "$ENTRY" ] \
  && log "✅ 远端 index.html 与本地产物一致" \
  || log "⚠ 远端入口与本机不一致，请核对 $REMOTE_DIR"

cat <<EOF

完成。让容器读新包（二选一）：
  挂载模式：  docker compose ... -f compose.front-dist.yml up -d --no-deps mag-front
  容器内覆盖：docker cp 后 docker exec mag-front nginx -s reload
验证：  curl -sk https://127.0.0.1:8443/ | grep -oE 'assets/[^"]+\\.js' | head -1
EOF
