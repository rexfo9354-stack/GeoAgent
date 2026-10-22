import urllib.request, base64, re, sys

BASE = 'http://127.0.0.1:8081/geoserver'
cred = base64.b64encode(b'admin:MagGeos@2026').decode()
hdr = {'Authorization': 'Basic ' + cred}


def get(url, auth=False, timeout=15):
    req = urllib.request.Request(url, headers=(hdr if auth else {}))
    return urllib.request.urlopen(req, timeout=timeout)


# 1) version
try:
    r = get(BASE + '/rest/about/version', auth=True)
    body = r.read().decode('utf-8', 'ignore')
    m = re.search(r'<version>([^<]+)</version>', body)
    print('version:', m.group(1) if m else body[:200])
except Exception as e:
    print('version ERR:', e)

# 2) layers via REST
try:
    r = get(BASE + '/rest/layers.xml', auth=True)
    body = r.read().decode('utf-8', 'ignore')
    names = re.findall(r'<layer>\s*<name>([^<]+)</name>', body)
    print('rest layers:', len(names))
    for n in names[:20]:
        print('   ', n)
except Exception as e:
    print('layers ERR:', e)

# 3) WMS capabilities: parse <Layer> blocks with <Name>
try:
    r = get(BASE + '/wms?service=WMS&version=1.3.0&request=GetCapabilities')
    body = r.read().decode('utf-8', 'ignore')
    # top-level named layers (skip the root 'WMS' capability name)
    names = re.findall(r'<Layer[^>]*>.*?<Name>([^<]+)</Name>', body, re.S)
    uniq = []
    for n in names:
        if n not in uniq:
            uniq.append(n)
    print('wms layers:', len(uniq))
    for n in uniq[:20]:
        print('   ', n)
except Exception as e:
    print('wms ERR:', e)

# 4) workspaces
try:
    r = get(BASE + '/rest/workspaces.xml', auth=True)
    body = r.read().decode('utf-8', 'ignore')
    ws = re.findall(r'<workspace>\s*<name>([^<]+)</name>', body)
    print('workspaces:', ws)
except Exception as e:
    print('workspaces ERR:', e)
