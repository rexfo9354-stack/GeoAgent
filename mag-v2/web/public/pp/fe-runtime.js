/* FE-V1 运行时基础设施 · EventBus / WebSocketBus / WebGL / Hash 路由（原型） */
'use strict';

const EventBus = {
  _handlers: {},
  on(evt, fn) {
    if (!this._handlers[evt]) this._handlers[evt] = [];
    this._handlers[evt].push(fn);
  },
  off(evt, fn) {
    if (!this._handlers[evt]) return;
    this._handlers[evt] = this._handlers[evt].filter(function(f) { return f !== fn; });
  },
  emit(evt, data) {
    (this._handlers[evt] || []).forEach(function(fn) {
      try { fn(data); } catch (e) { console.warn('[EventBus]', evt, e); }
    });
  },
};

function checkWebGL() {
  try {
    const c = document.createElement('canvas');
    return !!(c.getContext('webgl') || c.getContext('experimental-webgl'));
  } catch (e) {
    return false;
  }
}

const WebSocketBus = {
  connected: false,
  _timers: [],
  connect() {
    if (this.connected) return;
    if (typeof MagLive !== 'undefined' && typeof MagApi !== 'undefined' && MagApi.shouldUseBackend && MagApi.shouldUseBackend()) {
      this.connected = MagLive.startWsBridge();
      return;
    }
    this.connected = true;
    EventBus.emit('ws:open', { url: '/ws/monitor' });
    this._timers.push(setInterval(function() {
      EventBus.emit('ws:device.track', { ts: Date.now() });
    }, 2000));
    this._timers.push(setInterval(function() {
      EventBus.emit('ws:alarm.push', { ts: Date.now() });
    }, 8000));
  },
  disconnect() {
    if (typeof MagLive !== 'undefined') MagLive.stopWsBridge();
    this.connected = false;
    this._timers.forEach(function(t) { clearInterval(t); });
    this._timers = [];
    EventBus.emit('ws:close', {});
  },
  subscribe(channel, handler) {
    EventBus.on('ws:' + channel, handler);
  },
};

/** 视图 id → hash 路径（与 app.js switchView pathMap 一致） */
const VIEW_HASH_MAP = {
  dashboard: '/',
  gis: '/gis',
  'gis-type-catalog': '/gis/type/catalog',
  tasks: '/task',
  'mission-plan': '/mission/plan',
  devices: '/device',
  data: '/data/list',
  curves: '/curves',
  production: '/production',
  magmap: '/magmap',
  monitor: '/monitor',
  replay: '/replay',
  gateway: '/gateway',
  alerts: '/alerts',
  audit: '/audit',
  api: '/api',
  system: '/system',
  ops: '/ops',
  algo: '/algo',
  python: '/python',
  datasource: '/datasource',
  gaps: '/gaps'
};

const HASH_VIEW_MAP = {
  '/': 'dashboard', '/dash': 'dashboard', '/map': 'dashboard', '/dashboard': 'dashboard',
  '/gis': 'gis', '/map-ol': 'gis', '/gis/type/catalog': 'gis-type-catalog',
  '/task': 'tasks', '/tasks': 'tasks',
  '/device': 'devices', '/devices': 'devices',
  '/data': 'data', '/data/list': 'data', '/datalist': 'data', '/dns/search': 'data',
  '/production': 'production', '/mag-production': 'production',
  '/magmap': 'magmap',
  '/monitor': 'monitor', '/live-monitor': 'monitor',
  '/replay': 'replay', '/gateway': 'gateway',
  '/alerts': 'alerts', '/audit': 'audit', '/api': 'api',
  '/system': 'system', '/ops': 'ops', '/log': 'ops',
  '/algo': 'algo', '/python': 'python', '/datasource': 'datasource', '/gaps': 'gaps',
  '/curves': 'curves',
  '/mission/plan': 'mission-plan', '/mission-plan': 'mission-plan'
};

function hashPathForView(view) {
  return VIEW_HASH_MAP[view] || ('/' + String(view || 'dashboard'));
}

function parseHashRoute() {
  const hash = (location.hash || '').replace(/^#/, '') || '/';
  const replay = hash.match(/^\/data\/replay\/([^/?]+)/);
  if (replay) return { view: 'replay', missionId: decodeURIComponent(replay[1]) };
  const datalist = hash.match(/^\/datalist\/([^/?]+)/);
  if (datalist) return { view: 'data', dataId: decodeURIComponent(datalist[1]) };
  const mission = hash.match(/^\/mission\/([^/?]+)/);
  if (mission && mission[1] !== 'plan') return { view: 'mission', missionId: decodeURIComponent(mission[1]) };
  const plan = hash.match(/^\/mission\/plan/);
  if (plan) return { view: 'plan' };
  const base = hash.split('?')[0];
  if (HASH_VIEW_MAP[base]) return { view: HASH_VIEW_MAP[base] };
  return null;
}

function navigateHashRoute(path) {
  setHashRoute(path);
  applyHashRoute();
}

function setHashRoute(path) {
  if (path) location.hash = path;
}

function applyMissionHashFromLocation() {
  const r = parseHashRoute();
  if (r && r.view === 'mission' && r.missionId && typeof openTaskDetail === 'function') {
    if (typeof switchView === 'function') switchView('tasks');
    openTaskDetail(r.missionId);
  }
}

function applyHashRoute() {
  /* Vue 宿主 (/pp/*) 由 PrototypeHost.activatePrototypeView 驱动，勿用 hash 覆盖 */
  if (window.__MAG_VUE_HOST__) return;
  const r = parseHashRoute();
  if (!r) return;
  if (r.view === 'plan') {
    if (typeof switchView === 'function') switchView('mission-plan');
    return;
  }
  if (r.view === 'mission' && r.missionId && typeof openTaskDetail === 'function') {
    if (typeof switchView === 'function') switchView('tasks');
    openTaskDetail(r.missionId);
    return;
  }
  if (r.view === 'replay' && r.missionId && typeof openReplayForMission === 'function') {
    openReplayForMission(r.missionId, true);
    return;
  }
  if (r.view === 'ops' && typeof state !== 'undefined') state.opsTab = 'logs';
  if (r.view === 'data' && r.dataId && typeof state !== 'undefined') {
    state.dataDetailId = r.dataId;
    if ($('srchKw')) $('srchKw').value = r.dataId;
  }
  if (typeof switchView === 'function' && r.view && r.view !== 'mission' && r.view !== 'plan') {
    switchView(r.view);
  }
}

function initFeRuntime() {
  if (!window.__MAG_HASH_INIT__) {
    window.__MAG_HASH_INIT__ = true;
    window.addEventListener('hashchange', function () {
      if (window.__MAG_VUE_HOST__) applyMissionHashFromLocation();
      else applyHashRoute();
    });
  }
  if (!window.__MAG_VUE_HOST__) applyHashRoute();
  if (typeof state !== 'undefined') state.webglSupported = checkWebGL();
}

window.EventBus = EventBus;
window.WebSocketBus = WebSocketBus;
window.checkWebGL = checkWebGL;
window.parseHashRoute = parseHashRoute;
window.setHashRoute = setHashRoute;
window.applyHashRoute = applyHashRoute;
window.navigateHashRoute = navigateHashRoute;
window.HASH_VIEW_MAP = HASH_VIEW_MAP;
window.VIEW_HASH_MAP = VIEW_HASH_MAP;
window.hashPathForView = hashPathForView;
window.applyMissionHashFromLocation = applyMissionHashFromLocation;
window.initFeRuntime = initFeRuntime;
