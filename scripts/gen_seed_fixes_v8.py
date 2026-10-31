"""seed_v8：修复线上观感问题并补充业务数据。

用法：python scripts/gen_seed_fixes_v8.py
输出：sql/_bootstrap/seed_v8_fixes.sql（幂等可重跑，需在 seed_v7_scenarios.sql 之后执行）

只按 ID 段改写，不触碰线上手工数据（如 DR-* 空间对象、任务 1003/1009、航线计划 9009-9011）。
修复项：
  1. 任务 1004 航迹改到管廊区（项目 2 的 SO-014 中心线），并贴近 SO-009 禁入区边缘（擦边预警）
  2. 磁图 2001/2002 覆盖格 σ 连续分布，质量分 good/fair/poor
  3. 任务 1006 回放航迹从 imu_gnss 派生写入 nav_result（回放不再显示"暂无航迹点"）
  4. 新任务（1101-1107）的磁采样曲线从 nav_result 派生写入 mag_raw，拒止段 σ 上升
补充项：
  5. data_catalog 扩到 100+ 条，hash_status 含 PENDING / FAIL
  6. mission_plan 补齐 bow / corridor / spiral 扫描模式
"""

import math
import random
from datetime import datetime, timedelta
from pathlib import Path

from gen_scenario_seed import q, inserts, j, track, ground, with_elevation

OUT = Path(__file__).resolve().parents[1] / "sql" / "_bootstrap" / "seed_v8_fixes.sql"
rng = random.Random(88)


def sigma_quality(s):
    return "good" if s <= 15 else ("fair" if s <= 30 else "poor")


def main():
    L = [
        "-- =====================================================================",
        "-- seed_v8：线上观感修复 + 业务补数据",
        "-- 由 scripts/gen_seed_fixes_v8.py 生成，请勿手改；执行顺序：seed_v7_scenarios.sql 之后",
        "-- =====================================================================",
        "USE `ry-vue`;",
        "SET NAMES utf8mb4;",
        "SET FOREIGN_KEY_CHECKS = 0;",
        "",
        "-- ---------- 1. 任务 1004 航迹：管廊区中心线 + 禁入区边缘擦边 ----------",
        "DELETE FROM nav_result WHERE task_id = 1004;",
    ]

    corridor_1004 = [
        (121.44, 31.21), (121.46, 31.23), (121.48, 31.25), (121.50, 31.24),
        (121.52, 31.20), (121.545, 31.1985), (121.56, 31.1985),
    ]
    pts = track(corridor_1004, 300, alt=75, amp=6, pl=(3.5, 0.6), conf=0.95, denied=(0.30, 0.60))
    base = datetime(2026, 10, 21, 10, 0, 0)
    rows = []
    for k, p in enumerate(pts):
        rows.append([q(1004001 + k), q(1004), q(501), q(base + timedelta(seconds=2 * k)),
                     q(p["lat"]), q(p["lon"]), q(p["alt"]), q(p["hd"]), q(p["pl"]),
                     q(p["conf"]), q(p["state"]), q(p["fus"])])
    L += inserts("nav_result",
                 ["id", "task_id", "device_id", "ts", "lat", "lon", "altitude", "heading",
                  "protection_level", "confidence", "nav_state", "fusion_mode"], rows, chunk=500)
    L += [
        "DELETE FROM replay_event WHERE mission_id = 1004 AND label = 'NFZ 边缘接近（<200m）';",
        "INSERT INTO replay_event (mission_id, device_id, pos, event_type, label) VALUES",
        "  (1004, 501, 0.90, 'warn', 'NFZ 边缘接近（<200m）');",
        "",
        "-- ---------- 2. 磁图覆盖格 σ 连续分布（2001 A 区 / 2002 管廊） ----------",
    ]

    for map_id, base_sigma, span in ((2001, 2.5, 9.0), (2002, 5.0, 22.0)):
        for i in range(8):
            for jj in range(6):
                smooth = (math.sin(i * 0.5) + math.cos(jj * 0.6) + 2) / 4
                s = round(base_sigma + span * smooth + rng.uniform(-0.6, 0.6), 2)
                L.append(f"UPDATE mag_coverage_cell SET sigma_nT = {s}, quality = {q(sigma_quality(s))} "
                         f"WHERE mag_map_id = {map_id} AND cell_x = {i} AND cell_y = {jj} AND covered = 1;")

    L += [
        "",
        "-- ---------- 3. 任务 1006 回放航迹：由 imu_gnss 派生（原 mag_raw 仅用于曲线） ----------",
        "DELETE FROM nav_result WHERE task_id = 1006;",
        "INSERT INTO nav_result (id, task_id, device_id, ts, lat, lon, altitude, heading, protection_level, confidence, nav_state, fusion_mode)",
        "SELECT 1006000 + id, task_id, device_id, ts, gnss_lat, gnss_lon, 100, heading,",
        "       CASE WHEN gnss_fix = 4 THEN 3.2 WHEN gnss_fix = 2 THEN 6.5 ELSE 12.0 END,",
        "       CASE WHEN gnss_fix = 4 THEN 0.95 WHEN gnss_fix = 2 THEN 0.75 ELSE 0.45 END,",
        "       CASE WHEN gnss_fix = 1 THEN 'INIT' ELSE 'NAV' END,",
        "       'mag_imu_gnss'",
        "FROM imu_gnss WHERE task_id = 1006 AND device_id = 501;",
    ]
    # imu_gnss 的 ts = 08:00:00 + n 秒，n = 0..599；高度 = 地面高程 + 100 m AGL
    for n in range(600):
        lon, lat = 121.46 + n * 0.000015, 31.22 + n * 0.000012
        L.append(f"UPDATE nav_result SET altitude = {round(ground(lon, lat) + 100, 1)} WHERE task_id = 1006 "
                 f"AND ts = '2026-09-08 08:{n // 60:02d}:{n % 60:02d}';")
    L += [
        "",
        "-- ---------- 4. 新任务磁采样曲线：由 nav_result 派生，PL 越大磁噪声越大 ----------",
        "DELETE FROM mag_raw WHERE task_id BETWEEN 1101 AND 1199;",
        "INSERT INTO mag_raw (device_id, task_id, ts, mag_x, mag_y, mag_z, quality, lat, lon)",
        "SELECT device_id, task_id, ts,",
        "       0.50 + SIN(id * 0.05) * 0.25 + protection_level * 0.02 * SIN(id * 1.3),",
        "       0.40 + COS(id * 0.027) * 0.20 + protection_level * 0.02 * COS(id * 0.9),",
        "       0.55 + SIN(id * 0.019) * 0.15 + protection_level * 0.01 * SIN(id * 0.7),",
        "       CASE WHEN nav_state = 'DR' THEN 0 WHEN confidence > 0.85 THEN 2 ELSE 1 END,",
        "       lat, lon",
        "FROM nav_result WHERE task_id BETWEEN 1101 AND 1199;",
        "",
        "-- ---------- 5. data_catalog 扩充（100+ 条，含 PENDING / FAIL） ----------",
        "DELETE FROM data_catalog WHERE id LIKE 'D-9%';",
    ]

    types = ["地磁原始", "IMU", "GNSS", "视觉图像", "导航结果", "标定数据"]
    missions = [1001, 1002, 1003, 1004, 1005, 1006, 1009, 1101, 1102, 1103, 1104, 1105, 1106, 1107]
    devices = [501, 502, 503, 504, 505, 506, 507, 508]
    start = datetime(2026, 10, 15, 6, 0, 0)
    cat = []
    for n in range(1, 111):
        dtype = rng.choice(types)
        size = {"视觉图像": rng.randint(120, 400), "地磁原始": rng.randint(60, 180)}.get(dtype, rng.randint(1, 40))
        unit = "MB" if size >= 1 or dtype in ("地磁原始", "视觉图像") else "KB"
        roll = rng.random()
        hash_status = "OK" if roll < 0.88 else ("PENDING" if roll < 0.96 else "FAIL")
        ft = start + timedelta(minutes=rng.randint(0, 11 * 24 * 60))
        cat.append([q(f"D-9{n:04d}"), q(dtype), q(rng.choice(missions)), q(rng.choice(devices)),
                    q(ft), q(f"{size}{unit}"), q(hash_status)])
    L += inserts("data_catalog",
                 ["id", "data_type", "mission_id", "device_id", "file_time", "size_label", "hash_status"], cat, chunk=50)

    L += [
        "",
        "-- ---------- 6. mission_plan 补齐扫描模式（9101-9104） ----------",
        "DELETE FROM mission_plan WHERE id BETWEEN 9101 AND 9199;",
    ]
    plans = [
        (9101, "管廊走廊扫描-B线", "corridor", 2, "corridor", "L80", 20, 200, 10,
         "SUBMITTED", 1004, [(121.44, 31.21), (121.50, 31.24)]),
        (9102, "A区螺旋复测", "recheck", 1, "spiral", "100m", 25, 100, 6,
         "DRAFT", None, [(121.44, 31.22), (121.46, 31.24), (121.47, 31.23)]),
        (9103, "A区弓字形建图", "mapping", 1, "bow", "100m", 30, 100, 8,
         "DRAFT", None, [(121.43, 31.20), (121.47, 31.20), (121.47, 31.23), (121.43, 31.23)]),
        (9104, "演示网格建图", "mapping", 3, "grid", "120m", 30, 100, 8,
         "SUBMITTED", None, [(121.44, 31.21), (121.45, 31.21), (121.45, 31.22)]),
    ]
    for pid, name, mtype, proj, scan, layer, overlap, rate, speed, status, mission, wp in plans:
        route = {"type": "LineString", "coordinates": [list(p) for p in wp]}
        L += inserts("mission_plan",
                     ["id", "plan_name", "mission_type", "project_id", "scan_pattern", "height_layer",
                      "overlap_pct", "sample_rate_hz", "speed_ms", "sensors_json", "waypoints", "route_json",
                      "nfz_conflict", "route_valid", "validation_json", "status", "mission_id", "created_by",
                      "created_at", "updated_at"],
                     [[q(pid), q(name), q(mtype), q(proj), q(scan), q(layer), q(overlap), q(rate), q(speed),
                       q('{"mag":true,"imu":true,"gnss":true,"camera":false}'), q(len(wp)), j(route),
                       q(0), q(1), j({"coord": True, "nfz": True, "clearance": True}), q(status),
                       q(mission), q("zhanggui"), q(datetime(2026, 10, 18, 9, 0, 0)),
                       q(datetime(2026, 10, 19, 9, 0, 0))]], chunk=10)

    # (id, 名称, 任务类型, 项目, 扫描模式, 高度层, 重叠率, 采样率, 速度, 状态, 任务, 校验通过, 禁飞冲突)
    plans_more = [
        (9105, "A区弓字形建图（已校验）", "mapping", 1, "bow", "100m", 30, 100, 8, "VALIDATED", None, 1, 0),
        (9106, "管廊扫描（校验未通过）", "gnss_denied_nav", 2, "corridor", "L80", 20, 200, 10, "INVALID", 1004, 0, 1),
        (9107, "管廊 B 线已转任务", "mapping", 2, "corridor", "L80", 20, 200, 10, "CONVERTED", 1103, 1, 0),
    ]
    plan_rows = []
    for pid, name, mtype, proj, scan, layer, overlap, rate, speed, status, mission, valid, nfz in plans_more:
        plan_rows.append([
            q(pid), q(name), q(mtype), q(proj), q(scan), q(layer), q(overlap), q(rate), q(speed),
            q('{"mag":true,"imu":true,"gnss":true,"camera":false}'), q(3),
            j({"type": "LineString", "coordinates": [[121.44, 31.21], [121.47, 31.23], [121.50, 31.24]]}),
            q(nfz), q(valid), j({"coord": True, "nfz": nfz == 0, "clearance": valid == 1}),
            q(status), q(mission), q("zhanggui"), q(datetime(2026, 10, 19, 9, 0, 0)),
            q(datetime(2026, 10, 20, 9, 0, 0))])
    L += ["", "-- 航线计划状态补齐（VALIDATED / INVALID / CONVERTED）",
          "DELETE FROM mission_plan WHERE id BETWEEN 9105 AND 9107;"]
    L += inserts("mission_plan",
                 ["id", "plan_name", "mission_type", "project_id", "scan_pattern", "height_layer",
                  "overlap_pct", "sample_rate_hz", "speed_ms", "sensors_json", "waypoints", "route_json",
                  "nfz_conflict", "route_valid", "validation_json", "status", "mission_id", "created_by",
                  "created_at", "updated_at"], plan_rows, chunk=10)

    # 设备遥测（sys_device_telemetry）：4 台机，30 分钟一次电量/信号；UAV-003、UAV-004 有掉线与恢复
    tele = []
    start = datetime(2026, 10, 25, 0, 0, 0)
    outages = {"UAV-003": (datetime(2026, 10, 26, 2, 0), datetime(2026, 10, 26, 6, 0)),
               "UAV-004": (datetime(2026, 10, 26, 14, 0), datetime(2026, 10, 26, 15, 30))}
    for dev in ["UAV-001", "UAV-002", "UAV-003", "UAV-004"]:
        battery = rng.uniform(70, 95)
        for slot in range(108):
            ts = start + timedelta(minutes=30 * slot)
            gap = outages.get(dev)
            if gap and gap[0] <= ts < gap[1]:
                continue
            battery = max(15.0, battery - rng.uniform(0.2, 0.6))
            if slot % 36 == 35:
                battery = min(100.0, battery + 35)
            rssi = round(-60 - rng.uniform(0, 25), 1)
            for code, name, unit, val in (("battery", "电量", "%", round(battery, 1)),
                                          ("rssi", "信号强度", "dBm", rssi)):
                body = {"type": "TELEMETRY", "unit": unit, "value": val, "quality": "GOOD",
                        "deviceId": dev, "pointCode": code, "pointName": name,
                        "timestamp": int(ts.timestamp() * 1000), "source": "seed_v8"}
                tele.append([q(dev), q("telemetry"), j(body), q(ts), q(ts)])
    L += ["", "-- 设备遥测（电量 / 信号，UAV-003 与 UAV-004 有掉线恢复）",
          "DELETE FROM sys_device_telemetry WHERE JSON_UNQUOTE(JSON_EXTRACT(data_json, '$.source')) = 'seed_v8';"]
    L += inserts("sys_device_telemetry", ["device_id", "data_type", "data_json", "ts", "create_time"], tele, chunk=300)

    # 续传 / 断链（transfer_job）
    L += ["", "-- 传输续传 / 断链场景（transfer_job 4401-4406）", "DELETE FROM transfer_job WHERE id BETWEEN 4401 AND 4406;"]
    transfers = [
        (4401, "T-V8-001", 503, 1004, "resume", 200, 137, 3.1e8, 1.4e8, 68, "failed",
         "链路中断：RSSI < -95 dBm，第 137 块校验失败", datetime(2026, 10, 26, 2, 5), datetime(2026, 10, 26, 2, 40)),
        (4402, "T-V8-002", 501, 1101, "resume", 160, 160, 2.2e8, 2.2e8, 100, "done",
         None, datetime(2026, 10, 20, 12, 0), datetime(2026, 10, 20, 12, 25)),
        (4403, "T-V8-003", 502, 1102, "offline", 240, 108, 3.6e8, 1.6e8, 45, "transferring",
         None, datetime(2026, 10, 25, 9, 10), None),
        (4404, "T-V8-004", 504, 1106, "offline", 180, 90, 2.7e8, 1.35e8, 50, "paused",
         "手动暂停：机身存储余量不足", datetime(2026, 10, 26, 8, 0), None),
        (4405, "T-V8-005", 501, 1104, "resume", 120, 40, 1.8e8, 0.6e8, 33, "failed",
         "断链超过 300 s，续传会话过期", datetime(2026, 10, 22, 16, 0), datetime(2026, 10, 22, 16, 20)),
        (4406, "T-V8-006", 505, 1103, "offline", 150, 0, 2.3e8, 0, 0, "waiting",
         None, datetime(2026, 10, 26, 18, 0), None),
    ]
    L += inserts("transfer_job",
                 ["id", "job_code", "device_id", "mission_id", "transfer_type", "total_chunks", "done_chunks",
                  "total_bytes", "done_bytes", "progress", "status", "error_msg", "started_at", "finished_at"],
                 [[q(i), q(c), q(d), q(m), q(t), q(tc), q(dc), q(int(tb)), q(int(db)), q(p), q(s), q(e),
                   q(st), q(fi)] for i, c, d, m, t, tc, dc, tb, db, p, s, e, st, fi in transfers], chunk=10)

    # 禁飞 / 拒止告警（alarm）：由几何检测结果生成，与 1107 穿越、1004 擦边对应
    alarms = [
        (101, "critical", "AL-7", "mission:1107", 1107, None,
         "航迹穿越海岸禁飞区（华南海岸禁飞区，穿越段约 1.2 km）", "open", None, None),
        (102, "warning", "AL-7", "mission:1004", 1004, None,
         "管廊航迹接近禁入区边缘（<200 m，未穿越）", "acknowledged", "lishen", datetime(2026, 10, 21, 11, 0)),
        (103, "warning", "AL-7", "mission:1102", 1102, None,
         "GNSS 拒止段 PL 超过 10 m，已切换 mag_imu 融合", "open", None, None),
        (104, "warning", "AL-1", "device:503", None, 503,
         "UAV-003 掉线后恢复，续传任务 T-V8-001 失败", "open", None, None),
    ]
    L += ["", "-- 禁飞 / 拒止告警（alarm 101-104）", "DELETE FROM alarm WHERE id BETWEEN 101 AND 104;"]
    L += inserts("alarm",
                 ["id", "level", "alarm_type", "source", "mission_id", "device_id", "message", "status",
                  "handler", "handled_at"],
                 [[q(i), q(lv), q(t), q(s), q(m), q(d), q(msg), q(st), q(h), q(ha)]
                  for i, lv, t, s, m, d, msg, st, h, ha in alarms], chunk=10)

    L += ["", "SET FOREIGN_KEY_CHECKS = 1;", ""]
    OUT.write_text("\n".join(L), encoding="utf-8")
    print(f"written {OUT}  lines={len(L)}  nav1004={len(rows)}  catalog={len(cat)}")


if __name__ == "__main__":
    with_elevation(main)
