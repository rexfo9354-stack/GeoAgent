/* GIS 工具 · GeoJSON / 属性表单 / 几何回写 */
'use strict';

const GIS_OBJ_TYPE_MAP = {
  project_area: '项目区域',
  airport_point: '起降点',
  airway_corridor: '空中管廊',
  restricted_zone: '禁飞区',
  flight_level: '高度层',
  operation_route: '作业航线',
  safety_boundary: '安全边界',
  flyable_zone: '适飞空域',
  temp_restricted_zone: '临时禁飞区',
  geo_fence: '电子围栏',
  altitude_limit_zone: '限高区',
  em_sensitive_zone: '电磁敏感区',
  fixed_airway: '固定低空航路',
};

function nextGisId() {
  const nums = (typeof GIS_OBJECTS !== 'undefined' ? GIS_OBJECTS : [])
    .map(o => parseInt(String(o.id).replace(/\D/g, ''), 10))
    .filter(n => !isNaN(n));
  const n = nums.length ? Math.max.apply(null, nums) + 1 : 1;
  return 'SO-' + String(n).padStart(3, '0');
}

function updateCoordsSummary(o) {
  const g = o.geometry;
  if (!g) { o.coords = '—'; return; }
  if (g.kind === 'point') {
    o.coords = g.coord[0].toFixed(3) + '°E, ' + g.coord[1].toFixed(3) + '°N';
  } else if (g.kind === 'line') {
    o.coords = '折线 ' + g.coords.length + ' 点';
    if (o.objType === 'operation_route') o.waypointCount = g.coords.length;
  } else if (g.kind === 'polygon') {
    o.coords = '多边形 ' + (g.ring.length - 1) + ' 顶点';
  }
}

function geometryFromOl(geom, existing) {
  existing = existing || {};
  if (geom instanceof ol.geom.Polygon) {
    const ring = geom.getCoordinates()[0].map(c => ol.proj.toLonLat(c).map(v => +v.toFixed(6)));
    return Object.assign({}, existing, { kind: 'polygon', ring: ring });
  }
  if (geom instanceof ol.geom.LineString) {
    const coords = geom.getCoordinates().map(c => ol.proj.toLonLat(c).map(v => +v.toFixed(6)));
    return Object.assign({}, existing, { kind: 'line', coords: coords });
  }
  if (geom instanceof ol.geom.Point) {
    const coord = ol.proj.toLonLat(geom.getCoordinates()).map(v => +v.toFixed(6));
    return Object.assign({}, existing, { kind: 'point', coord: coord });
  }
  return existing;
}

function gisToGeoFeature(o) {
  const g = o.geometry;
  if (!g) return null;
  let geometry;
  if (g.kind === 'polygon') geometry = { type: 'Polygon', coordinates: [g.ring] };
  else if (g.kind === 'line') geometry = { type: 'LineString', coordinates: g.coords };
  else if (g.kind === 'point') geometry = { type: 'Point', coordinates: g.coord };
  else return null;
  const props = {
    id: o.id, name: o.name, objType: o.objType, type: o.type, color: o.color,
    projectId: o.projectId, creator: o.creator, updated: o.updated,
    opacity: o.opacity != null ? o.opacity : 1,
    validTo: o.validTo, reason: o.reason, altMin: o.altMin, altMax: o.altMax,
    bufferM: g.bufferM || o.bufferM, heading: g.heading, widthM: o.widthM,
    waypointCount: o.waypointCount, sampleRate: o.sampleRate,
  };
  Object.keys(props).forEach(k => { if (props[k] == null) delete props[k]; });
  return { type: 'Feature', properties: props, geometry: geometry };
}

function exportProjectGeoJSON(projectId) {
  const list = typeof filterByProject === 'function'
    ? filterByProject(typeof GIS_OBJECTS !== 'undefined' ? GIS_OBJECTS : [])
    : [];
  const features = list.map(gisToGeoFeature).filter(Boolean);
  const proj = typeof PROJECTS !== 'undefined' ? PROJECTS.find(p => p.id === projectId) : null;
  return {
    type: 'FeatureCollection',
    name: proj ? proj.name : projectId,
    crs: { type: 'name', properties: { name: 'EPSG:4326' } },
    features: features,
  };
}

function downloadProjectGeoJSON() {
  const pid = typeof state !== 'undefined' ? state.projectId : 'proj-east';
  const fc = exportProjectGeoJSON(pid);
  const blob = new Blob([JSON.stringify(fc, null, 2)], { type: 'application/geo+json' });
  const a = document.createElement('a');
  a.href = URL.createObjectURL(blob);
  a.download = 'spatial-' + pid + '-' + new Date().toISOString().slice(0, 10) + '.geojson';
  a.click();
  URL.revokeObjectURL(a.href);
  if (typeof toast === 'function') toast('已导出 ' + fc.features.length + ' 个空间对象');
  if (typeof addAudit === 'function') addAudit('导出 GeoJSON', (typeof ROLES !== 'undefined' && typeof state !== 'undefined') ? ROLES[state.roleIdx].name : 'user', pid);
}

function inferObjType(props, geomType) {
  if (props.objType) return props.objType;
  if (props.type && Object.values(GIS_OBJ_TYPE_MAP).includes(props.type)) {
    return Object.keys(GIS_OBJ_TYPE_MAP).find(k => GIS_OBJ_TYPE_MAP[k] === props.type);
  }
  if (geomType === 'Point') return 'airport_point';
  if (geomType === 'LineString') return 'airway_corridor';
  return 'project_area';
}

function importGeoJSONText(text, projectId) {
  const data = JSON.parse(text);
  const feats = data.type === 'FeatureCollection' ? data.features : [data];
  let added = 0;
  feats.forEach(f => {
    if (!f.geometry) return;
    const p = f.properties || {};
    const objType = inferObjType(p, f.geometry.type);
    let geometry;
    if (f.geometry.type === 'Polygon') {
      geometry = { kind: 'polygon', ring: f.geometry.coordinates[0] };
    } else if (f.geometry.type === 'LineString') {
      geometry = { kind: 'line', coords: f.geometry.coordinates };
    } else if (f.geometry.type === 'Point') {
      geometry = {
        kind: 'point', coord: f.geometry.coordinates,
        heading: p.heading || 0, bufferM: p.bufferM || 0,
      };
    } else return;
    const o = {
      id: p.id || nextGisId(),
      type: GIS_OBJ_TYPE_MAP[objType] || p.type || '空间对象',
      objType: objType,
      name: p.name || '导入对象 ' + (added + 1),
      color: p.color || '#58a6ff',
      checked: true,
      opacity: p.opacity != null ? p.opacity : 1,
      geometry: geometry,
      creator: p.creator || '导入',
      updated: new Date().toISOString().slice(0, 10),
      projectId: projectId,
      expAreaId: p.expAreaId || (typeof state !== 'undefined' ? state.selectedExpAreaId : null) || 'ea-east-a',
      validTo: p.validTo, reason: p.reason,
      altMin: p.altMin, altMax: p.altMax,
      bufferM: p.bufferM, widthM: p.widthM,
      waypointCount: p.waypointCount, sampleRate: p.sampleRate,
    };
    updateCoordsSummary(o);
    if (typeof GIS_OBJECTS !== 'undefined') {
      const exist = GIS_OBJECTS.findIndex(x => x.id === o.id);
      if (exist >= 0) GIS_OBJECTS[exist] = o;
      else GIS_OBJECTS.push(o);
    }
    added++;
  });
  return added;
}

function buildGisPropsForm(o) {
  const common = `
    <div class="form-group"><label>名称</label><input id="gisEditName" value="${esc(o.name)}"></div>
    <div class="form-group"><label>图层透明度</label><input type="range" id="gisOpacity" min="0.1" max="1" step="0.05" value="${o.opacity != null ? o.opacity : 1}"><span id="gisOpacityVal" style="font-size:11px;color:var(--muted);margin-left:6px">${Math.round((o.opacity != null ? o.opacity : 1) * 100)}%</span></div>`;
  let specific = '';
  switch (o.objType) {
    case 'restricted_zone':
    case 'temp_restricted_zone':
      specific = `
        <div class="form-row"><div class="form-group"><label>生效自</label><input id="gisValidFrom" type="date" value="${o.validFrom || ''}"></div>
        <div class="form-group"><label>有效期至</label><input id="gisValidTo" type="date" value="${o.validTo || ''}"></div></div>
        <div class="form-group"><label>管制原因</label><input id="gisReason" value="${esc(o.reason || '军事管制')}"></div>
        ${o.objType === 'temp_restricted_zone' ? '<div class="form-group"><label>发布机关</label><input id="gisPublishOrg" value="' + esc(o.publishOrg || '') + '"></div>' : ''}`;
      break;
    case 'flyable_zone':
      specific = `
        <div class="form-row"><div class="form-group"><label>限高 (m)</label><input id="gisMaxAlt" type="number" value="${o.maxAlt || 120}"></div>
        <div class="form-group"><label>适用机型</label><input id="gisUavClass" value="${esc(o.uavClass || '微/轻/小型')}"></div></div>
        <div class="form-group"><label>依据条款</label><input id="gisLegalBasis" value="${esc(o.legalBasis || '')}"></div>`;
      break;
    case 'geo_fence':
      specific = `
        <div class="form-row"><div class="form-group"><label>围栏等级</label><select id="gisFenceLevel"><option${o.fenceLevel === 'warning' ? ' selected' : ''}>warning</option><option${o.fenceLevel === 'alert' ? ' selected' : ''}>alert</option><option${o.fenceLevel === 'hard' ? ' selected' : ''}>hard</option></select></div>
        <div class="form-group"><label>触发动作</label><select id="gisTriggerAction"><option${o.triggerAction === 'return' ? ' selected' : ''}>return</option><option${o.triggerAction === 'hover' ? ' selected' : ''}>hover</option><option${o.triggerAction === 'land' ? ' selected' : ''}>land</option></select></div></div>
        <div class="form-group"><label>缓冲距离 (m)</label><input id="gisBufferM" type="number" value="${o.geometry?.bufferM || o.bufferM || 100}"></div>`;
      break;
    case 'em_sensitive_zone':
      specific = `
        <div class="form-row"><div class="form-group"><label>干扰源类型</label><input id="gisSourceType" value="${esc(o.sourceType || '雷达站')}"></div>
        <div class="form-group"><label>保护半径 (m)</label><input id="gisProtectRadius" type="number" value="${o.protectRadiusM || 500}"></div></div>
        <div class="form-group"><label>数据密级</label><select id="gisDataClass"><option${o.dataClass === '公开' ? ' selected' : ''}>公开</option><option${o.dataClass === '受限' ? ' selected' : ''}>受限</option><option${o.dataClass === '涉密' ? ' selected' : ''}>涉密</option></select></div>`;
      break;
    case 'altitude_limit_zone':
      specific = `
        <div class="form-row"><div class="form-group"><label>限高 (m)</label><input id="gisMaxAlt" type="number" value="${o.maxAlt || 120}"></div>
        <div class="form-group"><label>适用机型</label><input id="gisUavClass" value="${esc(o.uavClass || '')}"></div></div>`;
      break;
    case 'fixed_airway':
      specific = `
        <div class="form-row"><div class="form-group"><label>航路代号</label><input id="gisAirwayCode" value="${esc(o.airwayCode || '')}"></div>
        <div class="form-group"><label>限速 (m/s)</label><input id="gisSpeedLimit" type="number" value="${o.speedLimit || 15}"></div></div>
        <div class="form-row"><div class="form-group"><label>高度下限</label><input id="gisAltMin" type="number" value="${o.altMin || 80}"></div>
        <div class="form-group"><label>高度上限</label><input id="gisAltMax" type="number" value="${o.altMax || 120}"></div></div>`;
      break;
    case 'flight_level':
      specific = `
        <div class="form-row"><div class="form-group"><label>高度下限 (m)</label><input id="gisAltMin" type="number" value="${o.altMin != null ? o.altMin : (o.geometry?.altMin || 95)}"></div>
        <div class="form-group"><label>高度上限 (m)</label><input id="gisAltMax" type="number" value="${o.altMax != null ? o.altMax : (o.geometry?.altMax || 105)}"></div></div>`;
      break;
    case 'airport_point':
      specific = `
        <div class="form-row"><div class="form-group"><label>朝向 (°)</label><input id="gisHeading" type="number" value="${o.geometry?.heading != null ? o.geometry.heading : 0}"></div>
        <div class="form-group"><label>缓冲半径 (m)</label><input id="gisBufferM" type="number" value="${o.geometry?.bufferM != null ? o.geometry.bufferM : 50}"></div></div>
        <div class="form-row"><div class="form-group"><label>起降类型</label><select id="gisLandingType"><option${o.landingType === 'VTOL' ? ' selected' : ''}>VTOL</option><option${o.landingType === 'RWY' ? ' selected' : ''}>RWY</option></select></div>
        <div class="form-group"><label>适用机型</label><input id="gisUavClass" value="${esc(o.uavClass || '轻小型')}"></div></div>
        <div class="form-group"><label>运营方</label><input id="gisOperator" value="${esc(o.operator || '')}"></div>`;
      break;
    case 'safety_boundary':
      specific = `<div class="form-group"><label>缓冲距离 (m)</label><input id="gisBufferM" type="number" value="${o.geometry?.bufferM != null ? o.geometry.bufferM : (o.bufferM || 50)}"></div>`;
      break;
    case 'airway_corridor':
      specific = `
        <div class="form-row"><div class="form-group"><label>廊道宽度 (m)</label><input id="gisWidthM" type="number" value="${o.widthM || 30}"></div>
        <div class="form-group"><label>高度层 (m)</label><input id="gisAltMin" type="number" value="${o.altMin || 100}"></div></div>`;
      break;
    case 'operation_route':
      specific = `
        <div class="form-row"><div class="form-group"><label>航点数</label><input id="gisWpCount" type="number" value="${o.waypointCount || o.geometry?.coords?.length || 0}" readonly style="opacity:.7"></div>
        <div class="form-group"><label>采样率 (Hz)</label><input id="gisSampleRate" type="number" value="${o.sampleRate || 100}"></div></div>`;
      break;
    case 'project_area':
      specific = `<div class="form-group"><label>备注</label><input id="gisRemark" value="${esc(o.remark || '项目作业范围')}"></div>`;
      break;
    default:
      specific = '';
  }
  return common + specific;
}

function applyGisPropsFromForm(o) {
  const nameEl = document.getElementById('gisEditName');
  if (nameEl) o.name = nameEl.value;
  const opEl = document.getElementById('gisOpacity');
  if (opEl) o.opacity = parseFloat(opEl.value);
  const set = (id, key, num) => {
    const el = document.getElementById(id);
    if (!el) return;
    o[key] = num ? parseFloat(el.value) : el.value;
  };
  set('gisValidFrom', 'validFrom');
  set('gisValidTo', 'validTo');
  set('gisReason', 'reason');
  set('gisPublishOrg', 'publishOrg');
  set('gisLegalBasis', 'legalBasis');
  set('gisUavClass', 'uavClass');
  set('gisSourceType', 'sourceType');
  set('gisDataClass', 'dataClass');
  set('gisFenceLevel', 'fenceLevel');
  set('gisTriggerAction', 'triggerAction');
  set('gisAirwayCode', 'airwayCode');
  set('gisOperator', 'operator');
  set('gisLandingType', 'landingType');
  set('gisMaxAlt', 'maxAlt', true);
  set('gisProtectRadius', 'protectRadiusM', true);
  set('gisSpeedLimit', 'speedLimit', true);
  set('gisAltMin', 'altMin', true);
  set('gisAltMax', 'altMax', true);
  set('gisWidthM', 'widthM', true);
  set('gisSampleRate', 'sampleRate', true);
  set('gisRemark', 'remark');
  if (o.geometry) {
    const h = document.getElementById('gisHeading');
    if (h) o.geometry.heading = parseFloat(h.value);
    const b = document.getElementById('gisBufferM');
    if (b) {
      const v = parseFloat(b.value);
      o.geometry.bufferM = v;
      o.bufferM = v;
    }
    if (o.objType === 'flight_level') {
      o.geometry.altMin = o.altMin;
      o.geometry.altMax = o.altMax;
    }
  }
  o.updated = new Date().toISOString().slice(0, 10);
  updateCoordsSummary(o);
}

function esc(s) {
  return String(s || '').replace(/"/g, '&quot;').replace(/</g, '&lt;');
}

function buildConflictListHtml(c) {
  if (!c.hasConflict) {
    return '<p style="font-size:12px;color:var(--green);margin-top:8px">✓ 当前航线未与禁飞/围栏冲突</p>';
  }
  const rows = (c.conflicts || []).map(function(item) {
    const z = item.zone || {};
    const active = typeof isGisZoneActive === 'function' ? isGisZoneActive(z) : true;
    const timeHint = z.objType === 'temp_restricted_zone' ? (active ? ' · 生效中' : ' · 未生效') : '';
    return '<tr><td style="padding:4px 0;color:var(--red)">' + (z.name || '—') + timeHint + '</td><td>' + (z.type || z.objType) + '</td><td>#' + item.waypoints.join(', #') + '</td></tr>';
  }).join('');
  if (!rows) {
    return '<p style="font-size:12px;color:var(--red);margin-top:8px">⚠ ' + (c.message || '存在冲突') + '</p>';
  }
  return '<table style="width:100%;font-size:11px;margin-top:10px;border-collapse:collapse">'
    + '<thead><tr><th style="text-align:left;padding:4px 0;color:var(--muted)">冲突对象</th><th style="text-align:left;color:var(--muted)">类型</th><th style="text-align:left;color:var(--muted)">航点</th></tr></thead>'
    + '<tbody>' + rows + '</tbody></table>';
}

window.GIS_OBJ_TYPE_MAP = GIS_OBJ_TYPE_MAP;
window.nextGisId = nextGisId;
window.updateCoordsSummary = updateCoordsSummary;
window.geometryFromOl = geometryFromOl;
window.exportProjectGeoJSON = exportProjectGeoJSON;
window.downloadProjectGeoJSON = downloadProjectGeoJSON;
window.importGeoJSONText = importGeoJSONText;
window.buildGisPropsForm = buildGisPropsForm;
window.applyGisPropsFromForm = applyGisPropsFromForm;
window.buildConflictListHtml = buildConflictListHtml;
window.gisToGeoFeature = gisToGeoFeature;
