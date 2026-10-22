import urllib.request
try:
    r = urllib.request.urlopen('http://127.0.0.1:8080/geoserver/', timeout=4)
    print(r.getcode())
    data = r.read(160)
    print(data.decode('utf-8','ignore'))
except Exception as e:
    print('ERR')