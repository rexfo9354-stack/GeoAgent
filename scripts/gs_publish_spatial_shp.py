import base64
import re
import urllib.error
import urllib.request

BASE = "http://127.0.0.1:8081/geoserver"
AUTH = "Basic " + base64.b64encode(b"admin:MagGeos@2026").decode()


def call(method, path, body=None):
    data = body.encode("utf-8") if isinstance(body, str) else body
    req = urllib.request.Request(BASE + path, data=data, method=method)
    req.add_header("Authorization", AUTH)
    if body is not None:
        req.add_header("Content-Type", "text/xml")
    try:
        with urllib.request.urlopen(req, timeout=30) as r:
            return r.status, r.read().decode("utf-8", "ignore")
    except urllib.error.HTTPError as e:
        body = e.read().decode("utf-8", "ignore") if e.fp else ""
        if e.code >= 400 and body:
            print("       ", body[:400].replace("\n", " "))
        return e.code, body


def feature(name, native, title, style):
    return f"""<featureType><name>{name}</name><nativeName>{native}</nativeName>
<title>{title}</title><srs>EPSG:4326</srs><enabled>true</enabled>
<defaultStyle><name>{style}</name></defaultStyle>
<nativeBoundingBox><minx>121.40</minx><maxx>121.60</maxx><miny>31.15</miny><maxy>31.30</maxy><crs>EPSG:4326</crs></nativeBoundingBox>
<latLonBoundingBox><minx>121.40</minx><maxx>121.60</maxx><miny>31.15</miny><maxy>31.30</maxy><crs>EPSG:4326</crs></latLonBoundingBox>
</featureType>"""


try:
    req = urllib.request.Request(
        BASE + "/rest/workspaces/mag/datastores/maggeo?recurse=true",
        method="DELETE",
        headers={"Authorization": AUTH},
    )
    urllib.request.urlopen(req, timeout=20)
except urllib.error.HTTPError:
    pass

for name, native, title, style in (
    ("spatial", "spatial_poly", "GIS spatial polygons (MySQL)", "polygon"),
    ("spatial_line", "spatial_line", "GIS spatial lines (MySQL)", "line"),
    ("spatial_pt", "spatial_pt", "GIS spatial points (MySQL)", "point"),
):
    st, _ = call(
        "POST",
        "/rest/workspaces/mag/datastores/magshp/featuretypes",
        feature(name, native, title, style),
    )
    print(f"  featuretype mag:{name} -> {st}")

st, txt = call("GET", "/rest/layers.xml")
print("  layers:", re.findall(r"<layer>\s*<name>([^<]+)</name>", txt))
