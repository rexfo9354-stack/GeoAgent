#!/usr/bin/env bash
# 找回 compose 无默认值且 .env.run 缺失的变量，从运行中容器 env 恢复
set -u
cd /mnt/e/GeoAgent/mag-stack/script/docker
sed 's/\r$//' .env.dev > /tmp/have.env

# 无默认值的强制变量：${VAR:?...} 或 ${VAR}（VAR 后紧跟 } 或 :?）
{ grep -oE '\$\{[A-Z_][A-Z_0-9]*:?\?' docker-compose.mag-stack.yml | cut -d'{' -f2 | cut -d: -f1 | cut -d? -f1
  grep -oE '\$\{[A-Z_][A-Z_0-9]*\}' docker-compose.mag-stack.yml | cut -d'{' -f2 | cut -d'}' -f1
} | sort -u > /tmp/blocking.txt

grep -oE '^[A-Z_][A-Z_0-9]*' /tmp/have.env | sort -u > /tmp/havekeys.txt
comm -23 /tmp/blocking.txt /tmp/havekeys.txt > /tmp/blocking_missing.txt
echo "== 无默认值且缺失的变量 ($(wc -l < /tmp/blocking_missing.txt)) =="
cat /tmp/blocking_missing.txt

# 从所有容器收集 env 并集
: > /tmp/allenv.txt
for c in $(docker ps --format '{{.Names}}'); do
  docker inspect "$c" --format '{{range .Config.Env}}{{println .}}{{end}}' 2>/dev/null >> /tmp/allenv.txt
done

recovered=0
still=()
while IFS= read -r var; do
  [ -z "$var" ] && continue
  val=$(grep -m1 "^${var}=" /tmp/allenv.txt | cut -d= -f2-)
  if [ -n "$val" ]; then
    printf '%s=%s\n' "$var" "$val" >> /tmp/have.env
    printf '%s=%s\n' "$var" "$val" >> .env.dev
    recovered=$((recovered+1))
  else
    still+=("$var")
  fi
done < /tmp/blocking_missing.txt

echo "== 已从运行容器找回 $recovered 个 =="
if [ ${#still[@]} -gt 0 ]; then
  echo "== 仍缺失（容器里也没有） =="
  printf '%s\n' "${still[@]}"
fi
cp /tmp/have.env .env.run
echo "== .env.dev / .env.run 已更新，共 $(grep -c '=' .env.run) 个变量 =="
