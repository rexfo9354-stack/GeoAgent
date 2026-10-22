/* TM/SI/SEC/OPS/PY/RF-V1 差距项逐条实现 · 原型 Demo */
'use strict';

const GAP_CHECKLIST = [
  /* IV TM-V1 */
  { id:'TM-01', mod:'TM-V1', name:'地图场景切换 user_pattern', pri:'P0', demo:'gis', fn:'initUserPattern' },
  { id:'TM-02', mod:'TM-V1', name:'航线生成坐标/偏差校验', pri:'P1', demo:'tasks', fn:'initRouteValidation' },
  { id:'TM-03', mod:'TM-V1', name:'回放滑块/暂停/倍速', pri:'P1', demo:'replay', fn:'initReplayControls' },
  { id:'TM-04', mod:'TM-V1', name:'平板适配布局', pri:'P2', demo:'global', fn:'initTabletLayout' },
  { id:'TM-05', mod:'TM-V1', name:'ADS/BADA 3D 轨迹层', pri:'P1', demo:'replay', fn:'initAdsBadaLayer' },
  { id:'TM-06', mod:'TM-V1', name:'POST UI 布局自定义', pri:'P2', demo:'ops', fn:'initPostUiCustomize' },
  { id:'TM-07', mod:'TM-V1', name:'GIS 编辑历史 undo/redo', pri:'P1', demo:'gis', fn:'initGisEditHistory' },
  { id:'GIS-01', mod:'GIS-V2', name:'7大类50+类型字典树', pri:'P0', demo:'gis', status:'done' },
  { id:'GIS-02', mod:'GIS-V2', name:'适飞/临时禁飞/围栏/电磁敏感扩展', pri:'P0', demo:'gis', status:'done' },
  { id:'GIS-03', mod:'GIS-V2', name:'多禁飞区+时段冲突检测', pri:'P0', demo:'gis', status:'done' },
  { id:'TM-08', mod:'TM-V1', name:'设备 CSV 批量导入', pri:'P1', demo:'devices', fn:'initBatchDeviceImport' },
  { id:'TM-09', mod:'TM-V1', name:'详情页可配置渲染', pri:'P2', demo:'tasks', fn:'initDetailRenderer' },
  { id:'TM-10', mod:'TM-V1', name:'参数修改反馈闭环', pri:'P1', demo:'tasks', fn:'initParamFeedback' },
  { id:'TM-11', mod:'TM-V1', name:'GIS 仿真 UI', pri:'P1', demo:'gis', fn:'initGisSimulation' },
  { id:'TM-12', mod:'TM-V1', name:'场景录制预览', pri:'P2', demo:'replay', fn:'initSceneRecording' },
  /* V SI-V1 */
  { id:'SI-01', mod:'SI-V1', name:'磁图/电力线分层', pri:'P0', demo:'magmap', status:'done' },
  { id:'SI-02', mod:'SI-V1', name:'版本活力二级层/混合模式', pri:'P1', demo:'magmap', fn:'initVersionVitality' },
  { id:'SI-03', mod:'SI-V1', name:'倾斜摄影 3DTileset', pri:'P1', demo:'gis', fn:'initPhotogrammetry' },
  { id:'SI-04', mod:'SI-V1', name:'gRPC Proto 封装', pri:'P2', demo:'api', fn:'initGrpcTab' },
  { id:'SI-05', mod:'SI-V1', name:'MQTT 主题映射 UI', pri:'P1', demo:'api', fn:'initMqttEndpoint' },
  { id:'SI-06', mod:'SI-V1', name:'统一播放列表 GlobalPlaylist', pri:'P1', demo:'replay', fn:'initGlobalPlaylist' },
  { id:'SI-07', mod:'SI-V1', name:'屏幕条带透明窗', pri:'P2', demo:'monitor', fn:'initScreenStrip' },
  /* VI SEC-V1 */
  { id:'SEC-01', mod:'SEC-V1', name:'MFA 双因素认证', pri:'P1', demo:'login', fn:'initMfaLogin' },
  { id:'SEC-02', mod:'SEC-V1', name:'用户禁用策略', pri:'P1', demo:'system', fn:'initUserDisable' },
  { id:'SEC-03', mod:'SEC-V1', name:'异常操作实时告警', pri:'P2', demo:'audit', fn:'initAbnormalAlerts' },
  { id:'SEC-04', mod:'SEC-V1', name:'403 自定义页', pri:'P1', demo:'global', fn:'init403Page' },
  { id:'SEC-05', mod:'SEC-V1', name:'安全基线自检', pri:'P2', demo:'system', fn:'initSecurityBaseline' },
  /* VII OPS-V1 */
  { id:'OPS-01', mod:'OPS-V1', name:'图标系统 2D/3D 姿态', pri:'P2', demo:'ops', fn:'initIconSystem' },
  { id:'OPS-02', mod:'OPS-V1', name:'I18n 预览/切换', pri:'P2', demo:'global', fn:'initI18n' },
  { id:'OPS-03', mod:'OPS-V1', name:'监控仪表盘 API 指标', pri:'P1', demo:'ops', fn:'initMonitorDashboard' },
  { id:'OPS-04', mod:'OPS-V1', name:'告警实时推送 Socket', pri:'P2', demo:'alerts', fn:'initAlertRealtime' },
  { id:'OPS-05', mod:'OPS-V1', name:'日志 Trace/Filter/分类', pri:'P2', demo:'ops', fn:'initLogTrace' },
  { id:'OPS-06', mod:'OPS-V1', name:'容器指标 Pod Metrics', pri:'P2', demo:'ops', fn:'initContainerMetrics' },
  { id:'OPS-07', mod:'OPS-V1', name:'运行时映射库属性注入', pri:'P2', demo:'ops', fn:'initRuntimeMapping' },
  /* VIII PY-V1 */
  { id:'PY-01', mod:'PY-V1', name:'算法调度类型 UI', pri:'P1', demo:'python', fn:'initPyScheduleTypes' },
  { id:'PY-02', mod:'PY-V1', name:'实例管理/资源限制', pri:'P1', demo:'python', fn:'initPyInstances' },
  { id:'PY-03', mod:'PY-V1', name:'工作流编排 JSON/DAG', pri:'P1', demo:'python', fn:'initPyWorkflow' },
  { id:'PY-04', mod:'PY-V1', name:'任务队列 Worker 监控', pri:'P1', demo:'python', fn:'initPyQueueWorker' },
  { id:'PY-05', mod:'PY-V1', name:'状态持久化缓存', pri:'P2', demo:'python', fn:'initPyPersistence' },
  /* ALG-V2 分析算法 */
  { id:'ALG-01', mod:'ALG-V2', name:'全链路模块+指纹库', pri:'P0', demo:'algo', status:'done' },
  { id:'ALG-02', mod:'ALG-V2', name:'EKF/UKF/粒子滤波融合', pri:'P0', demo:'algo', status:'done' },
  { id:'ALG-03', mod:'ALG-V2', name:'多传感器 LiDAR/视觉', pri:'P1', demo:'algo', status:'done' },
  { id:'ALG-04', mod:'ALG-V2', name:'场景预设(深海/地下/开阔)', pri:'P1', demo:'algo', status:'done' },
  { id:'ALG-05', mod:'ALG-V2', name:'ARM/FPGA 部署台账', pri:'P1', demo:'algo', status:'done' },
  { id:'ALG-06', mod:'ALG-V2', name:'Gazebo/Webots 仿真', pri:'P1', demo:'algo', status:'done' },
  { id:'ALG-07', mod:'ALG-V2', name:'外场测试记录', pri:'P2', demo:'algo', status:'done' },
  /* IX RF-V1 */
  { id:'RF-01', mod:'RF-V1', name:'路由 /datasource', pri:'P1', demo:'datasource', fn:'initDatasourceView' },
  { id:'RF-02', mod:'RF-V1', name:'Hash 路由全量对照', pri:'P0', demo:'global', fn:'initRouteIndex' },
  { id:'RF-03', mod:'RF-V1', name:'Cesium 3D 页级切换 LOD', pri:'P0', demo:'gis', fn:'initCesiumLodSwitch' },
  { id:'RF-04', mod:'RF-V1', name:'OL 2D SVG 优化', pri:'P0', demo:'gis', fn:'initOlSvgOptimize' },
];

const USER_PATTERNS = [
  { id:'standard', label:'标准', basemap:'osm' },
  { id:'satellite', label:'卫星', basemap:'esri' },
  { id:'terrain', label:'地形', basemap:'terrain' },
  { id:'night', label:'夜间', basemap:'dark' },
  { id:'hybrid', label:'混合', basemap:'gaode' },
];

const I18N = {
  zh: { dashboard:'工作台', gis:'GIS 资源管理', tasks:'飞行任务', replay:'数据回放', play:'播放', pause:'暂停', forbidden:'无访问权限' },
  en: { dashboard:'Dashboard', gis:'GIS Assets', tasks:'Missions', replay:'Replay', play:'Play', pause:'Pause', forbidden:'Access Denied' },
};

const GlobalPlaylist = {
  items: [],
  currentId: null,
  add(item) {
    if (!this.items.find(function(x) { return x.id === item.id; })) this.items.push(item);
    this.currentId = item.id;
    if (typeof EventBus !== 'undefined') EventBus.emit('playlist:change', this);
  },
  play(id) {
    this.currentId = id;
    const it = this.items.find(function(x) { return x.id === id; });
    if (it && it.onPlay) it.onPlay();
    if (typeof EventBus !== 'undefined') EventBus.emit('playlist:play', it);
  },
  getCurrent() { return this.items.find(function(x) { return x.id === this.currentId; }.bind(this)); },
};

const GisEditHistory = {
  stack: [],
  ptr: -1,
  push(snapshot) {
    this.stack = this.stack.slice(0, this.ptr + 1);
    this.stack.push(JSON.stringify(snapshot));
    if (this.stack.length > 30) { this.stack.shift(); } else { this.ptr++; }
    try { localStorage.setItem('gis_edit_hist', JSON.stringify({ stack: this.stack, ptr: this.ptr })); } catch (e) {}
  },
  undo() {
    if (this.ptr <= 0) return null;
    this.ptr--;
    return JSON.parse(this.stack[this.ptr]);
  },
  redo() {
    if (this.ptr >= this.stack.length - 1) return null;
    this.ptr++;
    return JSON.parse(this.stack[this.ptr]);
  },
  load() {
    try {
      const raw = localStorage.getItem('gis_edit_hist');
      if (!raw) return;
      const d = JSON.parse(raw);
      this.stack = d.stack || [];
      this.ptr = d.ptr != null ? d.ptr : this.stack.length - 1;
    } catch (e) {}
  },
};

const PY_WORKERS = [
  { id:'worker-01', host:'gpu-node-01', cpu:67, mem:54, gpu:82, tasks:2, status:'busy' },
  { id:'worker-02', host:'gpu-node-02', cpu:23, mem:41, gpu:12, tasks:0, status:'idle' },
  { id:'worker-03', host:'cpu-node-01', cpu:45, mem:38, gpu:0, tasks:1, status:'busy' },
];

const PY_INSTANCES = [
  { id:'inst-mag-v23', type:'mag_solver', image:'mag-processor:2.3', cpu:'4', mem:'16Gi', gpu:'1', status:'running' },
  { id:'inst-preproc', type:'preprocess', image:'mag-pre:1.1', cpu:'2', mem:'8Gi', gpu:'0', status:'running' },
  { id:'inst-qa', type:'quality_check', image:'mag-qa:1.0', cpu:'1', mem:'4Gi', gpu:'0', status:'stopped' },
];

const DATASOURCES = [
  { id:'DS-001', name:'TDengine 时序库', type:'timeseries', host:'tdengine:6041', status:'online', records:'12.4M' },
  { id:'DS-002', name:'MinIO 对象存储', type:'object', host:'minio:9000', status:'online', records:'8.2 TB' },
  { id:'DS-003', name:'PostGIS 空间库', type:'spatial', host:'postgis:5432', status:'online', records:'45K features' },
  { id:'DS-004', name:'Redis 缓存', type:'cache', host:'redis:6379', status:'online', records:'2.1K keys' },
  { id:'DS-005', name:'Kafka 消息流', type:'stream', host:'kafka:9092', status:'degraded', records:'340K/min' },
];

const RF_ROUTES = [
  { path:'/', view:'dashboard', status:'done', label:'工作台' },
  { path:'/gis', view:'gis', status:'done', label:'GIS（2D/3D + 层级过滤）' },
  { path:'/map-ol', view:'gis', status:'done', label:'OpenLayers 2D' },
  { path:'/device', view:'devices', status:'done', label:'终端管控' },
  { path:'/task', view:'tasks', status:'done', label:'飞行任务' },
  { path:'/mission/plan', view:'mission-plan', status:'done', label:'独立航线规划页' },
  { path:'/mission/:id', view:'tasks', status:'done', label:'任务详情 Hash' },
  { path:'/data/list', view:'data', status:'done', label:'数据中心检索' },
  { path:'/data/replay/:id', view:'replay', status:'done', label:'2D/3D 回放' },
  { path:'/datalist/:id', view:'data', status:'done', label:'数据详情' },
  { path:'/production', view:'production', status:'done', label:'磁图生产 SM-4' },
  { path:'/algo', view:'algo', status:'done', label:'分析算法 ALG-V2' },
  { path:'/python', view:'python', status:'done', label:'Python 算法调度' },
  { path:'/datasource', view:'datasource', status:'done', label:'数据源管理' },
  { path:'/log', view:'ops', status:'done', label:'日志检索' },
  { path:'/dns/search', view:'data', status:'done', label:'统一检索' },
];

let gapImplStatus = {};
GAP_CHECKLIST.forEach(function(g) { gapImplStatus[g.id] = g.status === 'done' ? 'done' : 'pending'; });

function markGapDone(id) { gapImplStatus[id] = 'done'; }

function initAllGaps() {
  GisEditHistory.load();
  GAP_CHECKLIST.forEach(function(g) {
    if (g.status === 'done') return;
    if (g.fn && typeof window[g.fn] === 'function') {
      try { window[g.fn](); markGapDone(g.id); } catch (e) { console.warn('[GAP]', g.id, e); }
    }
  });
  bindGapPanelEvents();
  if (typeof EventBus !== 'undefined') {
    EventBus.on('ws:alarm.push', function() { pushRealtimeAlert(); });
  }
}

/* ---------- TM-V1 ---------- */
function initUserPattern() {
  if (typeof state !== 'undefined' && !state.userPattern) state.userPattern = 'standard';
  const bar = document.getElementById('gisLayerBar');
  if (!bar || document.getElementById('gisUserPattern')) return;
  const sel = document.createElement('select');
  sel.id = 'gisUserPattern';
  sel.className = 'btn btn-sm';
  sel.title = 'TM-V1 user_pattern 场景模式';
  USER_PATTERNS.forEach(function(p) {
    sel.innerHTML += '<option value="' + p.id + '">' + p.label + '</option>';
  });
  bar.insertBefore(sel, bar.firstChild);
  sel.addEventListener('change', function() {
    state.userPattern = sel.value;
    const pat = USER_PATTERNS.find(function(p) { return p.id === sel.value; });
    if (state.gisViewMode === '3d' && typeof cycleImageryProvider === 'function') {
      for (let i = 0; i < USER_PATTERNS.indexOf(pat); i++) cycleImageryProvider('gisMap');
    }
    if (typeof syncGisViewMode === 'function') syncGisViewMode();
    toast('场景模式：' + pat.label + ' (' + pat.basemap + ')');
  });
}

function initRouteValidation() {
  window.validateRouteCoords = function(coords) {
    const issues = [];
    (coords || []).forEach(function(c, i) {
      if (!c || c.length < 2) issues.push({ idx: i, msg: '坐标缺失' });
      else if (Math.abs(c[0]) > 180 || Math.abs(c[1]) > 90) issues.push({ idx: i, msg: '坐标越界' });
      if (i > 0 && coords[i - 1]) {
        const dx = (c[0] - coords[i - 1][0]) * 111000 * Math.cos(c[1] * Math.PI / 180);
        const dy = (c[1] - coords[i - 1][1]) * 111000;
        const dist = Math.sqrt(dx * dx + dy * dy);
        if (dist > 500) issues.push({ idx: i, msg: '航点间距 ' + dist.toFixed(0) + 'm 超限(500m)' });
      }
    });
    return { valid: !issues.length, issues: issues };
  };
}

function initReplayControls() {
  if (typeof EventBus === 'undefined') return;
  EventBus.on('replay:jump-to', function(d) {
    GlobalPlaylist.add({ id: 'replay-' + (d.missionId || 'default'), type: 'replay', pos: d.pos });
  });
  const pb = document.getElementById('playBtn');
  if (pb) pb.title = '播放/暂停 (Space)';
  document.addEventListener('keydown', function(e) {
    if (state.view !== 'replay' || e.target.tagName === 'INPUT' || e.target.tagName === 'TEXTAREA') return;
    if (e.code === 'Space') { e.preventDefault(); if (typeof toggleReplay === 'function') toggleReplay(); }
    if (e.code === 'ArrowLeft' && typeof setReplayPos === 'function') setReplayPos(state.replayPos - 0.02);
    if (e.code === 'ArrowRight' && typeof setReplayPos === 'function') setReplayPos(state.replayPos + 0.02);
  });
}

function initTabletLayout() {
  document.body.classList.add('gap-tablet-ready');
}

function initAdsBadaLayer() {
  if (typeof state !== 'undefined') state.showAdsBada = true;
  const hdr = document.querySelector('#view-replay .panel-header');
  if (!hdr || document.getElementById('replayAdsToggle')) return;
  const btn = document.createElement('button');
  btn.type = 'button'; btn.id = 'replayAdsToggle'; btn.className = 'btn btn-sm active';
  btn.textContent = 'ADS-B 3D';
  btn.title = 'TM-V1 ADS/BADA 3D 轨迹层';
  hdr.insertBefore(btn, hdr.querySelector('#replayView2d'));
  btn.addEventListener('click', function() {
    state.showAdsBada = !state.showAdsBada;
    btn.classList.toggle('active', state.showAdsBada);
    if (typeof refreshReplayCesium === 'function') refreshReplayCesium(state.replayPos);
    toast(state.showAdsBada ? 'ADS-B 3D 轨迹已开启' : 'ADS-B 3D 轨迹已关闭');
  });
}

function initPostUiCustomize() {
  if (typeof state !== 'undefined' && !state.postLayout) state.postLayout = 'default';
  window.renderPostUiPanel = function() {
    const el = document.getElementById('postUiPanel');
    if (!el) return;
    const layouts = ['default', 'wide-map', 'compact-table', 'ops-dual'];
    el.innerHTML = '<div class="panel"><div class="panel-header">POST UI 布局自定义</div><div class="panel-body">'
      + layouts.map(function(l) {
        return '<label class="map-layer-opt"><input type="radio" name="postLayout" value="' + l + '" '
          + (state.postLayout === l ? 'checked' : '') + '> ' + l + '</label>';
      }).join('<br>')
      + '<button class="btn btn-sm btn-primary" id="postLayoutApply" style="margin-top:10px">应用布局</button></div></div>';
    el.querySelector('#postLayoutApply').addEventListener('click', function() {
      const v = el.querySelector('input[name="postLayout"]:checked');
      state.postLayout = v ? v.value : 'default';
      document.body.dataset.postLayout = state.postLayout;
      toast('布局已切换：' + state.postLayout);
    });
  };
}

function initGisEditHistory() {
  window.pushGisEditSnapshot = function() {
    if (typeof GIS_OBJECTS === 'undefined') return;
    GisEditHistory.push(GIS_OBJECTS.map(function(o) { return Object.assign({}, o); }));
  };
  window.undoGisEdit = function() {
    const snap = GisEditHistory.undo();
    if (!snap) { toast('无可撤销操作', 'warn'); return; }
    GIS_OBJECTS.length = 0;
    snap.forEach(function(o) { GIS_OBJECTS.push(o); });
    if (typeof renderGisHierarchyTree === 'function') renderGisHierarchyTree();
    if (typeof syncGisViewMode === 'function') syncGisViewMode();
    toast('已撤销');
  };
  window.redoGisEdit = function() {
    const snap = GisEditHistory.redo();
    if (!snap) { toast('无可重做操作', 'warn'); return; }
    GIS_OBJECTS.length = 0;
    snap.forEach(function(o) { GIS_OBJECTS.push(o); });
    if (typeof renderGisHierarchyTree === 'function') renderGisHierarchyTree();
    if (typeof syncGisViewMode === 'function') syncGisViewMode();
    toast('已重做');
  };
  const hdr = document.querySelector('#view-gis .gis-toolbar-main');
  if (hdr && !document.getElementById('gisUndoBtn')) {
    const wrap = document.createElement('span');
    wrap.style.cssText = 'display:inline-flex;gap:4px;margin-left:8px';
    wrap.innerHTML = '<button class="btn btn-sm" id="gisUndoBtn" title="撤销">↶</button><button class="btn btn-sm" id="gisRedoBtn" title="重做">↷</button>';
    hdr.appendChild(wrap);
    document.getElementById('gisUndoBtn').addEventListener('click', undoGisEdit);
    document.getElementById('gisRedoBtn').addEventListener('click', redoGisEdit);
  }
}

function initBatchDeviceImport() {
  window.importDevicesCsv = function(text) {
    const lines = text.trim().split(/\r?\n/).slice(1);
    let n = 0;
    lines.forEach(function(line) {
      const p = line.split(',');
      if (p.length < 2) return;
      const id = p[0].trim();
      if (!id || DEVICES.find(function(d) { return d.id === id; })) return;
      DEVICES.push({
        id: id, model: p[1].trim() || 'CSV-Import', smState: 'REGISTERED', battery: null,
        task: '—', map: '—', fw: p[2] ? p[2].trim() : '—', signal: null, cert: '待签发',
        projectId: state.projectId,
      });
      n++;
    });
    return n;
  };
  const hdr = document.querySelector('#devMainPanel .panel-header');
  if (hdr && !document.getElementById('devCsvImportBtn')) {
    const btn = document.createElement('button');
    btn.className = 'btn btn-sm'; btn.id = 'devCsvImportBtn'; btn.textContent = 'CSV 导入';
    hdr.insertBefore(btn, hdr.querySelector('#regDevBtn'));
    const inp = document.createElement('input');
    inp.type = 'file'; inp.accept = '.csv'; inp.style.display = 'none'; inp.id = 'devCsvFile';
    document.body.appendChild(inp);
    btn.addEventListener('click', function() { inp.click(); });
    inp.addEventListener('change', function(e) {
      const f = e.target.files[0]; if (!f) return;
      const r = new FileReader();
      r.onload = function() {
        const n = importDevicesCsv(r.result);
        renderDevices(); toast('CSV 导入 ' + n + ' 台设备');
        addAudit('批量导入设备', ROLES[state.roleIdx].name, f.name, n + ' 台');
      };
      r.readAsText(f);
      e.target.value = '';
    });
  }
}

function initDetailRenderer() {
  state.detailFields = state.detailFields || ['id', 'type', 'name', 'status', 'dev', 'progress', 'region', 'waypoints'];
  window.renderConfigurableDetail = function(t) {
    const labels = { id:'编号', type:'类型', name:'名称', status:'状态', dev:'终端', progress:'进度', region:'区域', waypoints:'航点数', sampleRate:'采样率', magMap:'磁图版本' };
    return state.detailFields.map(function(k) {
      let v = t[k];
      if (k === 'status') v = smLabel(t.smState);
      if (k === 'progress') v = t.progress + '%';
      return '<div class="stat-row"><span class="k">' + (labels[k] || k) + '</span><span>' + (v != null ? v : '—') + '</span></div>';
    }).join('');
  };
}

function initParamFeedback() {
  window.openParamModal = function(taskId) {
    const t = TASKS.find(function(x) { return x.id === taskId; });
    if (!t) return;
    $('modalContent').innerHTML = '<h3>参数修改 · ' + t.id + '</h3>'
      + '<div class="form-group"><label>采样率 (Hz)</label><input id="paramSample" value="' + (t.sampleRate || 100) + '"></div>'
      + '<div class="form-group"><label>航点数</label><input id="paramWp" value="' + (t.waypoints || 0) + '"></div>'
      + '<div id="paramSyncStatus" style="font-size:11px;color:var(--muted);margin:8px 0">等待同步…</div>'
      + '<div class="modal-actions"><button class="btn" onclick="closeModal()">取消</button><button class="btn btn-primary" id="paramApplyBtn">应用并同步终端</button></div>';
    $('modalOverlay').classList.add('open');
    $('paramApplyBtn').addEventListener('click', function() {
      t.sampleRate = +$('paramSample').value;
      t.waypoints = +$('paramWp').value;
      const st = $('paramSyncStatus');
      st.textContent = 'MQTT v1/' + (t.dev || 'UAV-001') + '/cmd/config 发送中…';
      st.style.color = 'var(--yellow)';
      setTimeout(function() {
        st.textContent = 'ACK 已收到 · 参数已同步 · 审计已记录';
        st.style.color = 'var(--green)';
        addAudit('参数修改', ROLES[state.roleIdx].name, t.id, 'sampleRate=' + t.sampleRate);
        toast('参数同步成功');
      }, 1200);
    });
  };
}

function initGisSimulation() {
  const canvas = document.getElementById('gisMap');
  if (!canvas || document.getElementById('gisSimPanel')) return;
  const panel = document.createElement('div');
  panel.id = 'gisSimPanel';
  panel.className = 'gis-sim-panel';
  panel.hidden = true;
  panel.innerHTML = '<div class="gis-sim-head">GIS 仿真 <button class="btn btn-sm" id="gisSimClose">✕</button></div>'
    + '<label class="map-layer-opt"><input type="checkbox" id="simFence" checked> 矢量围栏</label>'
    + '<label class="map-layer-opt"><input type="checkbox" id="simTileFusion" checked> 瓦片融合</label>'
    + '<label class="map-layer-opt"><input type="range" id="simWind" min="0" max="20" value="5"> 风速 <span id="simWindVal">5</span> m/s</label>'
    + '<button class="btn btn-sm btn-primary" id="simRunBtn" style="margin-top:8px;width:100%">运行仿真</button>';
  canvas.appendChild(panel);
  const btn = document.createElement('button');
  btn.className = 'btn btn-sm'; btn.id = 'gisSimBtn'; btn.textContent = '仿真';
  document.querySelector('#view-gis .gis-toolbar-main')?.appendChild(btn);
  btn.addEventListener('click', function() { panel.hidden = !panel.hidden; });
  document.getElementById('gisSimClose').addEventListener('click', function() { panel.hidden = true; });
  document.getElementById('simWind').addEventListener('input', function(e) {
    document.getElementById('simWindVal').textContent = e.target.value;
  });
  document.getElementById('simRunBtn').addEventListener('click', runGisSimulation);
}

/** GIS 仿真：3D 场景下沿作业航线模拟飞行（复用 Cesium 航线预览） */
function runGisSimulation() {
  const fenceOn = !!document.getElementById('simFence')?.checked;
  const fusionOn = !!document.getElementById('simTileFusion')?.checked;
  const windMs = Number(document.getElementById('simWind')?.value) || 5;
  if (typeof state !== 'undefined') {
    state.gisSim = { fence: fenceOn, tileFusion: fusionOn, windMs: windMs, running: true };
  }

  if (typeof state !== 'undefined' && state.gisViewMode !== '3d') {
    state.gisViewMode = '3d';
    if (typeof syncGisViewMode === 'function') syncGisViewMode();
  }

  if (fusionOn) {
    if (typeof state !== 'undefined') state.gisTerrain = true;
    if (typeof applyCesiumTerrainFor === 'function') applyCesiumTerrainFor('gisMap', true);
    if (typeof refreshCesiumScene === 'function') refreshCesiumScene('gisMap');
  } else if (typeof applyCesiumTerrainFor === 'function') {
    applyCesiumTerrainFor('gisMap', false);
  }

  const runPreview = function() {
    if (typeof openRoutePreview !== 'function') {
      toast('航线预览模块未加载', 'warn');
      return;
    }
    if (typeof state !== 'undefined') {
      if (!state.routePreview) state.routePreview = { active: false, playing: false, progress: 0, speed: 1, nfzWarned: false };
      state.routePreview.speed = Math.max(0.5, Math.min(3, windMs / 5));
      state.routePreview.simFence = fenceOn;
      state.routePreview.simWindMs = windMs;
    }
    openRoutePreview();
    toast('3D 仿真 · 风速 ' + windMs + ' m/s · 围栏=' + (fenceOn ? 'ON' : 'OFF') + ' · 融合=' + (fusionOn ? 'ON' : 'OFF'));
    document.getElementById('gisSimPanel')?.setAttribute('hidden', '');
  };

  if (typeof state !== 'undefined' && state.gisViewMode === '3d') {
    setTimeout(runPreview, 480);
  } else {
    runPreview();
  }
}

window.runGisSimulation = runGisSimulation;

function findReplayRecordCanvas() {
  const box = document.getElementById('replayMap');
  if (!box) return null;
  const pickVisible = function(inner) {
    if (!inner || inner.style.display === 'none') return null;
    return inner.querySelector('canvas');
  };
  return pickVisible(box.querySelector('.cesium-map-inner'))
    || pickVisible(box.querySelector('.ol-map-inner'))
    || box.querySelector('canvas');
}

function downloadBlob(blob, filename) {
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  a.style.display = 'none';
  document.body.appendChild(a);
  a.click();
  setTimeout(function() {
    URL.revokeObjectURL(url);
    a.remove();
  }, 1000);
}

function initSceneRecording() {
  window.startSceneRecording = function() {
    const canvas = findReplayRecordCanvas();
    $('modalContent').innerHTML = '<h3>场景录制预览</h3>'
      + '<p style="font-size:12px;color:var(--muted);margin:8px 0 0">捕获回放地图 Canvas，录制完成后自动下载 WebM；也可点「保存文件」再次下载。</p>'
      + '<div class="progress-bar" style="margin:12px 0"><div class="progress-fill accent" id="recProgress" style="width:0%"></div></div>'
      + '<div id="recStatus" style="font-size:11px;color:var(--muted)">' + (canvas ? '准备录制…' : '未找到地图 Canvas，请先打开回放页并确保地图已加载') + '</div>'
      + '<div class="modal-actions">'
      + '<button class="btn" onclick="closeModal()">关闭</button>'
      + '<button class="btn btn-primary" id="recStartBtn"' + (canvas ? '' : ' disabled') + '>开始录制 (5s)</button>'
      + '<a class="btn" id="recSaveBtn" style="display:none" download>保存文件</a>'
      + '</div>';
    $('modalOverlay').classList.add('open');

    let recorder = null;
    let chunks = [];
    let progressIv = null;
    let lastBlob = null;
    let lastName = '';

    function setProgress(p) {
      $('recProgress').style.width = Math.min(100, p) + '%';
    }

    function finishRecording() {
      if (progressIv) { clearInterval(progressIv); progressIv = null; }
      $('recStartBtn').disabled = false;
      $('recStartBtn').textContent = '重新录制 (5s)';
      if (!chunks.length) {
        $('recStatus').textContent = '录制失败：未采集到帧数据';
        toast('录制失败', 'warn');
        return;
      }
      const mime = (recorder && recorder.mimeType) || 'video/webm';
      lastBlob = new Blob(chunks, { type: mime });
      lastName = 'replay-' + new Date().toISOString().replace(/[:.]/g, '-').slice(0, 19) + '.webm';
      const saveBtn = $('recSaveBtn');
      saveBtn.style.display = 'inline-block';
      saveBtn.href = URL.createObjectURL(lastBlob);
      saveBtn.download = lastName;
      $('recStatus').textContent = '录制完成 · ' + lastName + ' · ' + (lastBlob.size / 1024).toFixed(1) + ' KB';
      setProgress(100);
      downloadBlob(lastBlob, lastName);
      toast('已保存 ' + lastName);
    }

    $('recSaveBtn').addEventListener('click', function(e) {
      if (!lastBlob) return;
      e.preventDefault();
      downloadBlob(lastBlob, lastName || ('replay-' + Date.now() + '.webm'));
    });

    $('recStartBtn').addEventListener('click', function() {
      const c = findReplayRecordCanvas();
      if (!c || typeof c.captureStream !== 'function') {
        $('recStatus').textContent = '当前浏览器不支持 Canvas.captureStream，请使用 Chrome / Edge';
        toast('无法录制：浏览器不支持', 'warn');
        return;
      }
      if (recorder && recorder.state === 'recording') return;

      chunks = [];
      lastBlob = null;
      $('recSaveBtn').style.display = 'none';
      $('recStartBtn').disabled = true;
      $('recStartBtn').textContent = '录制中…';
      setProgress(0);

      const stream = c.captureStream(30);
      const mimeCandidates = ['video/webm;codecs=vp9', 'video/webm;codecs=vp8', 'video/webm'];
      let mime = '';
      for (let i = 0; i < mimeCandidates.length; i++) {
        if (typeof MediaRecorder !== 'undefined' && MediaRecorder.isTypeSupported(mimeCandidates[i])) {
          mime = mimeCandidates[i];
          break;
        }
      }
      if (!mime) {
        $('recStatus').textContent = 'MediaRecorder 不支持 WebM 编码';
        $('recStartBtn').disabled = false;
        $('recStartBtn').textContent = '开始录制 (5s)';
        toast('无法录制：不支持 WebM', 'warn');
        return;
      }

      try {
        recorder = new MediaRecorder(stream, { mimeType: mime, videoBitsPerSecond: 2500000 });
      } catch (err) {
        $('recStatus').textContent = 'MediaRecorder 初始化失败：' + (err.message || err);
        $('recStartBtn').disabled = false;
        $('recStartBtn').textContent = '开始录制 (5s)';
        return;
      }

      recorder.ondataavailable = function(ev) {
        if (ev.data && ev.data.size) chunks.push(ev.data);
      };
      recorder.onstop = finishRecording;
      recorder.onerror = function() {
        $('recStatus').textContent = '录制出错，请重试';
        $('recStartBtn').disabled = false;
        $('recStartBtn').textContent = '开始录制 (5s)';
      };

      recorder.start(200);
      $('recStatus').textContent = '录制中… 请保持回放地图可见（5 秒）';
      let elapsed = 0;
      progressIv = setInterval(function() {
        elapsed += 200;
        setProgress(elapsed / 5000 * 100);
        $('recStatus').textContent = '录制中… ' + Math.min(100, Math.round(elapsed / 50)) + '%';
        if (elapsed >= 5000) {
          clearInterval(progressIv);
          progressIv = null;
          if (recorder && recorder.state === 'recording') recorder.stop();
        }
      }, 200);
    });
  };

  const hdr = document.querySelector('#view-replay .panel-header');
  if (hdr && !document.getElementById('recSceneBtn')) {
    const b = document.createElement('button');
    b.type = 'button'; b.className = 'btn btn-sm'; b.id = 'recSceneBtn'; b.textContent = '录制';
    hdr.appendChild(b);
    b.addEventListener('click', startSceneRecording);
  }
}

/* ---------- SI-V1 ---------- */
function initVersionVitality() {
  state.magHybridMode = state.magHybridMode || false;
  window.toggleMagHybrid = function(on) {
    state.magHybridMode = on;
    if (typeof drawMap === 'function') drawMap('coverageMap', { coverage: true, hybrid: on });
    toast(on ? '混合模式：叠加 σ 热力 + 覆盖格' : '标准覆盖格模式');
  };
}

function initPhotogrammetry() {
  if (document.getElementById('gisBuildingWhiteBtn')) return;
  const bar = document.getElementById('gisLayerBar');
  if (!bar || document.getElementById('gis3DTilesBtn')) return;
  const btn = document.createElement('button');
  btn.type = 'button'; btn.className = 'btn btn-sm'; btn.id = 'gis3DTilesBtn';
  btn.textContent = '建筑白膜';
  btn.title = 'SI-V1 倾斜摄影 / 3D Tiles 白膜';
  bar.appendChild(btn);
  btn.addEventListener('click', async function() {
    if (state.gisViewMode !== '3d') { toast('请先切换到 3D 视图', 'warn'); return; }
    const next = !state.gisBuildingWhite;
    if (typeof toggleCesiumBuildingWhite !== 'function') return;
    const ok = await toggleCesiumBuildingWhite('gisMap', next);
    if (!ok) state.gisBuildingWhite = false;
    btn.classList.toggle('active', !!state.gisBuildingWhite);
    document.getElementById('gisBuildingWhiteBtn')?.classList.toggle('active', !!state.gisBuildingWhite);
  });
}

function initGrpcTab() {
  window.renderGrpcApi = function(el) {
    el.innerHTML = '<div class="panel-body no-pad"><table><thead><tr><th>服务</th><th>方法</th><th>Proto</th><th>操作</th></tr></thead><tbody>'
      + [['MagMapService', 'GetCoverage', 'mag/v1/coverage.proto'],
         ['MissionService', 'DispatchTask', 'mission/v1/task.proto'],
         ['DeviceGateway', 'StreamTelemetry', 'gateway/v1/telemetry.proto'],
         ['ProdScheduler', 'SubmitJob', 'prod/v1/job.proto'],
        ].map(function(r) {
          return '<tr><td style="font-family:Consolas">' + r[0] + '</td><td>' + r[1]
            + '</td><td style="font-size:10px;color:var(--muted)">' + r[2]
            + '</td><td><button class="btn btn-sm" data-grpc="' + r[0] + '.' + r[1] + '">Unary 试调</button></td></tr>';
        }).join('')
      + '</tbody></table></div>';
    el.querySelectorAll('[data-grpc]').forEach(function(b) {
      b.addEventListener('click', function() {
        if (typeof MagApi !== 'undefined' && MagApi.shouldUseBackend && MagApi.shouldUseBackend() && MagApi.testStreamTrace) {
          MagApi.testStreamTrace({ deviceId: 'trace-dev', pointCode: 'mag-bx', value: 42000 })
            .then(function(r) { toast('链路 trace · ' + b.dataset.grpc + ' · layers=' + (r && r.layers ? r.layers.length : 0)); })
            .catch(function(e) { toast('trace 失败：' + e.message, 'warn'); });
          return;
        }
        toast('gRPC ' + b.dataset.grpc + ' → 请先登录并 ?api=1');
      });
    });
  };
}

function initMqttEndpoint() {
  window.renderMqttEndpoint = function(el) {
    el.innerHTML = '<div class="panel-body"><div class="form-row">'
      + '<div class="form-group" style="margin:0;flex:1"><label>Broker</label><input id="mqttBroker" value="mqtt://127.0.0.1:19001"></div>'
      + '<div class="form-group" style="margin:0;flex:1"><label>主题</label><input id="mqttTopic" value="v1/UAV-001/telemetry/mag"></div></div>'
      + '<button class="btn btn-sm btn-primary" id="mqttSubBtn">订阅</button> '
      + '<button class="btn btn-sm" id="mqttPubBtn">发布测试</button>'
      + '<div id="mqttEndpointLog" style="margin-top:12px;font-family:Consolas,monospace;font-size:11px;max-height:180px;overflow:auto;border:1px solid var(--border);padding:8px;border-radius:6px"></div></div>';
    const log = el.querySelector('#mqttEndpointLog');
    el.querySelector('#mqttSubBtn').addEventListener('click', function() {
      log.innerHTML = '<div style="color:var(--green)">SUB ' + $('mqttTopic').value + ' QoS1 OK</div>' + log.innerHTML;
    });
    el.querySelector('#mqttPubBtn').addEventListener('click', function() {
      log.innerHTML = '<div style="color:var(--accent)">PUB ' + $('mqttTopic').value + ' {"Bx":23001} OK</div>' + log.innerHTML;
    });
  };
}

function initGlobalPlaylist() {
  window.renderGlobalPlaylist = function() {
    const el = document.getElementById('globalPlaylistBar');
    if (!el) return;
    el.innerHTML = GlobalPlaylist.items.length
      ? GlobalPlaylist.items.map(function(it) {
          return '<button class="btn btn-sm' + (GlobalPlaylist.currentId === it.id ? ' active' : '') + '" data-pl="' + it.id + '">' + it.id + '</button>';
        }).join('')
      : '<span style="font-size:10px;color:var(--muted)">播放列表为空</span>';
    el.querySelectorAll('[data-pl]').forEach(function(b) {
      b.addEventListener('click', function() { GlobalPlaylist.play(b.dataset.pl); });
    });
  };
  if (typeof EventBus !== 'undefined') EventBus.on('playlist:change', renderGlobalPlaylist);
}

function initScreenStrip() {
  window.toggleScreenStrip = function(show) {
    let el = document.getElementById('screenStripOverlay');
    if (!show) { if (el) el.remove(); return; }
    if (!el) {
      el = document.createElement('div');
      el.id = 'screenStripOverlay';
      el.className = 'screen-strip-overlay';
      el.innerHTML = '<div class="screen-strip-bar"><span>透明条带窗 · 10.101 远控</span><button class="btn btn-sm" id="stripClose">✕</button></div>';
      document.body.appendChild(el);
      el.querySelector('#stripClose').addEventListener('click', function() { toggleScreenStrip(false); });
    }
  };
  const hdr = document.querySelector('#view-monitor .panel-header');
  if (hdr && !document.getElementById('stripBtn')) {
    const b = document.createElement('button');
    b.className = 'btn btn-sm'; b.id = 'stripBtn'; b.textContent = '条带窗';
    hdr.appendChild(b);
    b.addEventListener('click', function() { toggleScreenStrip(true); });
  }
}

/* ---------- SEC-V1 ---------- */
function initMfaLogin() {
  const box = document.querySelector('.login-box');
  if (!box || document.getElementById('loginOtp')) return;
  const fg = document.createElement('div');
  fg.className = 'form-group';
  fg.innerHTML = '<label>OTP 验证码 (MFA)</label><input id="loginOtp" placeholder="6 位数字" maxlength="6" value="123456">';
  box.insertBefore(fg, box.querySelector('#loginBtn'));
}

function initUserDisable() {
  window.renderUsersWithDisable = function(el) {
    const users = [
      { u:'admin', r:'系统管理员', on:true }, { u:'zhanggui', r:'任务规划员', on:true },
      { u:'lishen', r:'任务审核员', on:true }, { u:'wangfei', r:'飞行操作员', on:true },
      { u:'zhaoalgo', r:'数据分析工程师', on:true }, { u:'test_locked', r:'测试账号', on:false },
    ];
    el.innerHTML = '<div class="panel-body no-pad"><table><thead><tr><th>用户名</th><th>角色</th><th>状态</th><th>策略</th><th>操作</th></tr></thead><tbody>'
      + users.map(function(u) {
        return '<tr><td>' + u.u + '</td><td>' + u.r + '</td>'
          + '<td><span class="tag ' + (u.on ? 'tag-online' : 'tag-fail') + '">' + (u.on ? '启用' : '禁用') + '</span></td>'
          + '<td style="font-size:10px;color:var(--muted)">' + (u.on ? '—' : 'API 访问阻断') + '</td>'
          + '<td><button class="btn btn-sm" data-toggle-user="' + u.u + '">' + (u.on ? '禁用' : '启用') + '</button></td></tr>';
      }).join('') + '</tbody></table></div>';
    el.querySelectorAll('[data-toggle-user]').forEach(function(b) {
      b.addEventListener('click', function() {
        toast('用户 ' + b.dataset.toggleUser + ' 状态已切换（原型）', 'warn');
        addAudit('用户状态变更', ROLES[state.roleIdx].name, b.dataset.toggleUser);
      });
    });
  };
}

function initAbnormalAlerts() {
  window.abnormalAlerts = [];
  window.pushAbnormalAlert = function(msg) {
    abnormalAlerts.unshift({ time: new Date().toLocaleTimeString('zh-CN'), msg: msg });
    if (abnormalAlerts.length > 20) abnormalAlerts.pop();
    renderAbnormalAlertStream();
  };
  window.renderAbnormalAlertStream = function() {
    const el = document.getElementById('abnormalAlertStream');
    if (!el) return;
    el.innerHTML = abnormalAlerts.map(function(a) {
      return '<div style="padding:4px 0;border-bottom:1px dashed var(--border);color:var(--red)"><span style="color:var(--muted)">' + a.time + '</span> ' + a.msg + '</div>';
    }).join('') || '<span style="color:var(--muted)">暂无异常操作</span>';
  };
}

function init403Page() {
  window.show403 = function(reason) {
    let el = document.getElementById('page403');
    if (!el) {
      el = document.createElement('div');
      el.id = 'page403';
      el.className = 'page-403';
      el.innerHTML = '<div class="page-403-box"><h2>403 Forbidden</h2><p id="page403Reason"></p><button class="btn btn-primary" id="page403Back">返回工作台</button></div>';
      document.querySelector('.main').appendChild(el);
      el.querySelector('#page403Back').addEventListener('click', function() { hide403(); switchView('dashboard'); });
    }
    el.querySelector('#page403Reason').textContent = reason || I18N[state.lang || 'zh'].forbidden;
    el.classList.add('open');
  };
  window.hide403 = function() {
    const el = document.getElementById('page403');
    if (el) el.classList.remove('open');
  };
  const orig = window.hasPerm;
  window.hasPerm = function(v) {
    if (state.force403) return false;
    return orig(v);
  };
}

function initSecurityBaseline() {
  window.renderSecurityBaseline = function(el) {
    const checks = [
      { name:'TLS 1.3', ok:true }, { name:'密码复杂度策略', ok:true }, { name:'会话超时 30min', ok:true },
      { name:'审计日志完整性', ok:true }, { name:'设备证书双向认证', ok:false }, { name:'敏感字段加密', ok:false },
    ];
    el.innerHTML = '<div class="panel"><div class="panel-header">安全基线自检 <button class="btn btn-sm btn-primary" id="baselineRun">立即检测</button></div><div class="panel-body" id="baselineResults">'
      + checks.map(function(c) {
        return '<div class="stat-row"><span class="k">' + c.name + '</span><span class="tag ' + (c.ok ? 'tag-online' : 'tag-fail') + '">' + (c.ok ? '通过' : '未通过') + '</span></div>';
      }).join('') + '</div></div>';
    el.querySelector('#baselineRun').addEventListener('click', function() {
      toast('基线检测完成 · 4/6 通过', checks.every(function(c) { return c.ok; }) ? 'ok' : 'warn');
    });
  };
}

/* ---------- OPS-V1 ---------- */
function initIconSystem() {
  state.iconConfig = { mode:'2d', size:24, headingAdjust:true };
  window.renderIconSystem = function(el) {
    el.innerHTML = '<div class="panel"><div class="panel-header">图标系统</div><div class="panel-body">'
      + '<label class="map-layer-opt"><input type="radio" name="iconMode" value="2d" checked> 2D SVG</label> '
      + '<label class="map-layer-opt"><input type="radio" name="iconMode" value="3d"> 3D 模型</label>'
      + '<div class="form-group" style="margin-top:10px"><label>尺寸</label><input type="range" id="iconSize" min="16" max="48" value="24"></div>'
      + '<label class="map-layer-opt"><input type="checkbox" id="iconHeading" checked> 姿态角调整</label>'
      + '<div style="margin-top:12px;font-size:32px;text-align:center" id="iconPreview">✈</div></div></div>';
  };
}

function initI18n() {
  state.lang = state.lang || 'zh';
  window.applyI18n = function() {
    const t = I18N[state.lang];
    const bc = { dashboard:t.dashboard, gis:t.gis, tasks:t.tasks, replay:t.replay };
    if (bc[state.view]) $('breadcrumb').textContent = bc[state.view];
    document.documentElement.lang = state.lang === 'en' ? 'en' : 'zh-CN';
  };
  window.toggleLang = function() {
    state.lang = state.lang === 'zh' ? 'en' : 'zh';
    applyI18n();
    toast(state.lang === 'en' ? 'Language: English' : '语言：中文');
  };
  const hdr = document.querySelector('.header-actions');
  if (hdr && !document.getElementById('langToggle')) {
    const b = document.createElement('button');
    b.className = 'btn btn-sm'; b.id = 'langToggle'; b.textContent = '中/EN';
    b.title = 'OPS-V1 I18n 切换';
    hdr.insertBefore(b, hdr.firstChild);
    b.addEventListener('click', toggleLang);
  }
}

function initMonitorDashboard() {
  window.renderMonitorDashboard = function(el) {
    el.innerHTML = '<div class="kpi-row" style="grid-template-columns:repeat(4,1fr)">'
      + [{ l:'API QPS', v:'128', c:'accent' }, { l:'P99 延迟', v:'42ms', c:'green' }, { l:'错误率', v:'0.3%', c:'yellow' }, { l:'活跃连接', v:'24', c:'accent' }]
        .map(function(k) { return '<div class="kpi"><div class="label">' + k.l + '</div><div class="value ' + k.c + '">' + k.v + '</div></div>'; }).join('')
      + '</div><div class="panel"><div class="panel-header">API 指标</div><div class="panel-body" style="font-family:Consolas,monospace;font-size:11px">'
      + '/api/v1/missions → 200 (45ms)<br>/api/v1/mag-maps → 200 (32ms)<br>/ws/monitor → 101 Switching<br>device-gateway gRPC → OK</div></div>';
  };
}

function initAlertRealtime() {
  let rtCount = 0;
  window.pushRealtimeAlert = function() {
    if (state.view !== 'alerts') return;
    rtCount++;
    const el = document.getElementById('alertRealtimeBanner');
    if (el) el.textContent = '实时推送 · 已收到 ' + rtCount + ' 条 (WebSocket Mock)';
  };
  const hdr = document.querySelector('#view-alerts .panel-header');
  if (hdr && !document.getElementById('alertRealtimeBanner')) {
    const s = document.createElement('span');
    s.id = 'alertRealtimeBanner';
    s.style.cssText = 'font-weight:400;font-size:10px;color:var(--green);margin-left:8px';
    s.textContent = 'WebSocket 监听中';
    hdr.appendChild(s);
  }
  if (typeof WebSocketBus !== 'undefined') WebSocketBus.connect();
}

function initLogTrace() {
  window.renderLogTrace = function(el) {
    el.innerHTML = '<div class="panel"><div class="panel-header">日志 Trace 检索</div><div class="panel-body">'
      + '<div class="form-row"><div class="form-group" style="margin:0"><label>Trace ID</label><input id="logTraceId" placeholder="trace-abc123"></div>'
      + '<div class="form-group" style="margin:0"><label>级别</label><select id="logLevel"><option>全部</option><option>ERROR</option><option>WARN</option><option>INFO</option></select></div></div>'
      + '<button class="btn btn-sm btn-primary" id="logTraceSearch">检索</button></div>'
      + '<div class="panel-body" id="logTraceResults" style="font-family:Consolas,monospace;font-size:11px;max-height:280px;overflow:auto;border-top:1px solid var(--border)">'
      + '<div><span style="color:var(--muted)">trace-abc123</span> [INFO] gateway → mission.dispatch</div>'
      + '<div><span style="color:var(--muted)">trace-abc123</span> [INFO] mqtt publish cmd/task</div>'
      + '<div><span style="color:var(--yellow)">trace-def456</span> [WARN] mag-processor GPU load 89%</div></div></div>';
    el.querySelector('#logTraceSearch').addEventListener('click', function() {
      toast('Trace 检索完成');
    });
  };
}

function initContainerMetrics() {
  window.renderContainerMetrics = function(el) {
    const pods = [
      { name:'device-gateway-7f8b', cpu:'89%', mem:'512Mi', restarts:2 },
      { name:'mag-processor-3a2c', cpu:'67%', mem:'4Gi', restarts:0 },
      { name:'ruoyi-admin-5d1e', cpu:'23%', mem:'1.2Gi', restarts:0 },
    ];
    el.innerHTML = '<div class="panel"><div class="panel-header">容器 Pod 指标</div><div class="panel-body no-pad"><table><thead><tr><th>Pod</th><th>CPU</th><th>内存</th><th>重启</th></tr></thead><tbody>'
      + pods.map(function(p) {
        return '<tr><td style="font-family:Consolas;font-size:11px">' + p.name + '</td><td>' + p.cpu + '</td><td>' + p.mem + '</td><td>' + p.restarts + '</td></tr>';
      }).join('') + '</tbody></table></div></div>';
  };
}

function initRuntimeMapping() {
  window.renderRuntimeMapping = function(el) {
    el.innerHTML = '<div class="panel"><div class="panel-header">运行时映射库 · 属性注入</div><div class="panel-body">'
      + '<div class="form-group"><label>源字段</label><input value="telemetry.magnetic.Bx"></div>'
      + '<div class="form-group"><label>目标属性</label><input value="gis.layer.heatmap.value"></div>'
      + '<div class="form-group"><label>转换</label><select><option>linear</option><option>log</option><option>custom JS</option></select></div>'
      + '<button class="btn btn-sm btn-primary" id="mappingInject">注入映射</button></div></div>';
    el.querySelector('#mappingInject').addEventListener('click', function() { toast('属性映射已注入运行时库'); });
  };
}

/* ---------- PY-V1 ---------- */
function renderPythonView() {
  const el = document.getElementById('pythonContent');
  if (!el) return;
  el.innerHTML = '<div class="tabs" id="pyTabs">'
    + '<div class="tab active" data-py="queue">任务队列</div>'
    + '<div class="tab" data-py="workers">Worker 监控</div>'
    + '<div class="tab" data-py="instances">实例管理</div>'
    + '<div class="tab" data-py="dag">DAG 编排</div>'
    + '<div class="tab" data-py="types">调度类型</div></div>'
    + '<div id="pyPanel"></div>';
  renderPyPanel('queue');
  el.querySelector('#pyTabs').addEventListener('click', function(e) {
    if (!e.target.dataset.py) return;
    el.querySelectorAll('#pyTabs .tab').forEach(function(t) { t.classList.remove('active'); });
    e.target.classList.add('active');
    renderPyPanel(e.target.dataset.py);
  });
}

function renderPyPanel(tab) {
  const el = document.getElementById('pyPanel');
  if (!el) return;
  if (tab === 'queue') {
    el.innerHTML = '<div class="panel" style="margin-top:12px"><div class="panel-header">Python 任务队列</div><div class="panel-body no-pad"><table><thead><tr><th>Job ID</th><th>类型</th><th>优先级</th><th>Worker</th><th>状态</th></tr></thead><tbody>'
      + [{ id:'JOB-101', type:'mag_solver', pri:'高', worker:'worker-01', st:'RUNNING' },
         { id:'JOB-102', type:'preprocess', pri:'中', worker:'worker-03', st:'QUEUED' },
         { id:'JOB-103', type:'quality_check', pri:'低', worker:'—', st:'PENDING' },
        ].map(function(j) {
          return '<tr><td>' + j.id + '</td><td>' + j.type + '</td><td>' + j.pri + '</td><td>' + j.worker + '</td><td><span class="tag tag-running">' + j.st + '</span></td></tr>';
        }).join('') + '</tbody></table></div></div>';
  } else if (tab === 'workers') {
    el.innerHTML = '<div class="grid-2" style="margin-top:12px">' + PY_WORKERS.map(function(w) {
      return '<div class="panel"><div class="panel-header">' + w.id + ' · ' + w.host + '</div><div class="panel-body">'
        + '<div class="stat-row"><span class="k">CPU</span><span>' + w.cpu + '%</span></div>'
        + '<div class="stat-row"><span class="k">内存</span><span>' + w.mem + '%</span></div>'
        + '<div class="stat-row"><span class="k">GPU</span><span>' + w.gpu + '%</span></div>'
        + '<div class="stat-row"><span class="k">任务数</span><span>' + w.tasks + '</span></div></div></div>';
    }).join('') + '</div>';
  } else if (tab === 'instances') {
    el.innerHTML = '<div class="panel" style="margin-top:12px"><div class="panel-header">算法实例 <button class="btn btn-sm btn-primary" id="pyNewInst">+ 新建</button></div><div class="panel-body no-pad"><table><thead><tr><th>实例</th><th>类型</th><th>镜像</th><th>CPU</th><th>内存</th><th>GPU</th><th>状态</th></tr></thead><tbody>'
      + PY_INSTANCES.map(function(i) {
        return '<tr><td>' + i.id + '</td><td>' + i.type + '</td><td style="font-size:10px">' + i.image + '</td><td>' + i.cpu + '</td><td>' + i.mem + '</td><td>' + i.gpu + '</td><td><span class="tag ' + (i.status === 'running' ? 'tag-online' : 'tag-offline') + '">' + i.status + '</span></td></tr>';
      }).join('') + '</tbody></table></div></div>';
    el.querySelector('#pyNewInst')?.addEventListener('click', function() { toast('新建算法实例（原型）'); });
  } else if (tab === 'dag') {
    el.innerHTML = '<div class="panel" style="margin-top:12px"><div class="panel-header">工作流 DAG</div><div class="panel-body"><div class="py-dag">'
      + '<div class="py-dag-node">原始数据</div><span class="py-dag-arrow">→</span>'
      + '<div class="py-dag-node">预处理</div><span class="py-dag-arrow">→</span>'
      + '<div class="py-dag-node">磁图解算</div><span class="py-dag-arrow">→</span>'
      + '<div class="py-dag-node">质量校验</div><span class="py-dag-arrow">→</span>'
      + '<div class="py-dag-node">成品入库</div></div>'
      + '<details style="margin-top:12px"><summary style="cursor:pointer;font-size:12px;color:var(--accent)">JSON 定义</summary>'
      + '<pre style="font-size:10px;margin-top:8px;color:var(--muted)">{"nodes":["raw","pre","solve","qa","store"],"edges":[["raw","pre"],["pre","solve"],["solve","qa"],["qa","store"]]}</pre></details></div></div>';
  } else {
    el.innerHTML = '<div class="panel" style="margin-top:12px"><div class="panel-header">算法调度类型</div><div class="panel-body">'
      + ['mag_solver','preprocess','quality_check','drift_correct','fusion'].map(function(t) {
        return '<label class="map-layer-opt"><input type="checkbox" checked> ' + t + '</label>';
      }).join('<br>') + '</div></div>';
  }
}

function initPyScheduleTypes() {}
function initPyInstances() {}
function initPyWorkflow() {}
function initPyQueueWorker() { window.renderPythonView = renderPythonView; }
function initPyPersistence() {
  state.pyCache = JSON.parse(localStorage.getItem('py_job_cache') || '[]');
  window.savePyCache = function(job) {
    state.pyCache.unshift(job);
    if (state.pyCache.length > 50) state.pyCache.pop();
    localStorage.setItem('py_job_cache', JSON.stringify(state.pyCache));
  };
}

/* ---------- RF-V1 ---------- */
function initDatasourceView() {
  window.renderDatasource = function() {
    const el = document.getElementById('datasourceContent');
    if (!el) return;
    el.innerHTML = '<div class="panel"><div class="panel-header">数据源管理 · /datasource <button class="btn btn-sm btn-primary" id="dsAddBtn">+ 注册</button></div>'
      + '<div class="panel-body no-pad"><table><thead><tr><th>ID</th><th>名称</th><th>类型</th><th>连接</th><th>状态</th><th>规模</th><th>操作</th></tr></thead><tbody>'
      + DATASOURCES.map(function(d) {
        return '<tr><td>' + d.id + '</td><td>' + d.name + '</td><td>' + d.type + '</td><td style="font-family:Consolas;font-size:11px">' + d.host + '</td>'
          + '<td><span class="tag ' + (d.status === 'online' ? 'tag-online' : 'tag-pending') + '">' + d.status + '</span></td>'
          + '<td>' + d.records + '</td><td><button class="btn btn-sm" data-test-ds="' + d.id + '">探活</button></td></tr>';
      }).join('') + '</tbody></table></div></div>';
    el.querySelectorAll('[data-test-ds]').forEach(function(b) {
      b.addEventListener('click', function() { toast('探活 ' + b.dataset.testDs + ' → OK'); });
    });
    el.querySelector('#dsAddBtn')?.addEventListener('click', function() { toast('注册新数据源（原型）'); });
  };
}

function initRouteIndex() {
  window.renderRouteIndex = function() {
    const el = document.getElementById('routeIndexContent');
    if (!el) return;
    el.innerHTML = '<div class="panel"><div class="panel-header">RF-V1 路由对照 · Hash 导航</div><div class="panel-body no-pad"><table><thead><tr><th>路径</th><th>视图</th><th>状态</th><th>操作</th></tr></thead><tbody>'
      + RF_ROUTES.map(function(r) {
        return '<tr><td style="font-family:Consolas;font-size:11px">#' + r.path + '</td><td>' + r.label + '</td>'
          + '<td><span class="tag tag-online">' + r.status + '</span></td>'
          + '<td><button class="btn btn-sm" data-nav-route="' + r.path + '">跳转</button></td></tr>';
      }).join('') + '</tbody></table></div></div>';
    el.querySelectorAll('[data-nav-route]').forEach(function(b) {
      b.addEventListener('click', function() {
        if (typeof navigateHashRoute === 'function') navigateHashRoute(b.dataset.navRoute);
        else if (typeof setHashRoute === 'function') setHashRoute(b.dataset.navRoute);
      });
    });
  };
}

function initCesiumLodSwitch() {
  state.cesiumLod = state.cesiumLod || 'overview';
  const LOD_LEVELS = [
    { id:'overview', label:'总览' }, { id:'slide', label:'滑览' }, { id:'preview', label:'预览' }, { id:'detail', label:'高精' },
  ];
  const hdr = document.querySelector('#view-gis .gis-view-switch');
  if (!hdr || document.getElementById('gisLodSwitch')) return;
  const sel = document.createElement('select');
  sel.id = 'gisLodSwitch';
  sel.className = 'btn btn-sm';
  sel.title = 'P0 Cesium LOD 页级切换';
  LOD_LEVELS.forEach(function(l) { sel.innerHTML += '<option value="' + l.id + '">' + l.label + '</option>'; });
  hdr.parentElement.insertBefore(sel, hdr.nextSibling);
  sel.addEventListener('change', function() {
    state.cesiumLod = sel.value;
    if (state.gisViewMode !== '3d') { state.gisViewMode = '3d'; if (typeof syncGisViewMode === 'function') syncGisViewMode(); }
    const altMap = { overview: 2000, slide: 800, preview: 300, detail: 80 };
    toast('3D LOD → ' + sel.options[sel.selectedIndex].text + ' · 相机高度 ~' + altMap[sel.value] + 'm');
    if (typeof flyCesiumToLod === 'function') flyCesiumToLod('gisMap', altMap[sel.value]);
  });
}

function initOlSvgOptimize() {
  state.olSvgOptimize = true;
  document.body.classList.add('ol-svg-optimized');
}

function flyCesiumToLod(mapId, height) {
  const entry = typeof getCesiumEntry === 'function' ? getCesiumEntry(mapId) : null;
  if (!entry || !entry.viewer) return;
  const c = entry.viewer.camera;
  const carto = c.positionCartographic;
  c.flyTo({
    destination: Cesium.Cartesian3.fromRadians(carto.longitude, carto.latitude, height),
    duration: 0.8,
  });
}

/* ---------- 差距对照面板 ---------- */
function renderGapChecklist(filterMod) {
  const el = document.getElementById('gapChecklistBody');
  if (!el) return;
  let list = GAP_CHECKLIST.slice();
  if (filterMod && filterMod !== 'all') list = list.filter(function(g) { return g.mod === filterMod; });
  const done = list.filter(function(g) { return gapImplStatus[g.id] === 'done'; }).length;
  $('gapStats').textContent = done + ' / ' + list.length + ' 已实现';
  el.innerHTML = '<table><thead><tr><th>编号</th><th>模块</th><th>需求项</th><th>优先级</th><th>状态</th><th>演示</th></tr></thead><tbody>'
    + list.map(function(g) {
      const st = gapImplStatus[g.id] === 'done' ? 'tag-online' : 'tag-pending';
      const stLabel = gapImplStatus[g.id] === 'done' ? '已实现' : '待实现';
      return '<tr><td>' + g.id + '</td><td>' + g.mod + '</td><td>' + g.name + '</td><td>' + (g.pri || '—') + '</td>'
        + '<td><span class="tag ' + st + '">' + stLabel + '</span></td>'
        + '<td>' + (g.demo ? '<button class="btn btn-sm" data-gap-demo="' + g.demo + '">前往</button>' : '—') + '</td></tr>';
    }).join('') + '</tbody></table>';
  el.querySelectorAll('[data-gap-demo]').forEach(function(b) {
    b.addEventListener('click', function() { navigateToGapDemo(b.dataset.gapDemo); });
  });
}

function navigateToGapDemo(demo) {
  hide403();
  const map = {
    gis:'gis', tasks:'tasks', replay:'replay', devices:'devices', magmap:'magmap',
    api:'api', system:'system', ops:'ops', alerts:'alerts', monitor:'monitor',
    algo:'algo', python:'python', datasource:'datasource', audit:'audit', login:'login', global:'gaps',
  };
  if (demo === 'login') { $('loginOverlay').style.display = 'flex'; return; }
  if (map[demo]) switchView(map[demo]);
}

function bindGapPanelEvents() {
  document.getElementById('gapModFilter')?.addEventListener('change', function(e) {
    renderGapChecklist(e.target.value);
  });
}

window.GAP_CHECKLIST = GAP_CHECKLIST;
window.GlobalPlaylist = GlobalPlaylist;
window.GisEditHistory = GisEditHistory;
window.initAllGaps = initAllGaps;
window.renderGapChecklist = renderGapChecklist;
window.renderPythonView = renderPythonView;
window.renderPyPanel = renderPyPanel;
window.navigateToGapDemo = navigateToGapDemo;
window.flyCesiumToLod = flyCesiumToLod;
window.gapImplStatus = gapImplStatus;
