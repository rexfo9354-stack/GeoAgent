/* 地磁导航平台 · OpenLayers 地图引擎（全局 ol 构建，支持 file:// 打开） */
'use strict';

const DEFAULT_CENTER = [121.47, 31.23];

const mapRegistry = {};

function ll(coords) {
  return coords.map(c => ol.proj.fromLonLat(c));
}

function alphaColor(color, factor) {
  if (factor == null || factor >= 1) return color;
  const m = String(color).match(/rgba?\(\s*([\d.]+)\s*,\s*([\d.]+)\s*,\s*([\d.]+)(?:\s*,\s*([\d.]+))?\s*\)/);
  if (!m) return color;
  const a = m[4] != null ? parseFloat(m[4]) * factor : factor;
  return 'rgba(' + m[1] + ',' + m[2] + ',' + m[3] + ',' + a + ')';
}

function polyStyle(fill, stroke, width, dash, opacity) {
  const op = opacity != null ? opacity : 1;
  return new ol.style.Style({
    fill: new ol.style.Fill({ color: alphaColor(fill, op) }),
    stroke: new ol.style.Stroke({ color: alphaColor(stroke, Math.min(1, op + 0.2)), width: width || 2, lineDash: dash || undefined }),
  });
}

function lineStyle(color, width, dash, opacity) {
  const op = opacity != null ? opacity : 1;
  return new ol.style.Style({
    stroke: new ol.style.Stroke({ color: alphaColor(color, op), width: width || 2, lineDash: dash || undefined }),
  });
}

function pointStyle(fill, radius, stroke, label) {
  return new ol.style.Style({
    image: new ol.style.Circle({
      radius: radius,
      fill: new ol.style.Fill({ color: fill }),
      stroke: stroke ? new ol.style.Stroke({ color: stroke, width: 2 }) : undefined,
    }),
    text: label ? new ol.style.Text({
      text: label,
      offsetY: -14,
      font: '10px Segoe UI, Microsoft YaHei, sans-serif',
      fill: new ol.style.Fill({ color: '#8b949e' }),
    }) : undefined,
  });
}

function getGisObjects() {
  if (typeof getVisibleMapGisObjects === 'function') {
    return getVisibleMapGisObjects();
  }
  if (typeof filterByProject === 'function' && typeof GIS_OBJECTS !== 'undefined') {
    return filterByProject(GIS_OBJECTS);
  }
  return typeof GIS_OBJECTS !== 'undefined' ? GIS_OBJECTS : [];
}

function sigmaToHeatAlpha(sigmaStr) {
  if (!sigmaStr || sigmaStr === '—') return 0.32;
  const m = String(sigmaStr).match(/([\d.]+)/);
  const v = m ? parseFloat(m[1]) : 1.2;
  return Math.max(0.18, Math.min(0.52, 0.52 - (v - 1.0) * 0.14));
}

function buildCoverageFeatures() {
  const cov = typeof getCoverageForMag === 'function' ? getCoverageForMag() : null;
  if (!cov || !cov.cells) return [];
  const heatmap = typeof state !== 'undefined' && state.coverageHeatmap !== false;
  return cov.cells.map(function(cell) {
    const f = new ol.Feature({
      geometry: new ol.geom.Polygon([ll(cell.ring)]),
      i: cell.i, j: cell.j, covered: cell.covered, sigma: cell.sigma,
      layer: 'coverage', magId: cov.productId, alt: cov.alt, res: cov.res,
    });
    if (cell.covered && heatmap) {
      const a = sigmaToHeatAlpha(cell.sigma);
      f.setStyle(polyStyle('rgba(63,185,80,' + a + ')', 'rgba(63,185,80,.75)', 1));
    } else {
      f.setStyle(polyStyle(
        cell.covered ? 'rgba(63,185,80,.28)' : 'rgba(248,81,73,.18)',
        cell.covered ? 'rgba(63,185,80,.6)' : 'rgba(248,81,73,.6)', 1
      ));
    }
    return f;
  });
}

function setupBboxLoad(entry) {
  if (entry.containerId !== 'gisMap') return;
  if (entry.bboxKey) ol.Observable.unByKey(entry.bboxKey);
  let debounceTimer = null;
  entry.bboxKey = entry.map.on('moveend', function() {
    clearTimeout(debounceTimer);
    debounceTimer = setTimeout(function() {
      const extent = entry.map.getView().calculateExtent(entry.map.getSize());
      const sw = ol.proj.toLonLat([extent[0], extent[1]]);
      const ne = ol.proj.toLonLat([extent[2], extent[3]]);
      const payload = {
        west: sw[0], south: sw[1], east: ne[0], north: ne[1],
        bbox: [sw[0], sw[1], ne[0], ne[1]],
      };
      if (typeof EventBus !== 'undefined') EventBus.emit('gis:bbox-change', payload);
      const el = document.getElementById('gisBboxStatus');
      if (el) {
        el.textContent = 'bbox ' + sw[0].toFixed(3) + '–' + ne[0].toFixed(3) + '°E · 防抖加载';
      }
    }, 350);
  });
}

function renderGisFeature(obj) {
  const g = obj.geometry;
  if (!g || !obj.checked) return [];
  const op = obj.opacity != null ? obj.opacity : 1;
  const out = [];
  if (g.kind === 'polygon') {
    const styleMap = {
      project_area: polyStyle('rgba(88,166,255,.08)', '#58a6ff', 1.5, null, op),
      flyable_zone: polyStyle('rgba(0,230,118,.08)', '#00e676', 1.5, [4, 6], op),
      restricted_zone: polyStyle('rgba(248,81,73,.2)', '#f85149', 2, [6, 4], op),
      temp_restricted_zone: polyStyle('rgba(255,82,82,.22)', '#ff5252', 2, [3, 3], op),
      geo_fence: polyStyle('rgba(255,193,7,.12)', '#ffc107', 2, [10, 5], op),
      em_sensitive_zone: polyStyle('rgba(179,136,255,.15)', '#b388ff', 2, [5, 5], op),
      altitude_limit_zone: polyStyle('rgba(139,148,158,.1)', '#8b949e', 1, [2, 2], op),
      safety_boundary: polyStyle('rgba(88,166,255,.04)', '#58a6ff', 2, [8, 4], op),
      flight_level: polyStyle('rgba(139,148,158,.12)', '#8b949e', 1, [2, 4], op),
    };
    const f = new ol.Feature({ geometry: new ol.geom.Polygon([ll(g.ring)]), gisId: obj.id, gisType: obj.objType, gisName: obj.name, layer: 'gis' });
    f.setStyle(styleMap[obj.objType] || polyStyle('rgba(88,166,255,.08)', obj.color, 1.5, null, op));
    out.push(f);
  } else if (g.kind === 'line') {
    const isRoute = obj.objType === 'operation_route' || obj.objType === 'fixed_airway';
    const f = new ol.Feature({ geometry: new ol.geom.LineString(ll(g.coords)), gisId: obj.id, gisType: obj.objType, gisName: obj.name, layer: 'gis' });
    const lineColor = obj.objType === 'fixed_airway' ? '#58a6ff' : (isRoute ? '#d29922' : '#3fb950');
    f.setStyle(lineStyle(lineColor, isRoute ? 3 : 2, isRoute ? null : null, op));
    out.push(f);
    if (isRoute) {
      g.coords.forEach(function(c, i) {
        const wf = new ol.Feature({ geometry: new ol.geom.Point(ol.proj.fromLonLat(c)), gisType: 'waypoint', wpIndex: i + 1, gisName: obj.name, layer: 'gis' });
        wf.setStyle(pointStyle('#d29922', 5, '#fff', String(i + 1)));
        out.push(wf);
      });
    }
  } else if (g.kind === 'point') {
    const f = new ol.Feature({ geometry: new ol.geom.Point(ol.proj.fromLonLat(g.coord)), gisId: obj.id, gisType: obj.objType, gisName: obj.name, heading: g.heading, bufferM: g.bufferM, layer: 'gis' });
    f.setStyle(pointStyle('#3fb950', 7, '#fff', obj.name));
    out.push(f);
    if (g.bufferM) {
      const center = ol.proj.fromLonLat(g.coord);
      const circle = new ol.geom.Circle(center, g.bufferM);
      const bf = new ol.Feature({ geometry: ol.geom.Polygon.fromCircle(circle, 32), gisId: obj.id, gisType: 'airport_buffer', gisName: obj.name, layer: 'gis' });
      bf.setStyle(polyStyle('rgba(63,185,80,.06)', '#3fb950', 1, [4, 4], op));
      out.push(bf);
    }
  }
  return out;
}

function drawTargetObject() {
  if (typeof state === 'undefined' || state.gisDrawTarget === 'new') return null;
  if (!state.selectedGisId || typeof GIS_OBJECTS === 'undefined') return null;
  return GIS_OBJECTS.find(function(o) { return o.id === state.selectedGisId; }) || null;
}

function getSelectedGisObject() {
  if (typeof filterByProject !== 'function' || typeof state === 'undefined') return null;
  const objs = filterByProject(typeof GIS_OBJECTS !== 'undefined' ? GIS_OBJECTS : []);
  return objs[state.selectedGis] || objs[0] || null;
}

function syncGeometryToObject(feature) {
  const gisId = feature.get('gisId');
  if (!gisId || typeof GIS_OBJECTS === 'undefined') return;
  const o = GIS_OBJECTS.find(function(x) { return x.id === gisId; });
  if (!o || typeof geometryFromOl !== 'function') return;
  o.geometry = geometryFromOl(feature.getGeometry(), o.geometry);
  if (typeof updateCoordsSummary === 'function') updateCoordsSummary(o);
  o.updated = new Date().toISOString().slice(0, 10);
}

function showMapPopup(entry, html, coord) {
  if (!entry.popup) {
    entry.popup = document.createElement('div');
    entry.popup.className = 'map-popup';
    entry.outer.appendChild(entry.popup);
  }
  entry.popup.innerHTML = html;
  entry.popup.style.display = 'block';
  if (coord) {
    const px = entry.map.getPixelFromCoordinate(coord);
    entry.popup.style.left = Math.min(px[0], entry.outer.clientWidth - 220) + 'px';
    entry.popup.style.top = Math.max(px[1] - 10, 8) + 'px';
  }
}

function hideMapPopup(entry) {
  if (entry.popup) entry.popup.style.display = 'none';
}

function buildDeviceFeatures() {
  const positions = (typeof state !== 'undefined' && state.devPositions) ? state.devPositions : {};
  const selected = (typeof state !== 'undefined') ? state.selectedDev : null;
  const devices = typeof DEVICES !== 'undefined' ? DEVICES : [];
  const connected = typeof isDevConnected === 'function' ? isDevConnected : function(s) { return ['ONLINE', 'BUSY', 'UPDATING', 'FAULT'].indexOf(s) >= 0; };

  const features = [];
  Object.keys(positions).forEach(function(id) {
    const pos = positions[id];
    const d = devices.find(function(x) { return x.id === id; });
    if (!d || !connected(d.smState)) return;
    const sel = id === selected;
    const f = new ol.Feature({
      geometry: new ol.geom.Point(ol.proj.fromLonLat([pos.lon, pos.lat])),
      devId: id,
      layer: 'device',
    });
    f.setStyle(pointStyle(sel ? '#58a6ff' : '#3fb950', sel ? 9 : 7, '#fff', id));
    features.push(f);
  });
  return features;
}

function ensureCoordsEl(container) {
  const id = container.id;
  let el = document.getElementById(id + '-coords');
  if (!el) {
    el = document.createElement('div');
    el.className = 'map-coords';
    el.id = id + '-coords';
    container.appendChild(el);
  }
  return el;
}

function ensureToolbar(containerId, entry, opts) {
  const container = document.getElementById(containerId);
  const parent = (container && container.closest('.map-box')) || container;
  if (!parent) return;
  let bar = parent.querySelector('.ol-map-toolbar');
  if (!bar) {
    bar = document.createElement('div');
    bar.className = 'ol-map-toolbar';
    parent.appendChild(bar);
  }
  const tools = [
    { id: 'pan', icon: '✥', title: '平移' },
    { id: 'select', icon: '✎', title: '节点编辑并入库' },
    { id: 'box', icon: '▣', title: '框选查询' },
    { id: 'point', icon: '●', title: '绘制点并入库' },
    { id: 'line', icon: '╱', title: '绘制线并入库' },
    { id: 'poly', icon: '▢', title: '绘制面并入库' },
    { id: 'note', icon: 'T', title: '标注并入库' },
  ];
  const activeTool = (typeof state !== 'undefined') ? state.gisTool : 'pan';
  bar.innerHTML = tools.map(function(t) {
    return '<button type="button" class="ol-tool-btn' + (activeTool === t.id ? ' active' : '') + '" data-tool="' + t.id + '" title="' + (t.title || t.id) + '">' + t.icon + '</button>';
  }).join('') +
    '<button type="button" class="ol-tool-btn ol-zoom-btn" data-zoom="in">+</button>' +
    '<button type="button" class="ol-tool-btn ol-zoom-btn" data-zoom="out">−</button>';

  bar.querySelectorAll('[data-tool]').forEach(function(btn) {
    btn.onclick = function(e) {
      e.stopPropagation();
      if (typeof state !== 'undefined') state.gisTool = btn.dataset.tool;
      const labels = { pan: '平移模式', select: '节点编辑', box: '框选查询', point: '绘制点', line: '绘制线', poly: '绘制面', note: '标注' };
      const labelEl = document.getElementById('gisToolLabel');
      if (labelEl) labelEl.textContent = labels[state.gisTool] || state.gisTool;
      if (typeof toast === 'function') toast('切换工具：' + (labels[state.gisTool] || state.gisTool));
      setupDrawInteraction(entry);
      setupModifyInteraction(entry);
      setupDragBoxInteraction(entry);
      ensureToolbar(containerId, entry, opts);
    };
  });
  bar.querySelectorAll('[data-zoom]').forEach(function(btn) {
    btn.onclick = function(e) {
      e.stopPropagation();
      const view = entry.map.getView();
      const z = view.getZoom();
      view.animate({ zoom: btn.dataset.zoom === 'in' ? z + 1 : z - 1, duration: 200 });
    };
  });
  bar.style.display = (opts.editable || opts.clickable) ? 'flex' : 'none';
}

function setupDrawInteraction(entry) {
  entry.map.getInteractions().getArray()
    .filter(function(i) { return i instanceof ol.interaction.Draw; })
    .forEach(function(i) { entry.map.removeInteraction(i); });

  const tool = (typeof state !== 'undefined') ? state.gisTool : 'pan';
  if (!entry.opts.editable || tool === 'pan' || tool === 'select' || tool === 'box') return;

  const typeMap = { point: 'Point', line: 'LineString', poly: 'Polygon', note: 'Point' };
  const drawType = typeMap[tool];
  if (!drawType) return;

  const draw = new ol.interaction.Draw({ source: entry.layers.gis.getSource(), type: drawType });
  draw.on('drawend', function(evt) {
    const feature = evt.feature;
    feature.set('layer', 'gis');
    const geometry = typeof geometryFromOl === 'function' ? geometryFromOl(feature.getGeometry(), {}) : null;
    const kind = tool === 'note' ? 'note' : tool === 'point' ? 'point' : tool === 'line' ? 'line' : 'poly';
    if (!window.MagApi || typeof MagApi.createSpatialFromDraw !== 'function') {
      if (typeof toast === 'function') toast('入库接口未就绪', 'warn');
      return;
    }
    MagApi.createSpatialFromDraw(kind, geometry).then(function() {
      if (typeof state !== 'undefined') state.gisDrawTarget = 'selected';
      if (typeof toast === 'function') toast('已写入数据库');
      return MagApi.loadBackendGis();
    }).then(function() {
      if (typeof drawMap === 'function') drawMap('gisMap', entry.opts || { editable: true, showConflict: true });
      if (typeof refreshCesiumScene === 'function') refreshCesiumScene('gisMap');
      if (typeof renderGisTree === 'function') renderGisTree();
    }).catch(function(e) {
      try { entry.layers.gis.getSource().removeFeature(feature); } catch (err) { /* ignore */ }
      if (e && e.code === 'cancel') {
        if (typeof toast === 'function') toast('已取消，未入库');
        return;
      }
      if (typeof toast === 'function') toast('入库失败：' + ((e && e.message) || e), 'warn');
    });
  });
  entry.map.addInteraction(draw);
  entry.drawInteraction = draw;
}

function setupModifyInteraction(entry) {
  if (entry.modifyInteraction) {
    entry.map.removeInteraction(entry.modifyInteraction);
    entry.modifyInteraction = null;
  }
  if (entry.snapInteraction) {
    entry.map.removeInteraction(entry.snapInteraction);
    entry.snapInteraction = null;
  }
  const tool = (typeof state !== 'undefined') ? state.gisTool : 'pan';
  if (!entry.opts.editable || tool !== 'select') return;

  const modify = new ol.interaction.Modify({
    source: entry.layers.gis.getSource(),
    filter: function(f) {
      if (!f.get('gisId')) return false;
      if (f.get('gisType') === 'waypoint' || f.get('gisType') === 'airport_buffer') return false;
      return true;
    },
  });
  modify.on('modifyend', function(evt) {
    const pending = [];
    evt.features.forEach(function(f) {
      syncGeometryToObject(f);
      const gisId = f.get('gisId');
      const o = (typeof GIS_OBJECTS !== 'undefined') ? GIS_OBJECTS.find(function(x) { return x.id === gisId; }) : null;
      if (o) pending.push(o);
    });
    if (typeof renderGisProps === 'function') renderGisProps();
    if (!window.MagApi || !MagApi.shouldUseBackend || !MagApi.shouldUseBackend()) {
      if (typeof toast === 'function') toast('未登录，节点未入库', 'warn');
    } else {
      Promise.all(pending.map(function(o) { return MagApi.saveSpatial(o); })).then(function() {
        if (typeof toast === 'function') toast(pending.length ? ('节点已入库：' + pending.map(function(o) { return o.name; }).join('、')) : '没有可保存的对象');
      }).catch(function(e) {
        if (typeof toast === 'function') toast('入库失败：' + ((e && e.message) || e), 'warn');
      });
    }
    updateMapLayers(entry);
  });
  entry.map.addInteraction(modify);
  entry.modifyInteraction = modify;

  const snap = new ol.interaction.Snap({ source: entry.layers.gis.getSource() });
  entry.map.addInteraction(snap);
  entry.snapInteraction = snap;
}

function setupDragBoxInteraction(entry) {
  if (entry.dragBox) {
    entry.map.removeInteraction(entry.dragBox);
    entry.dragBox = null;
  }
  if (entry.boxLayer) {
    entry.map.removeLayer(entry.boxLayer);
    entry.boxLayer = null;
  }
  const tool = (typeof state !== 'undefined') ? state.gisTool : 'pan';
  if (!entry.opts.editable || tool !== 'box') return;

  const boxSource = new ol.source.Vector();
  entry.boxLayer = new ol.layer.Vector({ source: boxSource, zIndex: 20 });
  entry.map.addLayer(entry.boxLayer);

  const dragBox = new ol.interaction.DragBox({ condition: ol.events.condition.always });
  dragBox.on('boxend', function() {
    const extent = dragBox.getGeometry().getExtent();
    boxSource.clear();
    const boxFeat = new ol.Feature({ geometry: dragBox.getGeometry().clone() });
    boxFeat.setStyle(polyStyle('rgba(88,166,255,.12)', '#58a6ff', 2, [4, 4]));
    boxSource.addFeature(boxFeat);

    const hits = [];
    entry.layers.gis.getSource().forEachFeatureIntersectingExtent(extent, function(f) {
      const id = f.get('gisId');
      if (id && f.get('gisType') !== 'waypoint' && hits.indexOf(id) < 0) hits.push(id);
    });
    const objs = typeof filterByProject === 'function' ? filterByProject(typeof GIS_OBJECTS !== 'undefined' ? GIS_OBJECTS : []) : [];
    const names = hits.map(function(id) {
      const o = objs.find(function(x) { return x.id === id; });
      return o ? o.name : id;
    });
    if (typeof state !== 'undefined') state.gisQueryHits = hits;
    if (typeof toast === 'function') {
      toast(hits.length ? '框选命中 ' + hits.length + ' 个对象：' + names.join('、') : '框选区域内无空间对象', hits.length ? 'ok' : 'warn');
    }
    if (typeof renderGisTree === 'function') renderGisTree();
  });
  entry.map.addInteraction(dragBox);
  entry.dragBox = dragBox;
}

function setupCoverageClick(entry) {
  if (entry.coverageClickKey) ol.Observable.unByKey(entry.coverageClickKey);
  entry.mapClickKey && ol.Observable.unByKey(entry.mapClickKey);

  entry.mapClickKey = entry.map.on('click', function(evt) {
    const layers = [entry.layers.coverage, entry.layers.devices, entry.layers.gis, entry.layers.conflict];
    let feature = null;
    for (let li = 0; li < layers.length && !feature; li++) {
      feature = entry.map.forEachFeatureAtPixel(evt.pixel, function(f) { return f; }, {
        layerFilter: function(l) { return l === layers[li]; },
      });
    }
    if (!feature) { hideMapPopup(entry); return; }

    const layer = feature.get('layer');
    if (layer === 'coverage') {
      const i = feature.get('i'), j = feature.get('j'), covered = feature.get('covered');
      const sigma = feature.get('sigma'), alt = feature.get('alt'), res = feature.get('res');
      const msg = covered ? '已覆盖 σ=' + sigma : '未覆盖，建议发起补测';
      if (typeof toast === 'function') toast('网格 [' + i + ',' + j + '] ' + alt + ' · ' + res + '：' + msg, covered ? 'ok' : 'warn');
      showMapPopup(entry, '<b>覆盖网格 [' + i + ',' + j + ']</b><br>高度层：' + alt + '<br>分辨率：' + res + '<br>σ：' + sigma + '<br>状态：' + (covered ? '已覆盖' : '空白区'), evt.coordinate);
    } else if (layer === 'device') {
      const id = feature.get('devId');
      const d = (typeof DEVICES !== 'undefined' ? DEVICES : []).find(function(x) { return x.id === id; });
      if (d && typeof state !== 'undefined') {
        state.selectedDev = id;
        if (typeof toast === 'function') toast('选中设备 ' + id + ' · ' + (typeof sm2Label === 'function' ? sm2Label(d.smState) : d.smState));
        if (state.view === 'devices' && typeof renderDevices === 'function') { renderDevices(); renderDevDetail(); }
        if (state.view === 'monitor' && typeof selectMonitorDev === 'function') selectMonitorDev(id);
        updateMapLayers(entry);
        showMapPopup(entry, '<b>' + id + '</b><br>SM-2：' + (typeof sm2Label === 'function' ? sm2Label(d.smState) : '') + '<br>电量：' + (d.battery != null ? d.battery + '%' : '—') + '<br>任务：' + d.task, evt.coordinate);
      }
    } else if (feature.get('gisType') === 'waypoint') {
      showMapPopup(entry, '<b>航点 #' + feature.get('wpIndex') + '</b><br>航线：' + feature.get('gisName'), evt.coordinate);
    } else if (feature.get('gisId')) {
      const o = getGisObjects().find(function(x) { return x.id === feature.get('gisId'); });
      if (o) showMapPopup(entry, '<b>' + o.type + '</b><br>' + o.name + '<br>' + o.coords + '<br>更新：' + o.updated, evt.coordinate);
    } else if (feature.get('layer') === 'conflict') {
      showMapPopup(entry, '<b style="color:var(--red)">禁飞冲突区域</b><br>航线与禁飞区交集<br>发布/分发将被阻断', evt.coordinate);
    }
  });
}

function setupDeviceClick(entry, opts) {
  /* merged into setupCoverageClick */
}

function extractPlanRouteCoords(entry) {
  const wps = [];
  entry.layers.gis.getSource().getFeatures().forEach(function(f) {
    if (f.get('layer') === 'planRoute' && f.get('gisType') === 'waypoint') {
      const c = ol.proj.toLonLat(f.getGeometry().getCoordinates());
      wps.push({ idx: f.get('wpIndex'), coord: [+c[0].toFixed(6), +c[1].toFixed(6)] });
    }
  });
  wps.sort(function(a, b) { return a.idx - b.idx; });
  return wps.map(function(w) { return w.coord; });
}

function rebuildPlanRouteLayer(entry, coords) {
  const src = entry.layers.gis.getSource();
  src.getFeatures().slice().forEach(function(f) {
    if (f.get('layer') === 'planRoute') src.removeFeature(f);
  });
  if (!coords || coords.length < 2) return;
  const routeF = new ol.Feature({ geometry: new ol.geom.LineString(ll(coords)), layer: 'planRoute' });
  routeF.setStyle(lineStyle('#d29922', 4));
  src.addFeature(routeF);
  coords.forEach(function(c, idx) {
    const wp = new ol.Feature({
      geometry: new ol.geom.Point(ol.proj.fromLonLat(c)),
      layer: 'planRoute',
      gisType: 'waypoint',
      wpIndex: idx + 1,
      gisName: '规划航线',
    });
    wp.setStyle(pointStyle('#d29922', 7, '#fff', String(idx + 1)));
    src.addFeature(wp);
  });
}

function applyPlanRouteCoords(entry, coords, silent) {
  coords = (coords || []).map(function(c) { return [Number(c[0]), Number(c[1])]; });
  window.__PLAN_ROUTE__ = coords;
  window.__PLAN_ROUTE_ACTIVE__ = true;
  if (typeof SPATIAL !== 'undefined') SPATIAL.ROUTE = coords;
  rebuildPlanRouteLayer(entry, coords);
  if (entry.opts) entry.opts.planRoute = coords;
  if (!silent && typeof window.onPlanRouteChanged === 'function') window.onPlanRouteChanged(coords);
}

function syncPlanGeometryToRegion(feature) {
  const id = feature.get('planGisId') || feature.get('gisId');
  if (!id || !window.__PLAN_GIS__) return;
  const o = window.__PLAN_GIS__.find(function(x) { return x.id === id; });
  if (!o || typeof geometryFromOl !== 'function') return;
  o.geometry = geometryFromOl(feature.getGeometry(), o.geometry);
  if (typeof updateCoordsSummary === 'function') updateCoordsSummary(o);
  o.updated = new Date().toISOString().slice(0, 10);
  if (typeof window.onPlanRegionChanged === 'function') window.onPlanRegionChanged();
}

function ensurePlanToolbar(containerId, entry, opts) {
  const container = document.getElementById(containerId);
  const parent = (container && container.closest('.map-box')) || container;
  if (!parent) return;
  let bar = parent.querySelector('.ol-map-toolbar');
  if (!bar) {
    bar = document.createElement('div');
    bar.className = 'ol-map-toolbar ol-plan-toolbar';
    parent.appendChild(bar);
  }
  window.__PLAN_TOOL__ = window.__PLAN_TOOL__ || 'pan';
  const tools = [
    { id: 'pan', icon: '✥', title: '平移' },
    { id: 'region-poly', icon: '▢', title: '绘制区域（面）' },
    { id: 'region-line', icon: '╱', title: '绘制管廊（线）' },
    { id: 'region-point', icon: '●', title: '绘制起降点' },
    { id: 'region-edit', icon: '✎', title: '编辑区域节点' },
    { id: 'region-del', icon: '⌫', title: '点击删除区域' },
    { id: 'edit', icon: '◎', title: '拖拽编辑航点' },
    { id: 'add', icon: '＋', title: '点击添加航点' },
    { id: 'del', icon: '✕', title: '点击删除航点' },
  ];
  bar.innerHTML = tools.map(function(t) {
    return '<button type="button" class="ol-tool-btn' + (window.__PLAN_TOOL__ === t.id ? ' active' : '') + '" data-plan-tool="' + t.id + '" title="' + t.title + '">' + t.icon + '</button>';
  }).join('') +
    '<button type="button" class="ol-tool-btn ol-zoom-btn" data-zoom="in">+</button>' +
    '<button type="button" class="ol-tool-btn ol-zoom-btn" data-zoom="out">−</button>';
  bar.querySelectorAll('[data-plan-tool]').forEach(function(btn) {
    btn.onclick = function(e) {
      e.stopPropagation();
      window.__PLAN_TOOL__ = btn.dataset.planTool;
      const labels = {
        pan: '平移', edit: '编辑航点', add: '添加航点', del: '删除航点',
        'region-poly': '绘制区域', 'region-line': '绘制线', 'region-point': '绘制点',
        'region-edit': '编辑区域', 'region-del': '删除区域',
      };
      if (typeof toast === 'function') toast('工具：' + (labels[window.__PLAN_TOOL__] || window.__PLAN_TOOL__));
      ensurePlanToolbar(containerId, entry, opts);
      setupPlanRouteInteractions(entry);
      setupPlanRegionInteractions(entry);
    };
  });
  bar.querySelectorAll('[data-zoom]').forEach(function(btn) {
    btn.onclick = function(e) {
      e.stopPropagation();
      const view = entry.map.getView();
      const z = view.getZoom();
      view.animate({ zoom: btn.dataset.zoom === 'in' ? z + 1 : z - 1, duration: 200 });
    };
  });
  bar.style.display = 'flex';
}

function setupPlanRegionInteractions(entry) {
  if (entry.planRegionDraw) {
    entry.map.removeInteraction(entry.planRegionDraw);
    entry.planRegionDraw = null;
  }
  if (entry.planRegionModify) {
    entry.map.removeInteraction(entry.planRegionModify);
    entry.planRegionModify = null;
  }
  if (entry.planRegionSnap) {
    entry.map.removeInteraction(entry.planRegionSnap);
    entry.planRegionSnap = null;
  }
  const tool = window.__PLAN_TOOL__ || 'pan';
  const drawMap = { 'region-poly': 'Polygon', 'region-line': 'LineString', 'region-point': 'Point' };
  if (drawMap[tool]) {
    const draw = new ol.interaction.Draw({ source: entry.layers.gis.getSource(), type: drawMap[tool] });
    draw.on('drawend', function(evt) {
      const feature = evt.feature;
      if (typeof geometryFromOl !== 'function' || typeof window.onPlanRegionAdded !== 'function') return;
      const geom = geometryFromOl(feature.getGeometry(), {});
      entry.layers.gis.getSource().removeFeature(feature);
      const sel = document.getElementById('planRegionType');
      const objType = sel ? sel.value : 'project_area';
      window.onPlanRegionAdded(geom, objType);
    });
    entry.map.addInteraction(draw);
    entry.planRegionDraw = draw;
  }
  if (tool === 'region-edit') {
    const modify = new ol.interaction.Modify({
      source: entry.layers.gis.getSource(),
      filter: function(f) { return f.get('layer') === 'planGis'; },
    });
    modify.on('modifyend', function(evt) {
      evt.features.forEach(function(f) { syncPlanGeometryToRegion(f); });
      if (typeof toast === 'function') toast('区域几何已更新');
    });
    entry.map.addInteraction(modify);
    entry.planRegionModify = modify;
    const snap = new ol.interaction.Snap({ source: entry.layers.gis.getSource() });
    entry.map.addInteraction(snap);
    entry.planRegionSnap = snap;
  }
}

function setupPlanRouteInteractions(entry) {
  if (entry.planModify) {
    entry.map.removeInteraction(entry.planModify);
    entry.planModify = null;
  }
  if (entry.planClickKey) {
    ol.Observable.unByKey(entry.planClickKey);
    entry.planClickKey = null;
  }
  const tool = window.__PLAN_TOOL__ || 'pan';
  if (tool === 'edit') {
    const modify = new ol.interaction.Modify({
      source: entry.layers.gis.getSource(),
      filter: function(f) { return f.get('layer') === 'planRoute' && f.get('gisType') === 'waypoint'; },
    });
    modify.on('modifyend', function() {
      const coords = extractPlanRouteCoords(entry);
      const src = entry.layers.gis.getSource();
      src.getFeatures().slice().forEach(function(f) {
        if (f.get('layer') === 'planRoute' && f.getGeometry().getType() === 'LineString') src.removeFeature(f);
      });
      if (coords.length > 1) {
        const routeF = new ol.Feature({ geometry: new ol.geom.LineString(ll(coords)), layer: 'planRoute' });
        routeF.setStyle(lineStyle('#d29922', 4));
        src.addFeature(routeF);
      }
      applyPlanRouteCoords(entry, coords);
    });
    entry.map.addInteraction(modify);
    entry.planModify = modify;
  }
  if (tool === 'add' || tool === 'del' || tool === 'region-del') {
    entry.planClickKey = entry.map.on('singleclick', function(evt) {
      if (window.__PLAN_TOOL__ === 'region-del') {
        const feature = entry.map.forEachFeatureAtPixel(evt.pixel, function(f) { return f; }, {
          layerFilter: function(l) { return l === entry.layers.gis; },
        });
        if (feature && feature.get('layer') === 'planGis') {
          const id = feature.get('planGisId') || feature.get('gisId');
          window.__PLAN_GIS__ = (window.__PLAN_GIS__ || []).filter(function(o) { return o.id !== id; });
          if (typeof window.onPlanRegionChanged === 'function') window.onPlanRegionChanged();
          if (typeof toast === 'function') toast('已删除区域 ' + id);
        }
        return;
      }
      if (window.__PLAN_TOOL__ === 'add') {
        const c = ol.proj.toLonLat(evt.coordinate);
        const coords = (window.__PLAN_ROUTE__ || []).slice();
        coords.push([+c[0].toFixed(6), +c[1].toFixed(6)]);
        applyPlanRouteCoords(entry, coords);
        if (typeof toast === 'function') toast('已添加航点 #' + coords.length);
      } else if (window.__PLAN_TOOL__ === 'del') {
        const feature = entry.map.forEachFeatureAtPixel(evt.pixel, function(f) { return f; }, {
          layerFilter: function(l) { return l === entry.layers.gis; },
        });
        if (feature && feature.get('layer') === 'planRoute' && feature.get('gisType') === 'waypoint') {
          const idx = feature.get('wpIndex') - 1;
          const coords = (window.__PLAN_ROUTE__ || []).slice();
          if (coords.length <= 2) {
            if (typeof toast === 'function') toast('航线至少保留 2 个航点', 'warn');
            return;
          }
          coords.splice(idx, 1);
          applyPlanRouteCoords(entry, coords);
          if (typeof toast === 'function') toast('已删除航点 #' + (idx + 1));
        }
      }
    });
  }
}

function updateMapLayers(entry) {
  const opts = entry.opts;
  const S = typeof SPATIAL !== 'undefined' ? SPATIAL : {};
  const sources = {};
  Object.keys(entry.layers).forEach(function(k) { sources[k] = entry.layers[k].getSource(); });
  Object.keys(sources).forEach(function(k) { sources[k].clear(); });

  if (opts.coverage) {
    sources.coverage.addFeatures(buildCoverageFeatures());
    if (opts.showRoutes) {
      getGisObjects().forEach(function(o) {
        if (!o.checked) return;
        if (o.objType === 'operation_route' || o.objType === 'project_area') {
          sources.gis.addFeatures(renderGisFeature(o));
        }
      });
    }
  }

  if (opts.planMode) {
    (opts.planGis || []).forEach(function(o) {
      if (o.checked === false) return;
      renderGisFeature(o).forEach(function(f) {
        f.set('layer', 'planGis');
        f.set('planGisId', o.id);
        sources.gis.addFeature(f);
      });
    });
  } else if (!opts.coverage) {
    if (opts.missionDetail && opts.detailGisMinimal) {
      if (opts.taskRegion && opts.taskRegion.length >= 3) {
        const rf = new ol.Feature({ geometry: new ol.geom.Polygon([ll(opts.taskRegion)]), layer: 'taskRegion' });
        rf.setStyle(polyStyle('rgba(88,166,255,.14)', '#58a6ff', 2));
        sources.gis.addFeature(rf);
      }
      getGisObjects().forEach(function(o) {
        if (o.objType === 'restricted_zone' || o.objType === 'airport_point') {
          sources.gis.addFeatures(renderGisFeature(o));
        }
      });
    } else {
      getGisObjects().forEach(function(o) {
        sources.gis.addFeatures(renderGisFeature(o));
      });
    }
  }

  if (opts.planRoute && opts.planRoute.length > 1) {
    const routeF = new ol.Feature({ geometry: new ol.geom.LineString(ll(opts.planRoute)), layer: 'planRoute' });
    routeF.setStyle(lineStyle('#d29922', 4));
    sources.gis.addFeature(routeF);
    opts.planRoute.forEach(function(c, idx) {
      const wp = new ol.Feature({
        geometry: new ol.geom.Point(ol.proj.fromLonLat(c)),
        layer: 'planRoute',
        gisType: 'waypoint',
        wpIndex: idx + 1,
        gisName: '规划航线',
      });
      wp.setStyle(pointStyle('#d29922', 7, '#fff'));
      sources.gis.addFeature(wp);
    });
  }

  const activeRoute = opts.planRoute && opts.planRoute.length ? opts.planRoute : null;
  const conflictCheck = opts.planMode && typeof checkRouteNfzConflict === 'function'
    ? checkRouteNfzConflict(activeRoute, null, opts.planGis || [])
    : (typeof checkRouteNfzConflict === 'function' ? checkRouteNfzConflict(activeRoute) : { hasConflict: false });
  const showConflict = opts.showConflict && conflictCheck && conflictCheck.hasConflict;
  if (showConflict && conflictCheck && conflictCheck.conflicts && conflictCheck.conflicts.length) {
    conflictCheck.conflicts.forEach(function(c) {
      const z = c.zone;
      if (z && z.geometry && z.geometry.ring) {
        const cf = new ol.Feature({ geometry: new ol.geom.Polygon([ll(z.geometry.ring)]), layer: 'conflict' });
        cf.setStyle(polyStyle('rgba(248,81,73,.35)', '#f85149', 3));
        sources.conflict.addFeature(cf);
      }
    });
  } else if (showConflict && S.CONFLICT_INTERSECT) {
    const cf = new ol.Feature({ geometry: new ol.geom.Polygon([ll(S.CONFLICT_INTERSECT)]), layer: 'conflict' });
    cf.setStyle(polyStyle('rgba(248,81,73,.35)', '#f85149', 3));
    sources.conflict.addFeature(cf);
  }

  const trajLine = (opts.taskTraj && opts.taskTraj.length > 1)
    ? opts.taskTraj
    : (opts.trajectory && S.TRAJ && (!opts.coverage || opts.showRoutes) ? S.TRAJ : null);
  if (trajLine && trajLine.length > 1) {
    const prog = opts.taskTrajProgress != null ? opts.taskTrajProgress
      : (opts.replayPos != null ? opts.replayPos : 1);
    const rp = Math.max(1, Math.floor(trajLine.length * prog));
    const done = trajLine.slice(0, rp);
    const todo = trajLine.slice(Math.max(0, rp - 1));
    if (done.length > 1) {
      const df = new ol.Feature({ geometry: new ol.geom.LineString(ll(done)) });
      df.setStyle(lineStyle('#3fb950', 3));
      sources.trajDone.addFeature(df);
    }
    if (todo.length > 1) {
      const tf = new ol.Feature({ geometry: new ol.geom.LineString(ll(todo)) });
      tf.setStyle(lineStyle('rgba(63,185,80,.35)', 2, [4, 4]));
      sources.trajTodo.addFeature(tf);
    }
    if (rp > 0) {
      const pt = trajLine[Math.min(rp - 1, trajLine.length - 1)];
      const pf = new ol.Feature({ geometry: new ol.geom.Point(ol.proj.fromLonLat(pt)) });
      pf.setStyle(pointStyle('#58a6ff', 9, '#fff'));
      sources.replay.addFeature(pf);
    }
  }

  if (opts.devices || opts.clickable) {
    sources.devices.addFeatures(buildDeviceFeatures());
  }
}

function getMapShell(containerId) {
  const outer = document.getElementById(containerId);
  if (!outer) return null;
  if (!outer.classList.contains('map-box')) outer.classList.add('map-box');
  let inner = outer.querySelector(':scope > .ol-map-inner');
  if (!inner) {
    inner = document.createElement('div');
    inner.className = 'ol-map-inner';
    outer.appendChild(inner);
  }
  return { outer: outer, target: inner };
}

function getOrCreateMap(containerId) {
  const shell = getMapShell(containerId);
  if (!shell) return null;
  const outer = shell.outer;
  const target = shell.target;

  if (mapRegistry[containerId]) {
    const entry = mapRegistry[containerId];
    if (entry.map.getTarget() !== target) {
      entry.map.dispose();
      delete mapRegistry[containerId];
    } else {
      entry.map.updateSize();
      attachMapResizeObserver(entry);
      return entry;
    }
  }

  ensureCoordsEl(outer);

  const layerNames = ['coverage', 'gis', 'conflict', 'trajDone', 'trajTodo', 'replay', 'devices'];
  const layers = {};
  const zIndex = { coverage: 1, gis: 3, conflict: 12, trajDone: 5, trajTodo: 6, replay: 8, devices: 10 };
  layerNames.forEach(function(name) {
    layers[name] = new ol.layer.Vector({
      source: new ol.source.Vector(),
      zIndex: zIndex[name] || 5,
    });
  });

  const baseLayer = new ol.layer.Tile({
    source: new ol.source.XYZ({
      url: 'https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Dark_Gray_Base/MapServer/tile/{z}/{y}/{x}',
      attributions: 'Tiles © Esri',
      maxZoom: 16,
    }),
  });

  const wmsLayer = new ol.layer.Tile({
    source: new ol.source.TileWMS({
      url: '/geoserver/wms',
      params: { LAYERS: 'mag:coverage,mag:track,mag:spatial,mag:spatial_line,mag:spatial_pt', TILED: true, FORMAT: 'image/png' },
      serverType: 'geoserver',
      crossOrigin: 'anonymous',
    }),
    opacity: 0.55,
    visible: false,
    zIndex: 0.5,
  });

  const projection = ol.proj.get('EPSG:3857');
  const projectionExtent = projection.getExtent();
  const size = ol.extent.getWidth(projectionExtent) / 256;
  const resolutions = new Array(14);
  const matrixIds = new Array(14);
  for (let z = 0; z < 14; ++z) {
    resolutions[z] = size / Math.pow(2, z);
    matrixIds[z] = 'EPSG:900913:' + z;
  }
  const wmtsLayer = new ol.layer.Tile({
    source: new ol.source.WMTS({
      url: '/geoserver/gwc/service/wmts',
      layer: 'mag:coverage',
      matrixSet: 'EPSG:900913',
      format: 'image/png',
      projection: projection,
      tileGrid: new ol.tilegrid.WMTS({
        origin: ol.extent.getTopLeft(projectionExtent),
        resolutions: resolutions,
        matrixIds: matrixIds,
      }),
      style: '',
      wrapX: true,
    }),
    opacity: 0.5,
    visible: false,
    zIndex: 0.6,
  });

  const map = new ol.Map({
    target: target,
    layers: [baseLayer, wmsLayer, wmtsLayer].concat(Object.keys(layers).map(function(k) { return layers[k]; })),
    controls: [
      new ol.control.Zoom({ className: 'ol-zoom ol-custom-zoom' }),
      new ol.control.Attribution({ collapsible: true }),
    ],
    view: new ol.View({
      center: ol.proj.fromLonLat(DEFAULT_CENTER),
      zoom: containerId === 'planMap' ? 14 : 13,
      minZoom: 10,
      maxZoom: 18,
    }),
  });

  const coordsEl = ensureCoordsEl(outer);
  map.on('pointermove', function(evt) {
    if (evt.dragging) return;
    const lonlat = ol.proj.toLonLat(evt.coordinate);
    const zoom = map.getView().getZoom().toFixed(1);
    coordsEl.textContent = lonlat[0].toFixed(4) + '°E, ' + lonlat[1].toFixed(4) + '°N · zoom ' + zoom + 'x';
  });

  const entry = { map: map, layers: layers, opts: {}, containerId: containerId, outer: outer, target: target, baseLayer: baseLayer, wmsLayer: wmsLayer, wmtsLayer: wmtsLayer };
  mapRegistry[containerId] = entry;
  window._olMaps = mapRegistry;
  attachMapResizeObserver(entry);
  return entry;
}

function captureOlViewState(containerId) {
  const entry = mapRegistry[containerId];
  if (!entry || !entry.map) return null;
  const view = entry.map.getView();
  const center = view.getCenter();
  const size = entry.map.getSize();
  if (!center || !size) return null;
  const lonLat = ol.proj.toLonLat(center);
  const extent = view.calculateExtent(size);
  const sw = ol.proj.toLonLat([extent[0], extent[1]]);
  const ne = ol.proj.toLonLat([extent[2], extent[3]]);
  return {
    center: lonLat,
    zoom: view.getZoom(),
    width: size[0],
    height: size[1],
    extentLonLat: [sw[0], sw[1], ne[0], ne[1]],
  };
}

function setMapOverlay(containerId, type, enabled) {
  const entry = mapRegistry[containerId];
  if (!entry) return;
  if (type === 'wms' && entry.wmsLayer) {
    entry.wmsLayer.setVisible(!!enabled);
    if (enabled && typeof toast === 'function') toast('WMS 已开启 (PostGIS: coverage/track/spatial)');
  }
  if (type === 'wmts' && entry.wmtsLayer) {
    entry.wmtsLayer.setVisible(!!enabled);
    if (enabled && typeof toast === 'function') toast('WMTS 图层已开启 (EPSG:900913)');
  }
  entry.map.updateSize();
}

function attachMapResizeObserver(entry) {
  if (!entry || entry._resizeObs || typeof ResizeObserver === 'undefined') return;
  entry._resizeObs = new ResizeObserver(function() {
    if (entry.map) entry.map.updateSize();
  });
  entry._resizeObs.observe(entry.outer);
}

function scheduleMapDraw(containerId, opts, attempt) {
  attempt = attempt || 0;
  const shell = getMapShell(containerId);
  if (!shell) return;
  const h = shell.outer.clientHeight || shell.outer.offsetHeight || 0;
  const w = shell.outer.clientWidth || shell.outer.offsetWidth || 0;
  if (h > 32 && w > 32) {
    drawMapImpl(containerId, opts);
    return;
  }
  if (attempt >= 40) {
    drawMapImpl(containerId, opts);
    return;
  }
  requestAnimationFrame(function() {
    scheduleMapDraw(containerId, opts, attempt + 1);
  });
}

function drawMapImpl(containerId, opts) {
  opts = opts || {};
  const entry = getOrCreateMap(containerId);
  if (!entry) return;

  entry.opts = Object.assign({}, opts);
  updateMapLayers(entry);
  setupCoverageClick(entry);
  setupModifyInteraction(entry);
  setupDragBoxInteraction(entry);
  if (containerId === 'gisMap') setupBboxLoad(entry);

  if (containerId === 'planMap') {
    ensurePlanToolbar(containerId, entry, opts);
    setupPlanRouteInteractions(entry);
    setupPlanRegionInteractions(entry);
    const container = document.getElementById(containerId);
    const parent = (container && container.closest('.map-box')) || container;
    const gisBar = parent && parent.querySelector('.ol-map-toolbar:not(.ol-plan-toolbar)');
    if (gisBar) gisBar.style.display = 'none';
  } else if (opts.editable || opts.clickable) {
    ensureToolbar(containerId, entry, opts);
    setupDrawInteraction(entry);
  } else {
    const container = document.getElementById(containerId);
    const parent = (container && container.closest('.map-box')) || container;
    const bar = parent && parent.querySelector('.ol-map-toolbar');
    if (bar) bar.style.display = 'none';
    if (entry.drawInteraction) {
      entry.map.removeInteraction(entry.drawInteraction);
      entry.drawInteraction = null;
    }
  }

  if (opts.missionDetail) {
    entry._fitOnce = false;
  }
  if (containerId === 'planMap' && opts.planBlank) {
    entry._fitOnce = true;
  } else if (entry._fitOnce !== true) {
    entry._fitOnce = true;
    let ext = entry.layers.gis.getSource().getExtent();
    if (opts.planRoute && opts.planRoute.length > 1) {
      ext = ol.extent.boundingExtent(ll(opts.planRoute));
    }
    if (ext && ext.every(Number.isFinite)) {
      entry.map.getView().fit(ext, { padding: [30, 30, 30, 30], maxZoom: 14, duration: 300 });
    }
  }

  entry.map.updateSize();
  attachMapResizeObserver(entry);

  if (typeof hookMapDualView === 'function') hookMapDualView(containerId, opts);
}

function drawMap(containerId, opts) {
  if (typeof ol === 'undefined') {
    console.error('OpenLayers 未加载，请检查网络或 ol.js 引用');
    return;
  }
  scheduleMapDraw(containerId, opts || {});
}

function destroyMap(containerId) {
  const entry = mapRegistry[containerId];
  if (!entry) return;
  if (typeof cleanupMapDualView === 'function') cleanupMapDualView(containerId);
  entry.map.dispose();
  delete mapRegistry[containerId];
}

window.drawMap = drawMap;
window.destroyMap = destroyMap;
window.setMapOverlay = setMapOverlay;
window.captureOlViewState = captureOlViewState;
window.mapRegistry = mapRegistry;
window.DEFAULT_CENTER = DEFAULT_CENTER;
