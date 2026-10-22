/* 业务空间数据 · 契合 V2 / GD-V1 正式模型（原型 mock） */
'use strict';

// ========== 基准几何（EPSG:4326）==========
const SPATIAL = {
  REGION_EAST: [[121.43, 31.19], [121.51, 31.19], [121.51, 31.27], [121.43, 31.27], [121.43, 31.19]],
  REGION_NW: [[121.52, 31.18], [121.58, 31.18], [121.58, 31.24], [121.52, 31.24], [121.52, 31.18]],
  NFZ_EAST: [[121.48, 31.24], [121.50, 31.24], [121.50, 31.26], [121.48, 31.26], [121.48, 31.24]],
  NFZ_NW: [[121.54, 31.20], [121.56, 31.20], [121.56, 31.22], [121.54, 31.22], [121.54, 31.20]],
  SAFETY_EAST: [[121.425, 31.185], [121.515, 31.185], [121.515, 31.275], [121.425, 31.275], [121.425, 31.185]],
  AIRWAY: [[121.44, 31.21], [121.46, 31.23], [121.48, 31.25], [121.50, 31.24]],
  ROUTE: [[121.44, 31.22], [121.46, 31.24], [121.48, 31.22], [121.50, 31.25], [121.47, 31.26]],
  REGION_EAST_B: [[121.43, 31.19], [121.47, 31.19], [121.47, 31.23], [121.43, 31.23], [121.43, 31.19]],
  ROUTE_B: [[121.435, 31.20], [121.44, 31.21], [121.445, 31.22], [121.45, 31.215]],
  AIRPORT_B: [121.432, 31.192],
  TRAJ: [[121.44, 31.20], [121.45, 31.21], [121.46, 31.22], [121.47, 31.23], [121.48, 31.24], [121.49, 31.255]],
  AIRPORT: [121.435, 31.195],
  FLIGHT_LEVEL_RING: [[121.44, 31.20], [121.50, 31.20], [121.50, 31.26], [121.44, 31.26], [121.44, 31.20]],
  CONFLICT_INTERSECT: [[121.48, 31.24], [121.50, 31.24], [121.50, 31.26], [121.48, 31.26], [121.48, 31.24]],
};

// ========== SM-3 磁图产品 7 态 ==========
const SM3_STATES = [
  { key: 'PROCESSING', label: '生产中' }, { key: 'QUALITY_CHECK', label: '质检中' },
  { key: 'REJECTED', label: '已否决' }, { key: 'RELEASED', label: '已发布' },
  { key: 'GRAY', label: '灰度中' }, { key: 'CURRENT', label: '当前生效' },
  { key: 'DEPRECATED', label: '已失效' }, { key: 'ARCHIVED', label: '已归档' },
];
const SM3_TAG = {
  PROCESSING: 'tag-running', QUALITY_CHECK: 'tag-pending', REJECTED: 'tag-fail',
  RELEASED: 'tag-done', GRAY: 'tag-pending', CURRENT: 'tag-online',
  DEPRECATED: 'tag-fail', ARCHIVED: 'tag-offline',
};
function sm3Label(k) { return (SM3_STATES.find(s => s.key === k) || {}).label || k; }
function sm3Idx(k) { return SM3_STATES.findIndex(s => s.key === k); }
function usableMagProducts(mags) {
  return (mags || []).filter(m => ['CURRENT', 'GRAY', 'RELEASED'].includes(m.sm3State));
}

// ========== 磁图覆盖栅格（按产品 ID，模拟 PostGIS coverage_geom）==========
function buildMagCoverageCells(seed, ratio) {
  const cells = [];
  for (let i = 0; i < 8; i++) {
    for (let j = 0; j < 6; j++) {
      const lonMin = 121.43 + i * 0.01;
      const lonMax = lonMin + 0.009;
      const latMax = 31.27 - j * 0.013;
      const latMin = latMax - 0.012;
      const covered = ((i * 7 + j * 3 + seed) % 10) / 10 < ratio;
      cells.push({
        i, j, covered,
        sigma: covered ? (1.0 + (i + j) * 0.05).toFixed(1) + ' nT' : '—',
        ring: [[lonMin, latMin], [lonMax, latMin], [lonMax, latMax], [lonMin, latMax], [lonMin, latMin]],
      });
    }
  }
  return cells;
}

const MAG_COVERAGE = {
  'MAG-001': { productId: 'MAG-001', ver: 'v2.3', alt: '100m', res: '5m', ratio: 0.873, cells: buildMagCoverageCells(2, 0.873) },
  'MAG-002': { productId: 'MAG-002', ver: 'v2.3', alt: '50m', res: '5m', ratio: 0.812, cells: buildMagCoverageCells(5, 0.812) },
  'MAG-003': { productId: 'MAG-003', ver: 'v1.8', alt: '100m', res: '10m', ratio: 0.645, cells: buildMagCoverageCells(8, 0.645) },
  'MAG-004': { productId: 'MAG-004', ver: 'v2.1', alt: '100m', res: '5m', ratio: 0.901, cells: buildMagCoverageCells(1, 0.901) },
};

function getCoverageForMag(productId) {
  if (productId && MAG_COVERAGE[productId]) return MAG_COVERAGE[productId];
  const mags = typeof filterByProject === 'function' && typeof MAG_PRODUCTS !== 'undefined'
    ? filterByProject(MAG_PRODUCTS) : (typeof MAG_PRODUCTS !== 'undefined' ? MAG_PRODUCTS : []);
  const idx = typeof state !== 'undefined' ? state.selectedMag : 0;
  const m = mags[idx] || mags[0];
  return m ? MAG_COVERAGE[m.id] : MAG_COVERAGE['MAG-001'];
}

// ========== 禁飞冲突检测（模拟 ST_Intersects）==========
function checkRouteNfzConflict(route, nfz) {
  route = route || SPATIAL.ROUTE;
  nfz = nfz || SPATIAL.NFZ_EAST;
  const inNfz = route.map((c, i) => {
    const [lon, lat] = c;
    const lonIn = lon >= 121.48 && lon <= 121.50;
    const latIn = lat >= 31.24 && lat <= 31.26;
    return lonIn && latIn ? i + 1 : null;
  }).filter(Boolean);
  return {
    hasConflict: inNfz.length > 0,
    waypointIds: inNfz,
    intersection: SPATIAL.CONFLICT_INTERSECT,
    message: inNfz.length
      ? '航线与禁飞区「军事管制区」相交，冲突航点：#' + inNfz.join(', #')
      : '未发现禁飞冲突',
  };
}

window.SPATIAL = SPATIAL;
window.SM3_STATES = SM3_STATES;
window.SM3_TAG = SM3_TAG;
window.sm3Label = sm3Label;
window.sm3Idx = sm3Idx;
window.usableMagProducts = usableMagProducts;
window.MAG_COVERAGE = MAG_COVERAGE;
window.getCoverageForMag = getCoverageForMag;
function isPointInNfz(lon, lat, nfz) {
  nfz = nfz || SPATIAL.NFZ_EAST;
  const lons = nfz.map(c => c[0]);
  const lats = nfz.map(c => c[1]);
  return lon >= Math.min(...lons) && lon <= Math.max(...lons)
    && lat >= Math.min(...lats) && lat <= Math.max(...lats);
}

window.checkRouteNfzConflict = checkRouteNfzConflict;
window.isPointInNfz = isPointInNfz;
