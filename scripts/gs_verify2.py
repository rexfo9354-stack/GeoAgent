import urllib.request

BASE = 'http://127.0.0.1:8081/geoserver'


def get(url, want_bytes=False):
    req = urllib.request.Request(url)
    try:
        with urllib.request.urlopen(req, timeout=30) as r:
            raw = r.read()
            return r.status, r.headers.get('Content-Type', ''), raw
    except Exception as e:
        return 0, str(e), b''


print('=== 1) WMS GetCapabilities ===')
st, ct, raw = get(BASE + '/wms?service=WMS&version=1.3.0&request=GetCapabilities')
txt = raw.decode('utf-8', 'ignore')
print('  HTTP %s  type=%s  bytes=%d' % (st, ct, len(raw)))
import re
names = re.findall(r'<Name>(mag:[^<]+)</Name>', txt)
print('  mag layers in capabilities:', sorted(set(names)))

print('=== 2) GetMap mag:coverage EPSG:3857 ===')
st, ct, raw = get(BASE + '/wms?service=WMS&version=1.3.0&request=GetMap&layers=mag:coverage'
                  '&crs=EPSG:3857&bbox=13510000,3650000,13580000,3695000&width=512&height=256'
                  '&format=image/png&transparent=true')
print('  HTTP %s  type=%s  bytes=%d  png=%s' % (st, ct, len(raw), raw[:8] == b'\x89PNG\r\n\x1a\n'))
if raw[:5] == b'<?xml':
    print('  body:', raw.decode('utf-8', 'ignore')[:400])

print('=== 3) GetMap mag:track EPSG:3857 ===')
st, ct, raw = get(BASE + '/wms?service=WMS&version=1.3.0&request=GetMap&layers=mag:track'
                  '&crs=EPSG:3857&bbox=13515000,3660000,13520000,3664000&width=512&height=256'
                  '&format=image/png&transparent=true')
print('  HTTP %s  type=%s  bytes=%d  png=%s' % (st, ct, len(raw), raw[:8] == b'\x89PNG\r\n\x1a\n'))

print('=== 4) GetMap mag:coverage EPSG:4326 (WMS 1.1.0) ===')
st, ct, raw = get(BASE + '/wms?service=WMS&version=1.1.0&request=GetMap&layers=mag:coverage'
                  '&srs=EPSG:4326&bbox=121.4,31.1,121.6,31.35&width=512&height=256'
                  '&format=image/png&transparent=true')
print('  HTTP %s  type=%s  bytes=%d  png=%s' % (st, ct, len(raw), raw[:8] == b'\x89PNG\r\n\x1a\n'))

print('=== 5) GWC WMTS capabilities ===')
st, ct, raw = get(BASE + '/gwc/service/wmts?request=GetCapabilities')
txt = raw.decode('utf-8', 'ignore')
print('  HTTP %s  type=%s  bytes=%d' % (st, ct, len(raw)))
print('  has mag:coverage:', 'mag:coverage' in txt, ' has mag:track:', 'mag:track' in txt)
print('  has EPSG:900913:', 'EPSG:900913' in txt)
