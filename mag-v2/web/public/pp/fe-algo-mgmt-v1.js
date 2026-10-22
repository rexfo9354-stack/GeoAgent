/* ALG-V2 · 分析算法管理中心 · 全链路 / 融合 / 场景 / 工程化 */
'use strict';

const ALGO_PIPELINE = [
  { id: 'feat_extract', name: '地磁特征提取', module: 'mag_feature.py', ver: 'v1.2', status: 'ACTIVE', desc: 'Bx/By/Bz 梯度、曲率、局部方差特征' },
  { id: 'fp_build', name: '指纹库构建', module: 'fp_index.py', ver: 'v2.0', status: 'ACTIVE', desc: '网格化磁异常指纹 + 空间索引 (R-tree)' },
  { id: 'match_pos', name: '匹配定位', module: 'corr_2d.py', ver: 'v1.4', status: 'ACTIVE', desc: '2D 相关匹配 / DTW 序列匹配' },
  { id: 'dyn_comp', name: '动态环境补偿', module: 'igrf_wmm.py', ver: 'v1.1', status: 'ACTIVE', desc: 'IGRF/WMM 主磁场 + 载体硬磁/软磁补偿' },
];

const ALGO_FINGERPRINT_LIBS = [
  { id: 'FP-EA-A', region: 'A区实验区域', tiles: 128, res: '50m', points: '1.2M', ver: 'v2.3', updated: '2026-09-08', status: 'CURRENT' },
  { id: 'FP-EA-B', region: 'B区补测区', tiles: 42, res: '50m', points: '380K', ver: 'v1.1', updated: '2026-09-05', status: 'GRAY' },
  { id: 'FP-NW', region: '管廊实验段', tiles: 64, res: '30m', points: '520K', ver: 'v1.0', updated: '2026-08-20', status: 'CURRENT' },
];

let algoFusionConfig = {
  filter: 'EKF',
  sensors: { mag: true, imu: true, gnss: false, lidar: false, vision: false },
  imuRate: 200,
  magRate: 100,
  processNoise: 0.02,
  measNoise: 1.5,
  lidarWeight: 0.3,
  visionWeight: 0.25,
};

const ALGO_SCENARIOS = [
  { id: 'open_field', name: '开阔场', icon: '🌾', mapOverlap: 30, sampleHz: 100, matchWindow: 64, plTarget: 5, power: 'normal', active: true },
  { id: 'underground', name: '地下/管廊', icon: '🏗', mapOverlap: 40, sampleHz: 150, matchWindow: 96, plTarget: 3, power: 'high', active: false },
  { id: 'deep_sea', name: '深海/远海', icon: '🌊', mapOverlap: 25, sampleHz: 50, matchWindow: 48, plTarget: 8, power: 'low', active: false },
  { id: 'urban_metal', name: '金属密集区', icon: '🏙', mapOverlap: 35, sampleHz: 120, matchWindow: 128, plTarget: 4, power: 'high', active: false },
];

const ALGO_DEPLOY_TARGETS = [
  { id: 'arm-jetson', platform: 'ARM · Jetson Orin NX', os: 'Linux 5.15', runtime: 'ONNX + TensorRT', latency: '12ms', mem: '256MB', status: 'verified' },
  { id: 'arm-rk3588', platform: 'ARM · RK3588', os: 'Linux 5.10', runtime: 'NCNN', latency: '18ms', mem: '180MB', status: 'verified' },
  { id: 'fpga-zynq', platform: 'FPGA · Zynq UltraScale+', os: 'Petalinux', runtime: 'HLS mag_pre', latency: '3ms', mem: '64MB', status: 'beta' },
];

const ALGO_SIM_ENVS = [
  { id: 'gazebo', name: 'Gazebo Harmonic', scene: 'urban_mag_world.sdf', lastRun: '2026-09-08 14:22', pass: 12, fail: 1, status: 'ready' },
  { id: 'webots', name: 'Webots R2025a', scene: 'pipeline_corridor.wbt', lastRun: '2026-09-07 09:10', pass: 8, fail: 0, status: 'ready' },
];

const ALGO_FIELD_TESTS = [
  { id: 'FT-2026-09', site: '华东试验场 A区', date: '2026-09-06', cep: '2.1m', pl95: '4.8m', duration: '45min', report: 'field_report_0906.pdf' },
  { id: 'FT-2026-08', site: '西北管廊段', date: '2026-08-28', cep: '3.4m', pl95: '6.2m', duration: '30min', report: 'field_report_0828.pdf' },
];

function ensureAlgoState() {
  if (typeof state === 'undefined') return;
  if (!state.algoTab) state.algoTab = 'pipeline';
  if (!state.algoScenarioId) state.algoScenarioId = 'open_field';
}

function renderAlgoCenter() {
  ensureAlgoState();
  const root = document.getElementById('algoCenterRoot');
  if (!root) return;

  const tabs = [
    { id: 'pipeline', label: '全链路' },
    { id: 'fusion', label: '融合滤波' },
    { id: 'scenario', label: '场景适配' },
    { id: 'engineering', label: '工程化' },
  ];

  root.innerHTML = '<div class="algo-shell">'
    + '<div class="panel algo-head-panel">'
    + '<div class="panel-header">分析算法管理 · ALG-V2'
    + '<span style="font-weight:400;font-size:10px;color:var(--muted)">#/algo</span>'
    + '<button class="btn btn-sm" id="algoGoPython" style="margin-left:auto">→ 任务调度</button>'
    + '</div>'
    + '<div class="panel-body algo-kpi-row">'
    + '<div class="algo-kpi"><span class="label">流水线模块</span><span class="value accent">' + ALGO_PIPELINE.length + '</span></div>'
    + '<div class="algo-kpi"><span class="label">指纹库</span><span class="value">' + ALGO_FINGERPRINT_LIBS.length + '</span></div>'
    + '<div class="algo-kpi"><span class="label">融合滤波</span><span class="value">' + algoFusionConfig.filter + '</span></div>'
    + '<div class="algo-kpi"><span class="label">场景预设</span><span class="value">' + ALGO_SCENARIOS.filter(function(s) { return s.active; }).length + '/' + ALGO_SCENARIOS.length + '</span></div>'
    + '</div></div>'
    + '<div class="tabs algo-tabs" id="algoTabs">'
    + tabs.map(function(t) {
      return '<div class="tab' + (state.algoTab === t.id ? ' active' : '') + '" data-algo-tab="' + t.id + '">' + t.label + '</div>';
    }).join('')
    + '</div>'
    + '<div id="algoPanel" class="algo-panel"></div></div>';

  root.querySelector('#algoGoPython')?.addEventListener('click', function() {
    if (typeof switchView === 'function') switchView('python');
  });

  root.querySelector('#algoTabs').addEventListener('click', function(e) {
    const tab = e.target.dataset?.algoTab;
    if (!tab) return;
    state.algoTab = tab;
    renderAlgoCenter();
  });

  renderAlgoPanel(state.algoTab);
}

function renderAlgoPanel(tab) {
  const el = document.getElementById('algoPanel');
  if (!el) return;

  if (tab === 'pipeline') {
    el.innerHTML = '<div class="grid-2 algo-grid">'
      + ALGO_PIPELINE.map(function(m) {
        return '<div class="panel algo-module-card">'
          + '<div class="panel-header">' + m.name + ' <span class="tag tag-online">' + m.status + '</span></div>'
          + '<div class="panel-body">'
          + '<div class="stat-row"><span class="k">模块</span><span style="font-family:Consolas;font-size:11px">' + m.module + '</span></div>'
          + '<div class="stat-row"><span class="k">版本</span><span>' + m.ver + '</span></div>'
          + '<p class="algo-desc">' + m.desc + '</p>'
          + '<button class="btn btn-sm" data-run-mod="' + m.id + '">运行自检</button>'
          + '</div></div>';
      }).join('')
      + '</div>'
      + '<div class="panel" style="margin-top:12px"><div class="panel-header">磁指纹库 · 空间索引'
      + ' <button class="btn btn-sm btn-primary" id="algoBuildFp">构建指纹库</button></div>'
      + '<div class="panel-body no-pad"><table><thead><tr><th>库 ID</th><th>区域</th><th>Tile</th><th>分辨率</th><th>采样点</th><th>版本</th><th>状态</th><th>操作</th></tr></thead><tbody>'
      + ALGO_FINGERPRINT_LIBS.map(function(f) {
        const stTag = f.status === 'CURRENT' ? 'tag-online' : f.status === 'GRAY' ? 'tag-pending' : 'tag-draft';
        return '<tr><td style="font-family:Consolas">' + f.id + '</td><td>' + f.region + '</td><td>' + f.tiles + '</td><td>' + f.res + '</td>'
          + '<td>' + f.points + '</td><td>' + f.ver + '</td><td><span class="tag ' + stTag + '">' + f.status + '</span></td>'
          + '<td><button class="btn btn-sm" data-fp-view="' + f.id + '">详情</button></td></tr>';
      }).join('') + '</tbody></table></div></div>';

    el.querySelectorAll('[data-run-mod]').forEach(function(b) {
      b.addEventListener('click', function() {
        const m = ALGO_PIPELINE.find(function(x) { return x.id === b.dataset.runMod; });
        toast((m ? m.name : '模块') + ' 自检通过 · latency OK');
      });
    });
    el.querySelector('#algoBuildFp')?.addEventListener('click', function() {
      toast('fp_index.py 已提交 · JOB-FP-' + Date.now().toString().slice(-4));
    });
    el.querySelectorAll('[data-fp-view]').forEach(function(b) {
      b.addEventListener('click', function() {
        const f = ALGO_FINGERPRINT_LIBS.find(function(x) { return x.id === b.dataset.fpView; });
        if (f) toast(f.id + ' · ' + f.tiles + ' tiles · ' + f.points + ' points');
      });
    });
    return;
  }

  if (tab === 'fusion') {
    const fc = algoFusionConfig;
    el.innerHTML = '<div class="grid-2 algo-grid">'
      + '<div class="panel"><div class="panel-header">融合滤波器</div><div class="panel-body">'
      + '<div class="form-group"><label>滤波算法</label><select id="algoFilter">'
      + ['EKF', 'UKF', 'ParticleFilter'].map(function(f) {
        return '<option' + (fc.filter === f ? ' selected' : '') + '>' + f + '</option>';
      }).join('') + '</select></div>'
      + '<div class="form-row"><div class="form-group"><label>过程噪声 Q</label><input type="number" id="algoProcessNoise" step="0.01" value="' + fc.processNoise + '"></div>'
      + '<div class="form-group"><label>观测噪声 R</label><input type="number" id="algoMeasNoise" step="0.1" value="' + fc.measNoise + '"></div></div>'
      + '<div class="algo-filter-hint">'
      + (fc.filter === 'EKF' ? '扩展卡尔曼 · 适用于 mag+IMU 非线性适度场景' : fc.filter === 'UKF' ? '无迹卡尔曼 · 强非线性/大姿态机动' : '粒子滤波 · 多峰分布/磁异常复杂区')
      + '</div>'
      + '<button class="btn btn-sm btn-primary" id="algoSaveFusion" style="margin-top:10px">保存配置</button>'
      + '</div></div>'
      + '<div class="panel"><div class="panel-header">多传感器通道</div><div class="panel-body algo-sensor-grid">'
      + [
        { k: 'mag', label: '磁力计', rate: fc.magRate, hzId: 'algoMagRate' },
        { k: 'imu', label: 'IMU', rate: fc.imuRate, hzId: 'algoImuRate' },
        { k: 'gnss', label: 'GNSS', rate: '—', hzId: null },
        { k: 'lidar', label: 'LiDAR', rate: '10Hz', hzId: null },
        { k: 'vision', label: '视觉', rate: '30fps', hzId: null },
      ].map(function(s) {
        const on = fc.sensors[s.k];
        return '<label class="algo-sensor-item' + (on ? ' on' : '') + '">'
          + '<input type="checkbox" data-sensor="' + s.k + '"' + (on ? ' checked' : '') + '>'
          + '<span class="algo-sensor-name">' + s.label + '</span>'
          + '<span class="algo-sensor-rate">' + (s.hzId ? '<input type="number" id="' + s.hzId + '" value="' + s.rate + '" style="width:56px"> Hz' : s.rate) + '</span>'
          + '</label>';
      }).join('')
      + '<div class="form-row" style="margin-top:12px">'
      + '<div class="form-group"><label>LiDAR 权重</label><input type="range" id="algoLidarW" min="0" max="100" value="' + Math.round(fc.lidarWeight * 100) + '"><span id="algoLidarWVal">' + Math.round(fc.lidarWeight * 100) + '%</span></div>'
      + '<div class="form-group"><label>视觉权重</label><input type="range" id="algoVisionW" min="0" max="100" value="' + Math.round(fc.visionWeight * 100) + '"><span id="algoVisionWVal">' + Math.round(fc.visionWeight * 100) + '%</span></div>'
      + '</div></div></div></div>'
      + '<div class="panel" style="margin-top:12px"><div class="panel-header">融合链路预览</div><div class="panel-body">'
      + '<div class="py-dag">'
      + buildFusionDagNodes(fc)
      + '</div></div></div>';

    el.querySelector('#algoFilter')?.addEventListener('change', function(e) {
      algoFusionConfig.filter = e.target.value;
      renderAlgoPanel('fusion');
    });
    el.querySelectorAll('[data-sensor]').forEach(function(cb) {
      cb.addEventListener('change', function() {
        algoFusionConfig.sensors[cb.dataset.sensor] = cb.checked;
        renderAlgoPanel('fusion');
      });
    });
    el.querySelector('#algoLidarW')?.addEventListener('input', function(e) {
      $('algoLidarWVal').textContent = e.target.value + '%';
    });
    el.querySelector('#algoVisionW')?.addEventListener('input', function(e) {
      $('algoVisionWVal').textContent = e.target.value + '%';
    });
    el.querySelector('#algoSaveFusion')?.addEventListener('click', function() {
      algoFusionConfig.processNoise = parseFloat($('algoProcessNoise')?.value || 0.02);
      algoFusionConfig.measNoise = parseFloat($('algoMeasNoise')?.value || 1.5);
      algoFusionConfig.imuRate = parseInt($('algoImuRate')?.value || 200, 10);
      algoFusionConfig.magRate = parseInt($('algoMagRate')?.value || 100, 10);
      algoFusionConfig.lidarWeight = parseInt($('algoLidarW')?.value || 30, 10) / 100;
      algoFusionConfig.visionWeight = parseInt($('algoVisionW')?.value || 25, 10) / 100;
      toast('融合配置已保存 · ' + algoFusionConfig.filter + ' · 传感器 ' + Object.keys(algoFusionConfig.sensors).filter(function(k) { return algoFusionConfig.sensors[k]; }).join('+'));
      renderAlgoCenter();
    });
    return;
  }

  if (tab === 'scenario') {
    const active = ALGO_SCENARIOS.find(function(s) { return s.id === state.algoScenarioId; }) || ALGO_SCENARIOS[0];
    el.innerHTML = '<div class="algo-scenario-cards">'
      + ALGO_SCENARIOS.map(function(s) {
        return '<div class="algo-scenario-card' + (s.id === active.id ? ' active' : '') + '" data-scenario="' + s.id + '">'
          + '<span class="algo-scenario-icon">' + s.icon + '</span>'
          + '<span class="algo-scenario-name">' + s.name + '</span>'
          + (s.active ? '<span class="tag tag-online" style="margin-left:auto">生效</span>' : '')
          + '</div>';
      }).join('')
      + '</div>'
      + '<div class="panel" style="margin-top:12px"><div class="panel-header">场景参数 · ' + active.name
      + ' <button class="btn btn-sm btn-primary" id="algoApplyScenario">应用预设</button></div>'
      + '<div class="panel-body">'
      + '<div class="form-row"><div class="form-group"><label>重叠率 %</label><input type="number" id="scOverlap" value="' + active.mapOverlap + '"></div>'
      + '<div class="form-group"><label>采样率 Hz</label><input type="number" id="scSample" value="' + active.sampleHz + '"></div></div>'
      + '<div class="form-row"><div class="form-group"><label>匹配窗口</label><input type="number" id="scMatchWin" value="' + active.matchWindow + '"></div>'
      + '<div class="form-group"><label>PL 目标 m</label><input type="number" id="scPl" value="' + active.plTarget + '"></div></div>'
      + '<div class="form-group"><label>功耗策略</label><select id="scPower"><option' + (active.power === 'low' ? ' selected' : '') + '>low</option><option' + (active.power === 'normal' ? ' selected' : '') + '>normal</option><option' + (active.power === 'high' ? ' selected' : '') + '>high</option></select></div>'
      + '<div class="algo-perf-bars">'
      + renderPerfBar('建图效率', active.power === 'high' ? 85 : active.power === 'low' ? 55 : 72)
      + renderPerfBar('定位速度', active.sampleHz >= 120 ? 88 : 65)
      + renderPerfBar('功耗', active.power === 'low' ? 90 : active.power === 'high' ? 45 : 70)
      + '</div></div></div>';

    el.querySelectorAll('[data-scenario]').forEach(function(card) {
      card.addEventListener('click', function() {
        state.algoScenarioId = card.dataset.scenario;
        renderAlgoPanel('scenario');
      });
    });
    el.querySelector('#algoApplyScenario')?.addEventListener('click', function() {
      const s = ALGO_SCENARIOS.find(function(x) { return x.id === state.algoScenarioId; });
      if (!s) return;
      s.mapOverlap = parseInt($('scOverlap')?.value || s.mapOverlap, 10);
      s.sampleHz = parseInt($('scSample')?.value || s.sampleHz, 10);
      s.matchWindow = parseInt($('scMatchWin')?.value || s.matchWindow, 10);
      s.plTarget = parseInt($('scPl')?.value || s.plTarget, 10);
      s.power = $('scPower')?.value || s.power;
      ALGO_SCENARIOS.forEach(function(x) { x.active = x.id === s.id; });
      toast('场景「' + s.name + '」已应用 · 重叠' + s.mapOverlap + '% · ' + s.sampleHz + 'Hz');
      renderAlgoCenter();
    });
    return;
  }

  if (tab === 'engineering') {
    el.innerHTML = '<div class="grid-2 algo-grid">'
      + '<div class="panel"><div class="panel-header">嵌入式部署目标</div><div class="panel-body no-pad"><table><thead><tr><th>平台</th><th>运行时</th><th>延迟</th><th>内存</th><th>状态</th></tr></thead><tbody>'
      + ALGO_DEPLOY_TARGETS.map(function(d) {
        const st = d.status === 'verified' ? 'tag-online' : 'tag-pending';
        return '<tr><td>' + d.platform + '<div style="font-size:9px;color:var(--muted)">' + d.os + '</div></td><td>' + d.runtime + '</td><td>' + d.latency + '</td><td>' + d.mem + '</td><td><span class="tag ' + st + '">' + d.status + '</span></td></tr>';
      }).join('') + '</tbody></table></div></div>'
      + '<div class="panel"><div class="panel-header">仿真环境'
      + ' <button class="btn btn-sm btn-primary" id="algoRunSim">运行仿真</button></div><div class="panel-body">'
      + ALGO_SIM_ENVS.map(function(s) {
        return '<div class="algo-sim-row"><div><b>' + s.name + '</b><div style="font-size:10px;color:var(--muted)">' + s.scene + '</div></div>'
          + '<div style="text-align:right"><span class="tag tag-online">' + s.pass + ' pass</span> '
          + (s.fail ? '<span class="tag tag-fail">' + s.fail + ' fail</span> ' : '')
          + '<button class="btn btn-sm" data-sim="' + s.id + '">启动</button></div></div>';
      }).join('')
      + '</div></div></div>'
      + '<div class="panel" style="margin-top:12px"><div class="panel-header">外场测试记录'
      + ' <button class="btn btn-sm" id="algoNewFieldTest">+ 录入</button></div>'
      + '<div class="panel-body no-pad"><table><thead><tr><th>编号</th><th>场地</th><th>日期</th><th>CEP</th><th>PL95</th><th>时长</th><th>报告</th></tr></thead><tbody>'
      + ALGO_FIELD_TESTS.map(function(f) {
        return '<tr><td style="font-family:Consolas">' + f.id + '</td><td>' + f.site + '</td><td>' + f.date + '</td><td style="color:var(--green)">' + f.cep + '</td><td>' + f.pl95 + '</td><td>' + f.duration + '</td>'
          + '<td><button class="btn btn-sm" data-report="' + f.id + '">' + f.report + '</button></td></tr>';
      }).join('') + '</tbody></table></div></div>';

    el.querySelector('#algoRunSim')?.addEventListener('click', function() {
      toast('Gazebo + Webots 批量仿真已排队 · est. 8min');
    });
    el.querySelectorAll('[data-sim]').forEach(function(b) {
      b.addEventListener('click', function() {
        const s = ALGO_SIM_ENVS.find(function(x) { return x.id === b.dataset.sim; });
        toast((s ? s.name : '仿真') + ' 启动 · ' + (s ? s.scene : ''));
      });
    });
    el.querySelector('#algoNewFieldTest')?.addEventListener('click', function() {
      toast('外场测试录入表单（原型）');
    });
    el.querySelectorAll('[data-report]').forEach(function(b) {
      b.addEventListener('click', function() { toast('下载 ' + b.textContent); });
    });
  }
}

function buildFusionDagNodes(fc) {
  const nodes = [];
  if (fc.sensors.mag) nodes.push('mag');
  if (fc.sensors.imu) nodes.push('imu');
  if (fc.sensors.gnss) nodes.push('gnss');
  if (fc.sensors.lidar) nodes.push('lidar');
  if (fc.sensors.vision) nodes.push('vision');
  if (!nodes.length) nodes.push('—');
  let html = nodes.map(function(n) {
    return '<div class="py-dag-node">' + n + '</div>';
  }).join('<span class="py-dag-arrow">+</span>');
  html += '<span class="py-dag-arrow">→</span><div class="py-dag-node accent">' + fc.filter + '</div>';
  html += '<span class="py-dag-arrow">→</span><div class="py-dag-node">nav_state</div>';
  return html;
}

function renderPerfBar(label, pct) {
  const cls = pct >= 80 ? 'green' : pct >= 60 ? 'accent' : 'yellow';
  return '<div class="algo-perf-row"><span class="k">' + label + '</span><div class="progress-bar" style="flex:1"><div class="progress-fill ' + cls + '" style="width:' + pct + '%"></div></div><span style="font-size:10px;color:var(--muted);min-width:28px">' + pct + '%</span></div>';
}

function initAlgoMgmtV1() {
  ensureAlgoState();
  window.renderAlgoCenter = renderAlgoCenter;
  window.getAlgoFusionConfig = function() { return algoFusionConfig; };
}

document.addEventListener('DOMContentLoaded', initAlgoMgmtV1);
