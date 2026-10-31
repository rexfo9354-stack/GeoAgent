"""本地冒烟：python smoke_test.py  （需已 pip install -r requirements.txt 且服务在 :8095）"""
from __future__ import annotations

import json
import urllib.request

BASE = "http://127.0.0.1:8095"


def post(path: str, body: dict):
    req = urllib.request.Request(
        BASE + path,
        data=json.dumps(body).encode(),
        headers={"Content-Type": "application/json"},
        method="POST",
    )
    with urllib.request.urlopen(req, timeout=60) as resp:
        return json.loads(resp.read().decode())


def main():
    with urllib.request.urlopen(BASE + "/health", timeout=5) as resp:
        print("health", resp.read().decode())
    point = post("/v1/igrf/point", {"lon": 121.47, "lat": 31.23, "altM": 80})
    print("point ok=", point.get("ok"), "fNt=", (point.get("data") or {}).get("fNt"))
    grid = post(
        "/v1/igrf/grid",
        {
            "west": 121.4,
            "south": 31.2,
            "east": 121.5,
            "north": 31.3,
            "stepDeg": 0.05,
            "format": "geojson",
            "field": "fNt",
        },
    )
    data = grid.get("data") or {}
    print("grid ok=", grid.get("ok"), "cells=", data.get("cellCount"), "stats=", data.get("stats"))


if __name__ == "__main__":
    main()
