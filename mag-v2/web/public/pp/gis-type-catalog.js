/* GIS 空间对象类型字典 · 7 大类 / 50+ 种 · ALG-V2 低空扩展 */
'use strict';

const GIS_TYPE_CATALOG = [
  {
    id: 'airspace_control', name: '空域管控', icon: '⛔',
    types: [
      { objType: 'flyable_zone', label: '适飞空域', geom: '面', demo: true, color: '#00e676' },
      { objType: 'restricted_zone', label: '禁飞区/管制空域', geom: '面', demo: true, color: '#f85149' },
      { objType: 'temp_restricted_zone', label: '临时禁飞区', geom: '面', demo: true, color: '#ff5252' },
      { objType: 'controlled_airspace', label: '管制空域', geom: '面', demo: false },
      { objType: 'airport_clearance', label: '机场净空保护区', geom: '面', demo: false },
      { objType: 'military_zone', label: '军事禁区', geom: '面', demo: false },
      { objType: 'key_target_zone', label: '重点目标防护区', geom: '面', demo: false },
      { objType: 'linear_control_buffer', label: '铁路/高压沿线管制带', geom: '线+缓冲', demo: false },
      { objType: 'geo_fence', label: '电子围栏', geom: '面+缓冲', demo: true, color: '#ffc107' },
      { objType: 'altitude_limit_zone', label: '限高区', geom: '面', demo: true, color: '#8b949e' },
      { objType: 'temp_airspace_apply', label: '临时空域申请范围', geom: '面', demo: false },
    ],
  },
  {
    id: 'flight_facility', name: '飞行保障设施', icon: '🛬',
    types: [
      { objType: 'airport_point', label: '起降点', geom: '点', demo: true, color: '#3fb950' },
      { objType: 'vertiport', label: '垂直起降场', geom: '面', demo: false },
      { objType: 'hangar_apron', label: '机库/停机坪', geom: '面', demo: false },
      { objType: 'charge_station', label: '充电/换电设施', geom: '点', demo: false },
      { objType: 'emergency_landing', label: '应急迫降点', geom: '点', demo: false },
      { objType: 'cns_facility', label: 'CNS 监视设施', geom: '点', demo: false },
      { objType: 'weather_station', label: '气象观测站', geom: '点', demo: false },
      { objType: 'comm_base', label: '5G/卫星通信基站', geom: '点', demo: false },
      { objType: 'uss_edge', label: 'USS 边缘计算节点', geom: '点', demo: false },
      { objType: 'maint_facility', label: '维修保障设施', geom: '点/面', demo: false },
    ],
  },
  {
    id: 'traffic_network', name: '低空交通网络', icon: '🛤',
    types: [
      { objType: 'fixed_airway', label: '固定低空航路', geom: '3D线', demo: true, color: '#58a6ff' },
      { objType: 'operation_route', label: '作业航线', geom: '3D线', demo: true, color: '#d29922' },
      { objType: 'airway_corridor', label: '航线走廊/UAM', geom: '3D线', demo: true, color: '#3fb950' },
      { objType: 'access_procedure', label: '进离场程序', geom: '3D线', demo: false },
      { objType: 'vertical_layer_unit', label: '垂直分层单元', geom: '3D体', demo: false },
      { objType: 'beidou_grid_cell', label: '北斗网格单元', geom: '3D体', demo: false },
      { objType: 'emergency_route', label: '备用/应急航线', geom: '3D线', demo: false },
      { objType: 'transfer_route', label: '转场航线', geom: '3D线', demo: false },
    ],
  },
  {
    id: 'env_risk', name: '环境与风险', icon: '⚡',
    types: [
      { objType: 'em_sensitive_zone', label: '电磁敏感区', geom: '面+缓冲', demo: true, color: '#b388ff' },
      { objType: 'dense_population', label: '人口密集区', geom: '面', demo: false },
      { objType: 'sparse_population', label: '人口稀疏区', geom: '面', demo: false },
      { objType: 'building_cluster', label: '高层建筑群', geom: '3D体', demo: false },
      { objType: 'weather_risk_zone', label: '气象风险区', geom: '面', demo: false },
      { objType: 'terrain_complex', label: '地形复杂区', geom: '面', demo: false },
      { objType: 'forest_fire_zone', label: '森林防火区', geom: '面', demo: false },
      { objType: 'water_source', label: '水源地/自然保护区', geom: '面', demo: false },
      { objType: 'heritage_zone', label: '文物/纪念地保护区', geom: '面', demo: false },
    ],
  },
  {
    id: 'geo_base', name: '基础地理底座', icon: '🗺',
    types: [
      { objType: 'project_area', label: '项目区域', geom: '面', demo: true, color: '#58a6ff' },
      { objType: 'mesh_3d', label: '实景三维模型', geom: 'Mesh', demo: false },
      { objType: 'dem_dsm', label: 'DEM/DSM 栅格', geom: '栅格', demo: false },
      { objType: 'admin_boundary', label: '行政区划边界', geom: '面', demo: false },
      { objType: 'beidou_grid_ref', label: '北斗网格基准', geom: '3D体', demo: false },
      { objType: 'ortho_imagery', label: '正射影像/地形图', geom: '栅格', demo: false },
      { objType: 'cim_bim', label: 'CIM/BIM', geom: '3D体', demo: false },
    ],
  },
  {
    id: 'ops_regulatory', name: '运营与监管', icon: '📋',
    types: [
      { objType: 'flight_plan_scope', label: '飞行计划范围', geom: '面/3D体', demo: false },
      { objType: 'live_flight_blob', label: '实时飞行活动范围', geom: '动态面', demo: false },
      { objType: 'history_track', label: '历史飞行轨迹', geom: '3D线', demo: false },
      { objType: 'violation_event', label: '违规飞行事件范围', geom: '点+缓冲', demo: false },
      { objType: 'emergency_response', label: '应急响应区域', geom: '面', demo: false },
      { objType: 'privacy_zone', label: '隐私保护区', geom: '面', demo: false },
      { objType: 'data_security_cell', label: '数据安全分级单元', geom: '面', demo: false },
      { objType: 'safety_boundary', label: '安全边界', geom: '面', demo: true, color: '#58a6ff' },
      { objType: 'flight_level', label: '飞行高度层', geom: '面', demo: true, color: '#8b949e' },
    ],
  },
  {
    id: 'industry_topic', name: '行业应用专题', icon: '🏷',
    types: [
      { objType: 'topic_logistics', label: '物流配送走廊', geom: '3D线', demo: false },
      { objType: 'topic_uam', label: '城市空中交通航路', geom: '3D线', demo: false },
      { objType: 'topic_emergency', label: '应急救援空域', geom: '面', demo: false },
      { objType: 'topic_agri', label: '农业植保作业区', geom: '面', demo: false },
      { objType: 'topic_powerline', label: '电力巡检走廊', geom: '3D线', demo: false },
      { objType: 'topic_pipeline', label: '油气管道巡检走廊', geom: '3D线', demo: false },
      { objType: 'topic_tourism', label: '文旅观光航线', geom: '3D线', demo: false },
      { objType: 'topic_survey', label: '测绘作业区', geom: '面', demo: false },
      { objType: 'topic_env_monitor', label: '环境监测航线', geom: '3D线', demo: false },
      { objType: 'topic_police', label: '警用巡逻区', geom: '面', demo: false },
      { objType: 'topic_marine', label: '海洋监管区', geom: '面', demo: false },
    ],
  },
];

const GIS_RESTRICT_OBJ_TYPES = ['restricted_zone', 'temp_restricted_zone', 'geo_fence', 'military_zone'];

function getGisCatalogStats() {
  if (typeof window.__GIS_CATALOG_STATS__ !== 'undefined' && window.__GIS_CATALOG_STATS__) {
    return window.__GIS_CATALOG_STATS__;
  }
  let total = 0;
  let demo = 0;
  GIS_TYPE_CATALOG.forEach(function(cat) {
    cat.types.forEach(function(t) {
      total++;
      if (t.demo) demo++;
    });
  });
  return { categories: GIS_TYPE_CATALOG.length, total: total, demo: demo };
}

function getGisCategoryForObjType(objType) {
  for (let i = 0; i < GIS_TYPE_CATALOG.length; i++) {
    const cat = GIS_TYPE_CATALOG[i];
    if (cat.types.some(function(t) { return t.objType === objType; })) return cat;
  }
  return null;
}

function getGisTypeMeta(objType) {
  for (let i = 0; i < GIS_TYPE_CATALOG.length; i++) {
    const t = GIS_TYPE_CATALOG[i].types.find(function(x) { return x.objType === objType; });
    if (t) return Object.assign({ categoryId: GIS_TYPE_CATALOG[i].id, categoryName: GIS_TYPE_CATALOG[i].name }, t);
  }
  return null;
}

function getDemoGisTypes() {
  const list = [];
  GIS_TYPE_CATALOG.forEach(function(cat) {
    cat.types.filter(function(t) { return t.demo; }).forEach(function(t) {
      list.push(Object.assign({ categoryId: cat.id, categoryName: cat.name }, t));
    });
  });
  return list;
}

function isGisZoneActive(o, at) {
  if (!o) return false;
  at = at || new Date('2026-09-09T12:00:00');
  if (o.validFrom && new Date(o.validFrom + 'T00:00:00') > at) return false;
  if (o.validTo && new Date(o.validTo + 'T23:59:59') < at) return false;
  return true;
}

function pointInRing(lon, lat, ring) {
  if (!ring || ring.length < 3) return false;
  const lons = ring.map(function(c) { return c[0]; });
  const lats = ring.map(function(c) { return c[1]; });
  if (lon < Math.min.apply(null, lons) || lon > Math.max.apply(null, lons)) return false;
  if (lat < Math.min.apply(null, lats) || lat > Math.max.apply(null, lats)) return false;
  let inside = false;
  for (let i = 0, j = ring.length - 1; i < ring.length; j = i++) {
    const xi = ring[i][0]; const yi = ring[i][1];
    const xj = ring[j][0]; const yj = ring[j][1];
    const intersect = ((yi > lat) !== (yj > lat)) && (lon < (xj - xi) * (lat - yi) / (yj - yi + 1e-12) + xi);
    if (intersect) inside = !inside;
  }
  return inside;
}

function checkAllRouteConflicts(route, projectId, objsOverride) {
  route = route || (typeof SPATIAL !== 'undefined' ? SPATIAL.ROUTE : []);
  const objs = objsOverride || (typeof filterGisObjects === 'function'
    ? filterGisObjects()
    : (typeof filterByProject === 'function' ? filterByProject(typeof GIS_OBJECTS !== 'undefined' ? GIS_OBJECTS : []) : []));
  const zones = objs.filter(function(o) {
    return GIS_RESTRICT_OBJ_TYPES.indexOf(o.objType) >= 0 && o.checked !== false && o.geometry && o.geometry.kind === 'polygon' && isGisZoneActive(o);
  });
  const hits = [];
  route.forEach(function(c, idx) {
    zones.forEach(function(z) {
      if (pointInRing(c[0], c[1], z.geometry.ring)) {
        hits.push({ zone: z, waypoint: idx + 1, lon: c[0], lat: c[1] });
      }
    });
  });
  const byZone = {};
  hits.forEach(function(h) {
    if (!byZone[h.zone.id]) byZone[h.zone.id] = { zone: h.zone, waypoints: [] };
    if (byZone[h.zone.id].waypoints.indexOf(h.waypoint) < 0) byZone[h.zone.id].waypoints.push(h.waypoint);
  });
  const conflicts = Object.keys(byZone).map(function(k) { return byZone[k]; });
  const wpIds = [];
  conflicts.forEach(function(c) { c.waypoints.forEach(function(w) { if (wpIds.indexOf(w) < 0) wpIds.push(w); }); });
  wpIds.sort(function(a, b) { return a - b; });
  const names = conflicts.map(function(c) { return '「' + c.zone.name + '」'; }).join('、');
  return {
    hasConflict: conflicts.length > 0,
    conflicts: conflicts,
    waypointIds: wpIds,
    intersection: typeof SPATIAL !== 'undefined' ? SPATIAL.CONFLICT_INTERSECT : null,
    message: conflicts.length
      ? '航线与禁飞/围栏相交：' + names + ' · 冲突航点 #' + wpIds.join(', #')
      : '未发现禁飞/临时禁飞/电子围栏冲突',
  };
}

function patchExtendedGisObjects() {
  if (typeof GIS_OBJECTS === 'undefined' || typeof SPATIAL === 'undefined') return;
  if (GIS_OBJECTS.find(function(o) { return o.id === 'SO-016'; })) return;

  SPATIAL.FLYABLE_EAST = [[121.42, 31.18], [121.52, 31.18], [121.52, 31.28], [121.42, 31.28], [121.42, 31.18]];
  SPATIAL.TEMP_NFZ = [[121.475, 31.235], [121.495, 31.235], [121.495, 31.255], [121.475, 31.255], [121.475, 31.235]];
  SPATIAL.EM_SENSITIVE = [[121.455, 31.205], [121.465, 31.205], [121.465, 31.215], [121.455, 31.215], [121.455, 31.205]];
  SPATIAL.GEO_FENCE = [[121.428, 31.188], [121.442, 31.188], [121.442, 31.202], [121.428, 31.202], [121.428, 31.188]];
  SPATIAL.ALT_LIMIT = [[121.44, 31.19], [121.50, 31.19], [121.50, 31.27], [121.44, 31.27], [121.44, 31.19]];
  SPATIAL.FIXED_AIRWAY = [[121.435, 31.195], [121.445, 31.21], [121.46, 31.22], [121.475, 31.23]];

  const east = 'ea-east-a';
  const extras = [
    { id: 'SO-016', type: '适飞空域', objType: 'flyable_zone', name: 'A区适飞空域(≤120m)', color: '#00e676', checked: true, geometry: { kind: 'polygon', ring: SPATIAL.FLYABLE_EAST }, maxAlt: 120, uavClass: '微/轻/小型', legalBasis: '真高120m以下', approvalStatus: '已发布', categoryId: 'airspace_control', creator: 'admin', updated: '2026-09-01', projectId: 'proj-east', expAreaId: east },
    { id: 'SO-017', type: '临时禁飞区', objType: 'temp_restricted_zone', name: '赛事临时禁飞', color: '#ff5252', checked: true, geometry: { kind: 'polygon', ring: SPATIAL.TEMP_NFZ }, validFrom: '2026-09-08', validTo: '2026-09-12', reason: '重大体育赛事', publishOrg: '浦东新区公安分局', categoryId: 'airspace_control', creator: 'admin', updated: '2026-09-09', projectId: 'proj-east', expAreaId: east },
    { id: 'SO-018', type: '电子围栏', objType: 'geo_fence', name: '起降场三级围栏', color: '#ffc107', checked: true, geometry: { kind: 'polygon', ring: SPATIAL.GEO_FENCE, bufferM: 100 }, fenceLevel: 'warning', triggerAction: 'return', warnDistM: 200, alertDistM: 100, hardDistM: 50, categoryId: 'airspace_control', creator: '张规划', updated: '2026-09-07', projectId: 'proj-east', expAreaId: east },
    { id: 'SO-019', type: '电磁敏感区', objType: 'em_sensitive_zone', name: '雷达站保护圈', color: '#b388ff', checked: true, geometry: { kind: 'polygon', ring: SPATIAL.EM_SENSITIVE, bufferM: 500 }, sourceType: '雷达站', protectRadiusM: 500, bandLimit: 'L/S波段限用', dataClass: '受限', categoryId: 'env_risk', creator: 'admin', updated: '2026-08-30', projectId: 'proj-east', expAreaId: east },
    { id: 'SO-020', type: '限高区', objType: 'altitude_limit_zone', name: '城区分层限高120m', color: '#8b949e', checked: false, geometry: { kind: 'polygon', ring: SPATIAL.ALT_LIMIT }, maxAlt: 120, uavClass: '轻小型', legalBasis: '地方低空空域管理办法', categoryId: 'airspace_control', creator: 'admin', updated: '2026-09-01', projectId: 'proj-east', expAreaId: east },
    { id: 'SO-021', type: '固定低空航路', objType: 'fixed_airway', name: 'UAM-01 固定航路', color: '#58a6ff', checked: true, geometry: { kind: 'line', coords: SPATIAL.FIXED_AIRWAY }, altMin: 80, altMax: 120, speedLimit: 15, airwayCode: 'UAM-01', categoryId: 'traffic_network', creator: '张规划', updated: '2026-09-08', projectId: 'proj-east', expAreaId: east },
  ];
  extras.forEach(function(o) {
    if (typeof updateCoordsSummary === 'function') updateCoordsSummary(o);
    GIS_OBJECTS.push(o);
  });

  const ap = GIS_OBJECTS.find(function(o) { return o.id === 'SO-002'; });
  if (ap) {
    ap.uavClass = '轻小型';
    ap.landingType = 'VTOL';
    ap.operator = '华东试验场运营方';
    ap.maxPayloadKg = 25;
    ap.usageWindow = '06:00–22:00';
  }
}

function ensureGisLeftTab() {
  if (typeof state === 'undefined') return;
  if (!state.gisLeftTab) state.gisLeftTab = 'geo';
  if (state.gisCatalogExpanded == null) {
    state.gisCatalogExpanded = {};
    GIS_TYPE_CATALOG.forEach(function(c) { state.gisCatalogExpanded[c.id] = true; });
  }
}

function buildGisCatalogHtml(q) {
  const stats = getGisCatalogStats();
  const srcTag = window.__GIS_CATALOG_FROM_BACKEND__
    ? '<span class="tag tag-online" style="margin-left:8px;font-size:10px">后端</span>'
    : '';
  let html = '<div class="gis-catalog-stats">' + stats.categories + ' 大类 · ' + stats.total + ' 种 · <span style="color:var(--accent)">' + stats.demo + ' 种可演示</span>' + srcTag + '</div>';
  let visible = 0;
  GIS_TYPE_CATALOG.forEach(function(cat) {
    const types = cat.types.filter(function(t) {
      if (!q) return true;
      return t.label.toLowerCase().includes(q) || t.objType.includes(q) || cat.name.includes(q);
    });
    if (!types.length) return;
    visible += types.length;
    const expanded = state.gisCatalogExpanded[cat.id] !== false;
    html += '<div class="gis-catalog-cat">'
      + '<div class="gis-catalog-cat-head" data-cat-toggle="' + cat.id + '">'
      + '<span class="tree-caret">' + (expanded ? '▾' : '▸') + '</span>'
      + '<span class="gis-catalog-icon">' + cat.icon + '</span>'
      + '<span class="gis-catalog-cat-name">' + cat.name + '</span>'
      + '<span class="tree-layer-count">' + types.length + '</span></div>';
    if (expanded) {
      html += '<div class="gis-catalog-types">';
      types.forEach(function(t) {
        const instCount = t.instanceCount != null ? t.instanceCount : (typeof GIS_OBJECTS !== 'undefined' ? GIS_OBJECTS : []).filter(function(o) {
          return o.objType === t.objType && (!state.projectId || o.projectId === state.projectId);
        }).length;
        html += '<div class="gis-catalog-type' + (t.demo ? ' demo' : ' planned') + '" data-obj-type="' + t.objType + '" title="' + t.geom + '">'
          + '<span class="gis-catalog-dot" style="background:' + (t.color || 'var(--muted)') + '"></span>'
          + '<span class="gis-catalog-type-label">' + t.label + '</span>'
          + '<span class="gis-catalog-geom">' + t.geom + '</span>'
          + '<span class="gis-catalog-code">' + t.objType + '</span>'
          + (t.demo
            ? '<span class="tag tag-online gis-catalog-badge">' + (instCount ? instCount + ' 实例' : '可建') + '</span>'
            : '<span class="tag tag-draft gis-catalog-badge">V3</span>')
          + '</div>';
      });
      html += '</div>';
    }
    html += '</div>';
  });
  if (!visible) {
    html += '<p class="empty-tip" style="padding:16px;color:var(--muted)">无匹配类型 · 请调整搜索词</p>';
  }
  return html;
}

function bindGisCatalogEvents(el, rerender, options) {
  options = options || {};
  el.querySelectorAll('[data-cat-toggle]').forEach(function(head) {
    head.addEventListener('click', function() {
      const id = head.dataset.catToggle;
      state.gisCatalogExpanded[id] = !state.gisCatalogExpanded[id];
      rerender();
    });
  });
  el.querySelectorAll('.gis-catalog-type.demo').forEach(function(row) {
    row.addEventListener('click', function() {
      const objType = row.dataset.objType;
      const meta = getGisTypeMeta(objType);
      const inst = (typeof GIS_OBJECTS !== 'undefined' ? GIS_OBJECTS : []).find(function(o) {
        return o.objType === objType && o.projectId === state.projectId;
      });
      if (options.standalone) {
        if (typeof MagApi !== 'undefined' && MagApi.magAppNavigate) {
          MagApi.magAppNavigate('/pp/gis');
        } else if (typeof switchView === 'function') {
          switchView('gis');
        }
        if (inst) {
          state.selectedGisId = inst.id;
          state.selectedGis = GIS_OBJECTS.indexOf(inst);
          state.gisLeftTab = 'geo';
        } else {
          state.gisLeftTab = 'catalog';
          if (typeof toast === 'function') {
            toast((meta ? meta.label : objType) + ' · 请在 GIS 页「+ 新建」绘制', 'warn');
          }
        }
        setTimeout(function() {
          if (typeof bindGisLeftTabs === 'function') bindGisLeftTabs();
          if (inst && typeof renderGisHierarchyTree === 'function') renderGisHierarchyTree();
          else if (typeof renderGisTypeCatalog === 'function') renderGisTypeCatalog();
          if (typeof renderGisProps === 'function') renderGisProps();
          if (typeof syncGisViewMode === 'function') syncGisViewMode();
        }, 300);
        return;
      }
      if (inst) {
        state.selectedGisId = inst.id;
        state.selectedGis = GIS_OBJECTS.indexOf(inst);
        if (typeof renderGisHierarchyTree === 'function') renderGisHierarchyTree();
        if (typeof renderGisProps === 'function') renderGisProps();
        if (typeof syncGisViewMode === 'function') syncGisViewMode();
        if (typeof toast === 'function') toast('已定位图层：' + inst.name);
      } else if (typeof toast === 'function') {
        toast((meta ? meta.label : objType) + ' · 使用「+ 新建」在地图绘制', 'warn');
      }
    });
  });
}

function renderGisTypeCatalogInto(el, options) {
  options = options || {};
  ensureGisLeftTab();
  if (!el) return;
  const q = (options.search != null ? options.search : (state.gisSearch || '')).trim().toLowerCase();
  el.innerHTML = buildGisCatalogHtml(q);
  bindGisCatalogEvents(el, function() {
    if (options.standalone) renderGisTypeCatalogPage();
    else renderGisTypeCatalog();
  }, options);
}

function renderGisTypeCatalog() {
  renderGisTypeCatalogInto(document.getElementById('gisTypeCatalog'), { standalone: false });
}

function renderGisTypeCatalogPage() {
  renderGisTypeCatalogInto(document.getElementById('gisTypeCatalogPageRoot'), { standalone: true });
}

function updateGisCatalogPageHeader(stats, fromBackend) {
  const sub = document.querySelector('.gis-type-catalog-sub');
  if (!sub || !stats) return;
  const src = fromBackend ? ' · 数据来源：Java /mag/gis/types' : ' · 本地静态目录';
  sub.textContent = stats.categories + ' 大类 · ' + stats.total + ' 种 · ' + stats.demo + ' 种可演示' + src;
}

function setupGisCatalogPageUi() {
  if (window.__GIS_CATALOG_PAGE_UI__) return;
  window.__GIS_CATALOG_PAGE_UI__ = true;
  patchExtendedGisObjects();
  ensureGisLeftTab();
  const search = document.getElementById('gisCatalogPageSearch');
  if (search) {
    search.value = state.gisSearch || '';
    search.oninput = function() {
      state.gisSearch = search.value;
      renderGisTypeCatalogPage();
    };
  }
  const goGis = document.getElementById('gisCatalogGoGis');
  if (goGis) {
    goGis.onclick = function() {
      if (typeof MagApi !== 'undefined' && MagApi.magAppNavigate) MagApi.magAppNavigate('/pp/gis');
      else if (typeof switchView === 'function') switchView('gis');
    };
  }
}

async function initGisCatalogPage() {
  setupGisCatalogPageUi();
  if (typeof MagApi !== 'undefined' && MagApi.loadGisTypeCatalogPage) {
    await MagApi.loadGisTypeCatalogPage();
    return;
  }
  if (typeof MagApi !== 'undefined' && MagApi.fetchGisTypeCatalog && typeof MagApi.hasToken === 'function' && MagApi.hasToken()) {
    await MagApi.fetchGisTypeCatalog(false);
    if (window.__GIS_CATALOG_STATS__) updateGisCatalogPageHeader(window.__GIS_CATALOG_STATS__, !!window.__GIS_CATALOG_FROM_BACKEND__);
  }
  renderGisTypeCatalogPage();
}

function bindGisLeftTabs() {
  document.querySelectorAll('[data-gis-left-tab]').forEach(function(tab) {
    tab.classList.toggle('active', tab.dataset.gisLeftTab === (state.gisLeftTab || 'geo'));
    tab.onclick = function() {
      state.gisLeftTab = tab.dataset.gisLeftTab;
      bindGisLeftTabs();
      const geoSec = document.getElementById('gisGeoSection');
      const catSec = document.getElementById('gisCatalogSection');
      if (geoSec) geoSec.style.display = state.gisLeftTab === 'geo' ? '' : 'none';
      if (catSec) catSec.style.display = state.gisLeftTab === 'catalog' ? '' : 'none';
      if (state.gisLeftTab === 'catalog') renderGisTypeCatalog();
      else if (typeof renderGisHierarchyTree === 'function') renderGisHierarchyTree(false);
    };
  });
}

async function initGisTypeCatalog() {
  patchExtendedGisObjects();
  if (typeof MagApi !== 'undefined' && MagApi.shouldUseBackend && MagApi.shouldUseBackend()) {
    await MagApi.fetchGisTypeCatalog(true);
  }
  if (typeof checkRouteNfzConflict === 'function') {
    window._checkRouteNfzConflictLegacy = checkRouteNfzConflict;
  }
  window.checkRouteNfzConflict = checkAllRouteConflicts;
  window.isPointInNfz = function(lon, lat) {
    return checkAllRouteConflicts([[lon, lat], [lon, lat]]).hasConflict;
  };
  bindGisLeftTabs();
}

window.GIS_TYPE_CATALOG = GIS_TYPE_CATALOG;
window.getGisCatalogStats = getGisCatalogStats;
window.getGisCategoryForObjType = getGisCategoryForObjType;
window.getGisTypeMeta = getGisTypeMeta;
window.getDemoGisTypes = getDemoGisTypes;
window.renderGisTypeCatalog = renderGisTypeCatalog;
window.renderGisTypeCatalogPage = renderGisTypeCatalogPage;
window.initGisCatalogPage = initGisCatalogPage;
window.setupGisCatalogPageUi = setupGisCatalogPageUi;
window.updateGisCatalogPageHeader = updateGisCatalogPageHeader;
window.bindGisLeftTabs = bindGisLeftTabs;
window.isGisZoneActive = isGisZoneActive;
window.checkAllRouteConflicts = checkAllRouteConflicts;
window.patchExtendedGisObjects = patchExtendedGisObjects;
