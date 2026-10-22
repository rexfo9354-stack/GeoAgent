/* ALG-V1 · 载体磁标定 + GNSS 拒止导航算法 · 原型交互 */
'use strict';

// ========== SM-5 载体磁补偿系数 7 态 ==========
const SM5_STATES = [
  { key: 'DRAFT', label: '草稿' }, { key: 'PENDING_REVIEW', label: '待确认' },
  { key: 'ACTIVE', label: '生效中' }, { key: 'DEPRECATED', label: '已过期' },
  { key: 'SUPERSEDED', label: '已替换' }, { key: 'REJECTED', label: '已否决' },
  { key: 'ARCHIVED', label: '已归档' },
];
const SM5_TAG = {
  DRAFT: 'tag-draft', PENDING_REVIEW: 'tag-pending', ACTIVE: 'tag-online',
  DEPRECATED: 'tag-fail', SUPERSEDED: 'tag-offline', REJECTED: 'tag-fail', ARCHIVED: 'tag-offline',
};
function sm5Label(k) { return (SM5_STATES.find(function(s) { return s.key === k; }) || {}).label || k; }
function sm5Idx(k) { return SM5_STATES.findIndex(function(s) { return s.key === k; }); }

function _magApiMode(){ return !!(window.__MAG_VUE_HOST__||window.__MAG_EMBED__); }

const _MOCK_CALIB_COEFFS = [
  { id: 'CC-001', deviceId: 'UAV-003', version: 'CAL-v1.0.20260801', status: 'ACTIVE', method: 'multi_heading', residualRms: 28, maxResidual: 45, validTo: '2026-12-01', missionId: 'CAL-2026-0018', projectId: 'proj-east' },
  { id: 'CC-002', deviceId: 'UAV-001', version: 'CAL-v1.0.20260715', status: 'ACTIVE', method: 'yaw_spin', residualRms: 35, maxResidual: 48, validTo: '2026-11-15', missionId: 'CAL-2026-0010', projectId: 'proj-east' },
  { id: 'CC-003', deviceId: 'UAV-005', version: '—', status: 'DEPRECATED', method: '—', residualRms: null, maxResidual: null, validTo: '2026-08-01', missionId: '—', projectId: 'proj-east' },
  { id: 'CC-004', deviceId: 'UAV-009', version: 'CAL-v1.0.20260620', status: 'ACTIVE', method: 'multi_heading', residualRms: 31, maxResidual: 42, validTo: '2026-10-20', missionId: 'CAL-2026-0005', projectId: 'proj-east' },
  { id: 'CC-005', deviceId: 'UAV-003', version: 'CAL-v0.9.20260301', status: 'SUPERSEDED', method: 'multi_heading', residualRms: 52, maxResidual: 78, validTo: '2026-06-01', missionId: 'CAL-2026-0001', projectId: 'proj-east' },
];
let CALIB_COEFFS = _magApiMode() ? [] : _MOCK_CALIB_COEFFS.slice();

const _MOCK_ALG_PY_JOBS = [
  { id: 'JOB-CAL-01', type: 'calib_solve', pri: '高', worker: 'worker-03', st: 'SUCCEEDED', src: 'CAL-2026-0018' },
  { id: 'JOB-CAL-02', type: 'calib_solve', pri: '高', worker: '—', st: 'QUEUED', src: 'CAL-2026-0022' },
  { id: 'JOB-NAV-01', type: 'nav_replay_eval', pri: '中', worker: 'worker-01', st: 'RUNNING', src: 'GNSS-2026-0015' },
  { id: 'JOB-IGRF-01', type: 'igrf_correct', pri: '低', worker: 'worker-02', st: 'RUNNING', src: 'PROD-0045' },
];
let ALG_PY_JOBS = _magApiMode() ? [] : _MOCK_ALG_PY_JOBS.slice();

function getActiveCalib(deviceId) {
  return CALIB_COEFFS.find(function(c) {
    return c.deviceId === deviceId && c.status === 'ACTIVE';
  });
}

function isCalibValid(deviceId) {
  const c = getActiveCalib(deviceId);
  if (!c || !c.validTo || c.validTo === '—') return false;
  return new Date(c.validTo) >= new Date('2026-09-08');
}

function validateGnssPublish(task, deviceId) {
  if (!task.magMap) return { ok: false, msg: 'GNSS 拒止任务必须绑定有效磁图版本' };
  const mags = typeof usableMagProducts === 'function' && typeof filterByProject === 'function'
    ? usableMagProducts(filterByProject(typeof MAG_PRODUCTS !== 'undefined' ? MAG_PRODUCTS : []))
    : [];
  const hit = mags.find(function(m) { return m.ver === task.magMap; });
  if (!hit) return { ok: false, msg: '磁图 ' + task.magMap + ' 非 CURRENT/GRAY 或未在有效期内 (SM-3)' };
  const dev = deviceId || task.dev;
  if (dev && dev !== '—' && !isCalibValid(dev)) {
    return { ok: false, msg: '终端 ' + dev + ' 无 ACTIVE 标定系数或已过期 (SM-5) · 请先完成载体磁标定' };
  }
  return { ok: true };
}

function validateCalibPublish(task) {
  if (!task.calibMethod) return { ok: false, msg: '标定任务必须选择标定方法 (multi_heading / yaw_spin)' };
  return { ok: true };
}

function taskTypeLabel(tp) {
  if (tp === '建图') return '建图任务';
  if (tp === '复测') return '复测任务';
  if (tp === 'GNSS') return 'GNSS 导航';
  if (tp === '标定') return '载体标定';
  return tp;
}

function patchAlgTasksData() {
  if (typeof TASKS === 'undefined') return;
  /* Vue 嵌入 / 已接 Java 后端：标定任务从 mission 表读取，不再注入 mock 行 */
  if (_magApiMode() || (typeof state !== 'undefined' && state._magBackend)) { return; }
  if (!TASKS.find(function(t) { return t.id === 'CAL-2026-0022'; })) {
    TASKS.splice(3, 0,
      { id: 'CAL-2026-0022', type: '标定', name: 'UAV-005 旋回标定', status: '待审核', smState: 'PENDING_REVIEW', dev: '—', progress: 0, time: '2026-09-08 11:30', region: '华东试验场', waypoints: 1, sampleRate: 50, magMap: null, calibMethod: 'yaw_spin', spinRateDps: 10, projectId: 'proj-east' },
      { id: 'CAL-2026-0018', type: '标定', name: 'UAV-003 多航向标定', status: '已归档', smState: 'ARCHIVED', dev: 'UAV-003', progress: 100, time: '2026-08-01 09:00', region: '华东试验场', waypoints: 8, sampleRate: 20, magMap: null, calibMethod: 'multi_heading', residualRms: 28, projectId: 'proj-east' }
    );
  }
  const gnss = TASKS.find(function(t) { return t.id === 'GNSS-2026-0015'; });
  if (gnss) {
    gnss.fusionMode = gnss.fusionMode || 'mag_imu';
    gnss.filterAlgorithm = gnss.filterAlgorithm || 'EKF';
    gnss.matchAlgorithm = gnss.matchAlgorithm || 'corr_2d';
    gnss.scenarioId = gnss.scenarioId || 'open_field';
    gnss.plThreshold = gnss.plThreshold || 8;
    gnss.matchScore = gnss.matchScore || 0.84;
    gnss.navState = gnss.navState || 'normal';
    gnss.calibVer = 'CAL-v1.0.20260801';
  }
}

function patchAlgDevicesData() {
  if (typeof DEVICES === 'undefined') return;
  DEVICES.forEach(function(d) {
    if (d.calibVer != null) return;
    const c = getActiveCalib(d.id);
    d.calibVer = c ? c.version : '—';
    d.calibStatus = c ? c.status : (d.id === 'UAV-005' ? '缺失' : '—');
    d.magCalibCap = d.id !== 'UAV-012';
  });
}

function patchAlgAlertsData() {
  if (typeof ALERTS === 'undefined') return;
  if (!ALERTS.find(function(a) { return a.id === 6; })) {
    ALERTS.unshift({ id: 6, level: '警告', time: '10:15:00', msg: 'UAV-005 载体磁标定缺失/过期，无法发布 GNSS 拒止任务', dev: 'UAV-005', resolved: false, projectId: 'proj-east' });
  }
  if (!ALERTS.find(function(a) { return a.id === 7; })) {
    ALERTS.unshift({ id: 7, level: '严重', time: '09:55:20', msg: 'GNSS-0015 · PL=9.2m 超阈值 8m，navState→degraded', dev: 'UAV-003', resolved: false, projectId: 'proj-east' });
  }
}

function patchAlgDataRecords() {
  if (typeof DATA_ALL === 'undefined') return;
  if (!DATA_ALL.find(function(d) { return d.id === 'D-88007'; })) {
    DATA_ALL.push(
      { id: 'D-88007', type: '标定采样', task: 'CAL-0018', dev: 'UAV-003', time: '09:00:05', size: '8MB', hash: 'OK' },
      { id: 'D-88008', type: '导航遥测', task: 'GNSS-0015', dev: 'UAV-003', time: '09:00:12', size: '12MB', hash: 'OK' }
    );
  }
}

function renderTaskDetailAlgExtras(t) {
  if (!t) return '';
  let html = '';
  if (t.type === '标定') {
    html += '<div class="stat-row"><span class="k">标定方法</span><span>' + (t.calibMethod === 'yaw_spin' ? '旋回法 (4.4.2)' : '多航向比对 (4.4.1)') + '</span></div>';
    if (t.spinRateDps) html += '<div class="stat-row"><span class="k">旋回参数</span><span>' + t.spinRateDps + ' °/s</span></div>';
    if (t.residualRms) html += '<div class="stat-row"><span class="k">残差 RMS</span><span style="color:var(--green)">' + t.residualRms + ' nT</span></div>';
    html += '<div class="stat-row"><span class="k">产出</span><span>mag_calib_coeff (DE-18)</span></div>';
  }
  if (t.type === 'GNSS') {
    html += '<div class="stat-row"><span class="k">融合模式</span><span>' + (t.fusionMode || 'mag_imu') + '</span></div>';
    html += '<div class="stat-row"><span class="k">滤波算法</span><span>' + (t.filterAlgorithm || (typeof getAlgoFusionConfig === 'function' ? getAlgoFusionConfig().filter : 'EKF')) + '</span></div>';
    html += '<div class="stat-row"><span class="k">匹配算法</span><span>' + (t.matchAlgorithm || 'corr_2d') + '</span></div>';
    html += '<div class="stat-row"><span class="k">标定版本</span><span>' + (t.calibVer || '—') + '</span></div>';
    if (t.matchScore != null) html += '<div class="stat-row"><span class="k">匹配得分</span><span style="color:' + (t.matchScore >= 0.6 ? 'var(--green)' : 'var(--red)') + '">' + t.matchScore.toFixed(2) + '</span></div>';
    if (t.navState) html += '<div class="stat-row"><span class="k">导航状态</span><span class="tag ' + (t.navState === 'normal' ? 'tag-online' : t.navState === 'degraded' ? 'tag-pending' : 'tag-fail') + '">' + t.navState + '</span></div>';
    if (t.plThreshold) html += '<div class="stat-row"><span class="k">PL 阈值</span><span>' + t.plThreshold + ' m</span></div>';
  }
  return html;
}

function renderDevDetailAlgExtras(d) {
  const c = getActiveCalib(d.id);
  const idx = c ? sm5Idx(c.status) : -1;
  return ''
    + '<div class="stat-row"><span class="k">标定系数 (SM-5)</span><span class="tag ' + (SM5_TAG[c?.status] || 'tag-fail') + '">' + (c ? sm5Label(c.status) : (d.calibStatus || '缺失')) + '</span></div>'
    + '<div class="stat-row"><span class="k">标定版本</span><span style="font-family:Consolas;font-size:11px">' + (d.calibVer || '—') + '</span></div>'
    + (c ? '<div class="stat-row"><span class="k">残差 RMS</span><span>' + c.residualRms + ' nT · 有效至 ' + c.validTo + '</span></div>' : '<div class="stat-row"><span class="k">提示</span><span style="color:var(--yellow);font-size:11px">无生效系数 · GNSS 拒止任务将阻断发布</span></div>')
    + (c ? '<div style="margin:10px 0"><div style="font-size:11px;color:var(--muted);margin-bottom:6px">SM-5 系数生命周期</div><div class="state-flow" style="flex-wrap:wrap">'
      + SM5_STATES.filter(function(s) { return s.key !== 'ARCHIVED'; }).map(function(s, i) {
        return '<span class="state-node' + (s.key === c.status ? ' current' : i < idx ? ' passed' : '') + '" title="' + s.key + '">' + s.label + '</span>';
      }).join('') + '</div></div>' : '')
    + '<div style="display:flex;gap:8px;flex-wrap:wrap;margin-top:8px">'
    + '<button class="btn btn-sm" id="pushCalibBtn" ' + (!c ? 'disabled' : '') + '>推送系数 (cmd/config)</button>'
    + '<button class="btn btn-sm btn-primary" id="newCalibTaskBtn">新建标定任务</button>'
    + '</div>';
}

function bindDevDetailAlgEvents(d) {
  document.getElementById('pushCalibBtn')?.addEventListener('click', function() {
    const c = getActiveCalib(d.id);
    if (!c) return;
    toast('MQTT v1/' + d.id + '/cmd/config · magCalib ' + c.version + ' → ACK OK');
    if (typeof addAudit === 'function') addAudit('标定系数下发', ROLES[state.roleIdx].name, d.id, c.version);
  });
  document.getElementById('newCalibTaskBtn')?.addEventListener('click', function() {
    if (typeof switchView === 'function') switchView('tasks');
    if (typeof openDrawer === 'function') {
      openDrawer('create');
      state._prefillTaskType = '标定';
      if (typeof renderCreateDrawer === 'function') renderCreateDrawer();
    }
  });
}

function appendCreateDrawerAlgFields() {
  const typeEl = document.getElementById('newTaskType');
  if (!typeEl || typeEl.querySelector('option[value="标定"]')) return;
  const opt = document.createElement('option');
  opt.value = '标定';
  opt.textContent = '载体磁标定任务';
  typeEl.appendChild(opt);
  if (state._prefillTaskType === '标定') typeEl.value = '标定';

  const calibField = document.createElement('div');
  calibField.id = 'calibMethodField';
  calibField.className = 'form-group';
  calibField.style.display = 'none';
  calibField.innerHTML = '<label>标定方法</label><select id="newCalibMethod"><option value="multi_heading">多航向比对 (4.4.1)</option><option value="yaw_spin">旋回法 (4.4.2)</option></select>'
    + '<div class="form-group" style="margin-top:8px"><label>参考真航向来源</label><select><option>GNSS 航向</option><option>双天线</option></select></div>'
    + '<div class="form-group"><label>残差阈值 nT</label><input id="calibResidualMax" value="50"></div>';
  typeEl.parentElement.parentElement.insertBefore(calibField, document.getElementById('gnssMagField'));

  const gnssExtra = document.createElement('div');
  gnssExtra.id = 'gnssAlgoField';
  gnssExtra.style.display = 'none';
  const defaultFilter = typeof getAlgoFusionConfig === 'function' ? getAlgoFusionConfig().filter : 'EKF';
  gnssExtra.innerHTML = '<div class="form-row"><div class="form-group"><label>融合模式</label><select id="newFusionMode"><option>mag_imu</option><option>mag_imu_gnss</option><option>mag_imu_lidar</option><option>mag_imu_vision</option></select></div>'
    + '<div class="form-group"><label>滤波算法</label><select id="newFilterAlgo"><option>EKF</option><option>UKF</option><option>ParticleFilter</option></select></div></div>'
    + '<div class="form-row"><div class="form-group"><label>匹配算法</label><select id="newMatchAlgo"><option>corr_2d</option><option>seq_dtw</option></select></div>'
    + '<div class="form-group"><label>场景预设</label><select id="newScenario"><option value="open_field">开阔场</option><option value="underground">地下/管廊</option><option value="deep_sea">深海/远海</option><option value="urban_metal">金属密集区</option></select></div></div>'
    + '<div class="form-group"><label>PL 告警阈值 m</label><input id="newPlThreshold" value="8"></div>'
    + '<div id="gnssCalibHint" style="font-size:11px;color:var(--muted);margin-top:4px"></div>';
  document.getElementById('gnssMagField')?.after(gnssExtra);

  typeEl.addEventListener('change', function(e) {
    const v = e.target.value;
    calibField.style.display = v.includes('标定') ? 'block' : 'none';
    gnssExtra.style.display = v.includes('GNSS') ? 'block' : 'none';
    updateGnssCalibHint();
  });
  document.getElementById('newMagMap')?.addEventListener('change', updateGnssCalibHint);

  function updateGnssCalibHint() {
    const hint = document.getElementById('gnssCalibHint');
    if (!hint) return;
    hint.innerHTML = '发布校验：磁图 SM-3 生效 + 终端 SM-5 ACTIVE · <span style="color:var(--yellow)">绑定终端需有有效标定系数</span>';
  }
  if (typeEl.value.includes('标定')) calibField.style.display = 'block';
  if (typeEl.value.includes('GNSS')) { gnssExtra.style.display = 'block'; updateGnssCalibHint(); }
  const filterEl = document.getElementById('newFilterAlgo');
  if (filterEl) filterEl.value = defaultFilter;
}

function buildCreateTaskFromDrawer(name, type) {
  let tp = '建图';
  if (type.includes('GNSS')) tp = 'GNSS';
  else if (type.includes('复测')) tp = '复测';
  else if (type.includes('标定')) tp = '标定';
  const task = {
    id: (tp === 'GNSS' ? 'GNSS' : tp === '复测' ? 'RET' : tp === '标定' ? 'CAL' : 'MAP') + '-2026-' + String(Math.floor(Math.random() * 9000 + 1000)),
    type: tp, name: name, status: '待审核', smState: 'PENDING_REVIEW', dev: '—', progress: 0,
    time: new Date().toLocaleString('zh-CN'),
    region: (typeof PROJECTS !== 'undefined' && PROJECTS.find(function(p) { return p.id === state.projectId; }))?.name || '华东试验场',
    waypoints: tp === '标定' ? (document.getElementById('newCalibMethod')?.value === 'yaw_spin' ? 1 : 8) : 24,
    sampleRate: 100, magMap: document.getElementById('newMagMap')?.value || null, projectId: state.projectId,
  };
  if (tp === 'GNSS') {
    task.fusionMode = document.getElementById('newFusionMode')?.value || 'mag_imu';
    task.filterAlgorithm = document.getElementById('newFilterAlgo')?.value || 'EKF';
    task.matchAlgorithm = document.getElementById('newMatchAlgo')?.value || 'corr_2d';
    task.scenarioId = document.getElementById('newScenario')?.value || 'open_field';
    task.plThreshold = +(document.getElementById('newPlThreshold')?.value || 8);
  }
  if (tp === '标定') {
    task.calibMethod = document.getElementById('newCalibMethod')?.value || 'multi_heading';
    if (task.calibMethod === 'yaw_spin') task.spinRateDps = 10;
  }
  return task;
}

function simulateNavTelemetry(devId) {
  const pl = (6 + Math.random() * 4).toFixed(1);
  const ms = (0.7 + Math.random() * 0.25).toFixed(2);
  const ns = +pl > 8 ? 'degraded' : 'normal';
  return {
    ts: new Date().toISOString(),
    pos: { lon: (121.47 + Math.random() * 0.01).toFixed(4), lat: (31.23 + Math.random() * 0.01).toFixed(4), alt: (118 + Math.random() * 5).toFixed(1) },
    heading: (80 + Math.random() * 20).toFixed(1),
    protectionLevel: pl,
    matchScore: ms,
    navState: ns,
    magMapVer: 'v2.3',
    calibVer: getActiveCalib(devId)?.version || '—',
  };
}

function enhanceReplayNavMetrics() {
  const plEl = document.getElementById('plValue');
  const confEl = document.getElementById('confValue');
  const msEl = document.getElementById('matchScoreValue');
  const nsEl = document.getElementById('navStateValue');
  const pos = typeof state !== 'undefined' ? state.replayPos : 0.35;
  const pl = (2 + Math.sin(pos * 10) * 2.5 + (pos > 0.65 ? 3 : 0)).toFixed(1);
  const ms = (0.88 - Math.abs(pos - 0.68) * 0.35).toFixed(2);
  const ns = +pl > 8 ? 'degraded' : +ms < 0.5 ? 'lost' : 'normal';
  if (plEl) { plEl.textContent = pl + 'm'; plEl.style.color = +pl > 8 ? 'var(--red)' : +pl > 5 ? 'var(--yellow)' : 'var(--green)'; }
  if (confEl) confEl.textContent = (0.92 - Math.abs(pos - 0.68) * 0.25).toFixed(2);
  if (msEl) { msEl.textContent = ms; msEl.style.color = +ms >= 0.6 ? 'var(--green)' : 'var(--red)'; }
  if (nsEl) {
    nsEl.textContent = ns;
    nsEl.className = 'tag ' + (ns === 'normal' ? 'tag-online' : ns === 'degraded' ? 'tag-pending' : 'tag-fail');
  }
}

function renderCalibCoeffPanel() {
  const alt = document.getElementById('devAltPanel');
  const main = document.getElementById('devMainPanel');
  if (!alt || !main) return;
  main.style.display = 'none';
  alt.style.display = 'block';
  const list = typeof filterByProject === 'function'
    ? CALIB_COEFFS.filter(function(c) {
        const d = DEVICES.find(function(x) { return x.id === c.deviceId; });
        return !d || d.projectId === state.projectId;
      })
    : CALIB_COEFFS;
  alt.innerHTML = '<div class="panel"><div class="panel-header">载体磁补偿系数 · DE-18 / SM-5'
    + ' <button class="btn btn-sm btn-primary" id="simCalibSolveBtn">模拟 calib_solve</button></div>'
    + '<div class="panel-body no-pad"><table><thead><tr><th>设备</th><th>版本</th><th>方法</th><th>残差 RMS</th><th>有效期</th><th>状态</th><th>操作</th></tr></thead><tbody>'
    + list.map(function(c) {
      return '<tr><td style="font-family:Consolas">' + c.deviceId + '</td><td>' + c.version + '</td><td>' + c.method + '</td>'
        + '<td>' + (c.residualRms != null ? c.residualRms + ' nT' : '—') + '</td><td>' + c.validTo + '</td>'
        + '<td><span class="tag ' + (SM5_TAG[c.status] || 'tag-draft') + '">' + sm5Label(c.status) + '</span></td>'
        + '<td>' + (c.status === 'PENDING_REVIEW' ? '<button class="btn btn-sm btn-primary" data-act-calib="' + c.id + '">生效</button>' : c.status === 'ACTIVE' ? '<button class="btn btn-sm" data-push-calib="' + c.deviceId + '">推送</button>' : '—') + '</td></tr>';
    }).join('') + '</tbody></table></div></div>';
  alt.querySelector('#simCalibSolveBtn')?.addEventListener('click', function() {
    toast('Python calib_solve · CAL-2026-0022 → 系数 DRAFT · 待确认');
    CALIB_COEFFS.unshift({ id: 'CC-NEW', deviceId: 'UAV-005', version: 'CAL-v1.0.20260909', status: 'PENDING_REVIEW', method: 'yaw_spin', residualRms: 38, maxResidual: 47, validTo: '2026-12-09', missionId: 'CAL-2026-0022', projectId: 'proj-east' });
    renderCalibCoeffPanel();
  });
  alt.querySelectorAll('[data-act-calib]').forEach(function(b) {
    b.addEventListener('click', function() {
      const c = CALIB_COEFFS.find(function(x) { return x.id === b.dataset.actCalib; });
      if (!c) return;
      CALIB_COEFFS.filter(function(x) { return x.deviceId === c.deviceId && x.status === 'ACTIVE'; }).forEach(function(x) { x.status = 'SUPERSEDED'; });
      c.status = 'ACTIVE';
      const dev = DEVICES.find(function(d) { return d.id === c.deviceId; });
      if (dev) { dev.calibVer = c.version; dev.calibStatus = 'ACTIVE'; }
      toast('系数 ' + c.version + ' 已生效 (SM-5 → ACTIVE)');
      if (typeof renderDevices === 'function') renderDevices();
      renderCalibCoeffPanel();
    });
  });
  alt.querySelectorAll('[data-push-calib]').forEach(function(b) {
    b.addEventListener('click', function() { toast('cmd/config 已推送 · ' + b.dataset.pushCalib); });
  });
}

function patchRenderPyPanelAlg() {
  if (typeof renderPyPanel !== 'function' || renderPyPanel._algPatched) return;
  const orig = renderPyPanel;
  renderPyPanel = function(tab) {
    if (tab === 'queue') {
      const el = document.getElementById('pyPanel');
      if (!el) return;
      const rows = [
        { id: 'JOB-101', type: 'map_build', pri: '高', worker: 'worker-01', st: 'RUNNING' },
        { id: 'JOB-102', type: 'preprocess', pri: '中', worker: 'worker-03', st: 'QUEUED' },
      ].concat(ALG_PY_JOBS);
      el.innerHTML = '<div class="panel" style="margin-top:12px"><div class="panel-header">Python 任务队列 · 含 ALG-V1</div><div class="panel-body no-pad"><table><thead><tr><th>Job ID</th><th>类型</th><th>优先级</th><th>Worker</th><th>来源</th><th>状态</th></tr></thead><tbody>'
        + rows.map(function(j) {
          const accent = ['calib_solve', 'nav_replay_eval', 'igrf_correct'].includes(j.type);
          return '<tr><td style="font-family:Consolas">' + j.id + '</td><td style="color:' + (accent ? 'var(--accent)' : 'inherit') + '">' + j.type + '</td><td>' + j.pri + '</td><td>' + j.worker + '</td><td>' + (j.src || '—') + '</td><td><span class="tag tag-running">' + j.st + '</span></td></tr>';
        }).join('') + '</tbody></table></div></div>';
      return;
    }
    if (tab === 'dag') {
      const el = document.getElementById('pyPanel');
      if (!el) return;
      el.innerHTML = '<div class="panel" style="margin-top:12px"><div class="panel-header">ALG-V1 工作流 DAG</div><div class="panel-body">'
        + '<div style="font-size:11px;color:var(--muted);margin-bottom:10px">标定解算 calib_solve</div>'
        + '<div class="py-dag"><div class="py-dag-node">ingest</div><span class="py-dag-arrow">→</span><div class="py-dag-node">sync_imu</div><span class="py-dag-arrow">→</span><div class="py-dag-node">ls_solve</div><span class="py-dag-arrow">→</span><div class="py-dag-node">residual_check</div><span class="py-dag-arrow">→</span><div class="py-dag-node">DE-18</div></div>'
        + '<div style="font-size:11px;color:var(--muted);margin:14px 0 10px">导航评估 nav_replay_eval</div>'
        + '<div class="py-dag"><div class="py-dag-node">nav_result</div><span class="py-dag-arrow">→</span><div class="py-dag-node">corr_2d</div><span class="py-dag-arrow">→</span><div class="py-dag-node">replay_ekf</div><span class="py-dag-arrow">→</span><div class="py-dag-node">CEP/PL</div></div>'
        + '<div style="font-size:11px;color:var(--muted);margin:14px 0 10px">建图 igrf_correct (阶段 5a)</div>'
        + '<div class="py-dag"><div class="py-dag-node">grid</div><span class="py-dag-arrow">→</span><div class="py-dag-node">WMM/IGRF</div><span class="py-dag-arrow">→</span><div class="py-dag-node">anomaly</div><span class="py-dag-arrow">→</span><div class="py-dag-node">map_build</div></div>'
        + '</div></div>';
      return;
    }
    if (tab === 'types') {
      const el = document.getElementById('pyPanel');
      if (!el) return;
      el.innerHTML = '<div class="panel" style="margin-top:12px"><div class="panel-header">算法调度类型 · ALG-V1 扩展</div><div class="panel-body">'
        + ['map_build', 'calib_solve', 'nav_replay_eval', 'igrf_correct', 'recheck_compare', 'drift_fit'].map(function(t) {
          return '<label class="map-layer-opt"><input type="checkbox" checked> ' + t + '</label>';
        }).join('<br>') + '</div></div>';
      return;
    }
    return orig(tab);
  };
  renderPyPanel._algPatched = true;
  window.renderPyPanel = renderPyPanel;
}

function initAlgV1() {
  patchAlgTasksData();
  patchAlgDevicesData();
  patchAlgAlertsData();
  patchAlgDataRecords();
  patchRenderPyPanelAlg();

  if (typeof renderDevDetail === 'function' && !renderDevDetail._algWrapped) {
    const origDev = renderDevDetail;
    renderDevDetail = function() {
      origDev();
      const d = (typeof filterByProject === 'function' ? filterByProject(DEVICES) : DEVICES).find(function(x) { return x.id === state.selectedDev; });
      if (!d) return;
      const box = document.getElementById('devDetail');
      if (!box) return;
      box.querySelectorAll('.alg-dev-extra').forEach(function(n) { n.remove(); });
      const wrap = document.createElement('div');
      wrap.className = 'alg-dev-extra';
      wrap.style.cssText = 'margin-top:14px;padding-top:12px;border-top:1px solid var(--border)';
      wrap.innerHTML = '<div style="font-size:11px;color:var(--muted);margin-bottom:8px">ALG-V1 · 载体磁标定</div>' + renderDevDetailAlgExtras(d);
      box.appendChild(wrap);
      bindDevDetailAlgEvents(d);
    };
    renderDevDetail._algWrapped = true;
    window.renderDevDetail = renderDevDetail;
  }

}

window.initAlgV1 = initAlgV1;
window.getActiveCalib = getActiveCalib;
window.validateGnssPublish = validateGnssPublish;
window.validateCalibPublish = validateCalibPublish;
window.isCalibValid = isCalibValid;
window.renderTaskDetailAlgExtras = renderTaskDetailAlgExtras;
window.buildCreateTaskFromDrawer = buildCreateTaskFromDrawer;
window.appendCreateDrawerAlgFields = appendCreateDrawerAlgFields;
window.simulateNavTelemetry = simulateNavTelemetry;
window.enhanceReplayNavMetrics = enhanceReplayNavMetrics;
window.taskTypeLabel = taskTypeLabel;
window.CALIB_COEFFS = CALIB_COEFFS;
window.sm5Label = sm5Label;
