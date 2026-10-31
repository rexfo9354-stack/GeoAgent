/**
 * gis-map 父页 postMessage → Cesium/OL 场景操控（白名单）。
 * 消息：{ source:'mag-gis-ask', type:'mag-scene-cmd', command:{ op, ... } }
 */
(function () {
  var MSG_TYPE = 'mag-scene-cmd';
  var ALLOWED = {
    flyToLonLat: 1,
    flyToBbox: 1,
    flyToDevice: 1,
    flyToSpatial: 1,
    highlightSpatial: 1,
    clearFocus: 1,
    setLayerVisible: 1,
    switchView: 1
  };

  function firstCesiumViewer() {
    var reg = window.mapRegistry || window._olMaps || {};
    var keys = Object.keys(reg);
    for (var i = 0; i < keys.length; i++) {
      var entry = reg[keys[i]];
      if (entry && entry.viewer && entry.viewer.camera) return entry.viewer;
    }
    return null;
  }

  function flyToLonLat(viewer, lon, lat, height) {
    if (!viewer || !window.Cesium) return;
    var h = height != null ? height : 800;
    viewer.camera.flyTo({
      destination: Cesium.Cartesian3.fromDegrees(Number(lon), Number(lat), Number(h)),
      orientation: {
        heading: 0,
        pitch: Cesium.Math.toRadians(-45),
        roll: 0
      },
      duration: 0.9
    });
  }

  function flyToBbox(viewer, bbox) {
    if (!viewer || !window.Cesium || !bbox || bbox.length !== 4) return;
    var rect = Cesium.Rectangle.fromDegrees(bbox[0], bbox[1], bbox[2], bbox[3]);
    viewer.camera.flyTo({ destination: rect, duration: 0.9 });
  }

  function clearFocus(viewer) {
    if (!viewer) return;
    viewer.trackedEntity = undefined;
    if (viewer.selectedEntity !== undefined) viewer.selectedEntity = undefined;
  }

  function findEntityBySn(viewer, sn) {
    if (!viewer || !viewer.entities || !sn) return null;
    var target = String(sn).toUpperCase();
    var list = viewer.entities.values || [];
    for (var i = 0; i < list.length; i++) {
      var e = list[i];
      var name = (e.name || e.id || '') + '';
      var props = e.properties;
      var snProp = props && props.sn ? String(props.sn.getValue ? props.sn.getValue() : props.sn) : '';
      if (name.toUpperCase().indexOf(target) >= 0 || snProp.toUpperCase() === target) return e;
    }
    return null;
  }

  function applyCommand(cmd) {
    if (!cmd || !cmd.op || !ALLOWED[cmd.op]) return;
    var viewer = firstCesiumViewer();
    if (!viewer && cmd.op !== 'switchView') return;

    switch (cmd.op) {
      case 'flyToLonLat':
        flyToLonLat(viewer, cmd.lon, cmd.lat, cmd.height);
        break;
      case 'flyToBbox':
        flyToBbox(viewer, cmd.bbox);
        break;
      case 'flyToDevice': {
        var ent = findEntityBySn(viewer, cmd.sn);
        if (ent) {
          viewer.trackedEntity = ent;
          viewer.flyTo(ent, { duration: 0.9 });
        } else if (cmd.lon != null && cmd.lat != null) {
          flyToLonLat(viewer, cmd.lon, cmd.lat, cmd.height);
        }
        break;
      }
      case 'flyToSpatial':
      case 'highlightSpatial':
        // 实体侧以 id/name 弱匹配；无匹配则忽略
        if (viewer && viewer.entities && cmd.id != null) {
          var idStr = String(cmd.id);
          var values = viewer.entities.values || [];
          for (var j = 0; j < values.length; j++) {
            var e2 = values[j];
            var pid = e2.properties && e2.properties.id
              ? String(e2.properties.id.getValue ? e2.properties.id.getValue() : e2.properties.id)
              : '';
            if (pid === idStr || String(e2.id) === idStr) {
              viewer.selectedEntity = e2;
              if (cmd.op === 'flyToSpatial') viewer.flyTo(e2, { duration: 0.9 });
              break;
            }
          }
        }
        break;
      case 'clearFocus':
        clearFocus(viewer);
        break;
      case 'setLayerVisible':
        // v1: no-op in iframe（图层键需与原型对齐后再接）
        break;
      default:
        break;
    }
  }

  window.addEventListener('message', function (ev) {
    try {
      if (ev.origin !== window.location.origin) return;
      var data = ev.data;
      if (!data || data.source !== 'mag-gis-ask' || data.type !== MSG_TYPE) return;
      applyCommand(data.command);
    } catch (e) {
      console.warn('[mag-scene-bridge]', e);
    }
  });

  window.MagSceneBridge = { applyCommand: applyCommand };
})();
