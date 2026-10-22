#!/usr/bin/env python3
"""GeoServer：PostGIS 数据存储 + 图层 mag:spatial / mag:coverage / mag:track"""
import base64
import re
import urllib.error
import urllib.request

BASE = "http://127.0.0.1:8081/geoserver"
AUTH = "Basic " + base64.b64encode(b"admin:MagGeos@2026").decode()
# GeoServer 容器访问宿主机 PostGIS（Docker Desktop）
PG_HOST = "host.docker.internal"
PG_PORT = "5433"
PG_DB = "mag_gis"
PG_USER = "mag"
PG_PASS = "mag123456"


def call(method, path, body=None, ctype="text/xml"):
    data = body.encode("utf-8") if isinstance(body, str) else body
    req = urllib.request.Request(BASE + path, data=data, method=method)
    req.add_header("Authorization", AUTH)
    if body is not None:
        req.add_header("Content-Type", ctype)
    try:
        with urllib.request.urlopen(req, timeout=45) as r:
            txt = r.read().decode("utf-8", "ignore")
            print(f"  {method:4} {path[:70]:70} -> {r.status}")
            return r.status, txt
    except urllib.error.HTTPError as e:
        txt = e.read().decode("utf-8", "ignore") if e.fp else ""
        print(f"  {method:4} {path[:70]:70} -> HTTP {e.code}")
        if e.code not in (201, 409, 404):
            print("       ", txt[:240].replace("\n", " "))
        return e.code, txt


def feature(name, native, title, style, bbox):
    xmin, ymin, xmax, ymax = bbox
    return (
        f"<featureType><name>{name}</name><nativeName>{native}</nativeName>"
        f"<title>{title}</title><srs>EPSG:4326</srs><enabled>true</enabled>"
        f"<defaultStyle><name>{style}</name></defaultStyle>"
        f"<latLonBoundingBox><minx>{xmin}</minx><maxx>{xmax}</maxx>"
        f"<miny>{ymin}</miny><maxy>{ymax}</maxy></latLonBoundingBox></featureType>"
    )


def main():
    print("=== workspace mag ===")
    call("POST", "/rest/workspaces", "<workspace><name>mag</name></workspace>")

    print("=== PostGIS datastore magpg ===")
    ds = f"""<dataStore>
  <name>magpg</name>
  <type>PostGIS</type>
  <enabled>true</enabled>
  <connectionParameters>
    <entry key="dbtype">postgis</entry>
    <entry key="host">{PG_HOST}</entry>
    <entry key="port">{PG_PORT}</entry>
    <entry key="database">{PG_DB}</entry>
    <entry key="schema">public</entry>
    <entry key="user">{PG_USER}</entry>
    <entry key="passwd">{PG_PASS}</entry>
    <entry key="Expose primary keys">true</entry>
    <entry key="validate connections">true</entry>
    <entry key="Connection timeout">10</entry>
    <entry key="max connections">10</entry>
    <entry key="min connections">1</entry>
  </connectionParameters>
</dataStore>"""
    call("POST", "/rest/workspaces/mag/datastores", ds)

    bbox_sh = (121.43, 31.169, 121.583, 31.27)
    bbox_tr = (121.46, 31.22, 121.469, 31.228)
    bbox_sp = (121.40, 31.15, 121.60, 31.30)

    print("=== featuretypes (PostGIS tables) ===")
    call(
        "POST",
        "/rest/workspaces/mag/datastores/magpg/featuretypes",
        feature("spatial", "mag_spatial_feature", "GIS spatial objects", "polygon", bbox_sp),
    )
    call(
        "POST",
        "/rest/workspaces/mag/datastores/magpg/featuretypes",
        feature("coverage", "mag_coverage", "Magnetic coverage cells", "mag_coverage", bbox_sh),
    )
    call(
        "POST",
        "/rest/workspaces/mag/datastores/magpg/featuretypes",
        feature("track", "mag_track", "GNSS track points", "mag_track", bbox_tr),
    )

    print("=== reload ===")
    req = urllib.request.Request(BASE + "/rest/reload", data=b"", method="POST")
    req.add_header("Authorization", AUTH)
    try:
        with urllib.request.urlopen(req, timeout=30) as r:
            print(f"  reload -> {r.status}")
    except urllib.error.HTTPError as e:
        print(f"  reload -> HTTP {e.code}")

    st, txt = call("GET", "/rest/layers.xml")
    layers = re.findall(r"<layer>\s*<name>([^<]+)</name>", txt)
    print("  layers:", layers)


if __name__ == "__main__":
    main()
