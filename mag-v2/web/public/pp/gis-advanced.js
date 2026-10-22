/* GIS 高级能力 · 版本历史 / 空间 ACL (FR-1.6) · 原型 mock */
'use strict';

// ========== FR-1.6 项目级空间权限 ==========
const SPATIAL_ACL = {
  'proj-east': {
    '任务规划员': 'write', '任务审核员': 'read', '飞行操作员': 'read',
    '数据分析工程师': 'none', '系统管理员': 'admin',
  },
  'proj-nw': {
    '任务规划员': 'read', '任务审核员': 'read', '飞行操作员': 'write',
    '数据分析工程师': 'read', '系统管理员': 'admin',
  },
  'proj-demo': {
    '任务规划员': 'write', '任务审核员': 'read', '飞行操作员': 'read',
    '数据分析工程师': 'write', '系统管理员': 'admin',
  },
};

const ACL_LABEL = { none: '无权限', read: '只读', write: '读写', admin: '管理员' };
const ACL_TAG = { none: 'tag-fail', read: 'tag-pending', write: 'tag-done', admin: 'tag-online' };

function currentRoleName() {
  return (typeof ROLES !== 'undefined' && typeof state !== 'undefined')
    ? ROLES[state.roleIdx].role : '任务规划员';
}

function getSpatialAccess(projectId, role) {
  projectId = projectId || (typeof state !== 'undefined' ? state.projectId : 'proj-east');
  role = role || currentRoleName();
  const acl = SPATIAL_ACL[projectId];
  return acl ? (acl[role] || 'none') : 'none';
}

function canReadSpatial(projectId) {
  return ['read', 'write', 'admin'].includes(getSpatialAccess(projectId));
}

function canWriteSpatial(projectId) {
  return ['write', 'admin'].includes(getSpatialAccess(projectId));
}

function canAdminSpatial(projectId) {
  return getSpatialAccess(projectId) === 'admin';
}

function filterGisObjects() {
  const list = typeof filterByProject === 'function'
    ? filterByProject(typeof GIS_OBJECTS !== 'undefined' ? GIS_OBJECTS : [])
    : [];
  if (!canReadSpatial()) return [];
  return list;
}

function cloneGeometry(g) {
  return JSON.parse(JSON.stringify(g));
}

function cloneGisSnapshot(o) {
  return {
    name: o.name, coords: o.coords, geometry: cloneGeometry(o.geometry),
    opacity: o.opacity, validTo: o.validTo, reason: o.reason,
    altMin: o.altMin, altMax: o.altMax, bufferM: o.bufferM, widthM: o.widthM,
    waypointCount: o.waypointCount, sampleRate: o.sampleRate, remark: o.remark,
  };
}

// ========== P-9 对象版本历史 ==========
const GIS_VERSIONS = {};

function initGisVersions() {
  if (typeof GIS_OBJECTS === 'undefined') return;
  if (typeof state !== 'undefined' && state._magBackend) return;
  const snap = (o, v, date, user, note) => ({
    version: v, date: date, user: user, note: note, snapshot: cloneGisSnapshot(o),
  });
  const so4 = GIS_OBJECTS.find(o => o.id === 'SO-004');
  if (so4 && !GIS_VERSIONS['SO-004']) {
    GIS_VERSIONS['SO-004'] = [
      snap(so4, 3, '2026-09-08', 'admin', '当前版本'),
      { version: 2, date: '2026-08-20', user: 'admin', note: '初始划定',
        snapshot: { name: '军事管制区', coords: so4.coords,
          geometry: { kind: 'polygon', ring: [[121.485, 31.245], [121.495, 31.245], [121.495, 31.255], [121.485, 31.255], [121.485, 31.245]] },
          validTo: '2027-12-31', reason: '军事管制' } },
      { version: 1, date: '2026-07-01', user: '张规划', note: '草稿',
        snapshot: { name: '管制区草案', coords: '121.49°E 附近',
          geometry: { kind: 'polygon', ring: [[121.49, 31.25], [121.492, 31.25], [121.492, 31.252], [121.49, 31.252], [121.49, 31.25]] },
          validTo: '2026-12-31', reason: '临时管制' } },
    ];
  }
  const so6 = GIS_OBJECTS.find(o => o.id === 'SO-006');
  if (so6 && !GIS_VERSIONS['SO-006']) {
    GIS_VERSIONS['SO-006'] = [
      snap(so6, 2, '2026-09-08', '张规划', '24 航点航线'),
      { version: 1, date: '2026-09-05', user: '张规划', note: '初版 20 航点',
        snapshot: { name: 'MAP-0312 航线 v1', coords: '20 航点', waypointCount: 20,
          geometry: { kind: 'line', coords: SPATIAL.ROUTE.slice(0, 4) } } },
    ];
  }
}

function getGisVersions(objectId) {
  return GIS_VERSIONS[objectId] || [];
}

function snapshotGisVersion(o, note) {
  if (!o || !o.id) return;
  if (!GIS_VERSIONS[o.id]) GIS_VERSIONS[o.id] = [];
  const next = GIS_VERSIONS[o.id].length
    ? Math.max.apply(null, GIS_VERSIONS[o.id].map(v => v.version)) + 1 : 1;
  GIS_VERSIONS[o.id].unshift({
    version: next,
    date: new Date().toISOString().slice(0, 10),
    user: currentRoleName(),
    note: note || '保存变更',
    snapshot: cloneGisSnapshot(o),
  });
  if (GIS_VERSIONS[o.id].length > 10) GIS_VERSIONS[o.id].pop();
}

function rollbackGisVersion(o, versionNum) {
  const vers = getGisVersions(o.id);
  const v = vers.find(x => x.version === versionNum);
  if (!v || !v.snapshot) return false;
  snapshotGisVersion(o, '回滚前快照 v' + (vers[0]?.version || 0));
  Object.assign(o, v.snapshot);
  o.geometry = cloneGeometry(v.snapshot.geometry);
  o.updated = new Date().toISOString().slice(0, 10);
  if (typeof updateCoordsSummary === 'function') updateCoordsSummary(o);
  return true;
}

function compareGisVersions(objectId, vA, vB) {
  const vers = getGisVersions(objectId);
  const a = vers.find(x => x.version === vA);
  const b = vers.find(x => x.version === vB);
  if (!a || !b) return [];
  const fields = ['name', 'coords', 'validTo', 'reason', 'altMin', 'altMax', 'bufferM'];
  return fields.filter(f => JSON.stringify(a.snapshot[f]) !== JSON.stringify(b.snapshot[f]))
    .map(f => ({ field: f, old: b.snapshot[f], new: a.snapshot[f] }));
}

function renderGisVersionPanel(o) {
  const vers = getGisVersions(o.id);
  if (!vers.length) {
    return '<p class="empty-tip">暂无版本历史，保存后将自动创建快照</p>';
  }
  const compareSel = vers.slice(0, 3).map(v => v.version);
  return `
    <div style="font-size:11px;color:var(--muted);margin-bottom:8px">P-9 对象版本 · 共 ${vers.length} 个快照</div>
    <table style="width:100%;font-size:11px;border-collapse:collapse">
      <thead><tr><th style="text-align:left;padding:4px 0;color:var(--muted)">版本</th><th style="text-align:left;color:var(--muted)">日期</th><th style="text-align:left;color:var(--muted)">操作</th></tr></thead>
      <tbody>${vers.map(v => `<tr>
        <td style="padding:6px 0;font-family:Consolas">v${v.version}</td>
        <td>${v.date}<br><span style="color:var(--muted);font-size:10px">${v.note}</span></td>
        <td>
          <button class="btn btn-sm gis-ver-preview" data-ver="${v.version}">预览</button>
          ${canWriteSpatial() ? `<button class="btn btn-sm btn-danger gis-ver-rollback" data-ver="${v.version}">回滚</button>` : ''}
        </td></tr>`).join('')}</tbody>
    </table>
    ${compareSel.length >= 2 ? `<div style="margin-top:12px">
      <button class="btn btn-sm" id="gisVerCompareBtn" data-a="${compareSel[0]}" data-b="${compareSel[1]}">对比 v${compareSel[0]} ↔ v${compareSel[1]}</button>
    </div><div id="gisVerDiff" style="margin-top:8px;font-size:11px"></div>` : ''}`;
}

function renderGisAclPanel() {
  const pid = typeof state !== 'undefined' ? state.projectId : 'proj-east';
  const proj = typeof PROJECTS !== 'undefined' ? PROJECTS.find(p => p.id === pid) : null;
  const access = getSpatialAccess(pid);
  const acl = SPATIAL_ACL[pid] || {};
  return `
    <div style="font-size:11px;color:var(--muted);margin-bottom:8px">FR-1.6 项目级空间权限 · ${proj?.name || pid}</div>
    <div class="stat-row"><span class="k">当前角色</span><span>${currentRoleName()}</span></div>
    <div class="stat-row"><span class="k">本项权限</span><span class="tag ${ACL_TAG[access]}">${ACL_LABEL[access]}</span></div>
    ${!canReadSpatial() ? '<p style="color:var(--red);font-size:12px;margin:12px 0">⛔ 无权访问当前项目空间数据</p>' : ''}
    ${!canWriteSpatial() && canReadSpatial() ? '<p style="color:var(--yellow);font-size:11px;margin:8px 0">只读模式：不可编辑/导入/回滚</p>' : ''}
    <table style="width:100%;font-size:11px;margin-top:12px;border-collapse:collapse">
      <thead><tr><th style="text-align:left;padding:4px 0;color:var(--muted)">角色</th><th style="text-align:left;color:var(--muted)">空间权限</th></tr></thead>
      <tbody>${Object.keys(acl).map(role => `<tr>
        <td style="padding:4px 0${role === currentRoleName() ? ';color:var(--accent);font-weight:600' : ''}">${role}${role === currentRoleName() ? ' ← 当前' : ''}</td>
        <td><span class="tag ${ACL_TAG[acl[role]]}">${ACL_LABEL[acl[role]]}</span></td>
      </tr>`).join('')}</tbody>
    </table>
    ${canAdminSpatial() ? '<p style="font-size:10px;color:var(--muted);margin-top:12px">管理员可在正式系统中通过 RLS 策略配置 PostGIS 行级权限</p>' : ''}`;
}

function bindGisVersionEvents(o) {
  document.querySelectorAll('.gis-ver-rollback').forEach(btn => btn.addEventListener('click', () => {
    if (!canWriteSpatial()) { toast('无写权限', 'warn'); return; }
    const ver = +btn.dataset.ver;
    if (rollbackGisVersion(o, ver)) {
      toast('已回滚至 v' + ver, 'warn');
      addAudit?.('空间对象回滚', currentRoleName(), o.id + ' → v' + ver);
      renderGisProps?.(); renderGisTree?.();
      drawMap?.('gisMap', { editable: canWriteSpatial(), showConflict: true });
      if (typeof refreshCesiumScene === 'function') refreshCesiumScene();
    }
  }));
  document.querySelectorAll('.gis-ver-preview').forEach(btn => btn.addEventListener('click', () => {
    const ver = getGisVersions(o.id).find(x => x.version === +btn.dataset.ver);
    if (ver && typeof state !== 'undefined') {
      state._previewGisVer = ver;
      if (typeof openModal === 'function') openModal('gisVersionPreview', o.id);
    }
  }));
  $('gisVerCompareBtn')?.addEventListener('click', () => {
    const a = +$('gisVerCompareBtn').dataset.a;
    const b = +$('gisVerCompareBtn').dataset.b;
    const diffs = compareGisVersions(o.id, a, b);
    const el = $('gisVerDiff');
    if (!el) return;
    el.innerHTML = diffs.length
      ? diffs.map(d => `<div class="stat-row"><span class="k">${d.field}</span><span>v${b}: ${d.old ?? '—'} → v${a}: ${d.new ?? '—'}</span></div>`).join('')
      : '<span style="color:var(--green)">两版本无字段差异</span>';
  });
}

window.SPATIAL_ACL = SPATIAL_ACL;
window.getSpatialAccess = getSpatialAccess;
window.canReadSpatial = canReadSpatial;
window.canWriteSpatial = canWriteSpatial;
window.canAdminSpatial = canAdminSpatial;
window.filterGisObjects = filterGisObjects;
window.initGisVersions = initGisVersions;
window.snapshotGisVersion = snapshotGisVersion;
window.getGisVersions = getGisVersions;
window.rollbackGisVersion = rollbackGisVersion;
window.compareGisVersions = compareGisVersions;
window.renderGisVersionPanel = renderGisVersionPanel;
window.renderGisAclPanel = renderGisAclPanel;
window.bindGisVersionEvents = bindGisVersionEvents;
