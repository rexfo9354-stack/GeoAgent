"""生成多区域 / 多业务 / 多场景三维 GIS 演示数据（seed_v7）。

用法：python scripts/gen_scenario_seed.py
输出：sql/_bootstrap/seed_v7_scenarios.sql（幂等可重跑，需在 seed.sql 之后执行）
新增：项目 4-6、磁图 2003-2005、空间对象 3001+、任务 1101-1107。
业务写入 attrs.business，场景写入 attrs.scenario，前端据此过滤着色。
"""

import json
import math
import random
import time
import urllib.error
import urllib.request
from datetime import datetime, timedelta
from pathlib import Path

OUT = Path(__file__).resolve().parents[1] / "sql" / "_bootstrap" / "seed_v7_scenarios.sql"
ELEV_CACHE = Path(__file__).resolve().parent / "data" / "elevation_cache.json"
rng = random.Random(20261027)

_elev_cache = json.loads(ELEV_CACHE.read_text(encoding="utf-8")) if ELEV_CACHE.exists() else {}
_pending = set()


def _key(lon, lat):
    return f"{round(lon, 5)},{round(lat, 5)}"


def ground(lon, lat):
    """地面高程（米，DEM）。缓存未命中时记入待取队列，由 with_elevation 批量获取。"""
    k = _key(lon, lat)
    if k not in _elev_cache:
        _pending.add(k)
        return 0.0
    return _elev_cache[k]


def _save_cache():
    ELEV_CACHE.parent.mkdir(parents=True, exist_ok=True)
    ELEV_CACHE.write_text(json.dumps(_elev_cache, ensure_ascii=False, sort_keys=True), encoding="utf-8")


def _get_elevation(batch):
    url = ("https://api.open-meteo.com/v1/elevation?latitude="
           + ",".join(f"{la}" for _, la in batch)
           + "&longitude=" + ",".join(f"{lo}" for lo, _ in batch))
    for attempt in range(6):
        try:
            with urllib.request.urlopen(url, timeout=60) as resp:
                return json.loads(resp.read().decode("utf-8"))["elevation"]
        except urllib.error.HTTPError as e:
            if e.code != 429 or attempt == 5:
                raise
            time.sleep(15 * (attempt + 1))
    raise RuntimeError("unreachable")


def fetch_pending():
    keys = sorted(_pending)
    for i in range(0, len(keys), 100):
        chunk = keys[i:i + 100]
        batch = [tuple(map(float, k.split(","))) for k in chunk]
        for k, e in zip(chunk, _get_elevation(batch)):
            _elev_cache[k] = e
        _save_cache()
        time.sleep(3)
    print(f"elevation fetched: {len(keys)} points")
    _pending.clear()


def with_elevation(build):
    """先收集所有需要的坐标，批量取高程，再构建一次（输出只依赖缓存）。"""
    build()
    if _pending:
        fetch_pending()
    return build()

REGIONS = [
    dict(idx=0, pid=4, short="SW", code="proj-sw", name="西南山区试验场", owner="川渝测绘组",
         bbox=(103.90, 29.80, 104.02, 29.90), map_id=2003, map_code="MAG-SW-100",
         scenario="mountain", coverage=0.86),
    dict(idx=1, pid=5, short="HB", code="proj-hb", name="华北平原试验场", owner="京津冀测试组",
         bbox=(116.50, 39.50, 116.62, 39.60), map_id=2004, map_code="MAG-HB-120",
         scenario="high_mag_noise", coverage=0.80),
    dict(idx=2, pid=6, short="GD", code="proj-gd", name="华南海岸试验场", owner="粤港澳测绘组",
         bbox=(113.50, 22.20, 113.62, 22.29), map_id=2005, map_code="MAG-GD-100",
         scenario="coastal", coverage=0.90),
]

BASE_TIME = {
    "SW": datetime(2026, 10, 20, 9, 0, 0),
    "HB": datetime(2026, 10, 22, 14, 0, 0),
    "GD": datetime(2026, 10, 24, 8, 30, 0),
}


def lonlat(bb, fx, fy):
    w, s, e, n = bb
    return (round(w + fx * (e - w), 6), round(s + fy * (n - s), 6))


def rect(bb, x0, y0, x1, y1):
    ring = [lonlat(bb, x0, y0), lonlat(bb, x1, y0), lonlat(bb, x1, y1), lonlat(bb, x0, y1)]
    return ring + [ring[0]]


def zigzag(bb, x0, y0, x1, y1, rows):
    pts = []
    for r in range(rows):
        fy = y0 + (y1 - y0) * r / (rows - 1)
        xa, xb = (x0, x1) if r % 2 == 0 else (x1, x0)
        pts += [lonlat(bb, xa, fy), lonlat(bb, xb, fy)]
    return pts


def polyline(bb, fracs):
    return [lonlat(bb, fx, fy) for fx, fy in fracs]


def figure8(bb, cx, cy, a, n):
    pts = []
    for k in range(n):
        t = 2 * math.pi * k / (n - 1)
        pts.append(lonlat(bb, cx + a * math.sin(t), cy + a * math.sin(t) * math.cos(t)))
    return pts


def seg(a, b):
    dx = (b[0] - a[0]) * math.cos(math.radians((a[1] + b[1]) / 2)) * 111320
    dy = (b[1] - a[1]) * 110540
    return math.hypot(dx, dy), math.degrees(math.atan2(dx, dy)) % 360


def resample(route, n):
    segs = [seg(route[i], route[i + 1]) for i in range(len(route) - 1)]
    total = sum(s[0] for s in segs)
    out = []
    for k in range(n):
        target = total * k / (n - 1)
        acc, i = 0.0, 0
        while i < len(segs) - 1 and acc + segs[i][0] < target:
            acc += segs[i][0]
            i += 1
        length, brg = segs[i]
        t = 0.0 if length == 0 else min(1.0, (target - acc) / length)
        a, b = route[i], route[i + 1]
        out.append((a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, brg))
    return out


def track(route, n, *, alt, amp, pl, conf, fusion="mag_imu_gnss", denied=None, sweep=False):
    """alt 为离地高度（AGL）；输出 altitude = 地面高程 + AGL，即椭球高，与前端 Cesium 一致。"""
    rows = []
    for k, (lon, lat, hd) in enumerate(resample(route, n)):
        f = k / (n - 1)
        a = ground(lon, lat) + alt + amp * math.sin(k * 0.11) + rng.uniform(-1, 1)
        plk = pl[0] + rng.uniform(-pl[1], pl[1])
        cf = conf + rng.uniform(-0.02, 0.02)
        state, fus = "NAV", fusion
        if denied and denied[0] <= f <= denied[1]:
            g = (f - denied[0]) / (denied[1] - denied[0])
            state, fus = "DR", "mag_imu"
            plk = 4 + 10 * g
            cf = conf - 0.35 * g
        if sweep:
            hd = (k * 7) % 360
        rows.append(dict(
            lon=round(lon + rng.uniform(-2e-5, 2e-5), 6),
            lat=round(lat + rng.uniform(-2e-5, 2e-5), 6),
            alt=round(a, 1), hd=round(hd, 1), pl=round(plk, 2),
            conf=round(min(0.99, max(0.3, cf)), 3), state=state, fus=fus))
    return rows


def mean_ground(geom):
    pts = []
    if geom["type"] == "Point":
        pts = [geom["coordinates"]]
    elif geom["type"] == "LineString":
        pts = geom["coordinates"]
    else:
        pts = geom["coordinates"][0]
    step = max(1, len(pts) // 40)
    samples = pts[::step]
    return sum(ground(p[0], p[1]) for p in samples) / len(samples)


def region_objects(r, base_id):
    bb, sc, sh = r["bbox"], r["scenario"], r["short"]
    items, routes = [], {}

    poly = lambda ring: {"type": "Polygon", "coordinates": [[list(p) for p in ring]]}
    line = lambda pts: {"type": "LineString", "coordinates": [list(p) for p in pts]}

    def add(obj_type, name, geom, amin, amax, attrs, desc=""):
        # amin/amax 为相对地面的高度（AGL），入库时加上该对象范围内的平均地面高程
        n = len(items) + 1
        g = mean_ground(geom)
        items.append(dict(id=base_id + n, obj_type=obj_type, name=name, code=f"SO-{sh}-{n:02d}",
                          geom=geom, amin=round(g + amin, 1), amax=round(g + amax, 1),
                          attrs=dict(attrs, ground_m=round(g, 1)), desc=desc))

    add("project_area", f"{r['name']}范围", poly(rect(bb, 0, 0, 1, 1)), 0, 500,
        dict(business="mapping", scenario=sc, area_code=f"{sh}01", area_usage="建图/复测"), "试验区边界")
    add("safety_boundary", "安全边界", poly(rect(bb, 0.02, 0.02, 0.98, 0.98)), 0, 200,
        dict(business="safety", scenario=sc, boundary_type="geofence", buffer_m=50, action_on_breach="auto_return"))
    add("airport_point", "起降点", {"type": "Point", "coordinates": list(lonlat(bb, 0.08, 0.12))}, 0, 5,
        dict(business="mapping", scenario=sc, airport_type="takeoff_landing", safety_radius=50))
    add("flight_level", "建图高度层 100m", poly(rect(bb, 0.10, 0.10, 0.90, 0.90)), 95, 105,
        dict(business="mapping", scenario=sc, level_code="L100"))

    scan = zigzag(bb, 0.12, 0.15, 0.88, 0.85, 5)
    routes["mapping"] = scan
    add("operation_route", "常规建图航线", line(scan), 50, 120,
        dict(business="mapping", scenario=sc, route_type="scan", overlap_ratio=0.7, waypoint_count=len(scan)))

    rech = zigzag(bb, 0.55, 0.20, 0.90, 0.60, 3)
    routes["recheck"] = rech
    add("operation_route", "增量复测航线", line(rech), 50, 100,
        dict(business="recheck", scenario=sc, route_type="recheck", waypoint_count=len(rech)))

    cal = figure8(bb, 0.40, 0.40, 0.05, 80)
    routes["calibration"] = cal
    add("operation_route", "磁标定八字航线", line(cal), 50, 80,
        dict(business="calibration", scenario=sc, route_type="calibration", waypoint_count=len(cal)))
    add("flyable_zone", "磁标定场", poly(rect(bb, 0.33, 0.33, 0.47, 0.47)), 0, 120,
        dict(business="calibration", scenario=sc, field_type="calib_pad"))

    corridor = polyline(bb, [(0.04, 0.50), (0.35, 0.70), (0.65, 0.45), (0.96, 0.55)])
    routes["corridor"] = corridor
    routes["corridor_b"] = polyline(bb, [(0.04, 0.62), (0.35, 0.82), (0.65, 0.57), (0.96, 0.67)])
    width = 40 if sh == "SW" else 30
    add("airway_corridor", "管廊巡检走廊", line(corridor), 0, 500,
        dict(business="corridor", scenario=sc, corridor_type="pipe", width=width))

    if sh == "SW":
        add("em_sensitive_zone", "GNSS 拒止区", poly(rect(bb, 0.10, 0.10, 0.30, 0.35)), 0, 300,
            dict(business="gnss_denied", scenario="gnss_denied", jamming_level="high"))
        add("restricted_zone", "高压走廊禁飞区", poly(rect(bb, 0.70, 0.05, 0.85, 0.20)), 0, 1000,
            dict(business="safety", scenario=sc, restrict_level="permanent", authority="电网公司"))
    elif sh == "HB":
        add("em_sensitive_zone", "铁路磁干扰带", poly(rect(bb, 0.20, 0.60, 0.40, 0.85)), 0, 300,
            dict(business="mag_noise", scenario="high_mag_noise", noise_source="railway"))
        add("restricted_zone", "机场净空禁飞区", poly(rect(bb, 0.84, 0.82, 0.96, 0.96)), 0, 1000,
            dict(business="safety", scenario=sc, restrict_level="permanent", authority="空管"))
    else:
        add("em_sensitive_zone", "海上 GNSS 多径区", poly(rect(bb, 0.55, 0.55, 0.75, 0.80)), 0, 300,
            dict(business="gnss_denied", scenario="gnss_denied", jamming_level="medium"))
        add("restricted_zone", "海岸禁飞区", poly(rect(bb, 0.00, 0.00, 0.18, 0.20)), 0, 1000,
            dict(business="safety", scenario=sc, restrict_level="permanent", authority="海事局"))

    for k, (x0, y0, x1, y1, h) in enumerate([(0.30, 0.30, 0.32, 0.33, 30),
                                             (0.60, 0.70, 0.63, 0.73, 45),
                                             (0.15, 0.60, 0.17, 0.63, 20)], start=1):
        add("building", f"白膜建筑 B{k}", poly(rect(bb, x0, y0, x1, y1)), 0, h,
            dict(business="obstacle", scenario=sc, height_m=h), "建筑白膜（底面贴地）")

    routes["breach"] = polyline(bb, [(0.02, 0.05), (0.50, 0.50)])
    return items, routes


MISSIONS = [
    dict(id=1101, reg="SW", type="mapping", name="西南山区常规建图", code="MAP-SW-0601", layer="FL-100",
         prio="high", status="COMPLETED", progress=100, backfill=100.0, publish=-5, dev=501,
         route="mapping", n=300, t=dict(alt=115, amp=20, pl=(3.5, 0.8), conf=0.95),
         events=[(0.05, "info", "起飞"), (0.50, "info", "航线中段"), (0.95, "info", "降落回收")]),
    dict(id=1102, reg="SW", type="gnss_denied_nav", name="西南管廊 GNSS 拒止导航", code="GNSS-SW-0004",
         layer="L80", prio="high", status="EXECUTING", progress=60, backfill=None, publish=0, dev=502,
         route="corridor", n=240, t=dict(alt=75, amp=6, pl=(3.5, 0.6), conf=0.95, denied=(0.30, 0.60)),
         events=[(0.10, "info", "任务开始"), (0.30, "warn", "进入 GNSS 拒止区"),
                 (0.60, "fail", "PL 超 10m"), (0.85, "info", "GNSS 恢复")]),
    dict(id=1103, reg="SW", type="mapping", name="西南管廊巡检（B 线）", code="INS-SW-0007", layer="L80",
         prio="normal", status="PUBLISHED", progress=0, backfill=None, publish=-1, dev=501,
         route="corridor_b", n=160, t=dict(alt=68, amp=4, pl=(3.0, 0.5), conf=0.94),
         events=[(0.20, "info", "管廊起点"), (0.70, "warn", "侧风超限")]),
    dict(id=1104, reg="HB", type="recheck", name="华北增量复测", code="CHK-HB-0011", layer="FL-100",
         prio="normal", status="PENDING_REVIEW", progress=0, backfill=None, publish=None, dev=502,
         route="recheck", n=220, t=dict(alt=62, amp=5, pl=(5.5, 2.5), conf=0.80, fusion="mag_imu")
         , events=[(0.40, "warn", "铁路段磁干扰升高")]),
    dict(id=1105, reg="HB", type="calibration", name="华北载体磁标定", code="CAL-HB-0005", layer=None,
         prio="normal", status="SAMPLING", progress=35, backfill=None, publish=None, dev=501,
         route="calibration", n=240, t=dict(alt=60, amp=2, pl=(2.5, 0.5), conf=0.96, fusion="mag_imu", sweep=True),
         events=[(0.25, "info", "航向 0°"), (0.50, "info", "航向 180°"), (0.75, "info", "航向 270°")]),
    dict(id=1106, reg="GD", type="mapping", name="华南海岸常规建图", code="MAP-GD-0402", layer="FL-100",
         prio="high", status="EXECUTING", progress=70, backfill=58.0, publish=-2, dev=502,
         route="mapping", n=300, t=dict(alt=98, amp=6, pl=(3.0, 1.0), conf=0.93),
         events=[(0.30, "warn", "海风阵风 8 m/s")]),
    dict(id=1107, reg="GD", type="mapping", name="华南禁飞穿越演示", code="DEMO-GD-0001", layer="FL-100",
         prio="normal", status="DRAFT", progress=0, backfill=None, publish=None, dev=501,
         route="breach", n=160, t=dict(alt=80, amp=3, pl=(4.0, 1.0), conf=0.90),
         events=[(0.70, "fail", "进入禁飞区")]),
]


def q(v):
    if v is None:
        return "NULL"
    if isinstance(v, bool):
        return "1" if v else "0"
    if isinstance(v, (int, float)):
        return str(v)
    if isinstance(v, datetime):
        return "'" + v.strftime("%Y-%m-%d %H:%M:%S") + "'"
    return "'" + str(v).replace("\\", "\\\\").replace("'", "''") + "'"


def j(obj):
    return "CAST(" + q(json.dumps(obj, ensure_ascii=False)) + " AS JSON)"


def inserts(table, cols, rows, chunk=300):
    out = []
    for i in range(0, len(rows), chunk):
        body = ",\n".join("  (" + ", ".join(r) + ")" for r in rows[i:i + chunk])
        out.append(f"INSERT INTO {table} ({', '.join(cols)}) VALUES\n{body};")
    return out


def coverage_cells(r):
    bb, cols, rows = r["bbox"], 12, 8
    out = []
    for i in range(cols):
        for jj in range(rows):
            x0, x1 = i / cols, (i + 1) / cols
            y0, y1 = jj / rows, (jj + 1) / rows
            lon0, lat0 = lonlat(bb, x0, y0)
            lon1, lat1 = lonlat(bb, x1, y1)
            covered = rng.random() < r["coverage"]
            smooth = (math.sin(i * 0.5) + math.cos(jj * 0.6) + 2) / 4
            if r["scenario"] == "mountain":
                sigma = 4 + 14 * smooth
            elif r["scenario"] == "high_mag_noise":
                sigma = 8 + 30 * smooth
            else:
                sigma = 2 + 7 * smooth
            sigma = round(sigma + rng.uniform(-0.5, 0.5), 2)
            quality = "good" if sigma <= 15 else ("fair" if sigma <= 30 else "poor")
            out.append((i, jj, lon0, lon1, lat0, lat1, covered, sigma, quality))
    return out


def main():
    lines = [
        "-- =====================================================================",
        "-- seed_v7：多区域 / 多业务 / 多场景三维 GIS 演示数据",
        "-- 由 scripts/gen_scenario_seed.py 生成，请勿手改；重新生成后覆盖本文件",
        "-- 执行顺序：seed.sql（或 fix-mag-data.sql）之后执行",
        "-- 新增：项目 4-6、磁图 2003-2005、空间对象 3001+、任务 1101-1107、航迹与覆盖格",
        "-- =====================================================================",
        "USE `ry-vue`;",
        "SET NAMES utf8mb4;",
        "SET FOREIGN_KEY_CHECKS = 0;",
        "",
        "DELETE FROM replay_event WHERE mission_id BETWEEN 1101 AND 1199;",
        "DELETE FROM nav_result WHERE task_id BETWEEN 1101 AND 1199;",
        "DELETE FROM mission_device WHERE mission_id BETWEEN 1101 AND 1199;",
        "DELETE FROM mission WHERE id BETWEEN 1101 AND 1199;",
        "DELETE FROM spatial_object WHERE id BETWEEN 3001 AND 3999;",
        "DELETE FROM mag_coverage_cell WHERE mag_map_id BETWEEN 2003 AND 2005;",
        "DELETE FROM mag_map_product WHERE id BETWEEN 2003 AND 2005;",
        "DELETE FROM project WHERE id BETWEEN 4 AND 6;",
        "",
    ]

    projects, maps, cells, spatial_rows, spatial_all = [], [], [], [], []
    region_routes = {}
    for r in REGIONS:
        projects.append([q(r["pid"]), q(r["name"]), q(r["code"]), q(r["owner"]), q("active")])
        maps.append([q(r["map_id"]), q(r["map_code"]), q(r["name"].replace("试验场", "磁图")),
                     q(r["pid"]), q("v1.0"), q("CURRENT" if r["short"] != "GD" else "GRAY"),
                     q(0.0), q(10.0), q(4.0), q("2026-06-01 00:00:00"), q("2027-06-01 00:00:00"),
                     j(dict(model="linear", offsets=dict(bx=3.1, by=-1.2, bz=0.8))),
                     q(BASE_TIME[r["short"]]), q("admin")])
        cs = coverage_cells(r)
        covered = sum(1 for c in cs if c[6])
        maps[-1][6] = q(round(covered / len(cs), 2))
        for i, jj, lon0, lon1, lat0, lat1, cov, sigma, quality in cs:
            cells.append([q(r["map_id"]), q(i), q(jj), q(lon0), q(lon1), q(lat0), q(lat1),
                          q(1 if cov else 0), q(sigma if cov else None), q(quality if cov else None)])

        objs, routes = region_objects(r, 3000 + r["idx"] * 100)
        region_routes[r["short"]] = routes
        for o in objs:
            a = dict(o["attrs"])
            spatial_all.append(o)
            spatial_rows.append([
                q(o["id"]), q(o["obj_type"]), q(r["pid"]), q(o["name"]), q(o["code"]),
                q(o["desc"] or None), j(o["geom"]), q(o["amin"]), q(o["amax"]), j(a),
                q("active"), q(1), q("2026-10-01"), q(None), q("seed_v7"),
                q(datetime(2026, 10, 1, 10, 0, 0)), q(datetime(2026, 10, 1, 10, 0, 0))])

    mission_rows, nav_rows, event_rows = [], [], []
    reg_by_short = {r["short"]: r for r in REGIONS}
    for m in MISSIONS:
        r = reg_by_short[m["reg"]]
        base = BASE_TIME[m["reg"]] + timedelta(hours=(m["id"] - 1101) * 3)
        publish = base + timedelta(days=m["publish"]) if m["publish"] is not None else None
        mission_rows.append([q(m["id"]), q(m["type"]), q(m["name"]), q(m["code"]), q(r["pid"]),
                             q(m["layer"]), q(m["prio"]), q(m["status"]), q(m["progress"]),
                             q(m["backfill"]), q("zhanggui"), q(publish)])
        t = m["t"]
        route = region_routes[m["reg"]][m["route"]]
        for k, p in enumerate(track(route, m["n"], **t)):
            ts = base + timedelta(seconds=2 * k)
            nav_rows.append([q(m["id"] * 1000 + k + 1), q(m["id"]), q(m["dev"]), q(ts),
                             q(p["lat"]), q(p["lon"]), q(p["alt"]), q(p["hd"]), q(p["pl"]),
                             q(p["conf"]), q(p["state"]), q(p["fus"])])
        for pos, etype, label in m["events"]:
            event_rows.append([q(m["id"]), q(m["dev"]), q(pos), q(etype), q(label)])

    lines += ["-- ---------- 项目 ----------"]
    lines += inserts("project", ["id", "name", "code", "owner", "status"], projects)
    lines += ["", "-- ---------- 磁图产品 / 覆盖格 ----------"]
    lines += inserts("mag_map_product",
                     ["id", "map_code", "name", "project_id", "version", "status", "coverage_ratio",
                      "resolution_m", "uncertainty_m", "valid_from", "valid_to", "drift_params",
                      "published_at", "published_by"], maps)
    lines += inserts("mag_coverage_cell",
                     ["mag_map_id", "cell_x", "cell_y", "lon_min", "lon_max", "lat_min", "lat_max",
                      "covered", "sigma_nT", "quality"], cells, chunk=500)
    lines += ["", "-- ---------- 空间对象（业务见 attrs.business，场景见 attrs.scenario） ----------"]
    lines += inserts("spatial_object",
                     ["id", "obj_type", "project_id", "name", "code", "description", "geometry",
                      "altitude_min", "altitude_max", "attrs", "status", "version", "valid_from",
                      "valid_to", "created_by", "created_at", "updated_at"], spatial_rows)
    lines += ["", "-- ---------- 任务 / 航迹 / 回放事件 ----------"]
    lines += inserts("mission",
                     ["id", "mission_type", "name", "code", "project_id", "height_layer", "priority",
                      "status", "progress", "backfill_ratio", "created_by", "publish_time"], mission_rows)
    lines += inserts("nav_result",
                     ["id", "task_id", "device_id", "ts", "lat", "lon", "altitude", "heading",
                      "protection_level", "confidence", "nav_state", "fusion_mode"], nav_rows, chunk=500)
    lines += inserts("replay_event", ["mission_id", "device_id", "pos", "event_type", "label"], event_rows)
    lines += ["", "SET FOREIGN_KEY_CHECKS = 1;", ""]

    OUT.write_text("\n".join(lines), encoding="utf-8")
    print(f"written {OUT}")
    print(f"projects={len(projects)} maps={len(maps)} cells={len(cells)} spatial={len(spatial_rows)} "
          f"missions={len(mission_rows)} nav={len(nav_rows)} events={len(event_rows)}")


if __name__ == "__main__":
    with_elevation(main)
