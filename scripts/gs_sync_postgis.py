#!/usr/bin/env python3
"""MySQL ry-vue -> PostGIS mag_gis（spatial_object / coverage / track）"""
import json
import subprocess
import sys
from pathlib import Path
_ROOT = next(p for p in Path(__file__).resolve().parents if (p / "scripts" / "magenv.py").exists())
sys.path.insert(0, str(_ROOT / "scripts"))
from magenv import require

DB_PASS = require("MAG_DB_PASSWORD")
MYSQL = ["docker", "exec", "ruoyi-mysql", "mysql", "-uroot", "-p" + DB_PASS, "-N", "-B"]
PSQL = ["docker", "exec", "-i", "mag-postgis", "psql", "-U", "mag", "-d", "mag_gis", "-v", "ON_ERROR_STOP=1"]


def mysql_query(sql: str, db: str = "ry-vue") -> str:
    cmd = MYSQL + ["-e", sql, db]
    r = subprocess.run(cmd, capture_output=True, text=True, encoding="utf-8", errors="replace")
    if r.returncode != 0:
        raise RuntimeError("mysql failed: " + (r.stderr or r.stdout))
    return r.stdout.strip()


def psql_script(sql: str) -> None:
    r = subprocess.run(PSQL, input=sql, capture_output=True, text=True, encoding="utf-8", errors="replace")
    if r.returncode != 0:
        raise RuntimeError("psql failed: " + (r.stderr or r.stdout))


def esc(s: str) -> str:
    return s.replace("'", "''")


def sync_spatial() -> int:
    lines = mysql_query(
        "SELECT id, IFNULL(code,''), obj_type, geometry "
        "FROM spatial_object WHERE status <> 'deleted' AND geometry IS NOT NULL"
    ).splitlines()
    stmts = [
        "TRUNCATE mag_spatial_feature RESTART IDENTITY;",
    ]
    n = 0
    for ln in lines:
        if not ln.strip():
            continue
        parts = ln.split("\t", 3)
        if len(parts) < 4:
            continue
        sid, code, obj_type, geo = parts[0], parts[1], parts[2], parts[3]
        geo = geo.strip()
        if not geo or geo == "NULL":
            continue
        try:
            json.loads(geo)
        except json.JSONDecodeError:
            continue
        props = json.dumps({"obj_type": obj_type, "mysql_id": int(sid)}, ensure_ascii=False)
        stmts.append(
            "INSERT INTO mag_spatial_feature (object_code, geom, props) VALUES "
            f"('{esc(code)}', ST_SetSRID(ST_GeomFromGeoJSON('{esc(geo)}'), 4326), '{esc(props)}'::jsonb);"
        )
        n += 1
    psql_script("\n".join(stmts))
    return n


def sync_coverage() -> int:
    sql = (
        "SELECT CONCAT('POLYGON((', lon_min, ' ', lat_min, ', ', lon_max, ' ', lat_min, ', ', "
        "lon_max, ' ', lat_max, ', ', lon_min, ' ', lat_max, ', ', lon_min, ' ', lat_min, '))'), "
        "cell_x, cell_y, covered, sigma_nT, mag_map_id FROM mag_coverage_cell"
    )
    lines = mysql_query(sql).splitlines()
    stmts = ["TRUNCATE mag_coverage RESTART IDENTITY;"]
    n = 0
    for ln in lines:
        if not ln.strip():
            continue
        f = ln.split("\t")
        if len(f) < 6:
            continue
        wkt, cx, cy, cov, sig, mid = f[0], f[1], f[2], f[3], f[4], f[5]
        stmts.append(
            "INSERT INTO mag_coverage (cell_x, cell_y, covered, sigma_nT, mag_map_id, geom) VALUES "
            f"({cx}, {cy}, {cov}, {sig if sig != 'NULL' else 'NULL'}, {mid}, "
            f"ST_GeomFromText('{esc(wkt)}', 4326));"
        )
        n += 1
    psql_script("\n".join(stmts))
    return n


def sync_track() -> int:
    sql = (
        "SELECT CONCAT('POINT(', gnss_lon, ' ', gnss_lat, ')'), device_id, "
        "UNIX_TIMESTAMP(ts)*1000, IFNULL(heading,0) FROM imu_gnss "
        "WHERE gnss_lat IS NOT NULL AND gnss_lon IS NOT NULL ORDER BY id"
    )
    lines = mysql_query(sql).splitlines()
    stmts = ["TRUNCATE mag_track RESTART IDENTITY;"]
    n = 0
    for ln in lines:
        if not ln.strip():
            continue
        f = ln.split("\t")
        if len(f) < 4:
            continue
        wkt, dev, ts, hdg = f[0], f[1], f[2], f[3]
        stmts.append(
            "INSERT INTO mag_track (device_id, ts, heading, geom) VALUES "
            f"('{esc(dev)}', {ts}, {hdg}, ST_GeomFromText('{esc(wkt)}', 4326));"
        )
        n += 1
    psql_script("\n".join(stmts))
    return n


def ensure_tables() -> None:
    ddl = """
CREATE EXTENSION IF NOT EXISTS postgis;
CREATE TABLE IF NOT EXISTS mag_spatial_feature (
    id BIGSERIAL PRIMARY KEY, tenant_id BIGINT DEFAULT 1, object_code VARCHAR(64) NOT NULL,
    geom GEOMETRY(Geometry, 4326), props JSONB, updated_at TIMESTAMPTZ DEFAULT NOW());
CREATE TABLE IF NOT EXISTS mag_coverage (
    id BIGSERIAL PRIMARY KEY, cell_x INT, cell_y INT, covered SMALLINT,
    sigma_nT DOUBLE PRECISION, mag_map_id BIGINT, geom GEOMETRY(Polygon, 4326));
CREATE TABLE IF NOT EXISTS mag_track (
    id BIGSERIAL PRIMARY KEY, device_id VARCHAR(64), ts BIGINT, heading DOUBLE PRECISION,
    geom GEOMETRY(Point, 4326));
"""
    psql_script(ddl)


def main() -> int:
    try:
        ensure_tables()
        s = sync_spatial()
        c = sync_coverage()
        t = sync_track()
        print(f"OK spatial={s} coverage={c} track={t}")
        return 0
    except Exception as e:
        print("ERR", e, file=sys.stderr)
        return 1


if __name__ == "__main__":
    sys.exit(main())
