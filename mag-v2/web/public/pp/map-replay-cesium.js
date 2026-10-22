/* Cesium 3D 回放工作台 · FE-V1 /data/replay/:id（原型） */
'use strict';

const REPLAY_MAP_ID = 'replayMap';
const UAV_GLB_URI = './assets/uav-drone.gltf';
const UAV_GLB_FALLBACK = 'https://cdn.jsdelivr.net/gh/KhronosGroup/glTF-Sample-Models@master/2.0/CesiumAir/glTF/CesiumAir.gltf';

function getReplayTraj() {
  return typeof SPATIAL !== 'undefined' ? SPATIAL.TRAJ : [];
}

function trajHeadingAt(traj, idx) {
  if (!traj || traj.length < 2) return 0;
  idx = Math.max(0, Math.min(traj.length - 2, idx));
  const a = traj[idx];
  const b = traj[idx + 1] || traj[idx];
  return Math.atan2(b[0] - a[0], b[1] - a[1]);
}

function trajToHeights(coords, alt) {
  const out = [];
  coords.forEach(function(c) { out.push(c[0], c[1], alt || 100); });
  return out;
}

function buildReplayCesiumScene(viewer, replayPos) {
  viewer.entities.removeAll();
  const traj = getReplayTraj();
  if (!traj.length) return [];
  const rp = Math.max(0, Math.min(1, replayPos != null ? replayPos : 0));
  const idx = Math.min(traj.length - 1, Math.floor(rp * (traj.length - 1)));
  const done = traj.slice(0, idx + 1);
  const todo = traj.slice(idx);
  const alt = typeof getPreviewAltitude === 'function' ? getPreviewAltitude() : 100;
  const added = [];

  if (done.length > 1) {
    added.push(viewer.entities.add({
      name: '已回放轨迹',
      polyline: {
        positions: Cesium.Cartesian3.fromDegreesArrayHeights(trajToHeights(done, alt)),
        width: 4,
        material: Cesium.Color.fromCssColorString('#3fb950'),
        arcType: Cesium.ArcType.NONE,
      },
    }));
  }
  if (todo.length > 1) {
    added.push(viewer.entities.add({
      name: '待回放轨迹',
      polyline: {
        positions: Cesium.Cartesian3.fromDegreesArrayHeights(trajToHeights(todo, alt)),
        width: 2,
        material: new Cesium.PolylineDashMaterialProperty({
          color: Cesium.Color.fromCssColorString('#58a6ff').withAlpha(0.55),
        }),
        arcType: Cesium.ArcType.NONE,
      },
    }));
  }

  const pt = traj[idx];
  const pl = 2 + Math.sin(rp * 10) * 1.5;
  const inAlert = pl > 3;
  const pos = Cesium.Cartesian3.fromDegrees(pt[0], pt[1], alt);
  const heading = trajHeadingAt(traj, idx);
  const orientation = Cesium.Transforms.headingPitchRollQuaternion(
    pos,
    new Cesium.HeadingPitchRoll(heading, 0, 0)
  );
  const useGltf = typeof state !== 'undefined' ? state.replayGltfModel !== false : true;
  if (useGltf) {
    added.push(viewer.entities.add({
      name: '回放 UAV · glTF',
      position: pos,
      orientation: orientation,
      model: {
        uri: UAV_GLB_URI,
        minimumPixelSize: 48,
        maximumScale: 120,
        scale: 1.8,
        silhouetteColor: Cesium.Color.fromCssColorString(inAlert ? '#f85149' : '#58a6ff'),
        silhouetteSize: inAlert ? 2.5 : 1.2,
      },
      label: {
        text: 'PL ' + pl.toFixed(1) + 'm · #' + (idx + 1) + ' · glTF',
        font: '11px sans-serif',
        pixelOffset: new Cesium.Cartesian2(0, -28),
        fillColor: Cesium.Color.WHITE,
        showBackground: true,
        backgroundColor: Cesium.Color.fromCssColorString('rgba(22,27,34,.88)'),
        disableDepthTestDistance: Number.POSITIVE_INFINITY,
      },
    }));
  } else {
    added.push(viewer.entities.add({
      name: '回放 UAV',
      position: pos,
      point: {
        pixelSize: 14,
        color: Cesium.Color.fromCssColorString(inAlert ? '#f85149' : '#58a6ff'),
        outlineColor: Cesium.Color.WHITE,
        outlineWidth: 2,
        disableDepthTestDistance: Number.POSITIVE_INFINITY,
      },
      label: {
        text: 'PL ' + pl.toFixed(1) + 'm · #' + (idx + 1),
        font: '11px sans-serif',
        pixelOffset: new Cesium.Cartesian2(0, -22),
        fillColor: Cesium.Color.WHITE,
        showBackground: true,
        backgroundColor: Cesium.Color.fromCssColorString('rgba(22,27,34,.88)'),
        disableDepthTestDistance: Number.POSITIVE_INFINITY,
      },
    }));
  }

  if (typeof state !== 'undefined' && state.showAdsBada && traj.length > 3) {
    const adsPts = [];
    for (let i = 0; i < traj.length; i += 2) {
      adsPts.push(traj[i][0] + 0.0008, traj[i][1] + 0.0005, alt + 20 + Math.sin(i) * 5);
    }
    added.push(viewer.entities.add({
      name: 'ADS-B 3D 轨迹',
      polyline: {
        positions: Cesium.Cartesian3.fromDegreesArrayHeights(adsPts),
        width: 2,
        material: Cesium.Color.fromCssColorString('#f0883e').withAlpha(0.85),
        arcType: Cesium.ArcType.NONE,
      },
    }));
  }

  if (typeof SPATIAL !== 'undefined' && SPATIAL.FLIGHT_LEVEL_RING) {
    added.push(viewer.entities.add({
      name: '100m 高度层',
      polygon: {
        hierarchy: Cesium.Cartesian3.fromDegreesArray(
          SPATIAL.FLIGHT_LEVEL_RING.reduce(function(a, c) { return a.concat(c); }, [])
        ),
        height: 95,
        extrudedHeight: 105,
        material: Cesium.Color.fromCssColorString('#8b949e').withAlpha(0.25),
        outline: true,
        outlineColor: Cesium.Color.fromCssColorString('#8b949e'),
      },
    }));
  }

  return added;
}

function initReplayCesiumMap() {
  if (location.protocol === 'file:') return null;
  if (typeof checkWebGL === 'function' && !checkWebGL()) return null;
  if (typeof initCesiumMap === 'function') return initCesiumMap(REPLAY_MAP_ID);
  return null;
}

function refreshReplayCesium(replayPos) {
  const reg = typeof cesiumRegistry !== 'undefined' ? cesiumRegistry : {};
  const entry = reg[REPLAY_MAP_ID];
  if (!entry || !entry.viewer) return;
  const entities = buildReplayCesiumScene(entry.viewer, replayPos);
  if (entities.length && entry.viewer) {
    entry.viewer.trackedEntity = entities[entities.length - 1];
    entry.viewer.scene.requestRender();
  }
  if (typeof resizeCesiumViewer === 'function') resizeCesiumViewer(REPLAY_MAP_ID);
}

function showReplayCesium(show) {
  const outer = document.getElementById(REPLAY_MAP_ID);
  if (!outer) return false;
  const olInner = outer.querySelector('.ol-map-inner');
  const cesiumInner = outer.querySelector('.cesium-map-inner');

  if (show) {
    if (typeof checkWebGL === 'function' && !checkWebGL()) {
      if (typeof toast === 'function') toast('WebGL 不可用，已回退 2D 轨迹回放', 'warn');
      if (typeof state !== 'undefined') state.replayViewMode = '2d';
      return false;
    }
    if (location.protocol === 'file:') {
      if (typeof toast === 'function') toast('3D 回放需 HTTP 启动（start.bat）', 'warn');
      if (typeof state !== 'undefined') state.replayViewMode = '2d';
      return false;
    }
    if (olInner) olInner.style.display = 'none';
    if (cesiumInner) cesiumInner.style.display = 'block';
    const entry = initReplayCesiumMap();
    if (!entry) {
      if (typeof state !== 'undefined') state.replayViewMode = '2d';
      if (olInner) olInner.style.display = 'block';
      if (cesiumInner) cesiumInner.style.display = 'none';
      return false;
    }
    setTimeout(function() {
      refreshReplayCesium(typeof state !== 'undefined' ? state.replayPos : 0);
      if (typeof resizeCesiumViewer === 'function') resizeCesiumViewer(REPLAY_MAP_ID);
    }, 400);
    return true;
  }

  if (olInner) olInner.style.display = 'block';
  if (cesiumInner) cesiumInner.style.display = 'none';
  const reg = typeof cesiumRegistry !== 'undefined' ? cesiumRegistry : {};
  const entry = reg[REPLAY_MAP_ID];
  if (entry && entry.viewer) entry.viewer.trackedEntity = undefined;
  const olEntry = typeof mapRegistry !== 'undefined' ? mapRegistry[REPLAY_MAP_ID] : null;
  if (olEntry && olEntry.map) olEntry.map.updateSize();
  return true;
}

function syncReplayViewMode() {
  if (typeof state === 'undefined') return;
  const is3d = state.replayViewMode === '3d';
  document.getElementById('replayView2d')?.classList.toggle('active', !is3d);
  document.getElementById('replayView3d')?.classList.toggle('active', is3d);
  const hint = document.getElementById('replayWebglHint');
  if (hint) {
    const ok = typeof checkWebGL === 'function' && checkWebGL();
    hint.textContent = ok ? 'WebGL ✓' : 'WebGL ✗ · 2D 降级';
    hint.style.color = ok ? 'var(--green)' : 'var(--yellow)';
  }
  if (is3d) {
    if (!showReplayCesium(true)) syncReplayViewMode();
  } else {
    showReplayCesium(false);
    if (typeof drawMap === 'function') {
      drawMap(REPLAY_MAP_ID, { trajectory: true, replayPos: state.replayPos });
    }
  }
}

function ensureReplayGltfToggle() {
  const hdr = document.querySelector('#view-replay .panel-header');
  if (!hdr || document.getElementById('replayGltfToggle')) return;
  const lbl = document.createElement('label');
  lbl.className = 'map-layer-opt';
  lbl.id = 'replayGltfToggle';
  lbl.style.cssText = 'margin-left:8px;font-size:10px';
  lbl.innerHTML = '<input type="checkbox" id="replayGltfChk" checked> glTF 姿态';
  hdr.appendChild(lbl);
  lbl.querySelector('#replayGltfChk').addEventListener('change', function(e) {
    if (typeof state !== 'undefined') state.replayGltfModel = e.target.checked;
    if (typeof refreshReplayCesium === 'function') refreshReplayCesium(typeof state !== 'undefined' ? state.replayPos : 0);
    if (typeof toast === 'function') toast(e.target.checked ? 'glTF 机体模型 ON' : 'glTF 机体模型 OFF');
  });
}

if (typeof window.cesiumSceneBuilders !== 'undefined') {
  window.cesiumSceneBuilders.replayMap = function(viewer) {
    return buildReplayCesiumScene(viewer, typeof state !== 'undefined' ? state.replayPos : 0);
  };
}

window.refreshReplayCesium = refreshReplayCesium;
window.showReplayCesium = showReplayCesium;
window.syncReplayViewMode = syncReplayViewMode;
window.ensureReplayGltfToggle = ensureReplayGltfToggle;
document.addEventListener('DOMContentLoaded', ensureReplayGltfToggle);
