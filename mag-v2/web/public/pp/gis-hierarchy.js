/* GIS 行政区划 + 实验区域层级树 · 省 / 市 / 区 / 实验区域（图层在地图侧栏） */
'use strict';

let GIS_HIERARCHY = [
  {
    id: 'prov-sh', type: 'province', name: '上海市', projectId: 'proj-east',
    children: [{
      id: 'city-sh', type: 'city', name: '上海市',
      children: [{
        id: 'dist-pudong', type: 'district', name: '浦东新区',
        children: [
          { id: 'ea-east-a', type: 'exp_area', name: 'A区实验区域', code: 'EA-A', desc: '主建图试验段' },
          { id: 'ea-east-b', type: 'exp_area', name: 'B区补测区', code: 'EA-B', desc: '空白格补测段' },
        ],
      }],
    }],
  },
  {
    id: 'prov-gs', type: 'province', name: '甘肃省', projectId: 'proj-nw',
    children: [{
      id: 'city-lz', type: 'city', name: '兰州市',
      children: [{
        id: 'dist-qlh', type: 'district', name: '七里河区',
        children: [
          { id: 'ea-nw-pipe', type: 'exp_area', name: '管廊实验段', code: 'EA-NW', desc: '西北管廊磁图试验' },
        ],
      }],
    }],
  },
  {
    id: 'prov-demo', type: 'province', name: '演示省', projectId: 'proj-demo',
    children: [{
      id: 'city-demo', type: 'city', name: '演示市',
      children: [{
        id: 'dist-demo', type: 'district', name: '演示区',
        children: [
          { id: 'ea-demo-1', type: 'exp_area', name: '培训实验区域', code: 'EA-DEMO', desc: '内部培训用' },
        ],
      }],
    }],
  },
];

const EXP_AREA_TYPE_LABEL = {
  province: '省', city: '市', district: '区', exp_area: '实验区域',
};

function ensureGisTreeState() {
  if (typeof state === 'undefined') return;
  if (!state.gisTreeExpanded) {
    state.gisTreeExpanded = {};
    walkHierarchy(function(node) {
      if (node.type !== 'exp_area') state.gisTreeExpanded[node.id] = true;
    });
  }
  if (!state.selectedGeoNodeId) state.selectedGeoNodeId = 'ea-east-a';
  if (!state.selectedExpAreaId) state.selectedExpAreaId = 'ea-east-a';
}

function walkHierarchy(fn, nodes) {
  nodes = nodes || GIS_HIERARCHY;
  nodes.forEach(function(node) {
    fn(node);
    if (node.children) walkHierarchy(fn, node.children);
  });
}

function getHierarchyForProject(projectId) {
  projectId = projectId || (typeof state !== 'undefined' ? state.projectId : null);
  return GIS_HIERARCHY.filter(function(p) { return p.projectId === projectId; });
}

function findGeoNode(nodeId, nodes) {
  nodes = nodes || GIS_HIERARCHY;
  for (let i = 0; i < nodes.length; i++) {
    const n = nodes[i];
    if (n.id === nodeId) return n;
    if (n.children) {
      const found = findGeoNode(nodeId, n.children);
      if (found) return found;
    }
  }
  return null;
}

function findExpArea(expAreaId) {
  const n = findGeoNode(expAreaId);
  return n && n.type === 'exp_area' ? n : null;
}

function collectExpAreaIdsUnder(node) {
  if (!node) return [];
  if (node.type === 'exp_area') return [node.id];
  const ids = [];
  if (node.children) {
    node.children.forEach(function(c) {
      ids.push.apply(ids, collectExpAreaIdsUnder(c));
    });
  }
  return ids;
}

function getExpAreaIdsForGeoNode(nodeId) {
  return collectExpAreaIdsUnder(findGeoNode(nodeId));
}

function getGeoNodeBreadcrumb(nodeId) {
  const parts = [];
  function walk(nodes, trail) {
    for (let i = 0; i < nodes.length; i++) {
      const n = nodes[i];
      const next = trail.concat(n);
      if (n.id === nodeId) {
        parts.push.apply(parts, next);
        return true;
      }
      if (n.children && walk(n.children, next)) return true;
    }
    return false;
  }
  walk(GIS_HIERARCHY, []);
  return parts;
}

function getExpAreaBreadcrumb(expAreaId) {
  return getGeoNodeBreadcrumb(expAreaId);
}

function getBaseGisList() {
  return typeof filterGisObjects === 'function'
    ? filterGisObjects()
    : (typeof filterByProject === 'function' ? filterByProject(typeof GIS_OBJECTS !== 'undefined' ? GIS_OBJECTS : []) : []);
}

function getObjectsForExpArea(expAreaId) {
  return getBaseGisList().filter(function(o) { return o.expAreaId === expAreaId; });
}

/** 当前选中行政区划节点范围内的全部图层（不含 checked 过滤） */
function getLayersForGeoNode(nodeId) {
  nodeId = nodeId || (typeof state !== 'undefined' ? state.selectedGeoNodeId : null);
  if (!nodeId) return [];
  const expIds = getExpAreaIdsForGeoNode(nodeId);
  if (!expIds.length) return [];
  return getBaseGisList().filter(function(o) { return expIds.indexOf(o.expAreaId) >= 0; });
}

/** 地图渲染：仅当前选中级别范围内且已勾选的图层 */
function getVisibleMapGisObjects() {
  if (typeof state === 'undefined' || !state.selectedGeoNodeId) return [];
  return getLayersForGeoNode(state.selectedGeoNodeId).filter(function(o) { return o.checked; });
}

function countLayersUnderNode(nodeId) {
  return getLayersForGeoNode(nodeId).length;
}

function getGisObjectById(id) {
  return (typeof GIS_OBJECTS !== 'undefined' ? GIS_OBJECTS : []).find(function(o) { return o.id === id; });
}

function toggleTreeNode(nodeId) {
  ensureGisTreeState();
  state.gisTreeExpanded[nodeId] = !state.gisTreeExpanded[nodeId];
}

function selectGeoNode(nodeId) {
  ensureGisTreeState();
  const node = findGeoNode(nodeId);
  if (!node) return;
  state.selectedGeoNodeId = nodeId;
  if (node.type === 'exp_area') state.selectedExpAreaId = nodeId;
  const layers = getLayersForGeoNode(nodeId);
  if (!layers.find(function(o) { return o.id === state.selectedGisId; })) {
    if (layers.length) {
      state.selectedGisId = layers[0].id;
      state.selectedGis = getBaseGisList().findIndex(function(o) { return o.id === layers[0].id; });
    } else {
      state.selectedGisId = null;
    }
  }
}

function selectExpArea(expAreaId) {
  selectGeoNode(expAreaId);
}

function renderLayerRailItem(o, objs, q) {
  const i = objs.indexOf(o);
  const hit = state.gisQueryHits && state.gisQueryHits.includes(o.id);
  const op = o.opacity != null ? o.opacity : 1;
  const active = state.selectedGisId === o.id;
  return '<div class="layer-rail-item' + (active ? ' active' : '') + (hit ? ' query-hit' : '') + '" data-id="' + o.id + '" data-i="' + i + '">'
    + '<label class="layer-rail-check"><input type="checkbox" ' + (o.checked ? 'checked' : '') + ' data-id="' + o.id + '"></label>'
    + '<span class="layer-rail-swatch" style="background:' + o.color + '"></span>'
    + '<div class="layer-rail-meta">'
    + '<span class="layer-rail-type">' + o.type + '</span>'
    + '<span class="layer-rail-name">' + o.name + '</span>'
    + '</div>'
    + '<input type="range" class="layer-rail-opacity" min="0.1" max="1" step="0.05" value="' + op + '" data-id="' + o.id + '" title="透明度">'
    + '</div>';
}

function groupLayersByCategory(layers) {
  const groups = [];
  const map = {};
  layers.forEach(function(o) {
    const cat = typeof getGisCategoryForObjType === 'function' ? getGisCategoryForObjType(o.objType) : null;
    const key = cat ? cat.id : '_other';
    if (!map[key]) {
      map[key] = { cat: cat, items: [] };
      groups.push(map[key]);
    }
    map[key].items.push(o);
  });
  return groups;
}

function renderGisLayerRail() {
  const body = document.getElementById('gisLayerRailBody');
  const crumbEl = document.getElementById('gisLayerRailCrumb');
  if (!body) return;

  if (typeof canReadSpatial === 'function' && !canReadSpatial()) {
    body.innerHTML = '<p class="empty-tip" style="padding:12px;color:var(--red)">无读取权限</p>';
    if (crumbEl) crumbEl.textContent = '';
    return;
  }

  ensureGisTreeState();
  const node = findGeoNode(state.selectedGeoNodeId);
  const objs = getBaseGisList();
  const q = (state.gisSearch || '').trim().toLowerCase();
  let layers = getLayersForGeoNode(state.selectedGeoNodeId);

  if (q) {
    layers = layers.filter(function(o) {
      return o.name.toLowerCase().includes(q) || o.type.includes(q) || (o.objType || '').includes(q);
    });
  }

  if (crumbEl && node) {
    const tag = EXP_AREA_TYPE_LABEL[node.type] || node.type;
    crumbEl.textContent = tag + ' · ' + node.name + (node.code ? ' · ' + node.code : '');
  } else if (crumbEl) {
    crumbEl.textContent = '—';
  }

  if (!node) {
    body.innerHTML = '<p class="empty-tip" style="padding:12px">← 选择行政区划节点</p>';
    return;
  }

  if (!layers.length) {
    body.innerHTML = '<p class="empty-tip" style="padding:12px">' + (q ? '无匹配图层' : '该级别暂无空间图层') + '</p>';
    return;
  }

  const expIds = getExpAreaIdsForGeoNode(state.selectedGeoNodeId);
  let html = '';
  function renderLayerGroups(list, groupLabel) {
    let out = groupLabel ? '<div class="layer-rail-group">' + groupLabel + '</div>' : '';
    const cats = groupLayersByCategory(list);
    cats.forEach(function(g) {
      if (g.cat) out += '<div class="layer-rail-group layer-rail-cat">' + g.cat.icon + ' ' + g.cat.name + '</div>';
      out += g.items.map(function(o) { return renderLayerRailItem(o, objs, q); }).join('');
    });
    return out;
  }
  if (node.type === 'exp_area' || expIds.length <= 1) {
    html = renderLayerGroups(layers, '');
  } else {
    expIds.forEach(function(eid) {
      const ea = findExpArea(eid);
      const groupLayers = layers.filter(function(o) { return o.expAreaId === eid; });
      if (!groupLayers.length) return;
      html += renderLayerGroups(groupLayers, ea ? ea.name : eid);
    });
  }

  body.innerHTML = html;
  bindLayerRailEvents(body, objs);
}

function bindLayerRailEvents(container, objs) {
  container.querySelectorAll('.layer-rail-item').forEach(function(row) {
    row.addEventListener('click', function(e) {
      if (e.target.type === 'checkbox' || e.target.classList.contains('layer-rail-opacity')) return;
      const id = row.dataset.id;
      state.selectedGisId = id;
      state.gisDrawTarget = 'selected';
      state.selectedGis = parseInt(row.dataset.i, 10);
      const o = getGisObjectById(id);
      if (o && o.expAreaId) selectGeoNode(o.expAreaId);
      renderGisLayerRail();
      renderGisHierarchyTree(false);
      if (typeof renderGisProps === 'function') renderGisProps();
      if (typeof syncGisViewMode === 'function') syncGisViewMode();
    });
  });

  container.querySelectorAll('input[type=checkbox]').forEach(function(cb) {
    cb.addEventListener('change', function(e) {
      e.stopPropagation();
      const o = getGisObjectById(cb.dataset.id);
      if (o) {
        o.checked = cb.checked;
        if (typeof toast === 'function') toast((cb.checked ? '显示' : '隐藏') + '图层：' + o.name);
      }
      if (typeof syncGisViewMode === 'function') syncGisViewMode();
    });
  });

  container.querySelectorAll('.layer-rail-opacity').forEach(function(sl) {
    sl.addEventListener('input', function(e) {
      e.stopPropagation();
      const o = getGisObjectById(sl.dataset.id);
      if (o) {
        o.opacity = parseFloat(sl.value);
        if (typeof syncGisViewMode === 'function') syncGisViewMode();
      }
    });
  });
}

function shouldSkipGeoNode(node, parentNode) {
  if (!node || !parentNode) return false;
  if (node.type === 'city' && parentNode.type === 'province' && node.name === parentNode.name) return true;
  return false;
}

function renderHierarchyNode(node, depth, parentNode) {
  ensureGisTreeState();
  depth = depth || 0;
  if (shouldSkipGeoNode(node, parentNode)) {
    let html = '';
    if (node.children) {
      node.children.forEach(function(child) {
        html += renderHierarchyNode(child, depth, node);
      });
    }
    return html;
  }
  const expanded = state.gisTreeExpanded[node.id] !== false;
  const caret = expanded ? '▾' : '▸';
  const typeLabel = EXP_AREA_TYPE_LABEL[node.type] || node.type;
  const isExp = node.type === 'exp_area';
  const isSelected = state.selectedGeoNodeId === node.id;
  const layerCount = countLayersUnderNode(node.id);
  let html = '';

  if (isExp) {
    html += '<div class="tree-node tree-exp-area tree-exp-leaf' + (isSelected ? ' selected-exp' : '') + '" data-exp="' + node.id + '">'
      + '<div class="tree-node-head tree-exp-head" data-geo-select="' + node.id + '" title="' + (node.desc || node.name) + '">'
      + '<span class="tree-type-tag">' + typeLabel + '</span>'
      + '<span class="tree-node-title">' + node.name + '</span>'
      + (node.code ? '<span class="tree-node-code">' + node.code + '</span>' : '')
      + (layerCount ? '<span class="tree-layer-count">' + layerCount + '</span>' : '')
      + '</div></div>';
    return html;
  }

  html += '<div class="tree-node tree-geo' + (isSelected ? ' selected-geo' : '') + '" data-node="' + node.id + '">'
    + '<div class="tree-node-head">'
    + '<span class="tree-caret" data-toggle-only="' + node.id + '" title="' + (expanded ? '收起' : '展开') + '">' + caret + '</span>'
    + '<span class="tree-node-select" data-geo-select="' + node.id + '">'
    + '<span class="tree-type-tag">' + typeLabel + '</span>'
    + '<span class="tree-node-title">' + node.name + '</span>'
    + (layerCount ? '<span class="tree-layer-count">' + layerCount + '</span>' : '')
    + '</span></div>';
  if (expanded && node.children) {
    html += '<div class="tree-children">';
    node.children.forEach(function(child) {
      html += renderHierarchyNode(child, depth + 1, node);
    });
    html += '</div>';
  }
  html += '</div>';
  return html;
}

function renderGisHierarchyTree(refreshRail) {
  if (typeof patchExtendedGisObjects === 'function') patchExtendedGisObjects();
  if (typeof bindGisLeftTabs === 'function') bindGisLeftTabs();
  if (state.gisLeftTab === 'catalog' && typeof renderGisTypeCatalog === 'function') renderGisTypeCatalog();
  if (refreshRail !== false) renderGisLayerRail();
  ensureGisTreeState();
  const el = document.getElementById('gisTree');
  if (!el) return;

  if (typeof canReadSpatial === 'function' && !canReadSpatial()) {
    el.innerHTML = '<p class="empty-tip" style="padding:12px;color:var(--red)">⛔ 当前角色对该项目无空间读取权限 (FR-1.6)</p>';
    renderGisLayerRail();
    return;
  }

  const roots = getHierarchyForProject();
  if (!roots.length) {
    el.innerHTML = '<p class="empty-tip" style="padding:12px">当前项目无行政区划数据</p>';
    return;
  }

  el.innerHTML = roots.map(function(root) {
    return renderHierarchyNode(root, 0, null);
  }).join('');

  updateGisAreaBreadcrumb();

  el.querySelectorAll('[data-toggle-only]').forEach(function(caret) {
    caret.addEventListener('click', function(e) {
      e.stopPropagation();
      toggleTreeNode(caret.dataset.toggleOnly);
      renderGisHierarchyTree(false);
    });
  });

  el.querySelectorAll('[data-geo-select]').forEach(function(head) {
    head.addEventListener('click', function(e) {
      e.stopPropagation();
      selectGeoNode(head.dataset.geoSelect);
      renderGisHierarchyTree();
      if (typeof renderGisProps === 'function') renderGisProps();
      if (typeof syncGisViewMode === 'function') syncGisViewMode();
    });
  });

  if (typeof updateGisAclBadge === 'function') updateGisAclBadge();
  if (typeof bindGisPropTabs === 'function') bindGisPropTabs();
  if (typeof renderGisProps === 'function') renderGisProps();
}

function formatGeoBreadcrumb(crumbs) {
  const names = [];
  crumbs.forEach(function(c) {
    if (names.length && names[names.length - 1] === c.name) return;
    names.push(c.name);
  });
  return names.join(' / ');
}

function updateGisAreaBreadcrumb() {
  const el = document.getElementById('gisAreaBreadcrumb');
  if (!el) return;
  const crumbs = getGeoNodeBreadcrumb(state.selectedGeoNodeId || 'ea-east-a');
  if (!crumbs.length) {
    el.textContent = '';
    return;
  }
  el.textContent = formatGeoBreadcrumb(crumbs);
}

function applyGisHierarchyFromBackend(tree) {
  if (!tree || !tree.length) return;
  GIS_HIERARCHY.length = 0;
  tree.forEach(function (n) { GIS_HIERARCHY.push(n); });
  window.GIS_HIERARCHY = GIS_HIERARCHY;
  if (typeof state !== 'undefined' && state.gisTreeExpanded) {
    walkHierarchy(function (node) {
      if (node.type !== 'exp_area') state.gisTreeExpanded[node.id] = true;
    });
  }
}

window.GIS_HIERARCHY = GIS_HIERARCHY;
window.applyGisHierarchyFromBackend = applyGisHierarchyFromBackend;
window.renderGisHierarchyTree = renderGisHierarchyTree;
window.renderGisLayerRail = renderGisLayerRail;
window.getExpAreaBreadcrumb = getExpAreaBreadcrumb;
window.findExpArea = findExpArea;
window.getObjectsForExpArea = getObjectsForExpArea;
window.updateGisAreaBreadcrumb = updateGisAreaBreadcrumb;
window.selectExpArea = selectExpArea;
window.selectGeoNode = selectGeoNode;
window.getVisibleMapGisObjects = getVisibleMapGisObjects;
window.getLayersForGeoNode = getLayersForGeoNode;
window.findGeoNode = findGeoNode;
window.getGeoNodeBreadcrumb = getGeoNodeBreadcrumb;
