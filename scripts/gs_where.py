import os, sys, re

root = sys.argv[1]
targets = [
    os.path.join(root, 'mag-v2', 'web', 'public', 'pp', 'map-ol.js'),
    os.path.join(root, 'oldstack-archive', 'plus-ui', 'public', 'pp', 'map-ol.js'),
]
# also find the prototype copy
for dp, dn, fn in os.walk(os.path.join(root, 'docs')):
    for f in fn:
        if f == 'map-ol.js':
            targets.append(os.path.join(dp, f))

pat = re.compile(r'geoserver', re.I)
urlpat = re.compile(r'https?://[^\s"\']+', re.I)

for t in targets:
    if not os.path.isfile(t):
        print('MISSING:', t)
        continue
    print('=== ' + t.replace(root, '<root>') + ' ===')
    try:
        with open(t, encoding='utf-8', errors='ignore') as fh:
            lines = fh.readlines()
    except Exception as e:
        print('  read err', e)
        continue
    shown = 0
    for i, ln in enumerate(lines):
        if pat.search(ln):
            print('  L%d: %s' % (i + 1, ln.strip()[:220]))
            shown += 1
            if shown >= 12:
                break
    if shown == 0:
        print('  (no geoserver literal)')
    # collect any wms/wmts/localhost urls in whole file
    urls = set()
    for ln in lines:
        for u in urlpat.findall(ln):
            if re.search(r'wms|wmts|wfs|8081|8080|localhost|127\.0\.0\.1', u, re.I):
                urls.add(u)
    for u in sorted(urls)[:10]:
        print('  URL: ' + u[:180])
    print('')
