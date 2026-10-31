#!/bin/sh
# nginx 官方镜像会执行 /docker-entrypoint.d/*.sh
# MAG_FORCE_HTTPS=1：去掉 :80 业务面，改为跳到 https://$host:$MAG_HTTPS_EXTERNAL_PORT
# 正式证书：挂载覆盖 /etc/nginx/certs/mag.crt + mag.key 即可（无需改脚本）
set -e
SRC=/etc/nginx/mag/front.docker.conf
DST=/etc/nginx/conf.d/default.conf
PORT="${MAG_HTTPS_EXTERNAL_PORT:-443}"

if [ ! -f "$SRC" ]; then
  echo "mag-front: missing $SRC" >&2
  exit 1
fi

if [ "${MAG_FORCE_HTTPS}" = "1" ]; then
  echo "mag-front: MAG_FORCE_HTTPS=1 → HTTP redirect to :${PORT}"
  # 去掉 HTTP 业务 server，保留 map + HTTPS server
  awk '
    BEGIN { skip=0 }
    /# ---------- HTTP / { skip=1; next }
    /# ---------- HTTPS / { skip=0 }
    skip==0 { print }
  ' "$SRC" > /tmp/mag-front.conf
  sed "s/__HTTPS_PORT__/${PORT}/g" /etc/nginx/mag/http-redirect.conf.tmpl > /tmp/mag-redir.conf
  # redirect 插在第一个 server（HTTPS）之前：maps 之后
  awk '
    BEGIN { inserted=0 }
    /^server[[:space:]]*\{/ && inserted==0 {
      while ((getline line < "/tmp/mag-redir.conf") > 0) print line
      close("/tmp/mag-redir.conf")
      inserted=1
    }
    { print }
  ' /tmp/mag-front.conf > "$DST"
else
  cp "$SRC" "$DST"
fi
