/* GIS 航线预览 · 沿规划航线模拟飞行（2D/3D） */
'use strict';

const PREVIEW_CONTAINER = 'gisMap';
const PREVIEW_STEPS_PER_SEG = 24;

function densifyRoute(coords, stepsPerSeg) {
  if (!coords || coords.length < 2) return coords ? coords.slice() : [];
  const out = [];
  for (let i = 0; i < coords.length - 1; i++) {
    const a = coords[i];
    const b = coords[i + 1];
    for (let s = 0; s < stepsPerSeg; s++) {
      const t = s / stepsPerSeg;
      out.push([a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t]);
    }
  }
  out.push(coords[coords.length - 1]);
  return out;
}

function getPreviewAltitude() {
  const objs = typeof filterGisObjects === 'function' ? filterGisObjects() : (typeof GIS_OBJECTS !== 'undefined' ? GIS_OBJECTS : []);
  const fl = objs.find(o => o.checked && o.objType === 'flight_level');
  if (fl && fl.geometry) {
    const g = fl.geometry;
    if (g.altMin != null && g.altMax != null) return (g.altMin + g.altMax) / 2;
    if (fl.altMin != null && fl.altMax != null) return (fl.altMin + fl.altMax) / 2;
  }
  return 100;
}

function getActivePreviewRoute() {
  const objs = typeof filterGisObjects === 'function' ? filterGisObjects() : (typeof GIS_OBJECTS !== 'undefined' ? GIS_OBJECTS : []);
  let route = null;
  if (typeof state !== 'undefined' && objs[state.selectedGis] && objs[state.selectedGis].objType === 'operation_route') {
    route = objs[state.selectedGis];
  }
  if (!route) route = objs.find(o => o.checked && o.objType === 'operation_route');
  if (!route || !route.geometry || route.geometry.kind !== 'line') {
    const coords = typeof SPATIAL !== 'undefined' ? SPATIAL.ROUTE : null;
    if (!coords) return null;
    return { id: 'default', name: '默认航线', geometry: { kind: 'line', coords: coords } };
  }
  return route;
}

function getPreviewFrame(progress) {
  const route = getActivePreviewRoute();
  if (!route) return null;
  const coords = route.geometry.coords;
  const dense = densifyRoute(coords, PREVIEW_STEPS_PER_SEG);
  const idx = Math.min(Math.floor(progress * (dense.length - 1)), dense.length - 1);
  const pos = dense[idx];
  let wpIndex = 1;
  let minDist = Infinity;
  coords.forEach(function(c, i) {
    const d = Math.hypot(c[0] - pos[0], c[1] - pos[1]);
    if (d < minDist) { minDist = d; wpIndex = i + 1; }
  });
  const rp = typeof state !== 'undefined' ? state.routePreview : null;
  const checkNfz = !rp || rp.simFence !== false;
  const inNfz = checkNfz && typeof isPointInNfz === 'function' ? isPointInNfz(pos[0], pos[1]) : false;
  const alt = getPreviewAltitude();
  return { route: route, coords: coords, dense: dense, idx: idx, pos: pos, wpIndex: wpIndex, inNfz: inNfz, alt: alt };
}

function ensurePreviewState() {
  if (typeof state === 'undefined') return null;
  if (!state.routePreview) {
    state.routePreview = { active: false, playing: false, progress: 0, speed: 1, nfzWarned: false };
  }
  return state.routePreview;
}

function updatePreviewHud(frame) {
  const hud = document.getElementById('routePreviewHud');
  const info = document.getElementById('routePreviewInfo');
  const warn = document.getElementById('routePreviewWarn');
  const playBtn = document.getElementById('routePreviewPlayBtn');
  if (!hud || !frame) return;
  hud.hidden = false;
  if (info) {
    const rp = ensurePreviewState();
    const wind = rp && rp.simWindMs != null ? ' · 风 ' + rp.simWindMs + 'm/s' : '';
    info.textContent = '3D 仿真 · ' + frame.route.name + ' · 航点 #' + frame.wpIndex + '/' + frame.coords.length + ' · ' + frame.alt + 'm' + wind;
    info.style.color = frame.inNfz ? 'var(--red)' : 'var(--text)';
  }
  if (warn) warn.hidden = !frame.inNfz;
  if (playBtn) playBtn.innerHTML = state.routePreview.playing ? '&#9646;&#9646;' : '&#9654;';
}

function ensureOlPreviewLayer() {
  const entry = typeof mapRegistry !== 'undefined' ? mapRegistry[PREVIEW_CONTAINER] : null;
  if (!entry || !entry.map) return null;
  if (!entry.flightPreviewLayer) {
    entry.flightPreviewLayer = new ol.layer.Vector({
      source: new ol.source.Vector(),
      zIndex: 20,
    });
    entry.map.addLayer(entry.flightPreviewLayer);
    entry.flightPreviewSource = entry.flightPreviewLayer.getSource();
  }
  return entry;
}

function uavOlStyle(inNfz) {
  return new ol.style.Style({
    image: new ol.style.RegularShape({
      points: 3,
      radius: 10,
      rotation: Math.PI,
      fill: new ol.style.Fill({ color: inNfz ? '#f85149' : '#58a6ff' }),
      stroke: new ol.style.Stroke({ color: '#fff', width: 2 }),
    }),
    zIndex: 30,
  });
}

function updateOlPreview(frame) {
  const entry = ensureOlPreviewLayer();
  if (!entry || !entry.flightPreviewSource) return;
  const src = entry.flightPreviewSource;
  src.clear();
  const done = frame.dense.slice(0, frame.idx + 1);
  const todo = frame.dense.slice(frame.idx);
  if (done.length > 1) {
    const df = new ol.Feature({ geometry: new ol.geom.LineString(done.map(c => ol.proj.fromLonLat(c))) });
    df.setStyle(new ol.style.Style({
      stroke: new ol.style.Stroke({ color: frame.inNfz ? '#f85149' : '#3fb950', width: 3 }),
    }));
    src.addFeature(df);
  }
  if (todo.length > 1) {
    const tf = new ol.Feature({ geometry: new ol.geom.LineString(todo.map(c => ol.proj.fromLonLat(c))) });
    tf.setStyle(new ol.style.Style({
      stroke: new ol.style.Stroke({ color: 'rgba(210,153,34,.45)', width: 2, lineDash: [6, 6] }),
    }));
    src.addFeature(tf);
  }
  const pf = new ol.Feature({ geometry: new ol.geom.Point(ol.proj.fromLonLat(frame.pos)) });
  pf.setStyle(uavOlStyle(frame.inNfz));
  src.addFeature(pf);
}

function ensureCesiumPreviewEntity() {
  const reg = typeof cesiumRegistry !== 'undefined' ? cesiumRegistry : null;
  const entry = reg ? reg[PREVIEW_CONTAINER] : null;
  if (!entry || !entry.viewer || typeof Cesium === 'undefined') return null;
  if (!entry.previewUav) {
    entry.previewUav = entry.viewer.entities.add({
      name: '航线预览 UAV',
      position: Cesium.Cartesian3.fromDegrees(121.47, 31.23, 100),
      point: {
        pixelSize: 14,
        color: Cesium.Color.fromCssColorString('#58a6ff'),
        outlineColor: Cesium.Color.WHITE,
        outlineWidth: 2,
        disableDepthTestDistance: Number.POSITIVE_INFINITY,
      },
      label: {
        text: 'UAV',
        font: '11px sans-serif',
        pixelOffset: new Cesium.Cartesian2(0, -20),
        fillColor: Cesium.Color.WHITE,
        showBackground: true,
        backgroundColor: Cesium.Color.fromCssColorString('rgba(22,27,34,.85)'),
        disableDepthTestDistance: Number.POSITIVE_INFINITY,
      },
    });
    entry.previewTrailDone = entry.viewer.entities.add({ polyline: { width: 4, clampToGround: false, arcType: Cesium.ArcType.NONE } });
    entry.previewTrailTodo = entry.viewer.entities.add({ polyline: { width: 2, clampToGround: false, arcType: Cesium.ArcType.NONE } });
    entry.viewer.trackedEntity = entry.previewUav;
  }
  return entry;
}

function lineToHeights(coords, alt) {
  const out = [];
  coords.forEach(function(c) { out.push(c[0], c[1], alt); });
  return out;
}

function updateCesiumPreview(frame) {
  const entry = ensureCesiumPreviewEntity();
  if (!entry) return;
  const color = frame.inNfz ? '#f85149' : '#58a6ff';
  entry.previewUav.position = Cesium.Cartesian3.fromDegrees(frame.pos[0], frame.pos[1], frame.alt);
  entry.previewUav.point.color = Cesium.Color.fromCssColorString(color);
  entry.previewUav.label.text = 'UAV · #' + frame.wpIndex;
  const done = frame.dense.slice(0, frame.idx + 1);
  const todo = frame.dense.slice(frame.idx);
  entry.previewTrailDone.polyline.positions = Cesium.Cartesian3.fromDegreesArrayHeights(lineToHeights(done, frame.alt));
  entry.previewTrailDone.polyline.material = Cesium.Color.fromCssColorString(frame.inNfz ? '#f85149' : '#3fb950');
  entry.previewTrailTodo.polyline.positions = Cesium.Cartesian3.fromDegreesArrayHeights(lineToHeights(todo, frame.alt));
  entry.previewTrailTodo.polyline.material = new Cesium.PolylineDashMaterialProperty({
    color: Cesium.Color.fromCssColorString('#d29922').withAlpha(0.6),
  });
  entry.viewer.scene.requestRender();
}

function clearCesiumPreview() {
  const reg = typeof cesiumRegistry !== 'undefined' ? cesiumRegistry : null;
  const entry = reg ? reg[PREVIEW_CONTAINER] : null;
  if (!entry || !entry.viewer) return;
  entry.viewer.trackedEntity = undefined;
  ['previewUav', 'previewTrailDone', 'previewTrailTodo'].forEach(function(k) {
    if (entry[k]) {
      entry.viewer.entities.remove(entry[k]);
      entry[k] = null;
    }
  });
}

function clearOlPreview() {
  const entry = typeof mapRegistry !== 'undefined' ? mapRegistry[PREVIEW_CONTAINER] : null;
  if (entry && entry.flightPreviewSource) entry.flightPreviewSource.clear();
}

function handleNfzAlert(frame, rp) {
  if (frame.inNfz && !rp.nfzWarned) {
    rp.nfzWarned = true;
    if (typeof toast === 'function') toast('预览：飞行器进入禁飞区「军事管制区」', 'warn');
  }
  if (!frame.inNfz) rp.nfzWarned = false;
}

function updateRoutePreviewFrame() {
  const rp = ensurePreviewState();
  if (!rp || !rp.active) return;
  const frame = getPreviewFrame(rp.progress);
  if (!frame) return;
  handleNfzAlert(frame, rp);
  updatePreviewHud(frame);
  if (state.gisViewMode === '3d') updateCesiumPreview(frame);
  else updateOlPreview(frame);
}

function startPreviewTimer() {
  if (typeof timers !== 'undefined' && timers.routePreview) clearInterval(timers.routePreview);
  if (typeof timers === 'undefined') return;
  timers.routePreview = setInterval(function() {
    const rp = ensurePreviewState();
    if (!rp || !rp.active || !rp.playing) return;
    rp.progress += 0.0025 * (rp.speed || 1);
    if (rp.progress >= 1) {
      rp.progress = 1;
      rp.playing = false;
      updateRoutePreviewFrame();
      if (typeof toast === 'function') toast('航线预览完成', 'ok');
      clearInterval(timers.routePreview);
      timers.routePreview = null;
      return;
    }
    updateRoutePreviewFrame();
  }, 50);
}

function stopPreviewTimer() {
  if (typeof timers !== 'undefined' && timers.routePreview) {
    clearInterval(timers.routePreview);
    timers.routePreview = null;
  }
}

function openRoutePreview() {
  const route = getActivePreviewRoute();
  if (!route) {
    if (typeof toast === 'function') toast('未找到可预览的作业航线', 'warn');
    return;
  }
  const rp = ensurePreviewState();
  rp.active = true;
  rp.playing = true;
  rp.progress = 0;
  rp.nfzWarned = false;
  document.getElementById('routePreviewHud')?.removeAttribute('hidden');
  document.getElementById('gisPreviewBtn')?.classList.add('active');
  if (typeof toast === 'function') toast('航线预览：' + route.name + '（规划预览，非真实采集数据）', 'ok');
  if (typeof addAudit === 'function' && typeof ROLES !== 'undefined') {
    addAudit('航线预览', ROLES[state.roleIdx].name, route.name);
  }
  if (state.gisViewMode === '3d' && typeof initCesiumMap === 'function') {
    initCesiumMap(PREVIEW_CONTAINER);
    setTimeout(function() { updateRoutePreviewFrame(); startPreviewTimer(); }, 450);
  } else {
    updateRoutePreviewFrame();
    startPreviewTimer();
  }
}

function stopRoutePreview(silent) {
  const rp = ensurePreviewState();
  if (!rp || !rp.active) return;
  rp.active = false;
  rp.playing = false;
  rp.progress = 0;
  rp.nfzWarned = false;
  stopPreviewTimer();
  clearOlPreview();
  clearCesiumPreview();
  const hud = document.getElementById('routePreviewHud');
  if (hud) hud.hidden = true;
  document.getElementById('gisPreviewBtn')?.classList.remove('active');
  if (!silent && typeof toast === 'function') toast('已停止航线预览');
}

function toggleRoutePreviewPlay() {
  const rp = ensurePreviewState();
  if (!rp || !rp.active) { openRoutePreview(); return; }
  if (rp.progress >= 1) rp.progress = 0;
  rp.playing = !rp.playing;
  if (rp.playing) startPreviewTimer();
  else stopPreviewTimer();
  updateRoutePreviewFrame();
}

function syncRoutePreviewView() {
  const rp = ensurePreviewState();
  if (!rp || !rp.active) return;
  if (state.gisViewMode === '3d') {
    clearOlPreview();
    if (typeof initCesiumMap === 'function') initCesiumMap(PREVIEW_CONTAINER);
    setTimeout(function() {
      updateRoutePreviewFrame();
      if (rp.playing) startPreviewTimer();
    }, 400);
  } else {
    clearCesiumPreview();
    updateRoutePreviewFrame();
    if (rp.playing) startPreviewTimer();
  }
}

function initRoutePreview() {
  document.getElementById('gisPreviewBtn')?.addEventListener('click', function() {
    const rp = ensurePreviewState();
    if (rp && rp.active) toggleRoutePreviewPlay();
    else openRoutePreview();
  });
  document.getElementById('routePreviewPlayBtn')?.addEventListener('click', toggleRoutePreviewPlay);
  document.getElementById('routePreviewStopBtn')?.addEventListener('click', function() { stopRoutePreview(false); });
  document.getElementById('routePreviewSpeed')?.addEventListener('change', function(e) {
    const rp = ensurePreviewState();
    if (rp) rp.speed = parseFloat(e.target.value) || 1;
  });
}

window.openRoutePreview = openRoutePreview;
window.stopRoutePreview = stopRoutePreview;
window.toggleRoutePreviewPlay = toggleRoutePreviewPlay;
window.syncRoutePreviewView = syncRoutePreviewView;
window.initRoutePreview = initRoutePreview;
window.updateRoutePreviewFrame = updateRoutePreviewFrame;
