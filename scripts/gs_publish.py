import base64
import json
import urllib.error
import urllib.request

BASE = 'http://127.0.0.1:8081/geoserver'
AUTH = 'Basic ' + base64.b64encode(b'admin:MagGeos@2026').decode()


def call(method, path, body=None, ctype='text/xml', expect=None):
    data = body.encode('utf-8') if isinstance(body, str) else body
    req = urllib.request.Request(BASE + path, data=data, method=method)
    req.add_header('Authorization', AUTH)
    if body is not None:
        req.add_header('Content-Type', ctype)
    try:
        with urllib.request.urlopen(req, timeout=30) as r:
            txt = r.read().decode('utf-8', 'ignore')
            print('  %-4s %-60s -> %s' % (method, path, r.status))
            if txt and len(txt) < 300:
                print('       ' + txt.replace('\n', ' ')[:280])
            return r.status, txt
    except urllib.error.HTTPError as e:
        txt = ''
        try:
            txt = e.read().decode('utf-8', 'ignore')
        except Exception:
            pass
        print('  %-4s %-60s -> HTTP %s' % (method, path, e.code))
        if txt:
            print('       ' + txt.replace('\n', ' ')[:280])
        return e.code, txt
    except Exception as e:
        print('  %-4s %-60s -> ERR %s' % (method, path, e))
        return 0, str(e)


print('=== 1) workspace ===')
call('POST', '/rest/workspaces', '<workspace><name>mag</name></workspace>')

print('=== 2) shapefile datastore ===')
ds = (
    '<dataStore><name>magshp</name><type>Shapefile</type><enabled>true</enabled>'
    '<connectionParameters><entry key="url">file:/opt/geoserver/data_dir/data/mag</entry>'
    '</connectionParameters></dataStore>'
)
call('POST', '/rest/workspaces/mag/datastores', ds)

print('=== 3) styles ===')
sld_cov = '''<?xml version="1.0" encoding="UTF-8"?>
<StyledLayerDescriptor version="1.0.0" xmlns="http://www.opengis.net/sld" xmlns:ogc="http://www.opengis.net/ogc">
 <NamedLayer><Name>mag_coverage</Name><UserStyle><Title>Magnetic coverage cells</Title>
  <FeatureTypeStyle>
   <Rule><Name>covered</Name>
    <ogc:Filter><ogc:PropertyIsEqualTo><ogc:PropertyName>covered</ogc:PropertyName><ogc:Literal>1</ogc:Literal></ogc:PropertyIsEqualTo></ogc:Filter>
    <PolygonSymbolizer><Fill><CssParameter name="fill">#2ecc71</CssParameter><CssParameter name="fill-opacity">0.55</CssParameter></Fill>
     <Stroke><CssParameter name="stroke">#27ae60</CssParameter><CssParameter name="stroke-width">0.6</CssParameter></Stroke></PolygonSymbolizer>
   </Rule>
   <Rule><Name>uncovered</Name><ElseFilter/>
    <PolygonSymbolizer><Fill><CssParameter name="fill">#e74c3c</CssParameter><CssParameter name="fill-opacity">0.30</CssParameter></Fill>
     <Stroke><CssParameter name="stroke">#c0392b</CssParameter><CssParameter name="stroke-width">0.6</CssParameter></Stroke></PolygonSymbolizer>
   </Rule>
  </FeatureTypeStyle>
 </UserStyle></NamedLayer>
</StyledLayerDescriptor>'''
call('POST', '/rest/styles?name=mag_coverage', sld_cov, 'application/vnd.ogc.sld+xml')

sld_trk = '''<?xml version="1.0" encoding="UTF-8"?>
<StyledLayerDescriptor version="1.0.0" xmlns="http://www.opengis.net/sld">
 <NamedLayer><Name>mag_track</Name><UserStyle><Title>GNSS track points</Title>
  <FeatureTypeStyle>
   <Rule><PointSymbolizer><Graphic><Mark><WellKnownName>circle</WellKnownName>
     <Fill><CssParameter name="fill">#f39c12</CssParameter></Fill>
     <Stroke><CssParameter name="stroke">#d35400</CssParameter><CssParameter name="stroke-width">0.5</CssParameter></Stroke>
    </Mark><Size>4</Size></Graphic></PointSymbolizer></Rule>
  </FeatureTypeStyle>
 </UserStyle></NamedLayer>
</StyledLayerDescriptor>'''
call('POST', '/rest/styles?name=mag_track', sld_trk, 'application/vnd.ogc.sld+xml')


def feature(name, title, srs, xmin, ymin, xmax, ymax, style):
    return (
        '<featureType><name>%s</name><nativeName>%s</nativeName><title>%s</title>'
        '<srs>%s</srs><enabled>true</enabled>'
        '<defaultStyle><name>%s</name></defaultStyle>'
        '<nativeBoundingBox><minx>%s</minx><maxx>%s</maxx><miny>%s</miny><maxy>%s</maxy><crs>%s</crs></nativeBoundingBox>'
        '<latLonBoundingBox><minx>%s</minx><maxx>%s</maxx><miny>%s</miny><maxy>%s</maxy></latLonBoundingBox>'
        '</featureType>'
    ) % (name, name, title, srs, style, xmin, xmax, ymin, ymax, srs, xmin, xmax, ymin, ymax)


print('=== 4) featuretypes ===')
call('POST', '/rest/workspaces/mag/datastores/magshp/featuretypes',
     feature('coverage', 'Magnetic coverage cells', 'EPSG:4326', 121.43, 31.169, 121.583, 31.27, 'mag_coverage'))
call('POST', '/rest/workspaces/mag/datastores/magshp/featuretypes',
     feature('track', 'GNSS track points', 'EPSG:4326', 121.46, 31.22, 121.468985, 31.227188, 'mag_track'))

print('=== 5) verify layers ===')
st, txt = call('GET', '/rest/layers.xml')
import re
print('   layers:', re.findall(r'<layer>\s*<name>([^<]+)</name>', txt))
