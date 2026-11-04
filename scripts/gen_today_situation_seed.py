# -*- coding: utf-8 -*-
"""
生成「今日作业态势」演示数据 SQL。

口径与线上一致（见 MagDashboardService / MagFrameMapper）：
- 今日架次 = COUNT(DISTINCT device_id, COALESCE(task_id,0)) FROM mag_raw WHERE ts >= 今日 0 点
- 今日磁测帧 = COUNT(*) FROM mag_raw WHERE ts >= 今日 0 点
- 今日完工 = COUNT(*) FROM prod_job WHERE status='SUCCEEDED' AND updated_at >= 今日 0 点
- 数据时效 = MAX(ts) FROM mag_raw

因此造数的单位是「架次」：每个架次 = 某设备飞某任务的连续时段，采样 1 帧/分钟，
与现有 mag_raw 数据（seed_geomag_lab_uav004.sql）的节奏、量纲、坐标范围保持一致。

用法：python scripts/gen_today_situtation_seed.py > sql/demo/xxx.sql
"""
import datetime as dt
import math
import random

DAY = dt.date.today()
TENANT = 1

# 时间整体平移量（分钟）：让最后一帧落在「生成时刻 - 12 分钟」，
# 这样「数据时效」永远是十几分钟前而不是几小时前；上限/下限避免排班落到凌晨或未来。
_NOW = dt.datetime.now().replace(second=0, microsecond=0)
_BASE_LAST = dt.datetime.combine(DAY, dt.time(10, 15))
SHIFT = max(-90, min(720, int((_NOW - dt.timedelta(minutes=12) - _BASE_LAST).total_seconds() // 60)))

# (设备, 任务, 起飞, 分钟数, 测区中心, 航高, 基准磁值) —— 今日 12 架次
SORTIES = [
    (509, 1102, "06:35", 20, (39.9480, 116.4410), 85, 27530),
    (506, 1105, "06:40", 20, (39.9520, 116.4520), 88, 27590),
    (501, 1106, "07:05", 25, (39.9445, 116.4605), 90, 27640),
    (508, 1106, "07:35", 25, (39.9515, 116.4675), 87, 27480),
    (505, 1105, "08:05", 20, (39.9460, 116.4750), 65, 27720),
    (509, 1105, "08:30", 20, (39.9555, 116.4460), 86, 27560),
    (506, 1102, "08:55", 20, (39.9490, 116.4700), 89, 27510),
    (501, 1102, "09:00", 20, (39.9430, 116.4530), 91, 27680),
    (508, 1105, "09:25", 17, (39.9570, 116.4610), 84, 27440),
    (505, 1106, "09:30", 17, (39.9405, 116.4665), 64, 27630),
    (501, 1105, "09:50", 15, (39.9530, 116.4340), 90, 27570),
    (508, 1102, "10:00", 15, (39.9470, 116.4280), 88, 27520),
]

# 前三个作业日的历史架次（7 个）：让「近 7 日采集态势」不是单根柱子，
# 中间的空白日是有意的——雨天/调机不飞，缺口本身要被看见。
HISTORY = [
    (-3, 501, 1106, "08:20", 18, (39.9440, 116.4590), 90, 27610),
    (-3, 508, 1106, "09:10", 16, (39.9510, 116.4660), 87, 27470),
    (-2, 509, 1105, "07:50", 20, (39.9550, 116.4450), 86, 27550),
    (-2, 506, 1106, "08:40", 15, (39.9495, 116.4690), 89, 27500),
    (-1, 501, 1106, "07:30", 20, (39.9435, 116.4525), 91, 27670),
    (-1, 508, 1105, "08:25", 18, (39.9565, 116.4605), 84, 27430),
    (-1, 505, 1102, "09:20", 16, (39.9400, 116.4660), 64, 27620),
]

# 完工的生产作业：(source_batch, mission_id, 创建, 完成, 对应架次)
JOBS = [
    ("MAP-GD-0402-B01", 1106, "07:36", "07:44", 2),
    ("MAP-GD-0402-B02", 1106, "08:06", "08:15", 3),
    ("CAL-HB-0005-B01", 1105, "08:31", "08:37", 4),
    ("GNSS-SW-0004-B01", 1102, "09:21", "09:29", 6),
    ("GNSS-SW-0004-B02", 1102, "09:26", "09:33", 7),
]
RUNNING_JOB = ("CAL-HB-0005-B02", 1105, "08:56", "10:24", 5)  # 采样入队后仍在解算

# 设备电量相对现状的下降（飞过的设备电会掉）
BATTERY = {509: 61.0, 506: 78.0, 501: 64.0, 508: 52.0, 505: 66.0}


def ts(day, hhmm, extra_min=0):
    h, m = (int(x) for x in hhmm.split(":"))
    return dt.datetime.combine(day, dt.time(h, m)) + dt.timedelta(minutes=extra_min + SHIFT)


def path_points(n, center, seed):
    """往复式航线：4 条测线，逐线推进纬向，经向来回。"""
    rnd = random.Random(seed)
    lat0, lon0 = center
    lines = 4
    per_line = max(2, math.ceil(n / lines))
    span_lon, step_lat = 0.0026, 0.00055
    pts = []
    for i in range(n):
        line = min(lines - 1, i // per_line)
        idx = i % per_line
        frac = idx / (per_line - 1) if per_line > 1 else 0.0
        if line % 2:
            frac = 1.0 - frac
        lat = lat0 + line * step_lat + rnd.uniform(-1e-6, 1e-6)
        lon = lon0 + frac * span_lon + rnd.uniform(-1e-6, 1e-6)
        pts.append((round(lat, 6), round(lon, 6)))
    return pts


def heading_of(pts, i):
    if i == 0 or pts[i] == pts[i - 1]:
        j = 1 if len(pts) > 1 else 0
    else:
        j = i
    dlat = pts[j][0] - pts[j - 1][0]
    dlon = pts[j][1] - pts[j - 1][1]
    return round((math.degrees(math.atan2(dlon, dlat)) + 360) % 360, 1)


def main():
    out = []
    w = out.append
    w("-- 今日作业态势演示数据（%s，tenant 1，整体时间平移 %+d 分钟）" % (DAY, SHIFT))
    w("-- 今日 12 架次 / 前三个作业日 7 架次 / ~1 帧每分钟 / 5 项磁图生产完工 + 1 项在解算")
    w("-- 口径与 /mag/dashboard/situation 一致，可由 MagDashboardService 直接读出")
    w("-- 可重复执行：先按 (设备, 任务, 时间窗) 精确清除本脚本自身产物，再插入")
    w("SET NAMES utf8mb4;")
    w("USE mag_tele;")
    w("")

    all_sorties = [(DAY + dt.timedelta(days=off), d, t, h, m, c, a, b)
                   for off, d, t, h, m, c, a, b in HISTORY]
    all_sorties += [(DAY, d, t, h, m, c, a, b) for d, t, h, m, c, a, b in SORTIES]

    devs = sorted({s[1] for s in all_sorties})
    first_day = DAY + dt.timedelta(days=min(off for off, *_ in HISTORY))
    w("DELETE FROM mag_raw WHERE tenant_id=%d AND ts >= '%s 00:00:00' AND ts < '%s 00:00:00'"
      " AND device_id IN (%s) AND task_id IN (1102,1105,1106);"
      % (TENANT, first_day, DAY + dt.timedelta(days=1), ",".join(map(str, devs))))
    w("DELETE FROM imu_gnss WHERE tenant_id=%d AND ts >= '%s 00:00:00' AND ts < '%s 00:00:00'"
      " AND device_id IN (%s) AND task_id IN (1102,1105,1106);"
      % (TENANT, first_day, DAY + dt.timedelta(days=1), ",".join(map(str, devs))))
    w("USE mag_prod;")
    w("DELETE FROM prod_job WHERE tenant_id=%d AND source_batch IN (%s);"
      % (TENANT, ",".join("'%s'" % j[0] for j in JOBS + [RUNNING_JOB])))
    w("")

    mag_rows, imu_rows = [], []
    last_ts_by_dev = {}

    for si, (day, dev, task, hhmm, minutes, center, alt, base) in enumerate(all_sorties):
        start = ts(day, hhmm)
        n = minutes + 1
        pts = path_points(n, center, seed=100 + si)
        # 每架次的磁异常段落位置不同，避免 12 条曲线完全同形
        bump_at = n * (0.35 + 0.05 * (si % 4))
        prev = None
        for i in range(n):
            t = start + dt.timedelta(minutes=i)
            lat, lon = pts[i]
            # 日变 + 空间异常 + 噪声：x 为主分量，z 近似总场量级
            drift = 0.55 * i
            bump = 46.0 * math.exp(-((i - bump_at) ** 2) / (2 * (n / 6.0) ** 2))
            noise = random.Random(7000 + si * 100 + i).uniform(-2.4, 2.4)
            x = base + drift + bump + noise
            y = -3700.0 + 40 * math.sin(i / 5.0) + noise * 1.3
            z = 47200.0 + drift * 0.8 + bump * 1.6 + noise * 1.1
            a = alt + 1.5 * math.sin(i / 4.0)
            q = 0
            # 末架次收尾 2 帧信号偏弱，质量降为可疑（SUSPECT=1）
            if si == len(all_sorties) - 1 and i >= n - 3:
                q = 1
            mag_rows.append(
                "(%d,%d,%d,'%s',%.2f,%.2f,%.2f,%d,%.6f,%.6f,%d)"
                % (TENANT, dev, task, t.strftime("%Y-%m-%d %H:%M:%S.000"),
                   x, y, z, q, lat, lon, round(a))
            )
            hd = heading_of(pts, i)
            imu_rows.append(
                "(%d,%d,%d,'%s',%.6f,%.6f,%d,%d,%.1f)"
                % (TENANT, dev, task, t.strftime("%Y-%m-%d %H:%M:%S.000"),
                   lat, lon, round(a), 4, hd)
            )
            prev = t
        last_ts_by_dev[dev] = max(last_ts_by_dev.get(dev, start), prev)

    w("USE mag_tele;")
    w("INSERT INTO mag_raw (tenant_id, device_id, task_id, ts, mag_x, mag_y, mag_z, quality, lat, lon, alt) VALUES")
    w(",\n".join(mag_rows) + ";")
    w("")
    w("INSERT INTO imu_gnss (tenant_id, device_id, task_id, ts, gnss_lat, gnss_lon, gnss_alt, gnss_fix, heading) VALUES")
    w(",\n".join(imu_rows) + ";")
    w("")

    job_rows = []
    for batch, mission, created, done, idx in JOBS:
        job_rows.append(
            "(%d,'%s',%d,5,'product',100,'SUCCEEDED',0,'%s','%s')"
            % (TENANT, batch, mission, ts(DAY, created).strftime("%Y-%m-%d %H:%M:%S.000"),
               ts(DAY, done).strftime("%Y-%m-%d %H:%M:%S.000"))
        )
    batch, mission, created, updated, idx = RUNNING_JOB
    job_rows.append(
        "(%d,'%s',%d,5,'solve',62,'RUNNING',0,'%s','%s')"
        % (TENANT, batch, mission, ts(DAY, created).strftime("%Y-%m-%d %H:%M:%S.000"),
           ts(DAY, updated).strftime("%Y-%m-%d %H:%M:%S.000"))
    )
    w("USE mag_prod;")
    w("INSERT INTO prod_job (tenant_id, source_batch, mission_id, priority, stage, progress, status, retry_count, created_at, updated_at) VALUES")
    w(",\n".join(job_rows) + ";")
    w("")

    # 飞过的设备心跳与电量跟随更新，避免「今日有架次但设备一天前失联」的自相矛盾
    sets = []
    for dev in sorted(last_ts_by_dev):
        sets.append(
            "WHEN %d THEN '%s'" % (dev, last_ts_by_dev[dev].strftime("%Y-%m-%d %H:%M:%S"))
        )
    w("USE mag_device;")
    w("UPDATE device SET")
    w("  last_seen = CASE id %s END," % " ".join(sets))
    w("  battery = CASE id %s END,"
      % " ".join("WHEN %d THEN %.1f" % (d, b) for d, b in sorted(BATTERY.items())))
    w("  updated_at = CURRENT_TIMESTAMP(3)")
    w("WHERE tenant_id=%d AND id IN (%s);" % (TENANT, ",".join(map(str, sorted(last_ts_by_dev)))))
    w("")
    w("-- 校验口径")
    w("USE mag_tele;")
    w("SELECT COUNT(*) AS frames, COUNT(DISTINCT device_id, COALESCE(task_id,0)) AS sorties,"
      " MIN(ts) AS first_ts, MAX(ts) AS last_ts FROM mag_raw WHERE ts >= '%s 00:00:00';" % DAY)
    print("\n".join(out))


if __name__ == "__main__":
    main()
