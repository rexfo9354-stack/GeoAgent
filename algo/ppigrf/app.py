"""
MAG IGRF 参考场算法服务（ppigrf）。
契约：marketplace/tools/ppigrf-reference/contract.md
"""
from __future__ import annotations

import math
import os
from datetime import datetime, timezone
from typing import Any, Literal, Optional

import numpy as np
import ppigrf
from fastapi import FastAPI, Header, HTTPException
from pydantic import BaseModel, Field

APP_MODEL = os.getenv("MAG_PPIGRF_MODEL", "IGRF-14")
ALGO_KEY = os.getenv("MAG_ALGO_PPIGRF_KEY", "").strip()
MAX_CELLS = int(os.getenv("MAG_PPIGRF_MAX_CELLS", "20000"))

app = FastAPI(title="mag-algo-ppigrf", version="0.1.0")


def _ok(data: dict[str, Any]) -> dict[str, Any]:
    return {"ok": True, "model": APP_MODEL, "data": data, "error": None}


def _err(code: str, message: str, http_status: int = 400) -> None:
    raise HTTPException(
        status_code=http_status,
        detail={"ok": False, "model": APP_MODEL, "data": None, "error": {"code": code, "message": message}},
    )


def _check_key(x_mag_algo_key: Optional[str]) -> None:
    if not ALGO_KEY:
        return
    if (x_mag_algo_key or "").strip() != ALGO_KEY:
        _err("UNAUTHORIZED", "invalid X-Mag-Algo-Key", 401)


def _parse_time(time: Optional[str]) -> datetime:
    """返回 naive UTC datetime（ppigrf/pandas 不接受 offset-aware）。"""
    if not time or not str(time).strip():
        return datetime.utcnow()
    raw = str(time).strip().replace("Z", "+00:00")
    try:
        dt = datetime.fromisoformat(raw)
    except ValueError:
        _err("BAD_REQUEST", f"invalid time ISO-8601: {time}")
        raise  # for type checkers
    if dt.tzinfo is not None:
        dt = dt.astimezone(timezone.utc).replace(tzinfo=None)
    return dt


def _as_float(v: Any) -> float:
    if isinstance(v, np.ndarray):
        return float(np.asarray(v).reshape(-1)[0])
    return float(v)


def _igrf_point(lon: float, lat: float, alt_m: float, dt: datetime) -> dict[str, Any]:
    if not (-180.0 <= lon <= 180.0) or not (-90.0 <= lat <= 90.0):
        _err("OUT_OF_RANGE", "lon/lat out of range")
    h_km = float(alt_m) / 1000.0
    be, bn, bu = ppigrf.igrf(lon, lat, h_km, dt)
    be_n = _as_float(be)
    bn_n = _as_float(bn)
    bu_n = _as_float(bu)
    h = math.hypot(be_n, bn_n)
    f = math.sqrt(be_n * be_n + bn_n * bn_n + bu_n * bu_n)
    decl = math.degrees(math.atan2(be_n, bn_n)) if h > 0 else 0.0
    # Bu=up → down=-Bu；倾角常用 atan2(down, H)
    incl = math.degrees(math.atan2(-bu_n, h)) if (h > 0 or abs(bu_n) > 0) else 0.0
    return {
        "lon": lon,
        "lat": lat,
        "altM": alt_m,
        "time": dt.replace(tzinfo=timezone.utc).isoformat().replace("+00:00", "Z"),
        "beNt": be_n,
        "bnNt": bn_n,
        "buNt": bu_n,
        "fNt": f,
        "declDeg": decl,
        "inclDeg": incl,
        "frame": "geodetic_enu",
    }


class PointBody(BaseModel):
    lon: float
    lat: float
    altM: float = 0.0
    time: Optional[str] = None


class GridBody(BaseModel):
    west: float
    south: float
    east: float
    north: float
    altM: float = 0.0
    time: Optional[str] = None
    stepDeg: float = Field(default=0.05, gt=0, le=1)
    format: Literal["geojson", "czml", "json"] = "geojson"
    field: Literal["fNt", "declDeg", "inclDeg", "beNt", "bnNt", "buNt"] = "fNt"


@app.get("/health")
def health() -> dict[str, Any]:
    return {"status": "UP", "model": APP_MODEL, "ppigrf": "ok"}


@app.post("/v1/igrf/point")
def igrf_point(
    body: PointBody,
    x_mag_algo_key: Optional[str] = Header(default=None, alias="X-Mag-Algo-Key"),
) -> dict[str, Any]:
    _check_key(x_mag_algo_key)
    dt = _parse_time(body.time)
    return _ok(_igrf_point(body.lon, body.lat, body.altM, dt))


@app.post("/v1/igrf/grid")
def igrf_grid(
    body: GridBody,
    x_mag_algo_key: Optional[str] = Header(default=None, alias="X-Mag-Algo-Key"),
) -> dict[str, Any]:
    _check_key(x_mag_algo_key)
    if body.west >= body.east or body.south >= body.north:
        _err("BAD_REQUEST", "bbox requires west<east and south<north")
    lons = np.arange(body.west, body.east + 1e-12, body.stepDeg)
    lats = np.arange(body.south, body.north + 1e-12, body.stepDeg)
    n = int(lons.size * lats.size)
    if n > MAX_CELLS:
        _err("OUT_OF_RANGE", f"cellCount {n} exceeds maxCells {MAX_CELLS}; enlarge stepDeg")
    if n < 1:
        _err("BAD_REQUEST", "empty grid")

    dt = _parse_time(body.time)
    values: list[float] = []
    features: list[dict[str, Any]] = []
    rows: list[dict[str, Any]] = []

    for lat in lats:
        for lon in lons:
            pt = _igrf_point(float(lon), float(lat), body.altM, dt)
            val = float(pt[body.field])
            values.append(val)
            rows.append({**pt, "value": val, "field": body.field})
            features.append(
                {
                    "type": "Feature",
                    "geometry": {"type": "Point", "coordinates": [float(lon), float(lat), body.altM]},
                    "properties": {
                        "field": body.field,
                        "value": val,
                        "fNt": pt["fNt"],
                        "declDeg": pt["declDeg"],
                        "inclDeg": pt["inclDeg"],
                        "beNt": pt["beNt"],
                        "bnNt": pt["bnNt"],
                        "buNt": pt["buNt"],
                        "time": pt["time"],
                        "model": APP_MODEL,
                    },
                }
            )

    arr = np.asarray(values, dtype=float)
    stats = {
        "min": float(arr.min()),
        "max": float(arr.max()),
        "mean": float(arr.mean()),
    }
    bbox = [body.west, body.south, body.east, body.north]
    base = {
        "format": body.format,
        "field": body.field,
        "model": APP_MODEL,
        "cellCount": n,
        "bbox": bbox,
        "stats": stats,
        "downloadHint": "可将 geojson 交给 /pp/gis-theme 覆盖层或 Cesium dataSource",
    }
    if body.format == "json":
        return _ok({**base, "points": rows})
    if body.format == "czml":
        doc: list[dict[str, Any]] = [
            {
                "id": "document",
                "name": f"IGRF {body.field}",
                "version": "1.0",
            }
        ]
        for i, f in enumerate(features):
            lon, lat, alt = f["geometry"]["coordinates"]
            v = f["properties"]["value"]
            doc.append(
                {
                    "id": f"igrf-{i}",
                    "name": f"{body.field}={v:.2f}",
                    "position": {"cartographicDegrees": [lon, lat, alt]},
                    "point": {
                        "pixelSize": 8,
                        "color": {"rgba": [0, 212, 255, 200]},
                    },
                    "properties": f["properties"],
                }
            )
        return _ok({**base, "czml": doc})
    return _ok(
        {
            **base,
            "geojson": {"type": "FeatureCollection", "features": features},
        }
    )
