#!/usr/bin/env bash
# mag-stack · Linux 健康闸门(镜像 stack_health.ps1 的确定性断言, exit 0 = 全绿)
# 用法: bash scripts/stack_health.sh
set -u
set -a; . "$(dirname "$0")/../script/docker/.env" 2>/dev/null || . "$(cd "$(dirname "$0")" && pwd)/../script/docker/.env"; set +a
PASS=0; FAIL=0
ok()   { PASS=$((PASS+1)); }
bad()  { FAIL=$((FAIL+1)); printf 'FAIL  %s :: %s\n' "$1" "$2"; }

probe_port() { (echo >/dev/tcp/127.0.0.1/"$1") 2>/dev/null; }

http_up() {
  local url="$1"
  curl -fsS --max-time 8 "$url" 2>/dev/null | grep -q '"status"[[:space:]]*:[[:space:]]*"UP"'
}

echo "=== [1/5] containers ==="
for c in ruoyi-mysql ruoyi-redis mqtt-broker mag-postgis mag-knowledge-db geoserver mag-server mag-front device-gateway; do
  st="$(docker inspect -f '{{.State.Status}}' "$c" 2>/dev/null || echo absent)"
  if [ "$st" = running ]; then ok; else bad "container:$c" "status=$st"; fi
done

echo "=== [2/5] ports ==="
for p in 3306 6379 18831 5433 5434 8081 8000 9090 8083 8088 8089 8092; do
  if probe_port "$p"; then ok; else bad "port:$p" "not listening"; fi
done

echo "=== [3/5] http ==="
if http_up http://127.0.0.1:8083/actuator/health; then ok; else bad "http:8083-health" "no UP"; fi
# 阶段1/2：agent-service :8088 与 knowledge-service :8089（/actuator/** 免密钥）
if http_up http://127.0.0.1:8088/actuator/health; then ok; else bad "http:8088-agent-health" "no UP"; fi
if http_up http://127.0.0.1:8089/actuator/health; then ok; else bad "http:8089-knowledge-health" "no UP"; fi
# MAG_FORCE_HTTPS=1 时 :80 全部 301 到 https，否则检查静态页
if [ "${MAG_FORCE_HTTPS:-0}" = "1" ]; then
  R301=$(curl -s -o /dev/null -w '%{http_code} %{redirect_url}' --max-time 8 'http://127.0.0.1:8092/pp/' 2>/dev/null || true)
  case "$R301" in 301\ https://*) ok ;; *) bad "http:8092-redirect-https" "got=$R301" ;; esac
else
  if curl -fsS --max-time 8 -o /dev/null http://127.0.0.1:8092/; then ok; else bad "http:8092-front" "no 2xx"; fi
fi
GW=$(curl -fsS --max-time 8 http://127.0.0.1:8000/api/gateway/health 2>/dev/null || true)
if echo "$GW" | grep -q '"ok"[[:space:]]*:[[:space:]]*true'; then ok; else bad "http:8000-gateway" "body=${GW:0:80}"; fi
if curl -fsS --max-time 8 -o /dev/null 'http://127.0.0.1:8081/geoserver/web/'; then ok; else bad "http:8081-geoserver" "no 2xx"; fi

echo "=== [4/5] data face (mysql) ==="
TC=$(docker exec ruoyi-mysql sh -c "mysql -uroot -p$MAG_DB_PASSWORD -N -e 'SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=0x72792d767565;'" 2>/dev/null | tail -1)
if [ "$TC" -ge 140 ] 2>/dev/null; then ok; else bad "mysql:tables" "ry-vue 表数=$TC (应>=140)"; fi

echo "=== [5/5] summary ==="
echo "PASS=$PASS FAIL=$FAIL"
if [ "$FAIL" -eq 0 ]; then echo "RESULT: ALL GREEN"; exit 0; else echo "RESULT: FAIL"; exit 1; fi
