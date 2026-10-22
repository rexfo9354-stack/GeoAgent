/**
 * 地磁业务 · RuoYi Java 后端桥接（/dev-api/mag/*）
 * 嵌入 RuoYi plus-ui 时从 localStorage 读取 Admin-Token
 */
'use strict';

const MAG_CLIENT_ID = 'e5cd7e4891bf95d1d19206ce24a7b32e';
const PROJECT_CODE = { 1: 'proj-east', 2: 'proj-nw', 3: 'proj-demo' };
const PROJECT_ID = { 'proj-east': 1, 'proj-nw': 2, 'proj-demo': 3 };

/** 前端项目代码/数字 → 后端 Long projectId */
function resolveBackendProjectId(projectId) {
  if (projectId == null || projectId === '') return 1;
  if (typeof projectId === 'number' && Number.isFinite(projectId)) return projectId;
  if (typeof projectId === 'string' && /^\d+$/.test(projectId)) return Number(projectId);
  return PROJECT_ID[projectId] || 1;
}
const PROJECT_NAME = { 1: '华东试验场', 2: '西北管廊区', 3: '演示项目' };
const MISSION_TYPE_ZH = { mapping: '建图', recheck: '复测', gnss_denied_nav: 'GNSS', calibration: '标定' };
const MISSION_STATUS_ZH = {
  DRAFT: '草稿', PENDING_REVIEW: '待审核', APPROVED: '已通过', REJECTED: '已驳回',
  PUBLISHED: '已发布', DISPATCHING: '分发中', DISPATCHED: '已分发', EXECUTING: '执行中',
  PAUSED: '已暂停', CANCELLED: '已取消', RECOVERING: '回收中', COLLECTING: '回收中',
  COMPLETED: '已完成', ARCHIVED: '已归档', FAILED: '失败', SAMPLING: '采集中', CALIBRATING: '标定中'
};
const OBJ_TYPE_ZH = {
  project_area: '项目区域', airport_point: '机场点位', air_corridor: '空中管廊',
  restricted_zone: '禁飞区', flight_level: '高度层',   operation_route: '作业航线',
  safety_boundary: '安全边界', airway_corridor: '空中管廊',
  map_note: '地图标注'
};
const MAP_STATUS_ZH = {
  CURRENT: '当前生效', GRAY: '灰度中', DEPRECATED: '已失效', ARCHIVED: '已归档',
  PROCESSING: '生产中', DRAFT: '草稿'
};

function apiBase() {
  if (typeof location !== 'undefined' && location.port === '81') return '/dev-api';
  if (typeof location !== 'undefined' && location.port === '80') return '/prod-api';
  return '/dev-api';
}

/** 与 RuoYi VueUse useStorage('Admin-Token') 兼容（支持 JSON 引号包裹） */
function readToken() {
  try {
    var keys = ['mag_web_token', 'Admin-Token'];
    for (var i = 0; i < keys.length; i++) {
      var raw = localStorage.getItem(keys[i]);
      if (!raw) continue;
      if (raw.charAt(0) === '"' && raw.charAt(raw.length - 1) === '"') {
        try { return JSON.parse(raw); } catch (e) { /* fall through */ }
      }
      return raw;
    }
    return null;
  } catch (e) {
    return null;
  }
}

function hasToken() {
  return !!readToken();
}

function isApiHostMode() {
  return !!(window.__MAG_VUE_HOST__ || window.__MAG_EMBED__);
}

function shouldUseBackend() {
  if (isApiHostMode()) {
    return hasToken();
  }
  try {
    if (localStorage.getItem('mag-pp-use-api') === '1') return hasToken();
  } catch (e) { /* ignore */ }
  const qs = new URLSearchParams(location.search);
  if (qs.get('api') === '1' && hasToken()) return true;
  const embed = qs.get('embed') === '1';
  return embed && hasToken();
}

async function magGet(path) {
  const token = readToken();
  const res = await fetch(apiBase() + path, {
    method: 'GET',
    headers: {
      Authorization: 'Bearer ' + token,
      clientid: MAG_CLIENT_ID,
      'Content-Language': 'zh_CN'
    },
    credentials: 'same-origin'
  });
  const json = await res.json();
  if (json.code !== 200) throw new Error(json.msg || '接口异常 ' + json.code);
  return json.data;
}

async function magSend(method, path, body) {
  const token = readToken();
  const res = await fetch(apiBase() + path, {
    method: method,
    headers: {
      Authorization: 'Bearer ' + token,
      clientid: MAG_CLIENT_ID,
      'Content-Type': 'application/json;charset=UTF-8',
      'Content-Language': 'zh_CN'
    },
    credentials: 'same-origin',
    body: body == null ? undefined : JSON.stringify(body)
  });
  const json = await res.json();
  if (json.code !== 200) throw new Error(json.msg || '接口异常 ' + json.code);
  return json.data;
}

function fmtTime(v) {
  if (!v) return '—';
  return String(v).replace('T', ' ').slice(0, 19);
}

function parseGeoJsonCoords(raw) {
  if (raw == null || raw === '') return null;
  try {
    var g = typeof raw === 'string' ? JSON.parse(raw) : raw;
    if (!g) return null;
    if (g.type === 'Feature' && g.geometry) g = g.geometry;
    if (g.type === 'FeatureCollection' && g.features && g.features[0]) {
      g = g.features[0].geometry || g.features[0];
    }
    if (g.type === 'LineString' && g.coordinates && g.coordinates.length >= 2) {
      return g.coordinates.map(function (c) { return [Number(c[0]), Number(c[1])]; });
    }
    if (g.type === 'MultiLineString' && g.coordinates && g.coordinates[0]) {
      return g.coordinates[0].map(function (c) { return [Number(c[0]), Number(c[1])]; });
    }
    if (g.type === 'Polygon' && g.coordinates && g.coordinates[0] && g.coordinates[0].length >= 3) {
      return g.coordinates[0].map(function (c) { return [Number(c[0]), Number(c[1])]; });
    }
  } catch (e) { /* ignore malformed geo */ }
  return null;
}

function ringFromMission(m) {
  var ring = parseGeoJsonCoords(m.region);
  if (ring && ring.length >= 3) {
    var first = ring[0];
    var last = ring[ring.length - 1];
    if (first[0] !== last[0] || first[1] !== last[1]) ring = ring.concat([[first[0], first[1]]]);
    return ring;
  }
  return null;
}

function routeFromMission(m) {
  return parseGeoJsonCoords(m.route);
}

function hashMissionSeed(s) {
  var h = 0;
  var str = String(s || '');
  for (var i = 0; i < str.length; i++) h = ((h << 5) - h + str.charCodeAt(i)) | 0;
  return Math.abs(h);
}

function syntheticRouteForTask(task) {
  var S = typeof SPATIAL !== 'undefined' ? SPATIAL : {};
  var base = (task.projectId === 'proj-nw' && S.ROUTE_B && S.ROUTE_B.length)
    ? S.ROUTE_B
    : (S.ROUTE && S.ROUTE.length ? S.ROUTE : [[121.44, 31.20], [121.46, 31.22], [121.48, 31.24], [121.47, 31.26]]);
  var seed = hashMissionSeed((task.id || '') + ':' + (task._backendId != null ? task._backendId : ''));
  var dx = ((seed % 97) - 48) / 6000;
  var dy = (((seed >> 7) % 97) - 48) / 6000;
  var n = 5 + (seed % 8);
  var pts = [];
  for (var i = 0; i < n; i++) {
    var b = base[i % base.length];
    pts.push([b[0] + dx * (i + 1), b[1] + dy * (i + 1) + (i % 2) * 0.0015]);
  }
  return pts;
}

function syntheticRegionForRoute(route) {
  if (!route || route.length < 2) return null;
  var lons = route.map(function (c) { return c[0]; });
  var lats = route.map(function (c) { return c[1]; });
  var pad = 0.006 + (hashMissionSeed(route[0].join(',')) % 40) / 10000;
  var minLon = Math.min.apply(null, lons) - pad;
  var maxLon = Math.max.apply(null, lons) + pad;
  var minLat = Math.min.apply(null, lats) - pad;
  var maxLat = Math.max.apply(null, lats) + pad;
  return [[minLon, minLat], [maxLon, minLat], [maxLon, maxLat], [minLon, maxLat], [minLon, minLat]];
}

function applyTaskRouteOffset(route, task) {
  if (!route || route.length < 2 || !task) return route || [];
  var seed = hashMissionSeed(String(task.id || '') + ':' + (task._backendId != null ? task._backendId : ''));
  var dx = ((seed % 31) - 15) / 8000;
  var dy = (((seed >> 6) % 31) - 15) / 8000;
  return route.map(function (c, i) {
    return [Number(c[0]) + dx * (i + 1), Number(c[1]) + dy * (i + 1)];
  });
}

function resolveTaskRouteCoords(task) {
  if (!task) return [];
  var base = (task._routeCoords && task._routeCoords.length >= 2)
    ? task._routeCoords.slice()
    : syntheticRouteForTask(task);
  return applyTaskRouteOffset(base, task);
}

function resolveTaskRegionRing(task, route) {
  if (task._regionRing && task._regionRing.length >= 3) return task._regionRing;
  return syntheticRegionForRoute(route);
}

function buildTaskDetailMapOpts(task) {
  var route = resolveTaskRouteCoords(task);
  var region = resolveTaskRegionRing(task, route);
  var prog = task.progress != null ? Math.max(0, Math.min(100, Number(task.progress))) / 100 : 0.55;
  return {
    missionDetail: true,
    missionId: task.id,
    planRoute: route,
    taskTraj: route,
    taskTrajProgress: prog,
    taskRegion: region,
    trajectory: route.length > 1,
    devices: true,
    showConflict: true,
    detailGisMinimal: true
  };
}

function findTaskByIdOrCode(id) {
  if (typeof TASKS === 'undefined' || !id) return null;
  var sid = String(id);
  return TASKS.find(function (x) { return String(x.id) === sid; })
    || TASKS.find(function (x) { return String(x._backendId) === sid; })
    || TASKS.find(function (x) { return sid.indexOf(String(x.id)) >= 0 || String(x.id).indexOf(sid) >= 0; });
}

function mapMission(m) {
  var route = routeFromMission(m);
  var ring = ringFromMission(m);
  return {
    id: m.code || 'MID-' + m.id,
    type: MISSION_TYPE_ZH[m.missionType] || m.missionType || '建图',
    name: m.name || m.code,
    status: MISSION_STATUS_ZH[m.status] || m.status,
    smState: m.status,
    dev: '—',
    progress: m.progress != null ? m.progress : 0,
    time: fmtTime(m.publishTime || m.createdAt),
    region: PROJECT_NAME[m.projectId] || '—',
    waypoints: route ? route.length : 0,
    sampleRate: 100,
    magMap: null,
    projectId: PROJECT_CODE[m.projectId] || 'proj-east',
    _backendId: m.id,
    _routeCoords: route,
    _regionRing: ring
  };
}

function fmtTaskCode(code) {
  if (!code) return '—';
  return String(code).replace('-2026-', '-');
}

function mapDevice(d, ctx) {
  ctx = ctx || {};
  const taskMap = ctx.deviceTasks || {};
  const taskCode = taskMap[d.id];
  const certRow = (ctx.certByDev || {})[d.id];
  let cert = '待签发';
  if (certRow) {
    const mapped = mapDeviceCert(certRow, ctx);
    cert = mapped.status === '有效'
      ? '有效 · ' + (mapped.expire || '').slice(0, 7)
      : mapped.status;
  } else if (d.certSn) {
    cert = '有效';
  }
  return {
    id: d.sn || ('DEV-' + d.id),
    model: d.model || '—',
    smState: d.onlineStatus || d.status || 'OFFLINE',
    battery: d.battery != null ? Number(d.battery) : null,
    task: fmtTaskCode(taskCode),
    map: d.mapVersion || '—',
    fw: d.fwVersion || '—',
    signal: d.signalQuality != null ? -100 + d.signalQuality : null,
    cert: cert,
    projectId: 'proj-east',
    _backendId: d.id,
    _params: safeJson(d.params, null)
  };
}

const OBJ_COLOR = {
  project_area: '#58a6ff', airport_point: '#3fb950', air_corridor: '#3fb950',
  airway_corridor: '#3fb950', restricted_zone: '#f85149', temp_restricted_zone: '#f85149',
  geo_fence: '#f85149', military_zone: '#f85149', flight_level: '#8b949e',
  operation_route: '#d29922', safety_boundary: '#58a6ff', map_note: '#e6edf3'
};

function mapSpatial(s) {
  let geometry = { kind: 'point', coord: [121.47, 31.23] };
  if (s.geometry) {
    try {
      const g = typeof s.geometry === 'string' ? JSON.parse(s.geometry) : s.geometry;
      if (g.type === 'Point') {
        geometry = { kind: 'point', coord: g.coordinates };
        if (g.coordinates.length > 2) geometry.alt = g.coordinates[2];
      } else if (g.type === 'LineString') geometry = { kind: 'line', coords: g.coordinates };
      else if (g.type === 'Polygon') geometry = { kind: 'polygon', ring: g.coordinates[0] };
    } catch (e) { /* keep default */ }
  }
  const attrs = safeJson(s.attrs, {});
  const heading = attrs.heading != null ? Number(attrs.heading) : null;
  const bufferM = attrs.buffer_m != null ? Number(attrs.buffer_m) : (attrs.safety_radius != null ? Number(attrs.safety_radius) : null);
  return {
    id: s.code || ('SO-' + s.id),
    type: OBJ_TYPE_ZH[s.objType] || s.objType,
    objType: s.objType,
    name: s.name,
    color: OBJ_COLOR[s.objType] || '#58a6ff',
    checked: s.status !== 'hidden' && s.status !== 'deleted',
    geometry: geometry,
    coords: s.description || s.name,
    creator: s.createdBy || 'admin',
    updated: fmtTime(s.updatedAt),
    validFrom: s.validFrom ? String(s.validFrom).slice(0, 10) : null,
    validTo: s.validTo ? String(s.validTo).slice(0, 10) : null,
    altMin: s.altitudeMin != null ? Number(s.altitudeMin) : null,
    altMax: s.altitudeMax != null ? Number(s.altitudeMax) : null,
    version: s.version || 1,
    status: s.status || 'active',
    projectId: PROJECT_CODE[s.projectId] || 'proj-east',
    expAreaId: attrs.exp_area_id || null,
    heading: heading,
    bufferM: bufferM,
    widthM: attrs.width != null ? Number(attrs.width) : null,
    note: attrs.text || null,
    waypointCount: attrs.waypoint_count != null ? Number(attrs.waypoint_count) : null,
    reason: attrs.restrict_level || attrs.boundary_type || null,
    _attrs: attrs,
    _backendId: s.id
  };
}

function geometryToGeoJson(g) {
  if (!g) return null;
  if (g.kind === 'point') return { type: 'Point', coordinates: g.coord };
  if (g.kind === 'line') return { type: 'LineString', coordinates: g.coords || [] };
  if (g.kind === 'polygon') return { type: 'Polygon', coordinates: [g.ring || []] };
  return null;
}

function gisObjToBackendBody(o) {
  const attrs = Object.assign({}, o._attrs || {});
  if (o.expAreaId) attrs.exp_area_id = o.expAreaId;
  if (o.heading != null) attrs.heading = o.heading;
  if (o.bufferM != null) attrs.buffer_m = o.bufferM;
  if (o.waypointCount != null) attrs.waypoint_count = o.waypointCount;
  if (o.widthM != null) attrs.width = o.widthM;
  if (o.note) attrs.text = o.note;
  if (attrs.text == null && o._attrs && o._attrs.text) attrs.text = o._attrs.text;
  const geo = geometryToGeoJson(o.geometry);
  const actor = (typeof ROLES !== 'undefined' && typeof state !== 'undefined') ? ROLES[state.roleIdx].name : 'admin';
  return {
    id: o._backendId,
    objType: o.objType,
    projectId: resolveBackendProjectId(o.projectId),
    name: o.name,
    code: o.id,
    description: o.coords || o.note || o.name,
    geometry: geo ? JSON.stringify(geo) : null,
    altitudeMin: o.altMin,
    altitudeMax: o.altMax,
    attrs: JSON.stringify(attrs),
    status: o.checked === false ? 'hidden' : (o.status || 'active'),
    version: o.version,
    validFrom: o.validFrom || null,
    validTo: o.validTo || null,
    createdBy: o.creator || actor,
    updatedBy: actor
  };
}

function applyGisHierarchy(tree) {
  if (!tree || !tree.length || typeof window === 'undefined') return;
  if (typeof window.applyGisHierarchyFromBackend === 'function') {
    window.applyGisHierarchyFromBackend(tree);
  }
}

function applySpatialList(rows) {
  if (!Array.isArray(rows) || typeof GIS_OBJECTS === 'undefined') return;
  GIS_OBJECTS.length = 0;
  rows.forEach(function (s) { GIS_OBJECTS.push(mapSpatial(s)); });
  syncSpatialLayersFromBackend();
}

function askSpatialMeta(kind) {
  if (kind === 'note') {
    var text = window.prompt('标注文字，确认后写入数据库', '标注');
    if (text == null) return null;
    text = String(text).trim() || '标注';
    return { objType: 'map_note', name: text.slice(0, 128), altMin: 0, altMax: 30, note: text };
  }
  var presets = {
    point: ['airport_point', '新起降点', '0', '5'],
    line: ['operation_route', '新作业航线', '50', '120', '30'],
    poly: ['restricted_zone', '新管制区', '0', '1000']
  };
  var p = presets[kind] || presets.poly;
  var hint = kind === 'line' ? '名称,高度下限,高度上限,走廊宽度(米)' : '名称,高度下限(米),高度上限(米)';
  var raw = window.prompt(hint + '，确认后写入数据库', kind === 'line' ? (p[1] + ',' + p[2] + ',' + p[3] + ',' + p[4]) : (p[1] + ',' + p[2] + ',' + p[3]));
  if (raw == null) return null;
  var parts = String(raw).split(',');
  var altMin = Number(parts[1]);
  var altMax = Number(parts[2]);
  var meta = {
    objType: p[0],
    name: (parts[0] || p[1]).trim().slice(0, 128) || p[1],
    altMin: isFinite(altMin) ? altMin : Number(p[2]),
    altMax: isFinite(altMax) ? altMax : Number(p[3])
  };
  if (kind === 'line') {
    var width = Number(parts[3]);
    meta.widthM = isFinite(width) && width > 0 ? width : 30;
  }
  return meta;
}

/** 新建空间对象并 POST /mag/spatial。meta 省略时弹出名称和高度。 */
async function createSpatialFromDraw(kind, geometry, meta) {
  if (!shouldUseBackend()) {
    throw new Error('未登录，无法入库');
  }
  if (!geometry) throw new Error('没有几何');
  var info = meta || askSpatialMeta(kind);
  if (!info) {
    var cancel = new Error('已取消');
    cancel.code = 'cancel';
    throw cancel;
  }
  var code = 'DR-' + Date.now();
  var o = {
    id: code,
    objType: info.objType,
    name: info.name,
    geometry: geometry,
    altMin: info.altMin,
    altMax: info.altMax,
    widthM: info.widthM,
    note: info.note || null,
    projectId: (typeof state !== 'undefined' && state.projectId) ? state.projectId : 'proj-east',
    checked: true,
    status: 'active',
    coords: info.note || info.name,
    creator: (typeof ROLES !== 'undefined' && typeof state !== 'undefined') ? ROLES[state.roleIdx].name : 'admin',
    _attrs: {}
  };
  if (info.note) o._attrs.text = info.note;
  if (info.widthM != null) o._attrs.width = info.widthM;
  var created = await saveSpatial(o);
  if (created && created.id) o._backendId = created.id;
  return o;
}

async function fetchSpatialList(projectId) {
  let path = '/mag/spatial/list?pageNum=1&pageSize=500';
  if (projectId) path += '&projectId=' + encodeURIComponent(projectId);
  const list = await magGet(path);
  const rows = (list && list.rows) || list || [];
  applySpatialList(rows);
  return rows;
}

/** 同一接口进行中/刚完成时合并请求，避免 mount + switchView 重复打后端 */
var _inflight = {};
var _recentDone = {};

function dedupeFetch(key, ttlMs, fn) {
  if (_inflight[key]) return _inflight[key];
  var now = Date.now();
  if (_recentDone[key] && now - _recentDone[key].at < ttlMs) {
    return Promise.resolve(_recentDone[key].data);
  }
  var p = Promise.resolve().then(fn).then(function (data) {
    _recentDone[key] = { at: Date.now(), data: data };
    return data;
  }).finally(function () {
    delete _inflight[key];
  });
  _inflight[key] = p;
  return p;
}

async function fetchGisBootstrap() {
  return dedupeFetch('gis/bootstrap', 1500, async function () {
  try {
    const data = await magGet('/mag/gis/bootstrap');
    if (data.hierarchy) applyGisHierarchy(data.hierarchy);
    if (data.spatials) applySpatialList(data.spatials);
    return data;
  } catch (e) {
    /* 旧版后端无 /mag/gis/bootstrap 时降级：spatial/list + bootstrap */
    console.warn('[MagApi] /mag/gis/bootstrap 不可用，降级 spatial/list', e.message || e);
    var spatials = [];
    try {
      var list = await magGet('/mag/spatial/list?pageNum=1&pageSize=500');
      spatials = (list && list.rows) || [];
    } catch (e2) {
      var boot = await magGet('/mag/bootstrap');
      spatials = (boot && boot.spatials) || [];
    }
    applySpatialList(spatials);
    return { spatials: spatials, hierarchy: null, _fallback: true };
  }
  });
}

function applyGisTypeCatalogVo(vo) {
  if (!vo || !vo.catalog) return false;
  window.GIS_TYPE_CATALOG = vo.catalog.map(function (cat) {
    return {
      id: cat.id,
      name: cat.name,
      icon: cat.icon,
      types: (cat.types || []).map(function (t) {
        return {
          objType: t.objType,
          label: t.label,
          geom: t.geom,
          demo: !!t.demo,
          color: t.color,
          instanceCount: t.instanceCount != null ? t.instanceCount : 0
        };
      })
    };
  });
  window.GIS_RESTRICT_OBJ_TYPES = vo.restrictObjTypes || [];
  window.__GIS_CATALOG_STATS__ = {
    categories: vo.categories,
    total: vo.total,
    demo: vo.demo
  };
  window.__GIS_CATALOG_FROM_BACKEND__ = true;
  if (typeof state !== 'undefined') {
    state.gisCatalogExpanded = {};
    window.GIS_TYPE_CATALOG.forEach(function (c) { state.gisCatalogExpanded[c.id] = true; });
  }
  return true;
}

async function fetchGisTypeCatalog(silent) {
  if (!hasToken()) {
    if (!silent && typeof toast === 'function') toast('未登录，无法加载后端类型字典', 'warn');
    return null;
  }
  try {
    var projectId = typeof state !== 'undefined' && state.projectId ? PROJECT_ID[state.projectId] : null;
    var q = projectId ? '?projectId=' + projectId : '';
    var vo = await magGet('/mag/gis/types' + q);
    if (applyGisTypeCatalogVo(vo)) return vo;
    return null;
  } catch (e) {
    if (!silent) {
      console.warn('[MagApi] fetchGisTypeCatalog failed', e);
      if (typeof toast === 'function') toast('类型字典加载失败：' + (e.message || e), 'err');
    }
    return null;
  }
}

/** GIS 类型字典独立页：拉取 /mag/gis/types 并渲染 */
async function loadGisTypeCatalogPage() {
  if (typeof setupGisCatalogPageUi === 'function') setupGisCatalogPageUi();
  var root = document.getElementById('gisTypeCatalogPageRoot');
  if (root) {
    root.innerHTML = '<p class="empty-tip" style="padding:24px;color:var(--muted)">正在从后端加载类型字典…</p>';
  }
  var vo = await fetchGisTypeCatalog(true);
  if (vo) {
    if (typeof updateGisCatalogPageHeader === 'function') updateGisCatalogPageHeader(vo, true);
    if (typeof renderGisTypeCatalogPage === 'function') renderGisTypeCatalogPage();
    return vo;
  }
  window.__GIS_CATALOG_FROM_BACKEND__ = false;
  if (typeof updateGisCatalogPageHeader === 'function') {
    updateGisCatalogPageHeader(typeof getGisCatalogStats === 'function' ? getGisCatalogStats() : null, false);
  }
  if (typeof toast === 'function') {
    toast('后端类型字典不可用，已回退本地静态数据（请执行 sql/patch-gis-type-catalog-columns.sql 并重启 Java）', 'warn');
  }
  if (typeof renderGisTypeCatalogPage === 'function') renderGisTypeCatalogPage();
  return null;
}

function refreshGisUiAfterLoad() {
  if (typeof state !== 'undefined') state._magBackend = true;
  if (typeof initGisTypeCatalog === 'function') initGisTypeCatalog();
  if (typeof initGisVersions === 'function') initGisVersions();
  if (typeof renderGisTree === 'function') renderGisTree();
  if (typeof updateGisAreaBreadcrumb === 'function') updateGisAreaBreadcrumb();
  if (typeof syncGisViewMode === 'function') {
    syncGisViewMode();
  } else if (typeof drawMap === 'function') {
    drawMap('gisMap', { editable: true, showConflict: true });
  }
  requestAnimationFrame(function () {
    window._olMaps && window._olMaps.gisMap && window._olMaps.gisMap.map && window._olMaps.gisMap.map.updateSize();
  });
}

async function loadBackendGis() {
  if (!shouldUseBackend()) {
    refreshGisUiAfterLoad();
    return null;
  }
  try {
    var data = await fetchGisBootstrap();
    await fetchGisTypeCatalog(true);
    refreshGisUiAfterLoad();
    return data;
  } catch (e) {
    console.warn('[MagApi] loadBackendGis failed', e);
    await fetchGisTypeCatalog(true);
    refreshGisUiAfterLoad();
    return null;
  }
}

async function saveSpatial(o) {
  const body = gisObjToBackendBody(o);
  if (o._backendId) {
    const saved = await magSend('PUT', '/mag/spatial', body);
    if (saved && saved.version) o.version = saved.version;
    return saved;
  }
  const created = await magSend('POST', '/mag/spatial', body);
  if (created && created.id) {
    o._backendId = created.id;
    if (created.version) o.version = created.version;
  }
  return created;
}

async function hideSpatial(o) {
  if (!o._backendId) {
    o.checked = false;
    o.status = 'hidden';
    return null;
  }
  await magSend('POST', '/mag/spatial/' + o._backendId + '/hide');
  o.checked = false;
  o.status = 'hidden';
  return true;
}

async function deleteSpatial(o) {
  if (!o._backendId) return null;
  await magSend('DELETE', '/mag/spatial/' + o._backendId);
  return true;
}

async function fetchSpatialAudits(backendId) {
  if (!backendId) return [];
  return await magGet('/mag/spatial/' + backendId + '/audits');
}

function applySpatialAuditsToVersions(objectCode, audits) {
  if (typeof GIS_VERSIONS === 'undefined' || !audits || !audits.length) return;
  GIS_VERSIONS[objectCode] = audits.map(function (a) {
    var snap = safeJson(a.newSnapshot, null);
    var note = a.action || 'update';
    return {
      version: a.version,
      date: fmtTime(a.createdAt).slice(0, 10),
      user: a.operator || '—',
      note: note,
      snapshot: snap ? {
        name: snap.name,
        coords: snap.description,
        geometry: mapSpatial(snap).geometry,
        validTo: snap.validTo ? String(snap.validTo).slice(0, 10) : null
      } : {}
    };
  });
}

function mapMapProduct(p) {
  return {
    id: p.mapCode || ('MAG-' + p.id),
    name: p.name,
    ver: p.version,
    alt: '100m',
    res: (p.resolutionM != null ? p.resolutionM : 5) + 'm',
    expire: p.validTo ? String(p.validTo).slice(0, 10) : '—',
    sm3State: p.status,
    status: MAP_STATUS_ZH[p.status] || p.status,
    sigma: p.uncertaintyM != null ? p.uncertaintyM + ' nT' : '—',
    drift: '—',
    coverageRatio: p.coverageRatio != null ? Number(p.coverageRatio) * 100 : 0,
    projectId: PROJECT_CODE[p.projectId] || 'proj-east',
    _backendId: p.id
  };
}

function mapAlarm(a) {
  const levelMap = { critical: '严重', warning: '警告', info: '信息' };
  return {
    id: a.id,
    level: levelMap[a.level] || a.level || '信息',
    time: fmtTime(a.createdAt),
    msg: a.message,
    dev: a.source || '—',
    resolved: a.status === 'closed' || a.status === 'resolved' || a.status === 'acknowledged',
    projectId: 'proj-east',
    _backendId: a.id,
    _status: a.status
  };
}

// ========== 生产队列 / 标定系数 / 网关 / 传输（后端 prod_job/calib_coeff/gw_connection/transfer_job）==========
function fmtBytes(b) {
  if (b == null || b <= 0) return '—';
  const mb = b / (1024 * 1024);
  return mb >= 1024 ? (mb / 1024).toFixed(2) + ' GB' : mb.toFixed(1) + ' MB';
}

function fmtRate(bps) {
  if (!bps || bps <= 0) return '—';
  return (bps / 1024 / 1024).toFixed(1) + ' MB/s';
}

function priLabel(n) {
  if (n == null) return '—';
  return n <= 2 ? '高' : (n <= 5 ? '中' : '低');
}

function nodeLabel(nodeId) {
  if (nodeId == null) return '—';
  return 'GPU-' + String(nodeId % 100).padStart(2, '0');
}

function mapProdJob(p, deviceCtx) {
  return {
    id: p.sourceBatch || ('PROD-' + String(p.id)),
    src: p.sourceBatch || '—',
    pri: priLabel(p.priority),
    node: nodeLabel(p.nodeId),
    progress: p.progress != null ? p.progress : 0,
    smState: p.status,
    time: fmtTime(p.createdAt),
    projectId: 'proj-1',
    missionCode: deviceCtx.misCode[p.missionId] || '—',
    _backendId: p.id
  };
}

function mapCalibCoeff(c, ctx) {
  return {
    id: 'CC-' + String(c.id),
    deviceId: ctx.devSn[c.deviceId] || ('DEV-' + c.deviceId),
    version: c.version || '—',
    status: c.status,
    method: c.method || '—',
    residualRms: c.residualRms != null ? Number(c.residualRms) : null,
    maxResidual: c.maxResidual != null ? Number(c.maxResidual) : null,
    validTo: c.validTo ? String(c.validTo).slice(0, 10) : '—',
    validFrom: c.validFrom ? String(c.validFrom).slice(0, 10) : '—',
    missionId: ctx.misCode[c.missionId] || '—',
    projectId: 'proj-1',
    _backendId: c.id
  };
}

function mapGwConnection(g, ctx) {
  return {
    sn: ctx.devSn[g.deviceId] || ('DEV-' + g.deviceId),
    smState: g.status,
    proto: g.proto || '—',
    session: g.sessionId || '—',
    rate: fmtRate(g.rateBps),
    cache: fmtBytes(g.cacheBytes),
    _backendId: g.id
  };
}

const TRANSFER_STATUS_ZH = {
  waiting: '等待网络', pending: '等待网络', transferring: '传输中', running: '传输中',
  complete: '已完成', failed: '失败', failed_retry: '失败重试'
};
const TRANSFER_TYPE_ZH = {
  resume: '断点续传', offline: '离线补传', mirror: '镜像回传'
};

function mapTransferJob(t, ctx) {
  return {
    id: t.jobCode,
    dev: ctx.devSn[t.deviceId] || ('DEV-' + t.deviceId),
    task: ctx.misCode[t.missionId] || '—',
    type: TRANSFER_TYPE_ZH[t.transferType] || t.transferType || '—',
    progress: t.progress != null ? t.progress : 0,
    chunks: (t.doneChunks != null ? t.doneChunks : 0) + '/' + (t.totalChunks != null ? t.totalChunks : 0),
    status: TRANSFER_STATUS_ZH[t.status] || t.status,
    _backendId: t.id
  };
}

function mapDeviceCert(c, ctx) {
  let status = '有效';
  if (c.status === 'revoked') status = '已吊销';
  else if (c.notAfter) {
    const days = Math.floor((new Date(c.notAfter) - Date.now()) / 86400000);
    if (days < 90) status = '即将过期';
  }
  return {
    dev: ctx.devSn[c.deviceId] || ('DEV-' + c.deviceId),
    sn: c.certSn || '—',
    issue: (c.notBefore || '').slice(0, 10),
    expire: (c.notAfter || '').slice(0, 10),
    status: status,
    _backendId: c.id
  };
}

function mapDeviceGroup(g) {
  return {
    name: g.name,
    members: g.members || [],
    desc: g.description || '—',
    _backendId: g.id
  };
}

async function registerDevice(d) {
  return magSend('POST', '/mag/device', d);
}

async function updateDevice(d) {
  return magSend('PUT', '/mag/device', d);
}

async function deleteDevice(id) {
  return magSend('DELETE', '/mag/device/' + id);
}

function buildDeviceCtx(data) {
  const devSn = {};
  (data.devices || []).forEach(function (d) { devSn[d.id] = d.sn; });
  const certByDev = {};
  (data.certs || data.deviceCerts || []).forEach(function (c) { certByDev[c.deviceId] = c; });
  const misCode = Object.assign({}, data.missionCodes || {});
  if (typeof TASKS !== 'undefined') {
    TASKS.forEach(function (t) {
      if (t._backendId) misCode[t._backendId] = t.id;
    });
  }
  return {
    devSn: devSn,
    misCode: misCode,
    deviceTasks: data.deviceTasks || {},
    certByDev: certByDev
  };
}

function applyDeviceBootstrap(data) {
  if (!data) return null;
  const keepDev = typeof state !== 'undefined' ? state.selectedDev : null;
  const ctx = buildDeviceCtx(data);
  if (data.devices && typeof DEVICES !== 'undefined') {
    DEVICES.length = 0;
    data.devices.forEach(function (d) { DEVICES.push(mapDevice(d, ctx)); });
    if (DEVICES.length && typeof state !== 'undefined') {
      state.selectedDev = keepDev && DEVICES.some(function (x) { return x.id === keepDev; })
        ? keepDev : DEVICES[0].id;
    }
  }
  if (data.certs && typeof DEV_CERTS !== 'undefined') {
    DEV_CERTS.length = 0;
    data.certs.forEach(function (c) { DEV_CERTS.push(mapDeviceCert(c, ctx)); });
  }
  if ((data.groups || data.deviceGroups) && typeof DEV_GROUPS !== 'undefined') {
    DEV_GROUPS.length = 0;
    (data.groups || data.deviceGroups).forEach(function (g) { DEV_GROUPS.push(mapDeviceGroup(g)); });
  }
  if (data.transferJobs && typeof GW_TRANSFERS !== 'undefined') {
    GW_TRANSFERS.length = 0;
    data.transferJobs.forEach(function (t) { GW_TRANSFERS.push(mapTransferJob(t, ctx)); });
  }
  if (data.calibCoeffs && typeof CALIB_COEFFS !== 'undefined') {
    CALIB_COEFFS.length = 0;
    data.calibCoeffs.forEach(function (c) { CALIB_COEFFS.push(mapCalibCoeff(c, ctx)); });
  }
  if (typeof state !== 'undefined') state._magBackend = true;
  return data;
}

function refreshDevicesUi() {
  if (typeof renderDevices === 'function') renderDevices();
  if (typeof renderDevDetail === 'function') renderDevDetail();
  var activeTab = document.querySelector('#devTabs .tab.active');
  if (activeTab && activeTab.dataset.dt && activeTab.dataset.dt !== 'list' && typeof renderDevAlt === 'function') {
    renderDevAlt(activeTab.dataset.dt);
  }
}

async function fetchDeviceBootstrap() {
  return magGet('/mag/device/bootstrap');
}

async function loadBackendDevices() {
  if (!shouldUseBackend()) {
    refreshDevicesUi();
    return null;
  }
  return dedupeFetch('device/bootstrap', 1500, async function () {
    try {
      var data = await fetchDeviceBootstrap();
      applyDeviceBootstrap(data);
      refreshDevicesUi();
      return data;
    } catch (e) {
      console.warn('[MagApi] loadBackendDevices failed', e);
      refreshDevicesUi();
      return null;
    }
  });
}

async function revokeCert(id, reason) {
  return magSend('POST', '/mag/cert/' + id + '/revoke', { reason: reason || null });
}

async function createGroup(g) {
  return magSend('POST', '/mag/group', g);
}

// ========== 磁图覆盖格点（后端 mag_coverage_cell 真数据，优先于 biz-spatial mock）==========
const BACKEND_COVERAGE = {};

function fmtSigma(v) {
  return v == null ? '—' : Number(v).toFixed(1) + ' nT';
}

function buildBackendCoverage(mapProducts, coverageCells) {
  for (const key of Object.keys(BACKEND_COVERAGE)) delete BACKEND_COVERAGE[key];
  const list = (mapProducts || []).map(mapMapProduct);
  const cellsByMap = {};
  (coverageCells || []).forEach(function (c) {
    if (!cellsByMap[c.magMapId]) cellsByMap[c.magMapId] = [];
    cellsByMap[c.magMapId].push(c);
  });
  Object.keys(cellsByMap).forEach(function (mid) {
    const prod = list.find(function (p) { return p._backendId === Number(mid); });
    if (!prod) return;
    const cells = cellsByMap[mid]
      .slice()
      .sort(function (a, b) { return (a.cellX - b.cellX) || (a.cellY - b.cellY); })
      .map(function (c) {
        return {
          i: c.cellX, j: c.cellY,
          covered: !!c.covered,
          sigma: c.covered ? fmtSigma(c.sigmaNt) : '—',
          ring: [
            [Number(c.lonMin), Number(c.latMin)],
            [Number(c.lonMax), Number(c.latMin)],
            [Number(c.lonMax), Number(c.latMax)],
            [Number(c.lonMin), Number(c.latMax)],
            [Number(c.lonMin), Number(c.latMin)]
          ]
        };
      });
    const coveredCount = cells.filter(function (x) { return x.covered; }).length;
    BACKEND_COVERAGE[prod.id] = {
      productId: prod.id,
      ver: prod.ver,
      alt: prod.alt,
      res: prod.res,
      ratio: cells.length ? coveredCount / cells.length : 0,
      cells: cells
    };
  });
}

function getCoverageWithBackend(productId) {
  if (productId && BACKEND_COVERAGE[productId]) return BACKEND_COVERAGE[productId];
  if (typeof window.__mockGetCoverageForMag === 'function') {
    return window.__mockGetCoverageForMag(productId);
  }
  return null;
}

function applyBackendCoverage(mapProducts, coverageCells) {
  buildBackendCoverage(mapProducts, coverageCells);
  if (!window.__mockGetCoverageForMag && typeof window.getCoverageForMag === 'function') {
    window.__mockGetCoverageForMag = window.getCoverageForMag;
  }
  if (Object.keys(BACKEND_COVERAGE).length) {
    window.getCoverageForMag = getCoverageWithBackend;
  }
}

async function hydrateAppData() {
  return dedupeFetch('bootstrap', 2000, async function () {
  const data = await magGet('/mag/bootstrap');
  const keepDev = typeof state !== 'undefined' ? state.selectedDev : null;
  if (typeof TASKS !== 'undefined') {
    TASKS.length = 0;
    (data.missions || []).forEach(function (m) { TASKS.push(mapMission(m)); });
  }
  if (typeof DEVICES !== 'undefined') {
    const devCtx = buildDeviceCtx(data);
    DEVICES.length = 0;
    (data.devices || []).forEach(function (d) { DEVICES.push(mapDevice(d, devCtx)); });
    if (DEVICES.length && typeof state !== 'undefined') {
      state.selectedDev = keepDev && DEVICES.some(function (x) { return x.id === keepDev; })
        ? keepDev : DEVICES[0].id;
    }
  }
  if (typeof GIS_OBJECTS !== 'undefined') {
    GIS_OBJECTS.length = 0;
    (data.spatials || []).forEach(function (s) { GIS_OBJECTS.push(mapSpatial(s)); });
  }
  if (typeof MAG_PRODUCTS !== 'undefined') {
    MAG_PRODUCTS.length = 0;
    (data.mapProducts || []).forEach(function (p) { MAG_PRODUCTS.push(mapMapProduct(p)); });
  }
  if (typeof ALERTS !== 'undefined') {
    ALERTS.length = 0;
    (data.alarms || []).forEach(function (a) { ALERTS.push(mapAlarm(a)); });
  }
  applyBackendCoverage(data.mapProducts, data.coverageCells);

  const devSn = {};
  (data.devices || []).forEach(function (d) { devSn[d.id] = d.sn; });
  const misCode = {};
  (data.missions || []).forEach(function (m) { misCode[m.id] = m.code; });
  const ctx = { devSn: devSn, misCode: misCode };

  if (typeof PROD_QUEUE !== 'undefined') {
    PROD_QUEUE.length = 0;
    (data.prodJobs || []).forEach(function (p) { PROD_QUEUE.push(mapProdJob(p, ctx)); });
  }
  if (typeof CALIB_COEFFS !== 'undefined') {
    CALIB_COEFFS.length = 0;
    (data.calibCoeffs || []).forEach(function (c) { CALIB_COEFFS.push(mapCalibCoeff(c, ctx)); });
  }
  if (typeof GW_CONNECTIONS !== 'undefined') {
    GW_CONNECTIONS.length = 0;
    (data.gwConnections || []).forEach(function (g) { GW_CONNECTIONS.push(mapGwConnection(g, ctx)); });
  }
  if (typeof GW_TRANSFERS !== 'undefined') {
    GW_TRANSFERS.length = 0;
    (data.transferJobs || []).forEach(function (t) { GW_TRANSFERS.push(mapTransferJob(t, ctx)); });
  }
  if (typeof DEV_CERTS !== 'undefined') {
    DEV_CERTS.length = 0;
    (data.deviceCerts || []).forEach(function (c) { DEV_CERTS.push(mapDeviceCert(c, ctx)); });
  }
  if (typeof DEV_GROUPS !== 'undefined') {
    DEV_GROUPS.length = 0;
    (data.deviceGroups || []).forEach(function (g) { DEV_GROUPS.push(mapDeviceGroup(g)); });
  }
  if (data.plans && data.plans.length) {
    applyPlanList(data.plans);
  }
  syncSpatialLayersFromBackend();
  return data;
  });
}

/** 规划列表（航线规划页左侧 list） */
function applyPlanList(plans) {
  window.PLAN_LIST = (plans || []).map(mapPlanRow);
}

function syncSpatialLayersFromBackend() {
  if (typeof GIS_OBJECTS === 'undefined' || typeof SPATIAL === 'undefined') return;
  GIS_OBJECTS.forEach(function (o) {
    if (!o.geometry) return;
    if (o.objType === 'restricted_zone' && o.geometry.ring) {
      SPATIAL.NFZ_EAST = o.geometry.ring;
    }
    if (o.objType === 'operation_route' && o.geometry.coords) {
      if (!window.__PLAN_ROUTE_ACTIVE__) SPATIAL.ROUTE = o.geometry.coords;
    }
    if (o.objType === 'project_area' && o.geometry.ring) {
      SPATIAL.REGION_EAST = o.geometry.ring;
    }
  });
}

function applyPlanRouteToSpatial(routeJson) {
  const geo = safeJson(routeJson, null);
  if (!geo || !geo.coordinates || !geo.coordinates.length) return;
  window.__PLAN_ROUTE__ = geo.coordinates;
  window.__PLAN_ROUTE_ACTIVE__ = true;
  if (typeof SPATIAL !== 'undefined') SPATIAL.ROUTE = geo.coordinates;
}

// ========== 航线规划（后端 mission_plan）==========
const PLAN_TYPE_ZH = { mapping: '建图任务', recheck: '复测任务', gnss_denied_nav: 'GNSS 拒止导航任务', calibration: '载体磁标定任务' };
const PLAN_TYPE_CODE = { '建图任务': 'mapping', '复测任务': 'recheck', 'GNSS 拒止导航任务': 'gnss_denied_nav', '载体磁标定任务': 'calibration' };

function safeJson(v, def) {
  if (v == null) return def;
  try { return typeof v === 'string' ? JSON.parse(v) : v; } catch (e) { return def; }
}

function mapPlanToDraft(p) {
  const sensors = Object.assign({ mag: true, imu: true, gnss: true, camera: false }, safeJson(p.sensorsJson, {}));
  const draft = {
    _backendId: p.id,
    name: p.planName || '未命名规划',
    type: PLAN_TYPE_ZH[p.missionType] || p.missionType || '建图任务',
    pattern: p.scanPattern || 'grid',
    waypoints: p.waypoints != null ? Number(p.waypoints) : 0,
    sampleRate: p.sampleRateHz != null ? Number(p.sampleRateHz) : 100,
    altitude: p.heightLayer || '100m',
    overlap: p.overlapPct != null ? Number(p.overlapPct) : 30,
    speed: p.speedMs != null ? Number(p.speedMs) : 8,
    sensors: sensors,
    routeValid: !!p.routeValid,
    conflict: !!p.nfzConflict,
    validation: safeJson(p.validationJson, null),
    status: p.status || 'DRAFT',
    missionId: p.missionId || null,
    projectId: p.projectId || 1,
    routeJson: p.routeJson || null,
    regionsJson: p.regionsJson || null
  };
  if (p.routeJson) applyPlanRouteToSpatial(p.routeJson);
  applyPlanRegionsToWindow(p.regionsJson);
  return draft;
}

function applyPlanRegionsToWindow(regionsJson) {
  var regions = safeJson(regionsJson, []);
  window.__PLAN_GIS__ = Array.isArray(regions) ? regions : [];
}

function buildRouteCoords(d) {
  const n = Math.max(d.waypoints != null ? Number(d.waypoints) : 12, 4);
  const baseLon = [121.44, 117.28, 116.40][(d.projectId || 1) - 1] || 121.44;
  const baseLat = [31.22, 32.06, 39.90][(d.projectId || 1) - 1] || 31.22;
  const stepLon = 0.0015, stepLat = 0.0018;
  const rows = Math.max(1, Math.round(Math.sqrt(n)));
  const coords = [];
  for (let i = 0; i < n; i++) {
    const r = Math.floor(i / rows), c = i % rows;
    const lat = baseLat + (r % 2 ? (rows - 1 - c) * stepLat : c * stepLat);
    coords.push([+(baseLon + r * stepLon).toFixed(6), +lat.toFixed(6)]);
  }
  return coords;
}

/** 优先使用地图/草稿中已有航线，避免保存时覆盖手工编辑 */
function getRouteCoords(d) {
  if (window.__PLAN_ROUTE__ && window.__PLAN_ROUTE__.length >= 2) {
    return window.__PLAN_ROUTE__.map(function (c) {
      return [Number(c[0]), Number(c[1])];
    });
  }
  const geo = safeJson(d.routeJson, null);
  if (geo && geo.coordinates && geo.coordinates.length >= 2) {
    return geo.coordinates.map(function (c) { return [Number(c[0]), Number(c[1])]; });
  }
  return buildRouteCoords(d);
}

function computeRouteStats(coords, speedMs) {
  coords = coords || [];
  var lenKm = 0;
  for (var i = 1; i < coords.length; i++) {
    var a = coords[i - 1], b = coords[i];
    var dLon = (b[0] - a[0]) * 111320 * Math.cos(((a[1] + b[1]) / 2) * Math.PI / 180);
    var dLat = (b[1] - a[1]) * 110540;
    lenKm += Math.sqrt(dLon * dLon + dLat * dLat) / 1000;
  }
  var spd = speedMs != null && speedMs > 0 ? speedMs : 8;
  var durationMin = lenKm > 0 ? Math.ceil((lenKm * 1000 / spd) / 60) : 0;
  return { waypoints: coords.length, lengthKm: lenKm, durationMin: durationMin };
}

function planPayload(d) {
  const v = d.validation || { coord: !!d.routeValid, nfz: !d.conflict, clearance: d.overlap >= 20 };
  const coords = getRouteCoords(d);
  const stats = computeRouteStats(coords, d.speed);
  return {
    planName: d.name,
    missionType: PLAN_TYPE_CODE[d.type] || 'mapping',
    scanPattern: d.pattern,
    heightLayer: d.altitude,
    overlapPct: Number(d.overlap) || 0,
    sampleRateHz: Number(d.sampleRate) || 0,
    speedMs: Number(d.speed) || 0,
    sensorsJson: JSON.stringify(d.sensors || {}),
    waypoints: stats.waypoints,
    routeJson: JSON.stringify({ type: 'LineString', coordinates: coords }),
    regionsJson: JSON.stringify((typeof window !== 'undefined' && window.__PLAN_GIS__) ? window.__PLAN_GIS__ : (d.regions || [])),
    nfzConflict: !!d.conflict,
    routeValid: !!d.routeValid,
    validationJson: JSON.stringify(v),
    status: d.status === 'SUBMITTED' ? 'SUBMITTED' : 'DRAFT',
    projectId: resolveBackendProjectId(d.projectId)
  };
}

async function fetchPlanDraft() {
  const pick = await magGet('/mag/plan/latest');
  return pick ? mapPlanToDraft(pick) : null;
}

async function fetchPlanById(id) {
  const p = await magGet('/mag/plan/' + id);
  return p ? mapPlanToDraft(p) : null;
}

async function savePlanDraft(d) {
  const payload = planPayload(Object.assign({}, d, { projectId: resolveBackendProjectId(d.projectId) }));
  if (d._backendId) {
    payload.id = d._backendId;
    await magSend('PUT', '/mag/plan', payload);
    return { id: d._backendId };
  }
  const created = await magSend('POST', '/mag/plan', payload);
  if (created && created.routeJson) applyPlanRouteToSpatial(created.routeJson);
  return created;
}

async function validatePlan(id) {
  return magSend('POST', '/mag/plan/' + id + '/validate', {});
}

async function generatePlanRoute(id) {
  const p = await magSend('POST', '/mag/plan/' + id + '/generate-route', {});
  if (p && p.routeJson) applyPlanRouteToSpatial(p.routeJson);
  return p;
}

async function submitPlan(d) {
  if (!d._backendId) {
    const created = await savePlanDraft(d);
    d._backendId = created.id;
  }
  return magSend('POST', '/mag/plan/' + d._backendId + '/submit');
}

function mapPlanRow(p) {
  return {
    id: p.id,
    name: p.planName,
    type: PLAN_TYPE_ZH[p.missionType] || p.missionType,
    pattern: p.scanPattern,
    status: p.status,
    wp: p.waypoints,
    updated: fmtTime(p.updatedAt),
    missionId: p.missionId || null,
    routeValid: !!p.routeValid,
    conflict: !!p.nfzConflict
  };
}

async function listPlansRaw() {
  const list = await magGet('/mag/plan/list?pageNum=1&pageSize=200');
  return ((list && list.rows) || []).map(mapPlanRow);
}

async function deletePlan(id) {
  return magSend('DELETE', '/mag/plan/' + id);
}

/** 飞行任务列表（任务页 /task） */
async function fetchMissionList() {
  const list = await magGet('/mag/mission/list?pageNum=1&pageSize=500');
  const rows = (list && list.rows) || [];
  if (rows.length && typeof TASKS !== 'undefined') {
    TASKS.length = 0;
    rows.forEach(function (m) { TASKS.push(mapMission(m)); });
    if (typeof patchAlgTasksData === 'function') patchAlgTasksData();
  }
  return rows;
}

async function fetchMissionById(backendId) {
  return magGet('/mag/mission/' + backendId);
}

function mergeMissionTask(task, missionRow) {
  if (!task || !missionRow) return task;
  var mapped = mapMission(missionRow);
  Object.keys(mapped).forEach(function (k) { task[k] = mapped[k]; });
  return task;
}

function refreshMissionUi() {
  if (typeof patchAlgTasksData === 'function') patchAlgTasksData();
  if (typeof renderTasks === 'function') renderTasks();
  if (typeof renderDashboard === 'function') renderDashboard();
}

async function missionTransition(backendId, action, body) {
  return magSend('POST', '/mag/mission/' + backendId + '/' + action, body);
}

async function approveMission(task) {
  var m = await missionTransition(task._backendId, 'approve');
  mergeMissionTask(task, m);
  refreshMissionUi();
  return task;
}

async function rejectMission(task, comment) {
  var m = await missionTransition(task._backendId, 'reject', { comment: comment || '' });
  mergeMissionTask(task, m);
  refreshMissionUi();
  return task;
}

async function publishMission(task) {
  var m = await missionTransition(task._backendId, 'publish');
  mergeMissionTask(task, m);
  refreshMissionUi();
  return task;
}

async function dispatchMission(task) {
  var m = await missionTransition(task._backendId, 'dispatch');
  mergeMissionTask(task, m);
  refreshMissionUi();
  return m;
}

async function ackMission(task) {
  var m = await missionTransition(task._backendId, 'ack');
  mergeMissionTask(task, m);
  refreshMissionUi();
  return task;
}

async function pauseMission(task) {
  var m = await missionTransition(task._backendId, 'pause');
  mergeMissionTask(task, m);
  refreshMissionUi();
  return task;
}

async function resumeMission(task) {
  var m = await missionTransition(task._backendId, 'resume');
  mergeMissionTask(task, m);
  refreshMissionUi();
  return task;
}

async function cancelMission(task, comment) {
  var m = await missionTransition(task._backendId, 'cancel', comment ? { comment: comment } : null);
  mergeMissionTask(task, m);
  refreshMissionUi();
  return task;
}

async function loadBackendTasks() {
  if (!shouldUseBackend()) return null;
  return dedupeFetch('loadBackendTasks', 1500, async function () {
    try {
      return await fetchMissionList();
    } catch (e) {
      console.warn('[MagApi] fetchMissionList failed', e);
      return null;
    }
  });
}

/** 工作台：拉取 bootstrap + KPI/todos 并刷新 */
async function loadBackendDashboard() {
  if (!shouldUseBackend()) return null;
  return dedupeFetch('loadBackendDashboard', 1500, async function () {
    try {
      var pid = typeof state !== 'undefined' ? resolveBackendProjectId(state.projectId) : 1;
      var data = await hydrateAppData();
      try {
        window.DASHBOARD_KPI = await magGet('/mag/dashboard/kpi?projectId=' + pid);
      } catch (e) { console.warn('[MagApi] dashboard/kpi failed', e); }
      try {
        var todos = await magGet('/mag/dashboard/todos?projectId=' + pid);
        applyDashboardTodos(todos);
      } catch (e) { console.warn('[MagApi] dashboard/todos failed', e); }
      if (typeof MagLive !== 'undefined' && MagLive.loadDashboardTrend) {
        await MagLive.loadDashboardTrend();
      }
      if (typeof state !== 'undefined') state._magBackend = true;
      if (typeof patchAlgTasksData === 'function') patchAlgTasksData();
      if (typeof renderDashboard === 'function') renderDashboard();
      if (typeof drawDashboardMap === 'function') drawDashboardMap();
      if (typeof renderDashCovStats === 'function') renderDashCovStats();
      if (typeof buildNav === 'function') buildNav();
      return data;
    } catch (e) {
      console.warn('[MagApi] loadBackendDashboard failed', e);
      return null;
    }
  });
}

function applyDashboardTodos(rows) {
  if (!rows || !rows.length || typeof state === 'undefined') return;
  state.todos = rows.map(function (t) {
    return {
      text: t.text,
      color: t.color || 'var(--accent)',
      done: !!t.done,
      action: function () {
        if (t.actionFilter && typeof state !== 'undefined') {
          state.taskStatusFilter = t.actionFilter;
          state.taskTypeTab = 'all';
          if (typeof renderTasks === 'function') renderTasks();
        }
        if (t.actionView && typeof switchView === 'function') switchView(t.actionView);
      }
    };
  });
}

async function checkSpatialConflict(body) {
  return magSend('POST', '/mag/spatial/conflict-check', body);
}

async function validateMissionRoute(body) {
  return magSend('POST', '/mag/mission/validate-route', body);
}

async function saveMissionDraft(body) {
  return magSend('POST', '/mag/mission/draft', body);
}

async function mapProdTransition(id, action) {
  return magSend('POST', '/mag/mapprod/' + id + '/' + action);
}

async function publishMapProduct(mag) {
  var p = await mapProdTransition(mag._backendId, 'publish');
  Object.assign(mag, mapMapProduct(p));
  if (typeof renderMagTable === 'function') renderMagTable();
  return mag;
}

async function grayMapProduct(mag) {
  var p = await mapProdTransition(mag._backendId, 'gray');
  Object.assign(mag, mapMapProduct(p));
  if (typeof renderMagTable === 'function') renderMagTable();
  return mag;
}

async function deprecateMapProduct(mag) {
  var p = await mapProdTransition(mag._backendId, 'deprecate');
  Object.assign(mag, mapMapProduct(p));
  if (typeof renderMagTable === 'function') renderMagTable();
  return mag;
}

async function retestMapProduct(mag) {
  var p = await mapProdTransition(mag._backendId, 'retest');
  if (typeof MAG_PRODUCTS !== 'undefined') MAG_PRODUCTS.push(mapMapProduct(p));
  if (typeof renderMagTable === 'function') renderMagTable();
  return mapMapProduct(p);
}

async function ackAlarmBackend(id) {
  return magSend('POST', '/mag/alarm/' + id + '/ack');
}

async function assignAlarmBackend(id, handler) {
  return magSend('POST', '/mag/alarm/' + id + '/assign', handler ? { handler: handler } : null);
}

async function retryProdJob(id) {
  return magSend('POST', '/mag/prod/job/' + id + '/retry');
}

async function abortProdJob(id) {
  return magSend('POST', '/mag/prod/job/' + id + '/abort');
}

// ========== 各业务页 bootstrap（/mag/page/*）==========
window.BACKEND_CURVES = null;
window.MAG_HISTORY = window.MAG_HISTORY || [];
window.PROTO_SYS_USERS = window.PROTO_SYS_USERS || [];
window.OPS_SERVICES = window.OPS_SERVICES || [];
window.OPS_METRICS = window.OPS_METRICS || [];
window.API_ENDPOINTS = window.API_ENDPOINTS || [];
window.SECURITY_BASELINE = window.SECURITY_BASELINE || [];
window.REPLAY_NAV = window.REPLAY_NAV || [];

function fmtTaskShort(code) {
  if (!code) return '—';
  return String(code).replace('-2026-', '-').replace('MAP-2026-', 'MAP-');
}

function applyDataCatalog(rows) {
  if (typeof DATA_ALL === 'undefined') return;
  DATA_ALL.length = 0;
  (rows || []).forEach(function (r) {
    DATA_ALL.push({
      id: r.id,
      type: r.dataType || r.data_type || '—',
      task: fmtTaskShort(r.missionCode || r.mission_code),
      dev: r.deviceSn || r.device_sn || '—',
      time: fmtTime(r.fileTime || r.file_time).slice(11, 19),
      size: r.sizeLabel || r.size_label || '—',
      hash: r.hashStatus || r.hash_status || 'OK'
    });
  });
}

function applyCurveBootstrap(data) {
  window.BACKEND_CURVES = data || null;
}

function applyCurvesMeta(data) {
  if (!data) return;
  var taskSel = document.getElementById('curveTask');
  if (taskSel && data.missions && data.missions.length) {
    taskSel.innerHTML = data.missions.map(function (m) {
      var code = m.code || ('MID-' + m.id);
      return '<option value="' + code + '">' + code + '</option>';
    }).join('');
  }
  var devSel = document.getElementById('curveDev');
  if (devSel && data.devices && data.devices.length) {
    devSel.innerHTML = data.devices.map(function (d) {
      var sn = d.sn || ('DEV-' + d.id);
      return '<option value="' + sn + '">' + sn + '</option>';
    }).join('');
  }
}

function getCurveQueryParams() {
  var taskEl = document.getElementById('curveTask');
  var devEl = document.getElementById('curveDev');
  var fromEl = document.querySelector('#view-curves input[type="datetime-local"]');
  return {
    missionCode: taskEl ? taskEl.value : null,
    deviceSn: devEl ? devEl.value : null,
    from: fromEl && fromEl.value ? fromEl.value : null,
    downsample: 150
  };
}

async function loadDataList(filter) {
  filter = filter || {};
  var q = new URLSearchParams();
  if (filter.task) q.set('task', filter.task);
  if (filter.dev) q.set('dev', filter.dev);
  if (filter.type) q.set('type', filter.type);
  if (filter.kw) q.set('kw', filter.kw);
  q.set('page', String(filter.page || 1));
  q.set('pageSize', String(filter.pageSize || 50));
  var data = await magGet('/mag/data/list?' + q.toString());
  applyDataCatalog(data.rows || []);
  window.DATA_LIST_TOTAL = data.total;
  return data;
}

async function loadCurveSeries(params) {
  params = params || getCurveQueryParams();
  var q = new URLSearchParams();
  if (params.missionId) q.set('missionId', params.missionId);
  if (params.missionCode) q.set('missionCode', params.missionCode);
  if (params.deviceId) q.set('deviceId', params.deviceId);
  if (params.deviceSn) q.set('deviceSn', params.deviceSn);
  if (params.from) q.set('from', params.from);
  if (params.to) q.set('to', params.to);
  if (params.type) q.set('type', params.type);
  q.set('downsample', String(params.downsample || 150));
  var data = await magGet('/mag/curves/series?' + q.toString());
  applyCurveBootstrap(data);
  return data;
}

function applyReplayMeta(data) {
  if (!data) return;
  if (data.events && typeof REPLAY_EVENTS !== 'undefined') {
    REPLAY_EVENTS.length = 0;
    data.events.forEach(function (e) {
      REPLAY_EVENTS.push({
        pos: Number(e.pos),
        type: e.event_type || e.eventType || 'info',
        label: e.label || '—'
      });
    });
  }
}

async function loadReplayBundle(missionCode) {
  var q = missionCode ? ('?missionCode=' + encodeURIComponent(missionCode)) : '';
  var meta = await magGet('/mag/replay/meta' + q);
  applyReplayMeta(meta);
  var nav = await magGet('/mag/replay/nav' + q + (q ? '&' : '?') + 'limit=500');
  window.REPLAY_NAV = nav.navResults || [];
  var series = await magGet('/mag/replay/series' + q + (q ? '&' : '?') + 'downsample=200');
  applyCurveBootstrap(series);
  return { meta: meta, nav: nav, series: series };
}

function mapQualityReportRow(r, jobId) {
  if (!r) return null;
  var metrics = safeJson(r.metrics, {});
  return {
    score: r.score != null ? Number(r.score) : null,
    badPointRate: r.bad_point_rate != null ? Number(r.bad_point_rate) : (r.badPointRate != null ? Number(r.badPointRate) : null),
    rmse: r.rmse != null ? Number(r.rmse) : null,
    maxResidual: r.max_residual != null ? Number(r.max_residual) : null,
    driftFit: r.drift_fit || r.driftFit || 'PENDING',
    gate: r.gate || 'PENDING',
    reviewer: r.reviewer || null,
    metrics: {
      coverage: metrics.coverage != null ? Number(metrics.coverage) : 0,
      sigmaP95: metrics.sigmaP95 != null ? Number(metrics.sigmaP95) : (metrics.sigma_p95 != null ? Number(metrics.sigma_p95) : null),
      outlierTiles: metrics.outlierTiles != null ? metrics.outlierTiles : 0
    },
    _jobId: jobId
  };
}

function applyAlgoShards(shards, taskId) {
  window.PY_SHARDS = (shards || []).map(function (s, idx) {
    return {
      id: 'SH-' + String(idx + 1).padStart(3, '0'),
      job: 'JOB-' + (taskId || s.task_id || s.taskId),
      tile: s.shard_key || s.shardKey || '—',
      status: String(s.status || 'PENDING').toUpperCase(),
      retries: s.retry_count || s.retryCount || 0,
      rows: 512,
      badRate: null
    };
  });
}

async function loadAlgoTaskShards(taskId) {
  var data = await magGet('/mag/algo/task/' + taskId + '/shards');
  applyAlgoShards(data.shards, taskId);
  window.PY_SELECTED_TASK_ID = taskId;
  return data;
}

async function loadAlgoQualityReport(taskId) {
  var data = await magGet('/mag/algo/task/' + taskId + '/quality-report');
  var jobId = 'JOB-' + taskId;
  window.PY_QUALITY_REPORTS = window.PY_QUALITY_REPORTS || {};
  var mapped = mapQualityReportRow(data.report, jobId);
  if (mapped) window.PY_QUALITY_REPORTS[jobId] = mapped;
  window.PY_SELECTED_TASK_ID = taskId;
  return data;
}

function applyProductionBootstrap(data, ctx) {
  ctx = ctx || buildDeviceCtx({ devices: typeof DEVICES !== 'undefined' ? DEVICES.map(function (d) { return { id: d._backendId, sn: d.id }; }) : [] });
  if (data.missionCodes) {
    ctx.misCode = Object.assign({}, ctx.misCode || {}, data.missionCodes);
  }
  if (data.prodJobs && typeof PROD_QUEUE !== 'undefined') {
    PROD_QUEUE.length = 0;
    data.prodJobs.forEach(function (p) { PROD_QUEUE.push(mapProdJob(p, ctx)); });
  }
  if (data.prodNodes) {
    window.PROD_NODES = data.prodNodes.map(function (n, i) {
      return {
        id: 'GPU-' + String((n.id || i + 1) % 100).padStart(2, '0'),
        load: n.load != null ? n.load * 10 : 15,
        health: n.health
      };
    });
  }
}

function applyMagmapBootstrap(data) {
  if (!data || !data.history) return;
  window.MAG_HISTORY = data.history.map(function (h) {
    return {
      ver: h.version,
      date: h.publishDate || h.publish_date || '—',
      change: h.changeNote || h.change_note || '—',
      status: h.status || '—',
      task: h.sourceTask || h.source_task || '—'
    };
  });
}

function applyAlgoBootstrap(data) {
  if (!data) return;
  if (data.pipeline && typeof window !== 'undefined') {
    window.ALGO_PIPELINE = data.pipeline.map(function (m) {
      return {
        id: m.code, name: m.name, module: m.module, ver: m.version, status: m.status, desc: m.description || ''
      };
    });
  }
  if (data.fingerprintLibs) {
    window.ALGO_FINGERPRINT_LIBS = data.fingerprintLibs.map(function (f) {
      return {
        id: f.code, region: f.region, tiles: f.tiles, res: (f.resolution_m || f.resolutionM || 50) + 'm',
        points: ((f.points_count || f.pointsCount || 0) / 1000) + 'K', ver: f.version, updated: fmtTime(f.updated_at || f.updatedAt).slice(0, 10), status: f.status
      };
    });
  }
  if (data.fusionConfig) {
    var fc = data.fusionConfig;
    var sensors = safeJson(fc.sensors, {});
    window.algoFusionConfig = {
      filter: fc.filter_type || fc.filterType || 'EKF',
      sensors: sensors,
      imuRate: fc.imu_rate || fc.imuRate || 200,
      magRate: fc.mag_rate || fc.magRate || 100,
      processNoise: fc.process_noise || fc.processNoise || 0.02,
      measNoise: fc.meas_noise || fc.measNoise || 1.5,
      lidarWeight: fc.lidar_weight || fc.lidarWeight || 0.3,
      visionWeight: fc.vision_weight || fc.visionWeight || 0.25
    };
  }
  if (data.scenarios) {
    window.ALGO_SCENARIOS = data.scenarios.map(function (s) {
      return {
        id: s.code, name: s.name, icon: s.icon || '•', mapOverlap: s.map_overlap || s.mapOverlap,
        sampleHz: s.sample_hz || s.sampleHz, matchWindow: s.match_window || s.matchWindow,
        plTarget: s.pl_target || s.plTarget, power: s.power, active: !!(s.active === 1 || s.active === true)
      };
    });
  }
  if (data.deployTargets) {
    window.ALGO_DEPLOY_TARGETS = data.deployTargets.map(function (d) {
      return {
        id: d.code, platform: d.platform, os: d.os, runtime: d.runtime,
        latency: (d.latency_ms || d.latencyMs || '—') + 'ms', mem: (d.memory_mb || d.memoryMb || '—') + 'MB', status: d.status
      };
    });
  }
  if (data.simEnvs) {
    window.ALGO_SIM_ENVS = data.simEnvs.map(function (e) {
      return {
        id: e.code, name: e.name, scene: e.scene, lastRun: fmtTime(e.last_run || e.lastRun).slice(0, 16),
        pass: e.pass_count || e.passCount || 0, fail: e.fail_count || e.failCount || 0, status: e.status
      };
    });
  }
  if (data.fieldTests) {
    window.ALGO_FIELD_TESTS = data.fieldTests.map(function (t) {
      return {
        id: t.code, site: t.site, date: String(t.test_date || t.testDate || '').slice(0, 10),
        cep: (t.cep_m || t.cepM || '—') + 'm', pl95: (t.pl95_m || t.pl95M || '—') + 'm',
        duration: t.duration || '—', report: t.report_key || t.reportKey || '—'
      };
    });
  }
}

function applyPythonBootstrap(data) {
  if (!data) return;
  if (data.workers) {
    window.PY_WORKERS = data.workers.map(function (w) {
      return {
        id: w.worker_code || w.workerCode, host: w.host,
        cpu: w.cpu_pct || w.cpuPct, mem: w.mem_pct || w.memPct, gpu: w.gpu_pct || w.gpuPct,
        tasks: w.task_count || w.taskCount || 0, status: w.status
      };
    });
  }
  if (data.instances) {
    window.PY_INSTANCES = data.instances.map(function (i) {
      return {
        id: i.instance_code || i.instanceCode, type: i.instance_type || i.instanceType,
        image: i.image, cpu: i.cpu_cores || i.cpuCores, mem: i.memory_gb || i.memoryGb,
        gpu: i.gpu_count || i.gpuCount, status: i.status
      };
    });
  }
  if (data.algoTasks) {
    window.PY_ALGO_TASKS = data.algoTasks;
    if (!window.PY_SELECTED_TASK_ID && data.algoTasks.length) {
      window.PY_SELECTED_TASK_ID = data.algoTasks[0].id;
    }
  }
}

function applyDatasourceBootstrap(data) {
  if (!data) return;
  var rows = [];
  if (data.liveProbes && data.liveProbes.length) {
    rows = data.liveProbes.map(function (p, i) {
      var st = p.status === 'online' ? 'online' : (p.status === 'degraded' ? 'degraded' : 'offline');
      return {
        id: 'DS-L' + String(i + 1).padStart(3, '0'),
        name: p.name, type: p.type, host: p.host, status: st,
        records: typeof p.records === 'string' ? p.records : JSON.stringify(p.records || '—')
      };
    });
  }
  if (data.connections && data.connections.length) {
    data.connections.forEach(function (c, i) {
      var metrics = safeJson(c.metrics, {});
      rows.push({
        id: 'DS-' + String(i + 1).padStart(3, '0'),
        name: c.name, type: c.conn_type || c.connType,
        host: c.endpoint, status: c.status, records: metrics.records || '—'
      });
    });
  }
  if (rows.length) window.DATASOURCES = rows;
}

async function loadInfraStatus() {
  if (!shouldUseBackend()) return null;
  return magGet('/mag/infra/status');
}

async function testStreamTrace(payload) {
  if (!shouldUseBackend()) return null;
  return magSend('POST', '/mag/monitor/trace/send', payload || { deviceId: 'trace-dev', pointCode: 'mag-bx', value: 45000 });
}

function applyAuditBootstrap(data) {
  if (!data || !data.logs || typeof AUDIT_LOGS === 'undefined') return;
  AUDIT_LOGS.length = 0;
  data.logs.forEach(function (a) {
    AUDIT_LOGS.push({
      time: fmtTime(a.ts),
      user: a.operator || '—',
      action: (a.action || '').replace('mission.', '').replace('menu.', '') || a.action,
      resource: a.resource || '—',
      ip: a.ip || '—',
      detail: typeof a.detail === 'string' ? a.detail : JSON.stringify(a.detail || {}),
      prev_hash: a.prevHash || a.prev_hash || '',
      hash: a.hash || ''
    });
  });
  if (typeof rebuildAuditChain === 'function') rebuildAuditChain(AUDIT_LOGS);
}

function applyApiBootstrap(data) {
  if (!data || !data.endpoints) return;
  window.API_ENDPOINTS = data.endpoints;
}

function applyOpsBootstrap(data) {
  if (!data) return;
  window.OPS_SERVICES = (data.services || []).map(function (s) {
    var st = s.status === 'healthy' ? '正常' : (s.status === 'degraded' ? '异常' : s.status);
    return {
      name: s.service_name || s.serviceName,
      status: st,
      replicas: (s.ready_replicas || s.readyReplicas || 0) + '/' + (s.replicas || 0),
      cpu: (s.cpu_pct || s.cpuPct || 0) + '%'
    };
  });
  window.OPS_METRICS = data.metrics || [];
}

function applySystemBootstrap(data) {
  if (!data) return;
  window.PROTO_SYS_USERS = data.users || [];
  window.SECURITY_BASELINE = data.securityBaseline || data.security_baseline || [];
}

function applyGapsBootstrap(data) {
  if (!data) return;
  if (data.checklist) {
    window.GAP_CHECKLIST = data.checklist.map(function (g) {
      return {
        id: g.id, mod: g.module, name: g.name, pri: g.priority,
        demo: g.demo_view || g.demoView, fn: g.fn_name || g.fnName, status: g.status
      };
    });
    if (typeof gapImplStatus !== 'undefined') {
      window.GAP_CHECKLIST.forEach(function (g) { gapImplStatus[g.id] = g.status === 'done' ? 'done' : 'pending'; });
    }
  }
  if (data.routes) {
    window.RF_ROUTES = data.routes.map(function (r) {
      return { path: r.path, view: r.view_id || r.viewId, status: r.status, label: r.label };
    });
  }
}

function applyReplayBootstrap(data) {
  applyReplayMeta(data);
}

function refreshPageUi(view) {
  var map = {
    data: function () { if (typeof renderDataResults === 'function') renderDataResults(); },
    curves: function () { if (typeof renderCurves === 'function') renderCurves(); },
    production: function () { if (typeof renderProduction === 'function') renderProduction(); },
    magmap: function () { if (typeof renderMagTable === 'function') renderMagTable(); },
    algo: function () { if (typeof renderAlgoCenter === 'function') renderAlgoCenter(); },
    python: function () { if (typeof renderPythonView === 'function') renderPythonView(); },
    datasource: function () { if (typeof renderDatasource === 'function') renderDatasource(); },
    replay: function () {
      if (typeof drawReplayCharts === 'function') drawReplayCharts();
      if (typeof drawGnssReplayChart === 'function') drawGnssReplayChart();
      if (typeof renderReplayTracks === 'function') renderReplayTracks();
      if (typeof renderVisionReplayPanel === 'function') renderVisionReplayPanel();
      if (typeof syncReplayViewMode === 'function') syncReplayViewMode();
      else if (typeof drawMap === 'function') drawMap('replayMap', { trajectory: true, replayPos: state.replayPos });
      if (typeof updateReplayUI === 'function') updateReplayUI();
      if (typeof updateReplayMissionTag === 'function') updateReplayMissionTag();
      if (typeof syncVisionFrames === 'function') syncVisionFrames(state.replayPos);
    },
    gateway: function () { if (typeof renderGateway === 'function') renderGateway(); },
    alerts: function () { if (typeof renderAlerts === 'function') renderAlerts(); },
    audit: function () { if (typeof renderAudit === 'function') renderAudit(); },
    api: function () { if (typeof renderApi === 'function') renderApi(state && state.apiTab ? state.apiTab : 'rest'); },
    ops: function () { if (typeof renderOps === 'function') renderOps(); if (typeof renderOpsAlt === 'function' && state && state.opsTab) renderOpsAlt(state.opsTab); },
    system: function () { if (typeof renderSystem === 'function') renderSystem(state && state.sysTab ? state.sysTab : 'users'); },
    gaps: function () {
      if (typeof renderGapChecklist === 'function') renderGapChecklist('all');
      if (typeof renderRouteIndex === 'function') renderRouteIndex();
    },
    monitor: function () {
      if (typeof renderMonitorDevs === 'function') renderMonitorDevs();
      if (typeof drawMap === 'function') drawMap('monitorMap', { trajectory: true, devices: true, animate: true });
    }
  };
  if (map[view]) map[view]();
}

async function loadPageBootstrap(view) {
  if (!shouldUseBackend()) {
    if (isApiHostMode() && typeof toast === 'function') {
      toast('未检测到登录 Token，无法从 Java 后端加载页面数据', 'warn');
    }
    refreshPageUi(view);
    return null;
  }
  var pathMap = {
    data: '/mag/data/bootstrap',
    curves: '/mag/curves/bootstrap',
    production: '/mag/production/bootstrap',
    magmap: '/mag/magmap/bootstrap',
    algo: '/mag/algo/bootstrap',
    python: '/mag/python/bootstrap',
    datasource: '/mag/datasource/bootstrap',
    replay: '/mag/replay/bootstrap',
    gateway: '/mag/gateway/bootstrap',
    alerts: '/mag/alerts/bootstrap',
    audit: '/mag/audit/bootstrap',
    api: '/mag/api/bootstrap',
    ops: '/mag/ops/bootstrap',
    system: '/mag/system/bootstrap',
    gaps: '/mag/gaps/bootstrap',
    monitor: '/mag/monitor/bootstrap'
  };
  var path = pathMap[view];
  if (!path) return null;
  return dedupeFetch('page/' + view, 1500, async function () {
    try {
      if (view === 'data') {
        await loadDataList({});
        refreshPageUi(view);
        return null;
      }
      if (view === 'curves') {
        var curveMeta = await magGet('/mag/curves/bootstrap');
        applyCurvesMeta(curveMeta);
        await loadCurveSeries(getCurveQueryParams());
        refreshPageUi(view);
        return curveMeta;
      }
      if (view === 'replay') {
        var missionCode = (typeof state !== 'undefined' && state.replayMissionId) ? state.replayMissionId : null;
        if (!missionCode) {
          var replaySel = document.getElementById('replayTaskSel');
          if (replaySel && replaySel.value) missionCode = replaySel.value.split(' · ')[0];
        }
        var replayData = await loadReplayBundle(missionCode);
        refreshPageUi(view);
        return replayData;
      }
      var data = await magGet(path);
      if (view === 'production') {
        applyProductionBootstrap(data, { devSn: {}, misCode: data.missionCodes || {}, deviceTasks: {}, certByDev: {} });
      }
      else if (view === 'magmap') applyMagmapBootstrap(data);
      else if (view === 'algo') applyAlgoBootstrap(data);
      else if (view === 'python') applyPythonBootstrap(data);
      else if (view === 'datasource') applyDatasourceBootstrap(data);
      else if (view === 'gateway') {
        var ctx = buildDeviceCtx(await fetchDeviceBootstrap().catch(function () { return {}; }));
        if (data.connections && typeof GW_CONNECTIONS !== 'undefined') {
          GW_CONNECTIONS.length = 0;
          data.connections.forEach(function (g) { GW_CONNECTIONS.push(mapGwConnection(g, ctx)); });
        }
        if (data.transferJobs && typeof GW_TRANSFERS !== 'undefined') {
          GW_TRANSFERS.length = 0;
          data.transferJobs.forEach(function (t) { GW_TRANSFERS.push(mapTransferJob(t, ctx)); });
        }
        if (typeof MagLive !== 'undefined' && MagLive.loadGatewaySummaryForRender) {
          await MagLive.loadGatewaySummaryForRender();
        }
      }
      else if (view === 'alerts') {
        if (data.alarms && typeof ALERTS !== 'undefined') {
          ALERTS.length = 0;
          data.alarms.forEach(function (a) { ALERTS.push(mapAlarm(a)); });
        }
      }
      else if (view === 'audit') applyAuditBootstrap(data);
      else if (view === 'api') applyApiBootstrap(data);
      else if (view === 'ops') applyOpsBootstrap(data);
      else if (view === 'system') applySystemBootstrap(data);
      else if (view === 'gaps') applyGapsBootstrap(data);
      else if (view === 'monitor') {
        try {
          var pos = await magGet('/mag/monitor/positions');
          if (pos && pos.devices && typeof MagLive !== 'undefined') {
            pos.devices.forEach(function (r) {
              var sn = r.deviceSn;
              if (!sn || r.lat == null || r.lon == null) return;
              if (typeof state !== 'undefined') {
                if (!state.devPositions) state.devPositions = {};
                state.devPositions[sn] = { lat: Number(r.lat), lon: Number(r.lon) };
              }
            });
          }
        } catch (e) { console.warn('[MagApi] monitor positions', e); }
      }
      refreshPageUi(view);
      return data;
    } catch (e) {
      console.warn('[MagApi] loadPageBootstrap(' + view + ') failed', e);
      if (isApiHostMode() && typeof toast === 'function') {
        toast('页面「' + view + '」数据加载失败：' + (e.message || e), 'err');
      }
      refreshPageUi(view);
      return null;
    }
  });
}

async function resolveAlarmBackend(id) {
  return ackAlarmBackend(id);
}

window.MagApi = {
  apiBase: apiBase,
  resolveBackendProjectId: resolveBackendProjectId,
  hasToken: hasToken,
  isApiHostMode: isApiHostMode,
  shouldUseBackend: shouldUseBackend,
  loadInfraStatus: loadInfraStatus,
  testStreamTrace: testStreamTrace,
  magGet: magGet,
  magSend: magSend,
  hydrateAppData: hydrateAppData,
  mapMission: mapMission,
  mapDevice: mapDevice,
  mapProdJob: mapProdJob,
  mapCalibCoeff: mapCalibCoeff,
  mapGwConnection: mapGwConnection,
  mapTransferJob: mapTransferJob,
  mapDeviceCert: mapDeviceCert,
  mapDeviceGroup: mapDeviceGroup,
  registerDevice: registerDevice,
  updateDevice: updateDevice,
  deleteDevice: deleteDevice,
  revokeCert: revokeCert,
  createGroup: createGroup,
  fetchDeviceBootstrap: fetchDeviceBootstrap,
  loadBackendDevices: loadBackendDevices,
  applyDeviceBootstrap: applyDeviceBootstrap,
  refreshDevicesUi: refreshDevicesUi,
  fetchPlanDraft: fetchPlanDraft,
  fetchPlanById: fetchPlanById,
  savePlanDraft: savePlanDraft,
  submitPlan: submitPlan,
  validatePlan: validatePlan,
  generatePlanRoute: generatePlanRoute,
  listPlansRaw: listPlansRaw,
  deletePlan: deletePlan,
  getRouteCoords: getRouteCoords,
  computeRouteStats: computeRouteStats,
  fetchMissionList: fetchMissionList,
  fetchMissionById: fetchMissionById,
  mergeMissionTask: mergeMissionTask,
  buildTaskDetailMapOpts: buildTaskDetailMapOpts,
  resolveTaskRouteCoords: resolveTaskRouteCoords,
  findTaskByIdOrCode: findTaskByIdOrCode,
  mergeMissionTask: mergeMissionTask,
  approveMission: approveMission,
  rejectMission: rejectMission,
  publishMission: publishMission,
  dispatchMission: dispatchMission,
  ackMission: ackMission,
  pauseMission: pauseMission,
  resumeMission: resumeMission,
  cancelMission: cancelMission,
  loadBackendTasks: loadBackendTasks,
  loadBackendDashboard: loadBackendDashboard,
  applyDashboardTodos: applyDashboardTodos,
  checkSpatialConflict: checkSpatialConflict,
  validateMissionRoute: validateMissionRoute,
  saveMissionDraft: saveMissionDraft,
  publishMapProduct: publishMapProduct,
  grayMapProduct: grayMapProduct,
  deprecateMapProduct: deprecateMapProduct,
  retestMapProduct: retestMapProduct,
  ackAlarmBackend: ackAlarmBackend,
  assignAlarmBackend: assignAlarmBackend,
  retryProdJob: retryProdJob,
  abortProdJob: abortProdJob,
  loadBackendGis: loadBackendGis,
  refreshGisUiAfterLoad: refreshGisUiAfterLoad,
  fetchGisTypeCatalog: fetchGisTypeCatalog,
  loadGisTypeCatalogPage: loadGisTypeCatalogPage,
  applyGisTypeCatalogVo: applyGisTypeCatalogVo,
  fetchGisBootstrap: fetchGisBootstrap,
  fetchSpatialList: fetchSpatialList,
  saveSpatial: saveSpatial,
  createSpatialFromDraw: createSpatialFromDraw,
  hideSpatial: hideSpatial,
  deleteSpatial: deleteSpatial,
  fetchSpatialAudits: fetchSpatialAudits,
  applySpatialAuditsToVersions: applySpatialAuditsToVersions,
  mapSpatial: mapSpatial,
  gisObjToBackendBody: gisObjToBackendBody,
  readToken: readToken,
  hasToken: hasToken,
  shouldUseBackend: shouldUseBackend,
  mapPlanToDraft: mapPlanToDraft,
  buildRouteCoords: buildRouteCoords,
  applyPlanRouteToSpatial: applyPlanRouteToSpatial,
  applyPlanRegionsToWindow: applyPlanRegionsToWindow,
  applyPlanList: applyPlanList,
  loadPageBootstrap: loadPageBootstrap,
  resolveAlarmBackend: resolveAlarmBackend,
  applyDataCatalog: applyDataCatalog,
  applyCurveBootstrap: applyCurveBootstrap,
  loadDataList: loadDataList,
  loadCurveSeries: loadCurveSeries,
  getCurveQueryParams: getCurveQueryParams,
  loadReplayBundle: loadReplayBundle,
  loadAlgoTaskShards: loadAlgoTaskShards,
  loadAlgoQualityReport: loadAlgoQualityReport
};

(function autoBootstrapPpApi() {
  try {
    if (typeof location === 'undefined') return;
    if (location.pathname.indexOf('/pp') === -1) return;
    if (!shouldUseBackend()) return;
    hydrateAppData().catch(function (e) { console.warn('[MagApi] auto hydrate', e); });
  } catch (e) { /* ignore */ }
})();
