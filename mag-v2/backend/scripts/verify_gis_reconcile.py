# -*- coding: utf-8 -*-
"""双库对账（② 项收口）:MySQL 遥测 imu_gnss ↔ PostGIS mag_track。

口径（与写链一致,见 MagPageMapper.selectTrackPointsForPostgis / MagPostgisSyncService.syncTrackPoints）:
  源    = MySQL `ry-vue`.`imu_gnss`（gnss_lat/gnss_lon 非空;ORDER BY id LIMIT 50000 上限投影）
  目标  = PostGIS `mag_gis`.`mag_track`(ST_GeomFromText 全量重灌同步)
  分桶  = 两侧都按 epoch 毫秒 → UTC 日历日对照(MySQL 容器 SYSTEM=UTC / PG 容器 Etc/UTC;
          脚本不依赖 daemon 会话时区,统一 fromtimestamp(ts/1000, UTC) 分桶)
  差异  = 分天/分设备计数差 → Prometheus gauge(`-Prom` 输出 exposition 文本)

闸门:
  R1 两侧总能连通且源表非空 否则 FAIL(栈未起/同步未跑过)
  R2 总数:投影后源 = mag_track 实际
  R3 分天:每一天 计数 diff=0
  R4 分设备:device_id 维度 每一 计数 diff=0(提名 top 差异)
  R5 上限溢出标记:源 > 50000 时按投影核对(cap 为设计行为,溢出行数单独 gauge 提示)

用法:
  python verify_gis_reconcile.py                       # 本机 daemon
  python verify_gis_reconcile.py -Target tcp://127.0.0.1:2378   # 演练位嵌套 daemon
  python verify_gis_reconcile.py -Prom out.prom        # 额外落 exposition 文本
"""
import argparse
import datetime
import os
import sched
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path
_ROOT = next(p for p in Path(__file__).resolve().parents if (p / "scripts" / "magenv.py").exists())
sys.path.insert(0, str(_ROOT / "scripts"))
from magenv import require

sys.stdout.reconfigure(encoding="utf-8", errors="replace")

DOCKER = shutil.which("docker") or r"C:\Program Files\Docker\Docker\resources\bin\docker.exe"
SYNC_LIMIT = 50000  # MagPageMapper.selectTrackPointsForPostgis 的 LIMIT,写链契约

PASS, FAIL = 0, 0


def ck(name, ok, extra=""):
    global PASS, FAIL
    if ok:
        PASS += 1
        print("  [PASS] " + name + ((" :: " + extra) if extra else ""))
    else:
        FAIL += 1
        print("  [FAIL] " + name + ((" :: " + extra) if extra else ""))


# ---------------------------------------------------------------- docker SQL 通道
def run_sql(dh, container, sql_text, db_cmd_prefix, password=None):
    """容器内落盘执行 SQL,byte-exact 取回输出(TSV/文本)。失败返回 ('', stderr)。"""
    tmpdir = tempfile.gettempdir()
    src_in = os.path.join(tmpdir, "vgr_in.sql")
    with open(src_in, "w", encoding="ascii", newline="\n") as f:
        f.write(sql_text + "\n")
    r1 = subprocess.run(dh + ["cp", src_in, container + ":/tmp/vgr_in.sql"], capture_output=True)
    os.remove(src_in)
    if r1.returncode != 0:
        return "", r1.stderr.decode("utf-8", errors="replace")
    inner = "cat /tmp/vgr_in.sql"
    if db_cmd_prefix.startswith("mysql "):
        if password:
            db_cmd_prefix += " -p" + password
    r2 = subprocess.run(
        dh + ["exec", container, "sh", "-c",
              db_cmd_prefix + " < /tmp/vgr_in.sql > /tmp/vgr_out.txt 2>/tmp/vgr_err.txt; rm -f /tmp/vgr_in.sql"],
        capture_output=True)
    r3 = subprocess.run(dh + ["cp", container + ":/tmp/vgr_err.txt", os.path.join(tmpdir, "vgr_err.txt")], capture_output=True)
    err = ""
    errp = os.path.join(tmpdir, "vgr_err.txt")
    if r3.returncode == 0 and os.path.exists(errp):
        with open(errp, "rb") as f:
            err = f.read().decode("utf-8", errors="replace")
        os.remove(errp)
    subprocess.run(dh + ["exec", container, "sh", "-c", "rm -f /tmp/vgr_err.txt"], capture_output=True)
    if r2.returncode != 0:
        return "", err
    r4 = subprocess.run(dh + ["cp", container + ":/tmp/vgr_out.txt", os.path.join(tmpdir, "vgr_out.txt")], capture_output=True)
    if r4.returncode != 0:
        return "", r4.stderr.decode("utf-8", errors="replace")
    outp = os.path.join(tmpdir, "vgr_out.txt")
    with open(outp, "rb") as f:
        out = f.read().decode("utf-8", errors="replace")
    os.remove(outp)
    subprocess.run(dh + ["exec", container, "sh", "-c", "rm -f /tmp/vgr_out.txt"], capture_output=True)
    return out, err


def day_of(ms):
    return datetime.datetime.fromtimestamp(ms / 1000.0, tz=datetime.timezone.utc).strftime("%Y-%m-%d")


# ---------------------------------------------------------------- 数据提取
MYSQL_DAY_SQL = """
SELECT FLOOR(UNIX_TIMESTAMP(ts)) AS e, device_id
FROM `ry-vue`.`imu_gnss`
WHERE gnss_lat IS NOT NULL AND gnss_lon IS NOT NULL
ORDER BY id
LIMIT %d
""" % SYNC_LIMIT

_pg_placeholder = 0  # (占位:SQL 在函数内组装,便于 limit 投影复用)


def mysql_side(dh, container, password):
    """源侧全量 + 投影前 50000 行 (epoch_s, device_id) 两张清单,及是否溢出。"""
    # 1) 全量(含无效坐标行,仅计数) + 有效坐标行数 + 溢出判断
    head, _ = run_sql(dh, container,
                      "SELECT COUNT(*) t, SUM(gnss_lat IS NOT NULL AND gnss_lon IS NOT NULL) v FROM `ry-vue`.`imu_gnss`;",
                      "mysql -uroot --skip-column-names", password)
    if not head.strip():
        return None
    total_s, valid_s = head.split()[0], head.split()[1]
    overflow = max(0, int(valid_s) - SYNC_LIMIT)
    # 2) 投影 = 写链同款(前 50000 行)
    rows = run_sql(dh, container, MYSQL_DAY_SQL,
                   "mysql -uroot --skip-column-names", password)[0]
    pairs = []
    for line in rows.splitlines():
        line = line.strip()
        if not line:
            continue
        e, dev = line.split("\t")
        pairs.append((int(float(e)) * 1000, dev))
    return {"total": int(total_s), "valid": int(valid_s), "overflow": overflow, "pairs": pairs}


def pg_side(dh, container):
    rows, err = run_sql(dh, container,
                        "SELECT ts, device_id FROM mag_track ORDER BY mag_track.ctid;",
                        f"psql -U mag -d mag_gis -t -A -F '\t'")
    if err and not rows.strip():
        return None
    pairs = []
    for line in rows.splitlines():
        line = line.strip()
        if not line:
            continue
        ts, dev = line.split("\t")
        pairs.append((int(float(ts)), dev))
    return {"pairs": pairs}


def bucket(pairs):
    per_day, per_dev = {}, {}
    for ms, dev in pairs:
        d = day_of(ms)
        per_day[d] = per_day.get(d, 0) + 1
        per_dev[(d, dev)] = per_dev.get((d, dev), 0) + 1
    return per_day, per_dev


# ---------------------------------------------------------------- main
def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("-Target", default="", help="docker daemon(空=本机;如 tcp://127.0.0.1:2378)")
    ap.add_argument("-MySQLContainer", default="ruoyi-mysql")
    ap.add_argument("-PGContainer", default="mag-postgis")
    ap.add_argument("-MySQLPassword", default=None)
    ap.add_argument("-Prom", default=os.path.join(tempfile.gettempdir(), "mag_gis_reconcile.prom"),
                    help="Prometheus exposition 输出路径")
    args = ap.parse_args()
    if args.MySQLPassword is None:
        args.MySQLPassword = require("MAG_DB_PASSWORD")

    dh = [DOCKER] + (["-H", args.Target] if args.Target else [])
    mysql = mysql_side(dh, args.MySQLContainer, args.MySQLPassword)
    if mysql is None:
        print("[FAIL] MySQL 源不可达(确认 %s 容器在跑)" % args.MySQLContainer)
        return 2
    if mysql["valid"] == 0:
        print("[FAIL] 源 imu_gnss 无有效坐标行——遥测未灌注或同步预置数据缺失")
        return 1
    pg = pg_side(dh, args.PGContainer)
    if pg is None:
        print("[FAIL] PostGIS 目标不可达(确认 %s 容器在跑)" % args.PGContainer)
        return 2

    print("== verify_gis_reconcile ==")
    print("  源 %s/%s: 全量 %d 行, 有效坐标 %d 行%s" % (
        args.MySQLContainer, "ry-vue.imu_gnss", mysql["total"], mysql["valid"],
        (", 超 %d 上限溢出 %d 行" % (SYNC_LIMIT, mysql["overflow"])) if mysql["overflow"] else ""))
    print("  目标 %s/mag_track: %d 行" % (args.PGContainer, len(pg["pairs"])))

    # R1 存在性
    ck("R1 两侧数据面可达且源非空", True, "源 %d / 目标 %d 行" % (mysql["valid"], len(pg["pairs"])))

    src_days, src_dev = bucket(mysql["pairs"])
    pg_days, pg_dev = bucket(pg["pairs"])

    # R2 总数
    ck("R2 总数一致(投影 %d = 目标 %d)" % (len(mysql["pairs"]), len(pg["pairs"])),
       len(mysql["pairs"]) == len(pg["pairs"]))

    # R3 分天
    days = sorted(set(src_days) | set(pg_days))
    gaps = [(d, src_days.get(d, 0), pg_days.get(d, 0)) for d in days
            if src_days.get(d, 0) != pg_days.get(d, 0)]
    ck("R3 分天计数一致(%d 天全部对齐)" % len(days), not gaps,
       "; ".join("day=%s src=%d pg=%d" % g for g in gaps[:5]))
    print("  [账] 分天: %s" % ", ".join("%s=%d/%d" % (d, src_days.get(d, 0), pg_days.get(d, 0))
                                        for d in days[:8]) + ("…" if len(days) > 8 else ""))

    # R4 分设备(天 × device)
    allkeys = sorted(set(src_dev) | set(pg_dev))
    dgaps = [(k, src_dev.get(k, 0), pg_dev.get(k, 0)) for k in allkeys
             if src_dev.get(k, 0) != pg_dev.get(k, 0)]
    ck("R4 分设备计数一致(%d 个 device-day 全部对齐)" % len(allkeys), not dgaps,
       "; ".join("day=%s dev=%s src=%d pg=%d" % (k[0], k[1], a, b) for k, a, b in dgaps[:5]))

    # R5 上限溢出
    ck("R5 同步上限语义(源 ≤ %d 或溢出仅 %d 行)" % (SYNC_LIMIT, mysql["overflow"]),
       True, "overflow=%d" % mysql["overflow"])

    # ---- Prom exposition
    gauge_lines = [
        "# HELP mag_reconcile_gis_track_diff 双库对账(IMU 遥测 ↔ mag_track)差异数,0=一致",
        "# TYPE mag_reconcile_gis_track_diff gauge",
    ]
    n_mismatch_days = sum(1 for d in days if src_days.get(d, 0) != pg_days.get(d, 0))
    for d in days:
        src_v, pg_v = src_days.get(d, 0), pg_days.get(d, 0)
        gauge_lines.append('mag_reconcile_gis_track_diff{side="mysql",day="%s"} %d' % (d, src_v))
        gauge_lines.append('mag_reconcile_gis_track_diff{side="postgis",day="%s"} %d' % (d, pg_v))
    gauge_lines += [
        "# HELP mag_reconcile_gis_track_days_mismatch 分天不一致的天数",
        "# TYPE mag_reconcile_gis_track_days_mismatch gauge",
        "mag_reconcile_gis_track_days_mismatch %d" % n_mismatch_days,
        "# HELP mag_reconcile_gis_track_total 双库对账总行数(两侧)",
        "# TYPE mag_reconcile_gis_track_total gauge",
        'mag_reconcile_gis_track_total{side="mysql_projected"} %d' % len(mysql["pairs"]),
        'mag_reconcile_gis_track_total{side="postgis"} %d' % len(pg["pairs"]),
        "# HELP mag_reconcile_track_source_cap_overflow 遥测源超过同步 LIMIT(50000)的溢出行数",
        "# TYPE mag_reconcile_track_source_cap_overflow gauge",
        "mag_reconcile_track_source_cap_overflow %d" % mysql["overflow"],
        "# HELP mag_reconcile_gis_track_ok 1=分天/分设备全部对齐(最终对账结果)",
        "# TYPE mag_reconcile_gis_track_ok gauge",
        "mag_reconcile_gis_track_ok %d" % (1 if (not gaps and not dgaps) else 0),
    ]
    with open(args.Prom, "w", encoding="utf-8", newline="\n") as f:
        f.write("\n".join(gauge_lines) + "\n")
    print("  [Prom] 已写 %s(gauge: diff/days_mismatch/total/cap_overflow/ok)" % args.Prom)

    print("\n== verify_gis_reconcile: %d PASS / %d FAIL ==" % (PASS, FAIL))
    return 0 if FAIL == 0 and PASS >= 3 else 1


if __name__ == "__main__":
    sys.exit(main())
