/* 通用地图 2D/3D 切换 · 为 dash/monitor/plan/coverage 及抽屉地图注入 Cesium */
'use strict';

const DUAL_VIEW_MAPS = ['dashMap', 'monitorMap', 'planMap', 'coverageMap', 'drawerMap', 'detailMap', 'conflictMap'];

const cesiumSceneBuilders = {};

function ringToFlat(ring) {
  const out = [];
  ring.forEach(function(c) { out.push(c[0], c[1]); });
  return out;
}

function trajToHeights(coords, alt) {
  const out = [];
  coords.forEach(function(c) { out.push(c[0], c[1], alt || 100); });
  return out;
}

function getMapDrawOpts(containerId) {
  const entry = typeof mapRegistry !== 'undefined' ? mapRegistry[containerId] : null;
  return entry && entry.opts ? Object.assign({}, entry.opts) : {};
}

function ensureMapViewModes() {
  if (typeof state === 'undefined') return;
  if (!state.mapViewModes) state.mapViewModes = {};
}

function getMapViewMode(containerId) {
  if (typeof state === 'undefined') return '2d';
  if (containerId === 'gisMap') return state.gisViewMode || '2d';
  if (containerId === 'replayMap') return state.replayViewMode || '2d';
  ensureMapViewModes();
  return state.mapViewModes[containerId] || '2d';
}

function setMapViewMode(containerId, mode) {
  if (typeof state === 'undefined') return;
  if (containerId === 'gisMap') { state.gisViewMode = mode; return; }
  if (containerId === 'replayMap') { state.replayViewMode = mode; return; }
  ensureMapViewModes();
  state.mapViewModes[containerId] = mode;
}

function getGisObjectsForScene() {
  if (typeof getVisibleMapGisObjects === 'function') return getVisibleMapGisObjects();
  if (typeof filterGisObjects === 'function') return filterGisObjects();
  if (typeof filterByProject === 'function' && typeof GIS_OBJECTS !== 'undefined') return filterByProject(GIS_OBJECTS);
  return typeof GIS_OBJECTS !== 'undefined' ? GIS_OBJECTS : [];
}

function appendGisEntities(viewer, objs, added) {
  if (typeof buildCesiumEntities === 'function') {
    buildCesiumEntities(viewer, objs, { clear: false }).forEach(function(e) { added.push(e); });
  }
  return added;
}

function buildCesiumCoverageEntities(viewer, cov) {
  const added = [];
  if (!cov || !cov.cells) return added;
  cov.cells.forEach(function(cell) {
    added.push(viewer.entities.add({
      name: cell.covered ? '已覆盖' : '未覆盖',
      polygon: {
        hierarchy: Cesium.Cartesian3.fromDegreesArray(ringToFlat(cell.ring)),
        height: 0,
        extrudedHeight: cell.covered ? 35 : 8,
        material: Cesium.Color.fromCssColorString(cell.covered ? '#3fb950' : '#f85149').withAlpha(cell.covered ? 0.32 : 0.18),
        outline: true,
        outlineColor: Cesium.Color.fromCssColorString(cell.covered ? '#3fb950' : '#f85149'),
      },
    }));
  });
  return added;
}

function buildCesiumDeviceEntities(viewer) {
  const added = [];
  const positions = (typeof state !== 'undefined' && state.devPositions) ? state.devPositions : {};
  const devices = typeof DEVICES !== 'undefined' ? DEVICES : [];
  const connected = typeof isDevConnected === 'function' ? isDevConnected : function(s) {
    return ['ONLINE', 'BUSY', 'UPDATING', 'FAULT'].indexOf(s) >= 0;
  };
  Object.keys(positions).forEach(function(id) {
    const pos = positions[id];
    const d = devices.find(function(x) { return x.id === id; });
    if (!d || !connected(d.smState)) return;
    added.push(viewer.entities.add({
      name: id,
      position: Cesium.Cartesian3.fromDegrees(pos.lon, pos.lat, 80),
      point: {
        pixelSize: 10,
        color: Cesium.Color.fromCssColorString('#3fb950'),
        outlineColor: Cesium.Color.WHITE,
        outlineWidth: 2,
        disableDepthTestDistance: Number.POSITIVE_INFINITY,
      },
      label: {
        text: id,
        font: '10px sans-serif',
        pixelOffset: new Cesium.Cartesian2(0, -16),
        fillColor: Cesium.Color.WHITE,
        showBackground: true,
        backgroundColor: Cesium.Color.fromCssColorString('rgba(22,27,34,.85)'),
        disableDepthTestDistance: Number.POSITIVE_INFINITY,
      },
    }));
  });
  return added;
}

function buildCesiumTrajectoryEntities(viewer, replayPos, trajOverride) {
  const added = [];
  const traj = (trajOverride && trajOverride.length > 1)
    ? trajOverride
    : (typeof SPATIAL !== 'undefined' ? SPATIAL.TRAJ : []);
  if (!traj.length) return added;
  const rp = replayPos != null ? replayPos : 1;
  const idx = Math.floor(traj.length * rp);
  const done = traj.slice(0, Math.max(1, idx));
  const todo = traj.slice(Math.max(0, idx - 1));
  const alt = typeof getPreviewAltitude === 'function' ? getPreviewAltitude() : 100;
  if (done.length > 1) {
    added.push(viewer.entities.add({
      name: '轨迹 · 已完成',
      polyline: {
        positions: Cesium.Cartesian3.fromDegreesArrayHeights(trajToHeights(done, alt)),
        width: 3,
        material: Cesium.Color.fromCssColorString('#3fb950'),
        arcType: Cesium.ArcType.NONE,
      },
    }));
  }
  if (todo.length > 1) {
    added.push(viewer.entities.add({
      name: '轨迹 · 待飞',
      polyline: {
        positions: Cesium.Cartesian3.fromDegreesArrayHeights(trajToHeights(todo, alt)),
        width: 2,
        material: new Cesium.PolylineDashMaterialProperty({
          color: Cesium.Color.fromCssColorString('#58a6ff').withAlpha(0.5),
        }),
        arcType: Cesium.ArcType.NONE,
      },
    }));
  }
  if (idx > 0) {
    const pt = traj[Math.min(idx, traj.length - 1)];
    added.push(viewer.entities.add({
      name: 'UAV',
      position: Cesium.Cartesian3.fromDegrees(pt[0], pt[1], alt),
      point: {
        pixelSize: 12,
        color: Cesium.Color.fromCssColorString('#58a6ff'),
        outlineColor: Cesium.Color.WHITE,
        outlineWidth: 2,
        disableDepthTestDistance: Number.POSITIVE_INFINITY,
      },
    }));
  }
  return added;
}

function buildCesiumPlanRouteEntities(viewer, route) {
  const added = [];
  if (!route || route.length < 2) return added;
  const alt = typeof getPreviewAltitude === 'function' ? getPreviewAltitude() : 100;
  added.push(viewer.entities.add({
    name: '规划航线',
    polyline: {
      positions: Cesium.Cartesian3.fromDegreesArrayHeights(trajToHeights(route, alt)),
      width: 4,
      material: Cesium.Color.fromCssColorString('#d29922'),
      arcType: Cesium.ArcType.NONE,
    },
  }));
  route.forEach(function(c, idx) {
    added.push(viewer.entities.add({
      name: '航点 #' + (idx + 1),
      position: Cesium.Cartesian3.fromDegrees(c[0], c[1], alt),
      point: {
        pixelSize: 9,
        color: Cesium.Color.fromCssColorString('#d29922'),
        outlineColor: Cesium.Color.WHITE,
        outlineWidth: 2,
      },
      label: {
        text: '#' + (idx + 1),
        font: '10px sans-serif',
        pixelOffset: new Cesium.Cartesian2(0, -14),
        fillColor: Cesium.Color.WHITE,
        showBackground: true,
        backgroundColor: Cesium.Color.fromCssColorString('rgba(22,27,34,.85)'),
        disableDepthTestDistance: Number.POSITIVE_INFINITY,
      },
    }));
  });
  return added;
}

function buildCesiumConflictEntities(viewer, opts) {
  const added = [];
  const S = typeof SPATIAL !== 'undefined' ? SPATIAL : {};
  let conflictCheck = null;
  if (opts.planMode && typeof checkRouteNfzConflict === 'function') {
    conflictCheck = checkRouteNfzConflict(opts.planRoute, null, opts.planGis || []);
  } else if (typeof checkRouteNfzConflict === 'function') {
    conflictCheck = checkRouteNfzConflict(opts.planRoute || S.ROUTE);
  }
  const showConflict = opts.showConflict && conflictCheck && conflictCheck.hasConflict;
  if (showConflict && conflictCheck.conflicts && conflictCheck.conflicts.length) {
    conflictCheck.conflicts.forEach(function(c) {
      const z = c.zone;
      if (z && z.geometry && z.geometry.ring) {
        added.push(viewer.entities.add({
          name: '冲突区',
          polygon: {
            hierarchy: Cesium.Cartesian3.fromDegreesArray(ringToFlat(z.geometry.ring)),
            height: 0,
            extrudedHeight: 120,
            material: Cesium.Color.fromCssColorString('#f85149').withAlpha(0.45),
            outline: true,
            outlineColor: Cesium.Color.fromCssColorString('#f85149'),
          },
        }));
      }
    });
  } else if (showConflict && S.CONFLICT_INTERSECT) {
    added.push(viewer.entities.add({
      name: '冲突区',
      polygon: {
        hierarchy: Cesium.Cartesian3.fromDegreesArray(ringToFlat(S.CONFLICT_INTERSECT)),
        height: 0,
        extrudedHeight: 120,
        material: Cesium.Color.fromCssColorString('#f85149').withAlpha(0.45),
        outline: true,
        outlineColor: Cesium.Color.fromCssColorString('#f85149'),
      },
    }));
  }
  return added;
}

function buildDashMapScene(viewer, opts) {
  viewer.entities.removeAll();
  const added = [];
  const cov = typeof getCoverageForMag === 'function' ? getCoverageForMag() : null;
  buildCesiumCoverageEntities(viewer, cov).forEach(function(e) { added.push(e); });
  if (opts.showRoutes) {
    appendGisEntities(viewer, getGisObjectsForScene().filter(function(o) {
      return o.checked && (o.objType === 'operation_route' || o.objType === 'project_area');
    }), added);
  } else {
    appendGisEntities(viewer, getGisObjectsForScene(), added);
  }
  if (opts.trajectory) buildCesiumTrajectoryEntities(viewer, 1).forEach(function(e) { added.push(e); });
  if (opts.devices || opts.clickable) buildCesiumDeviceEntities(viewer).forEach(function(e) { added.push(e); });
  buildCesiumConflictEntities(viewer, opts).forEach(function(e) { added.push(e); });
  return added;
}

function buildMonitorMapScene(viewer, opts) {
  viewer.entities.removeAll();
  const added = [];
  const rp = typeof state !== 'undefined' ? state.replayPos : 1;
  if (opts.trajectory) buildCesiumTrajectoryEntities(viewer, rp).forEach(function(e) { added.push(e); });
  if (opts.devices) buildCesiumDeviceEntities(viewer).forEach(function(e) { added.push(e); });
  appendGisEntities(viewer, getGisObjectsForScene(), added);
  return added;
}

function buildPlanMapScene(viewer, opts) {
  viewer.entities.removeAll();
  const added = [];
  appendGisEntities(viewer, (opts.planGis || []).filter(function(o) { return o.checked !== false; }), added);
  if (opts.planRoute && opts.planRoute.length > 1) {
    buildCesiumPlanRouteEntities(viewer, opts.planRoute).forEach(function(e) { added.push(e); });
  }
  buildCesiumConflictEntities(viewer, opts).forEach(function(e) { added.push(e); });
  return added;
}

function buildCoverageMapScene(viewer) {
  viewer.entities.removeAll();
  const cov = typeof getCoverageForMag === 'function' ? getCoverageForMag() : null;
  return buildCesiumCoverageEntities(viewer, cov);
}

function buildDrawerMapScene(viewer, opts) {
  viewer.entities.removeAll();
  const added = [];
  appendGisEntities(viewer, getGisObjectsForScene(), added);
  buildCesiumConflictEntities(viewer, opts).forEach(function(e) { added.push(e); });
  return added;
}

function buildDetailMapScene(viewer, opts) {
  viewer.entities.removeAll();
  const added = [];
  opts = opts || getMapDrawOpts('detailMap');
  const route = (opts.taskTraj && opts.taskTraj.length > 1) ? opts.taskTraj
    : (opts.planRoute && opts.planRoute.length > 1 ? opts.planRoute : null);
  if (opts.taskRegion && opts.taskRegion.length >= 3) {
    added.push(viewer.entities.add({
      name: '任务区域 · ' + (opts.missionId || ''),
      polygon: {
        hierarchy: Cesium.Cartesian3.fromDegreesArray(ringToFlat(opts.taskRegion)),
        height: 0,
        extrudedHeight: 40,
        material: Cesium.Color.fromCssColorString('#58a6ff').withAlpha(0.12),
        outline: true,
        outlineColor: Cesium.Color.fromCssColorString('#58a6ff'),
      },
    }));
  }
  if (opts.missionDetail && opts.detailGisMinimal) {
    getGisObjectsForScene().forEach(function(o) {
      if (o.objType === 'restricted_zone' || o.objType === 'airport_point') {
        appendGisEntities(viewer, [o], added);
      }
    });
  } else {
    appendGisEntities(viewer, getGisObjectsForScene(), added);
  }
  if (route) {
    buildCesiumPlanRouteEntities(viewer, route).forEach(function(e) { added.push(e); });
    const prog = opts.taskTrajProgress != null ? opts.taskTrajProgress : 0.55;
    buildCesiumTrajectoryEntities(viewer, prog, route).forEach(function(e) { added.push(e); });
  } else if (opts.trajectory) {
    buildCesiumTrajectoryEntities(viewer, 1).forEach(function(e) { added.push(e); });
  }
  buildCesiumConflictEntities(viewer, opts).forEach(function(e) { added.push(e); });
  if (opts.devices) buildCesiumDeviceEntities(viewer).forEach(function(e) { added.push(e); });
  return added;
}

function buildConflictMapScene(viewer, opts) {
  viewer.entities.removeAll();
  const added = [];
  appendGisEntities(viewer, getGisObjectsForScene().filter(function(o) {
    return o.checked && (o.objType === 'restricted_zone' || o.objType === 'temp_restricted_zone' || o.objType === 'operation_route');
  }), added);
  buildCesiumConflictEntities(viewer, opts).forEach(function(e) { added.push(e); });
  return added;
}

function registerDefaultSceneBuilders() {
  cesiumSceneBuilders.dashMap = buildDashMapScene;
  cesiumSceneBuilders.monitorMap = buildMonitorMapScene;
  cesiumSceneBuilders.planMap = buildPlanMapScene;
  cesiumSceneBuilders.coverageMap = function(viewer) { return buildCoverageMapScene(viewer); };
  cesiumSceneBuilders.drawerMap = buildDrawerMapScene;
  cesiumSceneBuilders.detailMap = buildDetailMapScene;
  cesiumSceneBuilders.conflictMap = buildConflictMapScene;
}

function syncMapViewSwitchUI(containerId, is3d) {
  const el2d = document.getElementById(containerId + 'View2d');
  const el3d = document.getElementById(containerId + 'View3d');
  el2d?.classList.toggle('active', !is3d);
  el3d?.classList.toggle('active', is3d);
}

function syncMapViewExtras(containerId) {
  const is3d = getMapViewMode(containerId) === '3d';
  document.querySelectorAll('#' + containerId + 'TerrainBtn, #' + containerId + 'BasemapBtn').forEach(function(btn) {
    btn.style.display = is3d ? 'inline-block' : 'none';
  });
  const terrainBtn = document.getElementById(containerId + 'TerrainBtn');
  if (terrainBtn && typeof getTerrainEnabledFor === 'function') {
    terrainBtn.classList.toggle('active', getTerrainEnabledFor(containerId) !== false);
  }
}

function bindMapViewSwitch(containerId) {
  const el2d = document.getElementById(containerId + 'View2d');
  const el3d = document.getElementById(containerId + 'View3d');
  if (!el2d || !el3d) return false;
  if (!el2d.dataset.dualViewBound) {
    el2d.dataset.dualViewBound = '1';
    el3d.dataset.dualViewBound = '1';
    el2d.addEventListener('click', function() {
      setMapViewMode(containerId, '2d');
      syncMapViewMode(containerId);
    });
    el3d.addEventListener('click', function() {
      setMapViewMode(containerId, '3d');
      syncMapViewMode(containerId);
    });
  }
  bindMapToolbarExtras(containerId);
  return true;
}

function bindMapToolbarExtras(containerId) {
  const terrainBtn = document.getElementById(containerId + 'TerrainBtn');
  if (terrainBtn && !terrainBtn.dataset.dualViewBound) {
    terrainBtn.dataset.dualViewBound = '1';
    terrainBtn.addEventListener('click', function() {
      const on = !(typeof getTerrainEnabledFor === 'function' ? getTerrainEnabledFor(containerId) : true);
      if (typeof applyCesiumTerrainFor === 'function') applyCesiumTerrainFor(containerId, on);
      syncMapViewExtras(containerId);
    });
  }
  const basemapBtn = document.getElementById(containerId + 'BasemapBtn');
  if (basemapBtn && !basemapBtn.dataset.dualViewBound) {
    basemapBtn.dataset.dualViewBound = '1';
    basemapBtn.addEventListener('click', function() {
      if (typeof cycleImageryProvider === 'function') cycleImageryProvider(containerId);
    });
  }
}

function ensureMapViewSwitch(containerId) {
  if (DUAL_VIEW_MAPS.indexOf(containerId) < 0) return;
  const outer = document.getElementById(containerId);
  if (!outer) return;
  if (bindMapViewSwitch(containerId)) {
    syncMapViewSwitchUI(containerId, getMapViewMode(containerId) === '3d');
    syncMapViewExtras(containerId);
    return;
  }
  const host = outer.classList.contains('map-box') ? outer : (outer.closest('.map-box') || outer);
  if (!host) return;
  if (!host.style.position || host.style.position === 'static') host.style.position = 'relative';

  let sw = host.querySelector(':scope > .map-view-switch');
  if (!sw) {
    sw = document.createElement('div');
    sw.className = 'map-view-switch gis-view-switch';
    sw.innerHTML = ''
      + '<button type="button" class="btn btn-sm active" id="' + containerId + 'View2d">2D</button>'
      + '<button type="button" class="btn btn-sm" id="' + containerId + 'View3d">3D</button>';
    host.appendChild(sw);
    bindMapViewSwitch(containerId);
  }
  syncMapViewSwitchUI(containerId, getMapViewMode(containerId) === '3d');
  syncMapViewExtras(containerId);
}

function syncMapViewMode(containerId) {
  if (DUAL_VIEW_MAPS.indexOf(containerId) < 0) return;
  const is3d = getMapViewMode(containerId) === '3d';
  if (typeof state !== 'undefined') {
    if (!state._mapWas3d) state._mapWas3d = {};
    if (is3d) state._mapWas3d[containerId] = true;
  }
  syncMapViewSwitchUI(containerId, is3d);
  syncMapViewExtras(containerId);
  if (is3d) {
    if (typeof configureCesium === 'function') configureCesium();
    if (typeof showCesiumMap === 'function') showCesiumMap(containerId, true);
  } else {
    if (typeof showCesiumMap === 'function') showCesiumMap(containerId, false);
    const opts = getMapDrawOpts(containerId);
    if (typeof drawMap === 'function') drawMap(containerId, opts);
  }
}

function resetMapViewModeOnFail(containerId) {
  if (containerId === 'gisMap' && typeof state !== 'undefined') {
    state.gisViewMode = '2d';
    document.getElementById('gisView2d')?.classList.add('active');
    document.getElementById('gisView3d')?.classList.remove('active');
    return;
  }
  if (containerId === 'replayMap' && typeof state !== 'undefined') {
    state.replayViewMode = '2d';
    document.getElementById('replayView2d')?.classList.add('active');
    document.getElementById('replayView3d')?.classList.remove('active');
    return;
  }
  setMapViewMode(containerId, '2d');
  syncMapViewSwitchUI(containerId, false);
}

function hookMapDualView(containerId, opts) {
  if (DUAL_VIEW_MAPS.indexOf(containerId) < 0) return;
  ensureMapViewSwitch(containerId);
  if (getMapViewMode(containerId) === '3d') {
    const reg = typeof cesiumRegistry !== 'undefined' ? cesiumRegistry : {};
    if (reg[containerId] && reg[containerId].ready && typeof refreshCesiumScene === 'function') {
      refreshCesiumScene(containerId);
    }
  }
}

function cleanupMapDualView(containerId) {
  if (typeof destroyCesiumMap === 'function') destroyCesiumMap(containerId);
  setMapViewMode(containerId, '2d');
  const outer = document.getElementById(containerId);
  const host = outer && (outer.classList.contains('map-box') ? outer : outer.closest('.map-box'));
  host?.querySelector(':scope > .map-view-switch')?.remove();
}

registerDefaultSceneBuilders();

window.cesiumSceneBuilders = cesiumSceneBuilders;
window.getMapViewMode = getMapViewMode;
window.setMapViewMode = setMapViewMode;
window.syncMapViewMode = syncMapViewMode;
window.ensureMapViewSwitch = ensureMapViewSwitch;
window.hookMapDualView = hookMapDualView;
window.cleanupMapDualView = cleanupMapDualView;
window.resetMapViewModeOnFail = resetMapViewModeOnFail;
window.resolveCesiumScene = function resolveCesiumScene(containerId, viewer) {
  try {
    const builder = cesiumSceneBuilders[containerId];
    if (builder) {
      viewer.entities.removeAll();
      return builder(viewer, getMapDrawOpts(containerId)) || [];
    }
    const objs = getGisObjectsForScene();
    if (typeof buildCesiumEntities === 'function') return buildCesiumEntities(viewer, objs);
  } catch (err) {
    console.error('[resolveCesiumScene]', containerId, err);
  }
  return [];
};
