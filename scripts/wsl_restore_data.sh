#!/usr/bin/env bash
# WSL 侧数据回灌：MySQL + PostGIS（从 E:\GeoAgent\mag-export 导出包）
set -euo pipefail
D=(sudo -n /usr/bin/docker)
EXP=/mnt/e/GeoAgent/mag-export

PW=$(grep '^MAG_DB_PASSWORD=' /mnt/c/ProgramData/mag-act-runner/env/mag-stack.env | cut -d= -f2 | tr -d '\r')

# MySQL 回灌（dump 含 CREATE DATABASE）
"${D[@]}" cp "$EXP/db/ry-vue_full.sql" ruoyi-mysql:/tmp/r.sql
"${D[@]}" exec ruoyi-mysql sh -c "mysql -uroot -p'$PW' --default-character-set=utf8mb4 < /tmp/r.sql" 2>/dev/null && echo MYSQL_IMPORT_OK

# 验证
"${D[@]}" exec ruoyi-mysql sh -c "mysql -uroot -p'$PW' -N -e 'SELECT COUNT(*) FROM \`ry-vue\`.sys_user;'" 2>/dev/null

# PostGIS 回灌
"${D[@]}" cp "$EXP/db/mag_gis.dump" mag-postgis:/tmp/m.dump
"${D[@]}" exec mag-postgis sh -c 'pg_restore -U mag -d mag_gis --clean --if-exists /tmp/m.dump' >/dev/null 2>&1 || true
"${D[@]}" exec mag-postgis psql -U mag -d mag_gis -tAc "SELECT count(*) FROM information_schema.tables WHERE table_schema='public';" && echo POSTGIS_TABLES_ABOVE

# redis 快照回灌
"${D[@]}" cp "$EXP/data/redis-data/dump.rdb" ruoyi-redis:/data/dump.rdb
"${D[@]}" restart ruoyi-redis >/dev/null && echo REDIS_RESTORED
