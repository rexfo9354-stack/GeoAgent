/* 链路增强 · 独立规划 / Python分片 / 审计链 / 视觉帧 / glTF 姿态 */
'use strict';

const PLAN_SCAN_PATTERNS = [
  { id: 'grid', label: '网格蛇形' },
  { id: 'bow', label: '弓形扫描' },
  { id: 'corridor', label: '沿管廊' },
  { id: 'manual', label: '手动选点' },
];

window.PY_SHARDS = window.PY_SHARDS || [
  { id: 'SH-001', job: 'JOB-101', tile: 'T-12-08', status: 'SUCCEEDED', retries: 0, rows: 1024, badRate: 0.012 },
  { id: 'SH-002', job: 'JOB-101', tile: 'T-12-09', status: 'RUNNING', retries: 0, rows: 512, badRate: null },
  { id: 'SH-003', job: 'JOB-101', tile: 'T-13-08', status: 'FAILED', retries: 2, rows: 0, badRate: null },
  { id: 'SH-004', job: 'JOB-102', tile: 'T-05-02', status: 'QUEUED', retries: 0, rows: 0, badRate: null },
  { id: 'SH-005', job: 'JOB-103', tile: 'T-01-01', status: 'PENDING', retries: 0, rows: 0, badRate: null },
];

window.PY_QUALITY_REPORTS = window.PY_QUALITY_REPORTS || {
  'JOB-101': {
    score: 92.4, badPointRate: 0.018, rmse: 1.12, maxResidual: 4.8, driftFit: 'PASS',
    gate: 'PASS', reviewer: null, metrics: { coverage: 0.873, sigmaP95: 1.35, outlierTiles: 2 },
  },
  'JOB-102': {
    score: null, badPointRate: null, rmse: null, maxResidual: null, driftFit: 'PENDING',
    gate: 'PENDING', reviewer: null, metrics: { coverage: 0.41, sigmaP95: null, outlierTiles: 0 },
  },
  'JOB-103': {
    score: 71.2, badPointRate: 0.062, rmse: 2.84, maxResidual: 9.1, driftFit: 'WARN',
    gate: 'FAIL', reviewer: 'zhaoalgo', metrics: { coverage: 0.92, sigmaP95: 2.1, outlierTiles: 14 },
  },
};

const VISION_FRAMES = Array.from({ length: 16 }, function(_, i) {
  const pos = i / 15;
  return {
    id: 'VF-' + String(i + 1).padStart(3, '0'),
    pos: pos,
    time: '08:' + String(15 + Math.floor(pos * 45)).padStart(2, '0') + ':' + String(Math.floor((pos * 45 % 1) * 60)).padStart(2, '0'),
    label: ['起飞', '爬升', '航点#3', '管廊入口', '禁飞边缘', '弱网', '续传', 'PL告警', '转弯', '补测', '降落准备', '着陆', '—', '—', '—', '结束'][i] || '帧',
    hue: 200 + Math.floor(Math.sin(i * 0.7) * 40),
  };
});

let planDraft = null;
let planBackendLoaded = false;
window.PLAN_LIST = window.PLAN_LIST || [];
window.__PLAN_GIS__ = window.__PLAN_GIS__ || [];

const PLAN_REGION_TYPES = [
  { id: 'project_area', label: '项目区域', color: '#58a6ff' },
  { id: 'flyable_zone', label: '适飞空域', color: '#00e676' },
  { id: 'restricted_zone', label: '禁飞区', color: '#f85149' },
  { id: 'temp_restricted_zone', label: '临时禁飞', color: '#ff5252' },
  { id: 'geo_fence', label: '电子围栏', color: '#ffc107' },
  { id: 'airport_point', label: '起降点', color: '#3fb950' },
  { id: 'airway_corridor', label: '空中管廊', color: '#3fb950' },
  { id: 'safety_boundary', label: '安全边界', color: '#58a6ff' },
];

function backendPlanActive() {
  return typeof MagApi !== 'undefined' && MagApi.shouldUseBackend && MagApi.shouldUseBackend();
}

function getPlanGisObjects() {
  return window.__PLAN_GIS__ || [];
}

function getPlanRouteForMap() {
  if (window.__PLAN_ROUTE__ && window.__PLAN_ROUTE__.length) return window.__PLAN_ROUTE__;
  return null;
}

function clearPlanCanvas() {
  window.__PLAN_ROUTE__ = null;
  window.__PLAN_ROUTE_ACTIVE__ = false;
  window.__PLAN_GIS__ = [];
  window.__PLAN_TOOL__ = 'pan';
  if (typeof mapRegistry !== 'undefined' && mapRegistry.planMap) {
    mapRegistry.planMap._fitOnce = false;
  }
}

function nextPlanRegionId() {
  const nums = getPlanGisObjects().map(function(o) {
    return parseInt(String(o.id).replace(/\D/g, ''), 10);
  }).filter(function(n) { return !isNaN(n); });
  const n = nums.length ? Math.max.apply(null, nums) + 1 : 1;
  return 'PR-' + String(n).padStart(3, '0');
}

function createPlanRegion(objType, geometry, name) {
  const meta = PLAN_REGION_TYPES.find(function(t) { return t.id === objType; }) || PLAN_REGION_TYPES[0];
  const projId = typeof state !== 'undefined' ? state.projectId : 'proj-east';
  const rid = nextPlanRegionId();
  const o = {
    id: rid,
    type: meta.label,
    objType: objType,
    name: name || meta.label + ' ' + rid,
    color: meta.color,
    checked: true,
    geometry: geometry,
    creator: (typeof ROLES !== 'undefined' && typeof state !== 'undefined') ? ROLES[state.roleIdx].name : '规划员',
    updated: new Date().toISOString().slice(0, 10),
    projectId: projId,
  };
  if (typeof updateCoordsSummary === 'function') updateCoordsSummary(o);
  return o;
}

function syncPlanRegionsToDraft() {
  const d = planDraft;
  if (!d) return;
  d.regions = getPlanGisObjects().slice();
  d.regionsJson = JSON.stringify(d.regions);
}

window.onPlanRegionChanged = function() {
  syncPlanRegionsToDraft();
  renderPlanRegionList();
  drawPlanMap();
};

window.onPlanRegionAdded = function(geometry, objType) {
  const sel = document.getElementById('planRegionType');
  const type = objType || (sel ? sel.value : 'project_area');
  const o = createPlanRegion(type, geometry);
  window.__PLAN_GIS__.push(o);
  syncPlanRegionsToDraft();
  renderPlanRegionList();
  drawPlanMap();
  toast('已添加' + o.type + '：' + o.name);
};

function deletePlanRegion(id) {
  window.__PLAN_GIS__ = getPlanGisObjects().filter(function(o) { return o.id !== id; });
  syncPlanRegionsToDraft();
  renderPlanRegionList();
  drawPlanMap();
}

function resetPlanMapView() {
  if (typeof mapRegistry === 'undefined' || !mapRegistry.planMap) return;
  const entry = mapRegistry.planMap;
  entry._fitOnce = false;
  const center = typeof DEFAULT_CENTER !== 'undefined' ? DEFAULT_CENTER : [121.47, 31.23];
  entry.map.getView().setCenter(ol.proj.fromLonLat(center));
  entry.map.getView().setZoom(14);
  entry._fitOnce = true;
}

function drawPlanMap(opts) {
  if (typeof drawMap !== 'function') return;
  opts = opts || {};
  const route = getPlanRouteForMap();
  const blank = !!opts.planBlank || (!route && !getPlanGisObjects().length);
  drawMap('planMap', {
    editable: true,
    planMode: true,
    planGis: getPlanGisObjects(),
    planRoute: route,
    showConflict: true,
    planBlank: blank,
  });
  if (blank) resetPlanMapView();
}

function checkPlanRouteConflict(route) {
  route = route || getPlanRouteForMap() || [];
  if (typeof checkRouteNfzConflict === 'function') {
    return checkRouteNfzConflict(route, null, getPlanGisObjects());
  }
  return { hasConflict: false };
}

function syncPlanDraftFromForm() {
  const d = ensurePlanDraft();
  const nameEl = document.getElementById('planTaskName');
  const typeEl = document.getElementById('planTaskType');
  const patternEl = document.getElementById('planPattern');
  const altEl = document.getElementById('planAlt');
  const overlapEl = document.getElementById('planOverlap');
  const sampleEl = document.getElementById('planSample');
  const speedEl = document.getElementById('planSpeed');
  if (nameEl) d.name = nameEl.value.trim() || d.name;
  if (typeEl) d.type = typeEl.value;
  if (patternEl) d.pattern = patternEl.value;
  if (altEl) d.altitude = altEl.value;
  if (overlapEl) d.overlap = Math.max(0, Number(overlapEl.value) || 0);
  if (sampleEl) d.sampleRate = Math.max(0, Number(sampleEl.value) || 0);
  if (speedEl) d.speed = Math.max(0, Number(speedEl.value) || 0);
  d.sensors = {
    mag: !!document.getElementById('planMag')?.checked,
    imu: !!document.getElementById('planImu')?.checked,
    gnss: !!document.getElementById('planGnss')?.checked,
    camera: !!document.getElementById('planCam')?.checked,
  };
  const coords = getPlanRouteForMap();
  if (coords && coords.length >= 2) {
    d.routeJson = JSON.stringify({ type: 'LineString', coordinates: coords });
    d.waypoints = coords.length;
  }
  if (typeof state !== 'undefined') d.projectId = state.projectId || d.projectId || 1;
  syncPlanRegionsToDraft();
  return d;
}

function updatePlanRouteStatsUI(coords) {
  coords = coords || getPlanRouteForMap() || [];
  const d = ensurePlanDraft();
  const stats = (typeof MagApi !== 'undefined' && MagApi.computeRouteStats)
    ? MagApi.computeRouteStats(coords, d.speed)
    : { waypoints: coords.length, lengthKm: coords.length * 0.42, durationMin: Math.ceil(coords.length * 2.5) };
  const wpEl = document.getElementById('planWpCount');
  const lenEl = document.getElementById('planRouteLen');
  const durEl = document.getElementById('planDuration');
  if (wpEl) wpEl.textContent = stats.waypoints;
  if (lenEl) lenEl.textContent = stats.lengthKm > 0 ? stats.lengthKm.toFixed(2) + ' km' : '—';
  if (durEl) durEl.textContent = stats.durationMin > 0 ? stats.durationMin + ' min' : '—';
  d.waypoints = stats.waypoints;
}

window.onPlanRouteChanged = function(coords) {
  const d = ensurePlanDraft();
  d.routeJson = JSON.stringify({ type: 'LineString', coordinates: coords });
  d.waypoints = coords.length;
  updatePlanRouteStatsUI(coords);
  renderWaypointTable();
  if (typeof checkRouteNfzConflict === 'function') {
    const nfz = checkPlanRouteConflict(coords);
    d.conflict = nfz.hasConflict;
    updatePlanValidation({
      coord: coords.length >= 2,
      nfz: !nfz.hasConflict,
      clearance: (d.altitude === '100m' || String(d.altitude).indexOf('80') >= 0) && d.overlap >= 20,
    });
  }
};

function renderWaypointTable() {
  const body = document.getElementById('planWpTableBody');
  if (!body) return;
  const coords = getPlanRouteForMap() || [];
  if (!coords.length) {
    body.innerHTML = '<tr><td colspan="4" style="padding:8px;color:var(--muted)">暂无航点 · 生成航线或在地图添加</td></tr>';
    return;
  }
  body.innerHTML = coords.map(function(c, i) {
    return '<tr data-wp-idx="' + i + '"><td>' + (i + 1) + '</td>'
      + '<td><input type="number" step="0.000001" class="plan-wp-lon" data-idx="' + i + '" value="' + c[0].toFixed(6) + '"></td>'
      + '<td><input type="number" step="0.000001" class="plan-wp-lat" data-idx="' + i + '" value="' + c[1].toFixed(6) + '"></td>'
      + '<td><button type="button" class="btn btn-sm plan-wp-del" data-idx="' + i + '">删</button></td></tr>';
  }).join('');
  body.querySelectorAll('.plan-wp-lon, .plan-wp-lat').forEach(function(inp) {
    inp.addEventListener('change', function() {
      const idx = Number(inp.dataset.idx);
      const row = inp.closest('tr');
      const lon = Number(row.querySelector('.plan-wp-lon').value);
      const lat = Number(row.querySelector('.plan-wp-lat').value);
      if (!Number.isFinite(lon) || !Number.isFinite(lat)) return;
      const next = (getPlanRouteForMap() || []).slice();
      next[idx] = [lon, lat];
      window.__PLAN_ROUTE__ = next;
      if (typeof MagApi !== 'undefined' && MagApi.applyPlanRouteToSpatial) {
        MagApi.applyPlanRouteToSpatial(JSON.stringify({ type: 'LineString', coordinates: next }));
      }
      drawPlanMap();
      window.onPlanRouteChanged(next);
    });
  });
  body.querySelectorAll('.plan-wp-del').forEach(function(btn) {
    btn.addEventListener('click', function(e) {
      e.stopPropagation();
      const idx = Number(btn.dataset.idx);
      const next = (getPlanRouteForMap() || []).slice();
      if (next.length <= 2) { toast('航线至少保留 2 个航点', 'warn'); return; }
      next.splice(idx, 1);
      window.__PLAN_ROUTE__ = next;
      if (typeof MagApi !== 'undefined' && MagApi.applyPlanRouteToSpatial) {
        MagApi.applyPlanRouteToSpatial(JSON.stringify({ type: 'LineString', coordinates: next }));
      }
      drawPlanMap();
      window.onPlanRouteChanged(next);
    });
  });
}

function initBlankPlanDraft() {
  clearPlanCanvas();
  const projId = typeof state !== 'undefined' ? state.projectId : 1;
  planDraft = {
    name: '新航线规划-' + new Date().toLocaleDateString('zh-CN').replace(/\//g, ''),
    type: '建图任务',
    pattern: 'grid',
    waypoints: 0,
    sampleRate: 100,
    altitude: '100m',
    overlap: 30,
    speed: 8,
    sensors: { mag: true, imu: true, gnss: true, camera: false },
    routeValid: false,
    conflict: false,
    projectId: projId,
    routeJson: null,
    regions: [],
    regionsJson: '[]',
    _isNew: true,
  };
}

function newPlanDraft() {
  initBlankPlanDraft();
  renderMissionPlan();
  drawPlanMap({ planBlank: true });
  toast('已新建空白规划 · 在地图上绘制区域与航线');
}

async function savePlanManual() {
  const d = syncPlanDraftFromForm();
  const coords = getPlanRouteForMap();
  if (!coords || coords.length < 2) {
    toast('请先绘制或生成至少 2 个航点的航线', 'warn');
    return;
  }
  if (!backendPlanActive()) {
    toast('航线已暂存于当前会话（未连接后端）');
    return;
  }
  await persistPlanDraft(d);
  await refreshPlanListFromBackend();
}

async function deletePlanById(id, name) {
  if (!backendPlanActive()) return;
  if (!confirm('确定删除规划「' + (name || id) + '」？此操作不可恢复。')) return;
  try {
    await MagApi.deletePlan(id);
    if (planDraft && planDraft._backendId === id) {
      planDraft = null;
      window.__PLAN_ROUTE__ = null;
    }
    toast('规划已删除');
    await refreshPlanListFromBackend();
    if (!planDraft) await loadBackendPlan(true);
    else renderPlanListTable();
  } catch (e) {
    toast('删除失败：' + e.message, 'warn');
  }
}

async function deleteCurrentPlan() {
  const d = syncPlanDraftFromForm();
  if (d._backendId) return deletePlanById(d._backendId, d.name);
  planDraft = null;
  window.__PLAN_ROUTE__ = null;
  newPlanDraft();
}

async function refreshPlanListFromBackend() {
  if (!backendPlanActive()) return;
  try {
    const rows = await MagApi.listPlansRaw();
    window.PLAN_LIST = rows || [];
    renderPlanListTable();
  } catch (e) {
    console.warn('plan list load failed', e);
  }
}

function persistPlanDraft(d, silent) {
  if (!backendPlanActive()) return Promise.resolve(null);
  return MagApi.savePlanDraft(d).then(function(saved) {
    if (!d._backendId && saved && saved.id) d._backendId = saved.id;
    if (!silent) toast(d._backendId ? '航线规划已保存到后端' : '规划已保存（草稿）');
    return saved;
  }).catch(function(e) {
    toast('保存失败：' + e.message, 'warn');
    console.error(e);
    return null;
  });
}

async function loadBackendPlan(force) {
  if (!backendPlanActive()) {
    if (!planDraft) initBlankPlanDraft();
    return;
  }
  try {
    await refreshPlanListFromBackend();
    planBackendLoaded = true;
    if (!planDraft) initBlankPlanDraft();
  } catch (e) {
    planBackendLoaded = false;
    console.warn('plan list load failed', e);
    if (!planDraft) initBlankPlanDraft();
  }
}

async function loadPlanByBackendId(id) {
  if (!backendPlanActive()) return;
  try {
    const d = await MagApi.fetchPlanById(id);
    if (!d) return;
    clearPlanCanvas();
    planDraft = d;
    planDraft._isNew = false;
    if (d.routeJson && MagApi.applyPlanRouteToSpatial) MagApi.applyPlanRouteToSpatial(d.routeJson);
    if (MagApi.applyPlanRegionsToWindow) MagApi.applyPlanRegionsToWindow(d.regionsJson || '[]');
    renderMissionPlan();
    toast('已切换规划：' + d.name);
  } catch (e) {
    toast('加载规划失败：' + e.message, 'warn');
  }
}

function ensurePlanDraft() {
  if (!planDraft) initBlankPlanDraft();
  return planDraft;
}

function renderPlanRegionList() {
  const body = document.getElementById('planRegionListBody');
  if (!body) return;
  const list = getPlanGisObjects();
  if (!list.length) {
    body.innerHTML = '<tr><td colspan="3" style="padding:8px;color:var(--muted)">暂无区域 · 选类型后在地图绘制</td></tr>';
    return;
  }
  body.innerHTML = list.map(function(o) {
    return '<tr data-region-id="' + o.id + '"><td>' + o.name + '</td><td>' + (o.type || o.objType) + '</td>'
      + '<td><button type="button" class="btn btn-sm plan-region-del" data-id="' + o.id + '">删</button></td></tr>';
  }).join('');
  body.querySelectorAll('.plan-region-del').forEach(function(btn) {
    btn.addEventListener('click', function(e) {
      e.stopPropagation();
      deletePlanRegion(btn.dataset.id);
      toast('已删除区域');
    });
  });
  body.querySelectorAll('tr[data-region-id]').forEach(function(tr) {
    tr.addEventListener('click', function(e) {
      if (e.target.closest('.plan-region-del')) return;
      const id = tr.dataset.regionId;
      const inp = document.getElementById('planRegionName');
      const o = getPlanGisObjects().find(function(x) { return x.id === id; });
      if (inp && o) inp.value = o.name;
    });
  });
}

function renderMissionPlan() {
  const el = document.getElementById('missionPlanRoot');
  if (!el) return;
  const d = ensurePlanDraft();
  const proj = typeof PROJECTS !== 'undefined' ? PROJECTS.find(function(p) { return p.id === state.projectId; }) : null;
  el.innerHTML = '<div class="mission-plan-shell">'
    + '<aside class="mission-plan-side">'
    + '<div class="panel mission-plan-config-panel">'
    + '<div class="panel-header">任务配置 <span class="plan-route-tag">#/mission/plan</span></div>'
    + '<div class="panel-body mission-plan-config-body">'
    + '<div class="form-group"><label>任务类型</label><select id="planTaskType">'
    + ['建图任务', '复测任务', 'GNSS 拒止导航任务', '载体磁标定任务'].map(function(t) {
      return '<option' + (d.type === t ? ' selected' : '') + '>' + t + '</option>';
    }).join('') + '</select></div>'
    + '<div class="form-group"><label>任务名称</label><input id="planTaskName" value="' + d.name + '"></div>'
    + '<div class="form-group"><label>项目区域</label><input readonly value="' + (proj ? proj.name : '—') + '"></div>'
    + '<div class="form-group"><label>航线模式</label><select id="planPattern">'
    + PLAN_SCAN_PATTERNS.map(function(p) {
      return '<option value="' + p.id + '"' + (d.pattern === p.id ? ' selected' : '') + '>' + p.label + '</option>';
    }).join('') + '</select></div>'
    + '<div class="form-row"><div class="form-group"><label>高度层</label><select id="planAlt"><option' + (d.altitude === '100m' ? ' selected' : '') + '>100m</option><option' + (d.altitude !== '100m' ? ' selected' : '') + '>50m</option></select></div>'
    + '<div class="form-group"><label>重叠率 %</label><input id="planOverlap" type="number" value="' + d.overlap + '"></div></div>'
    + '<div class="form-row"><div class="form-group"><label>采样率 Hz</label><input id="planSample" type="number" value="' + d.sampleRate + '"></div>'
    + '<div class="form-group"><label>速度 m/s</label><input id="planSpeed" type="number" value="' + d.speed + '"></div></div>'
    + '<div class="form-group"><label>传感器</label><div class="plan-sensor-row">'
    + '<label><input type="checkbox" id="planMag"' + (d.sensors.mag ? ' checked' : '') + '> 磁力计</label>'
    + '<label><input type="checkbox" id="planImu"' + (d.sensors.imu ? ' checked' : '') + '> IMU</label>'
    + '<label><input type="checkbox" id="planGnss"' + (d.sensors.gnss ? ' checked' : '') + '> GNSS</label>'
    + '<label><input type="checkbox" id="planCam"' + (d.sensors.camera ? ' checked' : '') + '> 相机</label></div></div>'
    + '</div></div>'
    + '<div class="panel mission-plan-list-panel">'
    + '<div class="panel-header mission-plan-list-header">规划列表'
    + '<span class="plan-route-tag">mission_plan</span>'
    + '<span class="plan-list-actions"><button type="button" class="btn btn-sm" id="planNewBtn">新建</button>'
    + '<button type="button" class="btn btn-sm" id="planRefreshBtn">刷新</button></span></div>'
    + '<div class="panel-body no-pad mission-plan-list-body" id="planListWrap">'
    + '<table class="plan-list-table"><thead><tr>'
    + '<th>名称</th><th>模式</th><th>状态</th><th>航点</th><th></th></tr></thead><tbody id="planListBody"></tbody></table></div>'
    + '</div></aside>'
    + '<div class="mission-plan-map-wrap"><div class="panel" style="height:100%;margin:0;display:flex;flex-direction:column">'
    + '<div class="panel-header plan-map-header">'
    + '<span class="plan-map-header-title">航线规划画布</span>'
    + '<div class="plan-map-header-tools">'
    + '<div class="plan-map-tool-group plan-map-tool-group--view">'
    + '<span class="gis-view-switch">'
    + '<button type="button" class="btn btn-sm active" id="planMapView2d">2D</button>'
    + '<button type="button" class="btn btn-sm" id="planMapView3d">3D</button>'
    + '</span>'
    + '<button type="button" class="btn btn-sm map-3d-extra" id="planMapTerrainBtn" style="display:none" title="3D 地形高程">地形</button>'
    + '<button type="button" class="btn btn-sm map-3d-extra" id="planMapBasemapBtn" style="display:none" title="3D 底图切换">底图</button>'
    + '</div>'
    + '<div class="plan-map-tool-group plan-map-tool-group--region">'
    + '<label class="plan-region-type-label">区域类型<select id="planRegionType">'
    + PLAN_REGION_TYPES.map(function(t) {
      return '<option value="' + t.id + '">' + t.label + '</option>';
    }).join('') + '</select></label></div>'
    + '<div class="plan-map-tool-group plan-map-tool-group--save">'
    + '<button class="btn btn-sm btn-primary" id="planSaveBtn">保存草稿</button>'
    + '<button class="btn btn-sm" id="planGenRoute">重新生成</button></div>'
    + '<div class="plan-map-tool-group plan-map-tool-group--check">'
    + '<button class="btn btn-sm btn-danger" id="planConflictBtn">禁飞检测</button>'
    + '<button class="btn btn-sm" id="planValidateBtn">三重校验</button></div>'
    + '<div class="plan-map-tool-group plan-map-tool-group--danger">'
    + '<button class="btn btn-sm" id="planDeleteBtn">删除</button></div>'
    + '</div></div>'
    + '<div class="map-box mission-plan-map" id="planMap"></div>'
    + '<div class="plan-validation-bar" id="planValidationBar"></div>'
    + '</div></div>'
    + '<aside class="mission-plan-side mission-plan-meta"><div class="panel" style="height:100%;margin:0">'
    + '<div class="panel-header">航点与提交</div><div class="panel-body">'
    + '<div class="stat-row"><span class="k">航点数量</span><span id="planWpCount">' + d.waypoints + '</span></div>'
    + '<div class="stat-row"><span class="k">航线长度</span><span id="planRouteLen">—</span></div>'
    + '<div class="stat-row"><span class="k">预计时长</span><span id="planDuration">—</span></div>'
    + '<div class="panel" style="margin-top:10px;max-height:160px;display:flex;flex-direction:column">'
    + '<div class="panel-header" style="font-size:11px">规划区域 <span style="color:var(--muted);font-weight:400">本规划独立图层</span></div>'
    + '<div class="form-group" style="margin:6px 10px 0"><input id="planRegionName" placeholder="区域名称（绘制后可选中编辑）"></div>'
    + '<div class="panel-body no-pad" style="overflow:auto;flex:1"><table class="plan-wp-table"><thead><tr>'
    + '<th>名称</th><th>类型</th><th></th></tr></thead><tbody id="planRegionListBody"></tbody></table></div></div>'
    + '<div class="panel" style="margin-top:10px;max-height:200px;display:flex;flex-direction:column">'
    + '<div class="panel-header" style="font-size:11px">航点列表 <span style="color:var(--muted);font-weight:400">可编辑坐标</span></div>'
    + '<div class="panel-body no-pad" style="overflow:auto;flex:1"><table class="plan-wp-table"><thead><tr>'
    + '<th>#</th><th>经度</th><th>纬度</th><th></th></tr></thead><tbody id="planWpTableBody"></tbody></table></div></div>'
    + '<div id="planChecklist" class="plan-checklist"></div>'
    + '<button class="btn btn-primary" id="planSubmitBtn" style="width:100%;margin-top:12px">提交审核</button>'
    + '<button class="btn" id="planBackTasks" style="width:100%;margin-top:8px">返回任务列表</button>'
    + '</div></div></aside></div>';
  bindMissionPlanEvents();
  updatePlanValidation(d.validation ? { coord: d.validation.coord, nfz: d.validation.nfz, clearance: d.validation.clearance } : null);
  renderPlanListTable();
  renderPlanRegionList();
  updatePlanRouteStatsUI(getPlanRouteForMap());
  renderWaypointTable();
  setTimeout(function() {
    drawPlanMap({ planBlank: !!(d._isNew && !getPlanRouteForMap() && !getPlanGisObjects().length) });
    if (typeof getMapViewMode === 'function' && getMapViewMode('planMap') === '3d' && typeof syncMapViewMode === 'function') {
      syncMapViewMode('planMap');
    } else if (typeof ensureMapViewSwitch === 'function') {
      ensureMapViewSwitch('planMap');
    }
  }, 200);
}

function renderPlanListTable() {
  const body = document.getElementById('planListBody');
  if (!body) return;
  const list = window.PLAN_LIST || [];
  if (!list.length) {
    body.innerHTML = '<tr><td colspan="5" style="padding:8px;color:var(--muted)">暂无规划记录 · 点「新建」创建</td></tr>';
    return;
  }
  body.innerHTML = list.map(function(p) {
    const stTag = p.status === 'DRAFT' ? 'tag-pending' : (p.status === 'SUBMITTED' ? 'tag-online' : 'tag-offline');
    const sel = planDraft && planDraft._backendId === p.id ? ' style="background:rgba(0,212,255,.08)"' : '';
    const delBtn = p.status === 'DRAFT'
      ? '<button type="button" class="btn btn-sm plan-list-del" data-plan-id="' + p.id + '" data-plan-name="' + p.name + '">删</button>'
      : '';
    return '<tr data-plan-id="' + p.id + '"' + sel + '><td>' + p.name + '</td><td>' + (p.pattern || '—') + '</td>'
      + '<td><span class="tag ' + stTag + '">' + p.status + '</span></td><td>' + (p.wp != null ? p.wp : '—') + '</td><td>' + delBtn + '</td></tr>';
  }).join('');
  body.querySelectorAll('tr[data-plan-id]').forEach(function(tr) {
    tr.addEventListener('click', function(e) {
      if (e.target.closest('.plan-list-del')) return;
      const id = tr.dataset.planId;
      if (backendPlanActive()) loadPlanByBackendId(id);
    });
  });
  body.querySelectorAll('.plan-list-del').forEach(function(btn) {
    btn.addEventListener('click', function(e) {
      e.stopPropagation();
      deletePlanById(btn.dataset.planId, btn.dataset.planName);
    });
  });
}

function bindMissionPlanEvents() {
  document.getElementById('planNewBtn')?.addEventListener('click', newPlanDraft);
  document.getElementById('planRegionName')?.addEventListener('change', function(e) {
    const list = getPlanGisObjects();
    if (!list.length) return;
    const o = list[list.length - 1];
    o.name = e.target.value.trim() || o.name;
    syncPlanRegionsToDraft();
    renderPlanRegionList();
  });
  document.getElementById('planRefreshBtn')?.addEventListener('click', function() {
    refreshPlanListFromBackend();
    toast('规划列表已刷新');
  });
  document.getElementById('planSaveBtn')?.addEventListener('click', savePlanManual);
  document.getElementById('planDeleteBtn')?.addEventListener('click', deleteCurrentPlan);
  document.getElementById('planGenRoute')?.addEventListener('click', function() {
    const d = syncPlanDraftFromForm();
    const done = function(planRow) {
      if (planRow && planRow.routeJson && MagApi.applyPlanRouteToSpatial) {
        MagApi.applyPlanRouteToSpatial(planRow.routeJson);
        d.routeJson = planRow.routeJson;
      }
      if (planRow && planRow.waypoints != null) d.waypoints = planRow.waypoints;
      else d.waypoints = 12 + Math.floor(Math.random() * 20);
      updatePlanRouteStatsUI(getPlanRouteForMap());
      renderWaypointTable();
      drawPlanMap();
      toast('航线已生成 · ' + d.waypoints + ' 航点 · ' + (PLAN_SCAN_PATTERNS.find(function(p) { return p.id === d.pattern; }) || {}).label);
      refreshPlanListFromBackend();
    };
    if (backendPlanActive()) {
      persistPlanDraft(d, true).then(function() {
        if (!d._backendId) return;
        return MagApi.generatePlanRoute(d._backendId).then(done);
      });
      return;
    }
    d.waypoints = 12 + Math.floor(Math.random() * 20);
    if (MagApi.buildRouteCoords) {
      const coords = MagApi.buildRouteCoords(d);
      d.routeJson = JSON.stringify({ type: 'LineString', coordinates: coords });
      if (MagApi.applyPlanRouteToSpatial) MagApi.applyPlanRouteToSpatial(d.routeJson);
    }
    done(null);
  });
  document.getElementById('planTaskType')?.addEventListener('change', function(e) {
    ensurePlanDraft().type = e.target.value;
  });
  document.getElementById('planTaskName')?.addEventListener('input', function(e) {
    ensurePlanDraft().name = e.target.value;
  });
  document.getElementById('planPattern')?.addEventListener('change', function(e) {
    ensurePlanDraft().pattern = e.target.value;
    toast('模式：' + (PLAN_SCAN_PATTERNS.find(function(p) { return p.id === e.target.value; }) || {}).label);
  });
  document.getElementById('planAlt')?.addEventListener('change', function(e) {
    ensurePlanDraft().altitude = e.target.value;
  });
  document.getElementById('planOverlap')?.addEventListener('input', function(e) {
    ensurePlanDraft().overlap = Math.max(0, Number(e.target.value) || 0);
  });
  document.getElementById('planSample')?.addEventListener('input', function(e) {
    ensurePlanDraft().sampleRate = Math.max(0, Number(e.target.value) || 0);
  });
  document.getElementById('planSpeed')?.addEventListener('input', function(e) {
    ensurePlanDraft().speed = Math.max(0, Number(e.target.value) || 0);
  });
  ['planMag', 'planImu', 'planGnss', 'planCam'].forEach(function(id) {
    document.getElementById(id)?.addEventListener('change', function(e) {
      const key = id.replace('plan', '').toLowerCase();
      ensurePlanDraft().sensors[key] = e.target.checked;
    });
  });
  document.getElementById('planConflictBtn')?.addEventListener('click', function() {
    if (typeof checkGisConflict === 'function') checkGisConflict();
    else if (typeof openModal === 'function') openModal('conflict');
    syncPlanDraftFromForm();
    runPlanTripleValidation();
    persistPlanDraft(planDraft);
  });
  document.getElementById('planValidateBtn')?.addEventListener('click', function() {
    syncPlanDraftFromForm();
    runPlanTripleValidation();
    persistPlanDraft(planDraft);
  });
  document.getElementById('planSubmitBtn')?.addEventListener('click', submitMissionPlan);
  document.getElementById('planBackTasks')?.addEventListener('click', function() {
    if (typeof switchView === 'function') switchView('tasks');
  });
}

function runPlanTripleValidation() {
  const d = syncPlanDraftFromForm();
  const finish = function(checks) {
    d.conflict = !checks.nfz;
    d.routeValid = checks.coord && checks.nfz && checks.clearance;
    d.validation = checks;
    updatePlanValidation(checks);
    toast(d.routeValid ? '三重校验通过，可提交审核' : '校验未通过，请修正后重试', d.routeValid ? 'ok' : 'warn');
  };
  if (backendPlanActive()) {
    persistPlanDraft(d, true).then(function() {
      if (!d._backendId) {
        toast('请先保存规划草稿', 'warn');
        return;
      }
      return MagApi.validatePlan(d._backendId).then(function(vo) {
        finish({
          coord: !!vo.coord,
          nfz: !!vo.nfz,
          clearance: !!vo.clearance
        });
        d.routeValid = !!vo.routeValid;
        d.conflict = !!vo.nfzConflict;
        refreshPlanListFromBackend();
      });
    }).catch(function(e) { toast('校验失败：' + e.message, 'warn'); });
    return;
  }
  const route = getPlanRouteForMap() || [];
  const nfz = checkPlanRouteConflict(route);
  const coordResult = typeof validateRouteCoords === 'function' ? validateRouteCoords(route) : { valid: true };
  const coordOk = coordResult.valid !== false;
  const clearanceOk = (d.altitude === '100m' || String(d.altitude).indexOf('80') >= 0) && d.overlap >= 20;
  finish({ coord: coordOk, nfz: !nfz.hasConflict, clearance: clearanceOk });
}

function updatePlanValidation(checks) {
  const bar = document.getElementById('planValidationBar');
  const list = document.getElementById('planChecklist');
  if (!bar || !list) return;
  checks = checks || {
    coord: true,
    nfz: !ensurePlanDraft().conflict,
    clearance: ensurePlanDraft().overlap >= 20,
  };
  const items = [
    { k: '完整性', ok: checks.coord },
    { k: '禁飞冲突', ok: checks.nfz },
    { k: '净空/重叠', ok: checks.clearance },
  ];
  bar.innerHTML = items.map(function(it) {
    return '<span class="tag ' + (it.ok ? 'tag-online' : 'tag-fail') + '">' + it.k + (it.ok ? ' ✓' : ' ✗') + '</span>';
  }).join('');
  list.innerHTML = items.map(function(it) {
    return '<div class="stat-row"><span class="k">' + it.k + '</span><span class="tag ' + (it.ok ? 'tag-online' : 'tag-fail') + '">' + (it.ok ? '通过' : '未通过') + '</span></div>';
  }).join('');
}

function submitMissionPlan() {
  syncPlanDraftFromForm();
  runPlanTripleValidation();
  const d = planDraft;
  if (!d.routeValid) { toast('请先通过三重校验', 'warn'); return; }
  const name = $('planTaskName')?.value || d.name;
  if (backendPlanActive()) {
    persistPlanDraft(d, true).then(function() {
      if (!d._backendId) { toast('保存失败，无法提交', 'warn'); return; }
      return MagApi.submitPlan(d).then(function(mission) {
        if (typeof addAudit === 'function') addAudit('创建任务(规划页)', ROLES[state.roleIdx].name, mission.code || mission.id, 'scan=' + d.pattern);
        toast('任务「' + (mission.code || mission.id) + '」已提交审核 · ' + name);
        planDraft = null;
        planBackendLoaded = false;
        return MagApi.hydrateAppData().then(function() {
          if (typeof switchView === 'function') switchView('tasks');
          if (typeof renderTasks === 'function') renderTasks();
        });
      });
    }).catch(function(e) {
      toast('提交失败：' + e.message, 'warn');
      console.error(e);
    });
    return;
  }
  const type = $('planTaskType')?.value || d.type;
  const tp = type.includes('GNSS') ? 'GNSS' : type.includes('复测') ? '复测' : type.includes('标定') ? '标定' : '建图';
  const id = (tp === 'GNSS' ? 'GNSS' : tp === '复测' ? 'RET' : tp === '标定' ? 'CAL' : 'MAP') + '-2026-' + String(Math.floor(Math.random() * 9000 + 1000));
  if (typeof TASKS !== 'undefined') {
    const row = {
      id: id, type: tp, name: name, status: '待审核', smState: 'PENDING_REVIEW',
      dev: '—', progress: 0, time: new Date().toLocaleString('zh-CN'),
      region: (typeof PROJECTS !== 'undefined' && PROJECTS.find(function(p) { return p.id === state.projectId; }))?.name || '华东试验场',
      waypoints: tp === '标定' ? 8 : d.waypoints, sampleRate: +(document.getElementById('planSample')?.value || d.sampleRate),
      magMap: null, projectId: state.projectId, scanPattern: d.pattern,
    };
    if (tp === '标定') row.calibMethod = 'multi_heading';
    if (tp === 'GNSS') { row.magMap = 'v2.3'; row.fusionMode = 'mag_imu'; row.matchAlgorithm = 'corr_2d'; row.plThreshold = 8; }
    TASKS.unshift(row);
  }
  if (typeof addAudit === 'function') addAudit('创建任务(规划页)', ROLES[state.roleIdx].name, id, 'scan=' + d.pattern);
  toast('任务「' + name + '」已提交审核');
  planDraft = null;
  if (typeof switchView === 'function') switchView('tasks');
  if (typeof renderTasks === 'function') renderTasks();
}

function renderPythonViewChain() {
  const el = document.getElementById('pythonContent');
  if (!el) return;
  el.innerHTML = '<div class="py-tab-hint">点击 Tab：<b>分片明细</b> · <b>质量报告</b>（PY-V1 新增）</div>'
    + '<div class="tabs" id="pyTabs">'
    + '<div class="tab active" data-py="queue">任务队列</div>'
    + '<div class="tab" data-py="shards" style="color:var(--accent)">★ 分片明细</div>'
    + '<div class="tab" data-py="quality" style="color:var(--accent)">★ 质量报告</div>'
    + '<div class="tab" data-py="workers">Worker</div>'
    + '<div class="tab" data-py="dag">DAG</div></div><div id="pyPanel"></div>';
  renderPyPanelChain('queue');
  el.querySelector('#pyTabs').addEventListener('click', function(e) {
    if (!e.target.dataset.py) return;
    el.querySelectorAll('#pyTabs .tab').forEach(function(t) { t.classList.remove('active'); });
    e.target.classList.add('active');
    renderPyPanelChain(e.target.dataset.py);
  });
}

function pySelectedTaskId() {
  if (window.PY_SELECTED_TASK_ID) return window.PY_SELECTED_TASK_ID;
  if (window.PY_ALGO_TASKS && window.PY_ALGO_TASKS.length) return window.PY_ALGO_TASKS[0].id;
  return 5002;
}

function renderPyPanelChain(tab) {
  const el = document.getElementById('pyPanel');
  if (!el) return;
  if (tab === 'shards') {
    const drawShards = function() {
      const shards = window.PY_SHARDS || [];
      el.innerHTML = '<div class="panel" style="margin-top:12px"><div class="panel-header">algo_task_shard 分片列表'
        + ' <button class="btn btn-sm" id="pyShardRetry">重试失败分片</button></div>'
        + '<div class="panel-body no-pad"><table><thead><tr><th>分片 ID</th><th>Job</th><th>Tile</th><th>状态</th><th>重试</th><th>行数</th><th>坏点率</th><th>操作</th></tr></thead><tbody>'
        + shards.map(function(s) {
        const stTag = s.status === 'SUCCEEDED' ? 'tag-online' : s.status === 'FAILED' ? 'tag-fail' : 'tag-running';
        return '<tr><td style="font-family:Consolas">' + s.id + '</td><td>' + s.job + '</td><td>' + s.tile + '</td>'
          + '<td><span class="tag ' + stTag + '">' + s.status + '</span></td><td>' + s.retries + '</td><td>' + (s.rows || '—') + '</td>'
          + '<td>' + (s.badRate != null ? (s.badRate * 100).toFixed(1) + '%' : '—') + '</td>'
          + '<td>' + (s.status === 'FAILED' ? '<button class="btn btn-sm" data-retry-shard="' + s.id + '">重试</button>' : '—') + '</td></tr>';
      }).join('') + '</tbody></table></div></div>';
      el.querySelector('#pyShardRetry')?.addEventListener('click', function() {
        (window.PY_SHARDS || []).filter(function(s) { return s.status === 'FAILED'; }).forEach(function(s) {
          s.status = 'QUEUED'; s.retries++;
        });
        renderPyPanelChain('shards');
        toast('失败分片已加入重试队列');
      });
      el.querySelectorAll('[data-retry-shard]').forEach(function(b) {
        b.addEventListener('click', function() {
          const s = (window.PY_SHARDS || []).find(function(x) { return x.id === b.dataset.retryShard; });
          if (s) { s.status = 'QUEUED'; s.retries++; renderPyPanelChain('shards'); toast(s.id + ' 已重试'); }
        });
      });
    };
    if (typeof MagApi !== 'undefined' && MagApi.shouldUseBackend && MagApi.shouldUseBackend()) {
      el.innerHTML = '<div class="panel" style="margin-top:12px"><div class="panel-body">加载分片…</div></div>';
      MagApi.loadAlgoTaskShards(pySelectedTaskId()).then(drawShards).catch(function() { drawShards(); });
      return;
    }
    drawShards();
    return;
  }
  if (tab === 'quality') {
    const drawQuality = function() {
      const reports = window.PY_QUALITY_REPORTS || {};
      el.innerHTML = '<div class="grid-2" style="margin-top:12px">'
      + Object.keys(reports).map(function(jobId) {
        const q = reports[jobId];
        const gateCls = q.gate === 'PASS' ? 'tag-online' : q.gate === 'FAIL' ? 'tag-fail' : 'tag-pending';
        return '<div class="panel"><div class="panel-header">quality_report · ' + jobId
          + ' <span class="tag ' + gateCls + '">' + q.gate + '</span></div><div class="panel-body">'
          + '<div class="stat-row"><span class="k">综合评分</span><span style="color:var(--accent)">' + (q.score != null ? q.score.toFixed(1) : '—') + '</span></div>'
          + '<div class="stat-row"><span class="k">坏点率</span><span>' + (q.badPointRate != null ? (q.badPointRate * 100).toFixed(2) + '%' : '—') + '</span></div>'
          + '<div class="stat-row"><span class="k">RMSE (nT)</span><span>' + (q.rmse != null ? q.rmse : '—') + '</span></div>'
          + '<div class="stat-row"><span class="k">最大残差</span><span>' + (q.maxResidual != null ? q.maxResidual + ' nT' : '—') + '</span></div>'
          + '<div class="stat-row"><span class="k">drift_fit</span><span class="tag ' + (q.driftFit === 'PASS' ? 'tag-online' : q.driftFit === 'FAIL' ? 'tag-fail' : 'tag-pending') + '">' + q.driftFit + '</span></div>'
          + '<div class="stat-row"><span class="k">覆盖率</span><span>' + (q.metrics.coverage * 100).toFixed(1) + '%</span></div>'
          + '<div class="stat-row"><span class="k">σ P95</span><span>' + (q.metrics.sigmaP95 != null ? q.metrics.sigmaP95 + ' nT' : '—') + '</span></div>'
          + (q.gate === 'FAIL' ? '<button class="btn btn-sm btn-primary" style="margin-top:10px" data-review="' + jobId + '">人工评审放行</button>' : '')
          + '<details style="margin-top:10px"><summary style="cursor:pointer;font-size:11px;color:var(--accent)">JSONB 原文</summary>'
          + '<pre style="font-size:10px;margin-top:6px;color:var(--muted);overflow:auto">' + JSON.stringify(q, null, 2) + '</pre></details>'
          + '</div></div>';
      }).join('') + '</div>';
      el.querySelectorAll('[data-review]').forEach(function(b) {
        b.addEventListener('click', function() {
          const q = (window.PY_QUALITY_REPORTS || {})[b.dataset.review];
          if (q) { q.gate = 'PASS'; q.reviewer = ROLES[state.roleIdx].name; renderPyPanelChain('quality'); toast('人工评审已通过 · ' + b.dataset.review); }
        });
      });
    };
    if (typeof MagApi !== 'undefined' && MagApi.shouldUseBackend && MagApi.shouldUseBackend()) {
      el.innerHTML = '<div class="panel" style="margin-top:12px"><div class="panel-body">加载质量报告…</div></div>';
      MagApi.loadAlgoQualityReport(pySelectedTaskId()).then(drawQuality).catch(function() { drawQuality(); });
      return;
    }
    drawQuality();
    return;
  }
  if (typeof renderPyPanel === 'function' && (tab === 'queue' || tab === 'workers' || tab === 'dag')) {
    renderPyPanel(tab);
    return;
  }
}

function syncVisionFrames(pos) {
  pos = pos != null ? pos : (typeof state !== 'undefined' ? state.replayPos : 0);
  const strip = document.getElementById('visionFrameStrip');
  const main = document.getElementById('visionFrameMain');
  const meta = document.getElementById('visionFrameMeta');
  if (!strip) return;
  let activeIdx = 0;
  let best = 1;
  VISION_FRAMES.forEach(function(f, i) {
    const d = Math.abs(f.pos - pos);
    if (d < best) { best = d; activeIdx = i; }
  });
  strip.querySelectorAll('.vision-thumb').forEach(function(el, i) {
    el.classList.toggle('active', i === activeIdx);
  });
  const frame = VISION_FRAMES[activeIdx];
  if (main) {
    main.style.background = 'linear-gradient(135deg, hsl(' + frame.hue + ',45%,22%), hsl(' + (frame.hue + 40) + ',35%,12%))';
    main.innerHTML = '<div class="vision-frame-overlay"><span>' + frame.label + '</span><span class="vision-frame-id">' + frame.id + '</span></div>'
      + '<div class="vision-frame-grid"></div><div class="vision-frame-crosshair"></div>';
  }
  if (meta) meta.textContent = frame.time + ' · ' + frame.label + ' · 2560×1440 · H.265';
}

function renderVisionReplayPanel() {
  const host = document.getElementById('visionReplayPanel');
  if (!host) return;
  host.innerHTML = '<div class="vision-replay-head"><span class="chart-label" style="margin:0">视觉关键帧 · 画中画</span>'
    + '<button class="btn btn-sm" id="visionPipToggle">画中画</button></div>'
    + '<div class="vision-replay-body"><div class="vision-frame-main" id="visionFrameMain"></div>'
    + '<div class="vision-frame-strip" id="visionFrameStrip">'
    + VISION_FRAMES.map(function(f, i) {
      return '<button type="button" class="vision-thumb" data-idx="' + i + '" data-pos="' + f.pos + '" title="' + f.label + '" style="background:linear-gradient(135deg,hsl(' + f.hue + ',50%,30%),hsl(' + (f.hue + 30) + ',40%,18%))"><span>' + (i + 1) + '</span></button>';
    }).join('') + '</div></div>'
    + '<div class="vision-frame-meta" id="visionFrameMeta"></div>';
  host.querySelectorAll('.vision-thumb').forEach(function(b) {
    b.addEventListener('click', function() {
      if (typeof setReplayPos === 'function') setReplayPos(+b.dataset.pos);
      else syncVisionFrames(+b.dataset.pos);
    });
  });
  host.querySelector('#visionPipToggle')?.addEventListener('click', function() {
    host.classList.toggle('vision-pip-mode');
    toast(host.classList.contains('vision-pip-mode') ? '画中画模式 ON' : '画中画模式 OFF');
  });
  syncVisionFrames(typeof state !== 'undefined' ? state.replayPos : 0);
}

function activatePyTab(tab) {
  const tabs = document.querySelector('#pyTabs');
  if (!tabs) return;
  tabs.querySelectorAll('.tab').forEach(function(t) {
    t.classList.toggle('active', t.dataset.py === tab);
  });
  renderPyPanelChain(tab);
}

function goChainStep(step) {
  const hint = document.getElementById('chainDemoHint');
  const setHint = function(msg) { if (hint) hint.textContent = msg; };
  if (step === 1) {
    if (typeof setRoleByIndex === 'function') setRoleByIndex(0);
    if (typeof setHashRoute === 'function') setHashRoute('/mission/plan');
    if (typeof switchView === 'function') switchView('mission-plan');
    setHint('① 当前：航线规划页 · 左侧配置 → 中间地图 → 右侧点「提交审核」');
    toast('① 航线规划 · 侧栏「航线规划」或本按钮进入');
    return;
  }
  if (step === 2) {
    if (typeof setRoleByIndex === 'function') setRoleByIndex(4);
    if (typeof setHashRoute === 'function') setHashRoute('/python');
    if (typeof switchView === 'function') switchView('python');
    if (typeof renderPythonView === 'function') renderPythonView();
    setTimeout(function() { activatePyTab('shards'); toast('② 分片明细 Tab · 可切「质量报告」'); }, 120);
    setHint('② 当前：算法调度 · 点击 Tab「分片明细」「质量报告」');
    return;
  }
  if (step === 3) {
    if (typeof setRoleByIndex === 'function') setRoleByIndex(4);
    if (typeof setHashRoute === 'function') setHashRoute('/audit');
    if (typeof switchView === 'function') switchView('audit');
    if (typeof renderAudit === 'function') renderAudit();
    setHint('③ 当前：审计中心 · 点右上角红色「模拟篡改」，观察哈希链变红');
    toast('③ 审计中心 · 点「模拟篡改」按钮');
    return;
  }
  if (step === 4) {
    if (typeof setRoleByIndex === 'function') setRoleByIndex(0);
    if (typeof setHashRoute === 'function') setHashRoute('/data/replay/MAP-2026-0308');
    state.replayViewMode = '3d';
    if (typeof openReplayForMission === 'function') openReplayForMission('MAP-2026-0308', true);
    else if (typeof switchView === 'function') switchView('replay');
    setTimeout(function() {
      if (typeof renderVisionReplayPanel === 'function') renderVisionReplayPanel();
      if (typeof syncReplayViewMode === 'function') syncReplayViewMode();
      if (typeof ensureReplayGltfToggle === 'function') ensureReplayGltfToggle();
    }, 400);
    setHint('④ 当前：数据回放 · 地图下视觉帧条带 · 底部时间轴可拖动 · 勾选 glTF 姿态');
    toast('④ 3D 回放 · 地图下方视觉关键帧 · 拖时间轴联动');
    return;
  }
  if (step === 5) {
    if (typeof setRoleByIndex === 'function') setRoleByIndex(0);
    if (typeof switchView === 'function') switchView('devices');
    state.selectedDev = 'UAV-005';
    if (typeof renderDevices === 'function') renderDevices();
    if (typeof renderDevDetail === 'function') renderDevDetail();
    setTimeout(function() {
      if (typeof switchView === 'function') switchView('tasks');
      if (typeof openTaskDetail === 'function') openTaskDetail('GNSS-2026-0015');
    }, 1200);
    setHint('⑤ ALG-V1：UAV-005 缺标定 → 终端「标定系数」页 · GNSS 任务详情含 PL/匹配 · 监控 UAV-003 看 telemetry/nav');
    toast('⑤ 标定→拒止导航 · 先看 UAV-005 标定缺失，再看 GNSS-0015 详情');
  }
}

function initChainEnhancements() {
  window.renderMissionPlan = renderMissionPlan;
  window.submitMissionPlan = submitMissionPlan;
  window.loadBackendPlan = loadBackendPlan;
  window.savePlanManual = savePlanManual;
  window.newPlanDraft = newPlanDraft;
  window.deleteCurrentPlan = deleteCurrentPlan;
  window.renderPythonViewChain = renderPythonViewChain;
  window.syncVisionFrames = syncVisionFrames;
  window.renderVisionReplayPanel = renderVisionReplayPanel;
  window.renderPythonView = renderPythonViewChain;
  window.goChainStep = goChainStep;
  window.activatePyTab = activatePyTab;
  if (typeof EventBus !== 'undefined') {
    EventBus.on('replay:jump-to', function(d) { syncVisionFrames(d && d.pos != null ? d.pos : state.replayPos); });
  }
}

document.addEventListener('DOMContentLoaded', function() {
  initChainEnhancements();
});
