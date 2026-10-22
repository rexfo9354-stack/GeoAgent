/**
 * 实时数据轮询 · 替代 WebSocketBus / startMonitor / startGwStream 的 Mock
 */
'use strict';

(function () {
  var timers = { monitor: null, gw: null, wsBridge: null, positions: null };
  var lastTelemetryTs = 0;
  var lastAlarmMaxId = 0;
  var gwSummary = null;

  function useBackend() {
    return typeof MagApi !== 'undefined' && MagApi.shouldUseBackend && MagApi.shouldUseBackend();
  }

  function fmtTime(ts) {
    if (!ts) return new Date().toTimeString().slice(0, 8);
    var d = new Date(Number(ts));
    return isNaN(d.getTime()) ? String(ts) : d.toTimeString().slice(0, 8);
  }

  function formatTelemetryLine(item) {
    var cat = item.category || 'telemetry';
    var v = item.value;
    var pc = item.pointCode || '';
    if (cat === 'magnetic') {
      return 'Bx/By/Bz point=' + pc + ' val=' + v;
    }
    if (cat === 'gnss') {
      return 'gnss point=' + pc + ' val=' + v;
    }
    if (cat === 'imu') {
      return 'imu point=' + pc + ' val=' + v;
    }
    if (cat === 'nav') {
      return 'nav point=' + pc + ' val=' + v;
    }
    if (cat === 'heartbeat') {
      return 'status point=' + pc + ' val=' + v;
    }
    return pc + '=' + v;
  }

  function appendTelemLine(streamEl, item) {
    if (!streamEl || !item) return;
    var cat = item.category || 'telemetry';
    var colors = {
      heartbeat: 'var(--yellow)',
      magnetic: 'var(--mag)',
      gnss: 'var(--green)',
      imu: 'var(--orange)',
      nav: 'var(--red)',
      telemetry: 'var(--accent)'
    };
    var el = document.createElement('div');
    el.style.cssText = 'padding:3px 0;border-bottom:1px dashed #21262d;color:' + (colors[cat] || colors.telemetry) + ';animation:fadeIn .2s';
    el.innerHTML = '<span style="color:var(--muted)">' + fmtTime(item.timestamp) + '</span> [' + cat + '] ' + formatTelemetryLine(item);
    streamEl.prepend(el);
    if (streamEl.children.length > 60) streamEl.lastChild.remove();
  }

  function applyPositions(rows) {
    if (!rows || typeof state === 'undefined') return;
    if (!state.devPositions) state.devPositions = {};
    rows.forEach(function (r) {
      var sn = r.deviceSn || r.device_sn;
      var lat = r.lat != null ? Number(r.lat) : null;
      var lon = r.lon != null ? Number(r.lon) : null;
      if (!sn || lat == null || lon == null || isNaN(lat) || isNaN(lon)) return;
      state.devPositions[sn] = { lat: lat, lon: lon };
    });
  }

  async function pollMonitorTelemetry() {
    if (typeof state === 'undefined' || state.view !== 'monitor') return;
    var dev = state.selectedDev || '';
    var q = '/mag/monitor/telemetry/recent?limit=20';
    if (dev) q += '&deviceSn=' + encodeURIComponent(dev);
    if (lastTelemetryTs) q += '&since=' + lastTelemetryTs;
    try {
      var data = await MagApi.magGet(q);
      var items = (data && data.items) || [];
      var stream = document.getElementById('telemStream');
      items.forEach(function (item) {
        if (item.timestamp && item.timestamp > lastTelemetryTs) lastTelemetryTs = item.timestamp;
        appendTelemLine(stream, item);
      });
    } catch (e) {
      console.warn('[MagLive] monitor telemetry', e);
    }
  }

  async function pollMonitorPositions() {
    if (typeof state === 'undefined' || state.view !== 'monitor') return;
    try {
      var data = await MagApi.magGet('/mag/monitor/positions');
      applyPositions(data && data.devices);
      if (typeof drawMap === 'function') {
        drawMap('monitorMap', { trajectory: true, devices: true, animate: true });
      }
    } catch (e) {
      console.warn('[MagLive] monitor positions', e);
    }
  }

  async function pollGatewayStream() {
    if (typeof state === 'undefined' || state.view !== 'gateway') return;
    try {
      gwSummary = await MagApi.magGet('/mag/gateway/live/summary');
      window.GW_LIVE_SUMMARY = gwSummary;
      var items = (gwSummary && gwSummary.recentMessages) || [];
      var el = document.getElementById('gwMsgStream');
      if (!el || !items.length) return;
      var item = items[items.length - 1];
      var t = fmtTime(item.timestamp);
      var sn = item.deviceId || '—';
      var topic = 'ingest/' + (item.pointCode || 'telemetry');
      var div = document.createElement('div');
      div.style.cssText = 'padding:2px 0;border-bottom:1px dashed #21262d';
      div.innerHTML = '<span style="color:var(--muted)">' + t + '</span> <span style="color:var(--accent)">' + sn + '/' + topic + '</span> val=' + item.value;
      el.prepend(div);
      if (el.children.length > 40) el.lastChild.remove();
      if (typeof renderGateway === 'function') renderGateway();
    } catch (e) {
      console.warn('[MagLive] gateway stream', e);
    }
  }

  async function pollAlarmsForWs() {
    if (!useBackend() || typeof EventBus === 'undefined') return;
    try {
      var data = await MagApi.magGet('/mag/alarm/list?pageNum=1&pageSize=10');
      var rows = (data && (data.rows || data.records)) || [];
      if (!Array.isArray(rows)) return;
      var maxId = 0;
      rows.forEach(function (a) {
        var id = Number(a.id || 0);
        if (id > maxId) maxId = id;
        if (id > lastAlarmMaxId) {
          EventBus.emit('ws:alarm.push', { id: id, message: a.message || a.alarmType });
        }
      });
      if (maxId > lastAlarmMaxId) lastAlarmMaxId = maxId;
      EventBus.emit('ws:device.track', { ts: Date.now() });
    } catch (e) {
      /* 列表接口形态不一致时忽略 */
    }
  }

  function startMonitorLive() {
    stopMonitorLive();
    if (!useBackend()) return false;
    lastTelemetryTs = 0;
    pollMonitorTelemetry();
    pollMonitorPositions();
    timers.monitor = setInterval(pollMonitorTelemetry, 1500);
    timers.positions = setInterval(pollMonitorPositions, 4000);
    return true;
  }

  function stopMonitorLive() {
    if (timers.monitor) clearInterval(timers.monitor);
    if (timers.positions) clearInterval(timers.positions);
    timers.monitor = timers.positions = null;
  }

  function startGatewayLive() {
    stopGatewayLive();
    if (!useBackend()) return false;
    pollGatewayStream();
    timers.gw = setInterval(pollGatewayStream, 1200);
    return true;
  }

  function stopGatewayLive() {
    if (timers.gw) clearInterval(timers.gw);
    timers.gw = null;
  }

  function startWsBridge() {
    stopWsBridge();
    if (!useBackend()) return false;
    if (typeof EventBus !== 'undefined') EventBus.emit('ws:open', { url: '/mag/monitor/telemetry/recent' });
    pollAlarmsForWs();
    timers.wsBridge = setInterval(pollAlarmsForWs, 8000);
    return true;
  }

  function stopWsBridge() {
    if (timers.wsBridge) clearInterval(timers.wsBridge);
    timers.wsBridge = null;
    if (typeof EventBus !== 'undefined') EventBus.emit('ws:close', {});
  }

  function stopAll() {
    stopMonitorLive();
    stopGatewayLive();
    stopWsBridge();
  }

  async function loadGatewaySummaryForRender() {
    if (!useBackend()) return null;
    try {
      gwSummary = await MagApi.magGet('/mag/gateway/live/summary');
      window.GW_LIVE_SUMMARY = gwSummary;
      return gwSummary;
    } catch (e) {
      return null;
    }
  }

  async function loadDashboardTrend() {
    if (!useBackend()) return null;
    try {
      var data = await MagApi.magGet('/mag/dashboard/throughput-trend');
      window.DASHBOARD_CHART_SERIES = data;
      return data;
    } catch (e) {
      return null;
    }
  }

  window.MagLive = {
    startMonitorLive: startMonitorLive,
    stopMonitorLive: stopMonitorLive,
    startGatewayLive: startGatewayLive,
    stopGatewayLive: stopGatewayLive,
    startWsBridge: startWsBridge,
    stopWsBridge: stopWsBridge,
    stopAll: stopAll,
    loadGatewaySummaryForRender: loadGatewaySummaryForRender,
    loadDashboardTrend: loadDashboardTrend,
    getGatewaySummary: function () { return gwSummary; }
  };
})();
