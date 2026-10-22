import os, sys, zipfile

root = sys.argv[1]

print("=== 1) ruoyi-admin.jar has geoserver? ===")
jar = os.path.join(root, 'RuoYi-Vue-Plus', 'ruoyi-admin', 'target', 'ruoyi-admin.jar')
hits = []
try:
    z = zipfile.ZipFile(jar)
    for n in z.namelist():
        ln = n.lower()
        if 'geoserver' in ln or 'geowebcache' in ln:
            hits.append(n)
    z.close()
    print("  geoserver entries:", len(hits))
    for h in hits[:5]:
        print("   ", h)
except Exception as e:
    print("  ERR", e)

print()
print("=== 2) standard GeoServer install dirs ===")
cands = [
    r'C:\Program Files\GeoServer',
    r'C:\Program Files (x86)\GeoServer',
    r'D:\GeoServer',
    r'E:\GeoServer',
    r'D:\geoserver',
    r'E:\geoserver',
    r'D:\Program Files\GeoServer',
    r'E:\Program Files\GeoServer',
]
for c in cands:
    print(("  FOUND: " if os.path.isdir(c) else "  no   : ") + c)

print()
print("=== 3) search start.jar / geoserver.war / geoserver dir (depth-limited) ===")
found = []
for base in (r'E:', r'D:'):
    for dp, dn, fn in os.walk(base):
        depth = os.path.relpath(dp, base).count(os.sep)
        if depth > 3:
            dn[:] = []
            continue
        low = dp.lower()
        if any(s in low for s in ('node_modules', '.git', '$recycle', 'windows', 'appdata')):
            dn[:] = []
            continue
        for f in fn:
            fl = f.lower()
            if fl in ('start.jar', 'geoserver.war') or fl == 'geoserver.exe':
                found.append(os.path.join(dp, f))
        if len(found) > 12:
            break
    if len(found) > 12:
        break
if found:
    for f in found[:12]:
        print("  FOUND:", f)
else:
    print("  none found")
