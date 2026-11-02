/**
 * 三维回放与磁网格的纯计算：色标、航点、Home、ΔF 对齐、起伏面网格。
 * Cesium 只消费这里的结果，不在这里创建 Primitive。
 */
import { correctMainField } from '@/lib/geomag/anomaly';
import { hypot3 } from '@/lib/geomag/magnetic-units';

export type Rgb = [number, number, number];

/** 停靠点：t∈[0,1]，后三项为 RGB */
export type RampStop = [number, number, number, number];

/** 低青 → 绿 → 黄 → 高红，对应航迹高度图例 */
export const ALTITUDE_STOPS: RampStop[] = [
  [0, 0, 212, 255],
  [0.35, 63, 185, 80],
  [0.65, 210, 180, 40],
  [1, 248, 81, 73]
];

/** ΔF：负蓝、零绿、正红 */
export const DELTAF_STOPS: RampStop[] = [
  [0, 47, 110, 210],
  [0.5, 63, 185, 80],
  [1, 210, 48, 42]
];

/** 起伏面：低黄 → 绿 → 青 → 高蓝 */
export const SURFACE_STOPS: RampStop[] = [
  [0, 240, 220, 40],
  [0.35, 120, 220, 40],
  [0.65, 40, 210, 190],
  [1, 30, 90, 220]
];

export const SPIKE_RGB: Rgb = [140, 42, 32];
export const WALL_RGB: Rgb = [28, 32, 38];
export const MISSING_RGB: Rgb = [140, 148, 158];

const MAX_GRID_VALUES = 250_000;

export function colorAt(stops: RampStop[], t: number): Rgb {
  const u = Number.isFinite(t) ? Math.max(0, Math.min(1, t)) : 0;
  let i = 1;
  while (i < stops.length - 1 && stops[i][0] < u) i += 1;
  const a = stops[i - 1];
  const b = stops[i];
  const span = b[0] - a[0] || 1;
  const f = (u - a[0]) / span;
  return [
    Math.round(a[1] + (b[1] - a[1]) * f),
    Math.round(a[2] + (b[2] - a[2]) * f),
    Math.round(a[3] + (b[3] - a[3]) * f)
  ];
}

export function rampCss(stops: RampStop[]): string {
  const parts = stops.map((s) => `rgb(${s[1]},${s[2]},${s[3]}) ${(s[0] * 100).toFixed(0)}%`);
  return `linear-gradient(to top, ${parts.join(', ')})`;
}

export function finiteRange(values: Array<number | null | undefined>): { min: number; max: number } | null {
  let min = Infinity;
  let max = -Infinity;
  for (const v of values) {
    const n = Number(v);
    if (!Number.isFinite(n)) continue;
    if (n < min) min = n;
    if (n > max) max = n;
  }
  if (!Number.isFinite(min) || !Number.isFinite(max)) return null;
  return { min, max };
}

export function sampleColor(value: number | null | undefined, min: number, max: number, stops: RampStop[]): Rgb {
  if (value == null || !Number.isFinite(value) || !Number.isFinite(min) || !Number.isFinite(max)) return MISSING_RGB;
  if (max === min) return colorAt(stops, 0.5);
  return colorAt(stops, (value - min) / (max - min));
}

export function decimateIndexed(length: number, max: number): number[] {
  if (length <= 0) return [];
  if (length <= max) return Array.from({ length }, (_, i) => i);
  const last = length - 1;
  const out: number[] = [];
  const used = new Set<number>();
  for (let i = 0; i < max; i++) {
    const idx = Math.round((i * last) / (max - 1));
    if (used.has(idx)) continue;
    used.add(idx);
    out.push(idx);
  }
  if (out[out.length - 1] !== last) out.push(last);
  return out;
}

export type HomeRing = { lon: number; lat: number; radiusM: number };

function asRecord(v: unknown): Record<string, unknown> | null {
  return v != null && typeof v === 'object' ? (v as Record<string, unknown>) : null;
}

function num(v: unknown): number | null {
  const n = Number(v);
  return Number.isFinite(n) ? n : null;
}

function parseJson(text: string | null | undefined): unknown {
  if (!text || !text.trim()) return null;
  try {
    return JSON.parse(text);
  } catch {
    return null;
  }
}

function homeFromPoint(lon: number | null, lat: number | null, radius: number | null): HomeRing | null {
  if (lon == null || lat == null || radius == null || radius <= 0) return null;
  if (Math.abs(lon) > 180 || Math.abs(lat) > 90) return null;
  return { lon, lat, radiusM: radius };
}

/** 只在 regionsJson 明确给出 Home 点与半径时返回。没有半径就不画椭圆。 */
export function parseHomeRing(regionsJson: string | null | undefined): HomeRing | null {
  const root = parseJson(regionsJson);
  const rec = asRecord(root);
  if (!rec) return null;
  const direct = asRecord(rec.home);
  if (direct) {
    const hit = homeFromPoint(num(direct.lon ?? direct.longitude), num(direct.lat ?? direct.latitude), num(direct.radiusM ?? direct.radius));
    if (hit) return hit;
  }
  const features = Array.isArray(rec.features) ? rec.features : rec.type === 'Feature' ? [rec] : [];
  for (const raw of features) {
    const feature = asRecord(raw);
    if (!feature) continue;
    const props = asRecord(feature.properties) ?? {};
    const role = String(props.role ?? props.kind ?? props.name ?? '').toLowerCase();
    if (role !== 'home') continue;
    const geom = asRecord(feature.geometry);
    const coords = geom?.type === 'Point' && Array.isArray(geom.coordinates) ? geom.coordinates : null;
    const hit = homeFromPoint(
      coords ? num(coords[0]) : num(props.lon),
      coords ? num(coords[1]) : num(props.lat),
      num(props.radiusM ?? props.radius)
    );
    if (hit) return hit;
  }
  return null;
}

export type RouteVertex = { lon: number; lat: number; alt?: number };

export function parseRouteVertices(route: string | null | undefined): RouteVertex[] {
  const root = asRecord(parseJson(route));
  if (!root) return [];
  const geom = root.type === 'Feature' ? asRecord(root.geometry) : root;
  const coords =
    geom?.type === 'LineString' && Array.isArray(geom.coordinates)
      ? geom.coordinates
      : Array.isArray(root.coordinates)
        ? root.coordinates
        : null;
  if (!coords) return [];
  const out: RouteVertex[] = [];
  for (const c of coords) {
    if (!Array.isArray(c) || c.length < 2) continue;
    const lon = num(c[0]);
    const lat = num(c[1]);
    if (lon == null || lat == null) continue;
    const alt = c.length >= 3 ? num(c[2]) : null;
    out.push(alt == null ? { lon, lat } : { lon, lat, alt });
  }
  return out;
}

export type TrackMarker = {
  key: string;
  lon: number;
  lat: number;
  alt: number;
  label: string;
  waypointIndex?: number;
};

export type PhotoMarkerInput = {
  id: number;
  waypointIndex?: number | null;
  lon?: number | null;
  lat?: number | null;
  altitude?: number | null;
};

export function buildTrackMarkers(
  vertices: RouteVertex[],
  photos: PhotoMarkerInput[],
  fallbackAlt: number
): TrackMarker[] {
  const alt0 = Number.isFinite(fallbackAlt) ? fallbackAlt : 80;
  const markers: TrackMarker[] = [];
  vertices.forEach((v, i) => {
    const photo = photos.find((p) => p.waypointIndex === i && p.lon != null && p.lat != null);
    markers.push({
      key: `wp-${i}`,
      lon: photo?.lon != null ? Number(photo.lon) : v.lon,
      lat: photo?.lat != null ? Number(photo.lat) : v.lat,
      alt: Number(photo?.altitude ?? v.alt ?? alt0),
      label: String(i + 1),
      waypointIndex: i
    });
  });
  for (const photo of photos) {
    const idx = photo.waypointIndex;
    if (idx != null && idx >= 0 && idx < vertices.length) continue;
    if (photo.lon == null || photo.lat == null) continue;
    markers.push({
      key: `ph-${photo.id}`,
      lon: Number(photo.lon),
      lat: Number(photo.lat),
      alt: Number(photo.altitude ?? alt0),
      label: String((idx ?? markers.length) + 1),
      waypointIndex: idx ?? undefined
    });
  }
  return markers.filter((m) => Number.isFinite(m.lon) && Number.isFinite(m.lat));
}

export type MagFrameSample = {
  ts?: string | null;
  lat?: number | null;
  lon?: number | null;
  alt?: number | null;
  magX?: number | null;
  magY?: number | null;
  magZ?: number | null;
};

export type NavSample = {
  ts?: string | null;
  lon?: number | null;
  lat?: number | null;
  altitude?: number | null;
};

type CorrectFn = (sample: {
  latDeg: number;
  lonDeg: number;
  altKm: number;
  fMeas: number;
  timestamp?: string;
}) => number | null;

function defaultCorrect(sample: {
  latDeg: number;
  lonDeg: number;
  altKm: number;
  fMeas: number;
  timestamp?: string;
}): number | null {
  const [out] = correctMainField(
    [
      {
        latDeg: sample.latDeg,
        lonDeg: sample.lonDeg,
        altKm: sample.altKm,
        fMeas: sample.fMeas,
        timestamp: sample.timestamp
      }
    ],
    { frame: 'total' }
  );
  return out && Number.isFinite(out.deltaT) ? out.deltaT : null;
}

function stampMs(ts: string | null | undefined): number | null {
  if (!ts) return null;
  const ms = Date.parse(String(ts));
  return Number.isFinite(ms) ? ms : null;
}

/**
 * 每个导航点取容差内最近的磁测帧，ΔF = |B| − F_IGRF。
 * |B| 由 bx/by/bz 合成。传感器帧未旋到 NED，只用总场，不做分量残差。
 * 对不上的点保持 null，调用方不要涂成 0 nT。
 */
export function alignDeltaT(
  nav: NavSample[],
  frames: MagFrameSample[],
  opts?: { toleranceMs?: number; correct?: CorrectFn }
): Array<number | null> {
  const tolerance = opts?.toleranceMs ?? 500;
  const correct = opts?.correct ?? defaultCorrect;
  const rows = frames
    .map((f) => ({ f, ms: stampMs(f.ts) }))
    .filter((row) => row.ms != null) as Array<{ f: MagFrameSample; ms: number }>;
  rows.sort((a, b) => a.ms - b.ms);
  return nav.map((p) => {
    const ms = stampMs(p.ts);
    if (ms == null || !rows.length) return null;
    let lo = 0;
    let hi = rows.length - 1;
    while (lo < hi) {
      const mid = (lo + hi) >> 1;
      if (rows[mid].ms < ms) lo = mid + 1;
      else hi = mid;
    }
    let best = rows[lo];
    if (lo > 0 && Math.abs(rows[lo - 1].ms - ms) < Math.abs(best.ms - ms)) best = rows[lo - 1];
    if (Math.abs(best.ms - ms) > tolerance) return null;
    const x = num(best.f.magX);
    const y = num(best.f.magY);
    const z = num(best.f.magZ);
    const lat = num(best.f.lat ?? p.lat);
    const lon = num(best.f.lon ?? p.lon);
    const alt = num(best.f.alt ?? p.altitude) ?? 0;
    if (x == null || y == null || z == null || lat == null || lon == null) return null;
    return correct({
      latDeg: lat,
      lonDeg: lon,
      altKm: alt / 1000,
      fMeas: hypot3(x, y, z),
      timestamp: best.f.ts ?? undefined
    });
  });
}

export type MagSurfaceGrid = {
  /** 东北天原点。origin 省略或 center 时为网格中心；sw 时为顶点 (0,0) 的西南角 */
  originLon: number;
  originLat: number;
  origin?: 'center' | 'sw';
  cols: number;
  rows: number;
  cellM: number;
  values: number[];
  field: 'F' | 'deltaF';
  unit: 'nT' | 'm';
  /** 图例标题。产品网格可省略，由 field 决定 */
  legendTitle?: string;
  crs: 'EPSG:4326';
  rampId: string;
  vMin?: number;
  vMax?: number;
  /** 高于色标上限才拉尖峰，单位 nT。省略时用色标上限 */
  spikeAbsNt?: number;
  /** 稳健色标范围对应的垂直高度（米）。省略时 36 */
  zScale?: number;
  heightDatum?: string;
  magFrame?: string;
};

function quantile(sorted: number[], q: number): number {
  if (!sorted.length) return NaN;
  const pos = (sorted.length - 1) * q;
  const lo = Math.floor(pos);
  const hi = Math.ceil(pos);
  if (lo === hi) return sorted[lo];
  const f = pos - lo;
  return sorted[lo] * (1 - f) + sorted[hi] * f;
}

/** 从磁图产品 metaJson.surfaceGrid 解析。缺字段、长度不符或超过 25 万格时返回 null。 */
export function parseSurfaceGrid(meta: unknown): MagSurfaceGrid | null {
  const root = typeof meta === 'string' ? asRecord(parseJson(meta)) : asRecord(meta);
  const g = asRecord(root?.surfaceGrid);
  if (!g) return null;
  const cols = Math.floor(Number(g.cols));
  const rows = Math.floor(Number(g.rows));
  const cellM = Number(g.cellM);
  const originLon = Number(g.originLon);
  const originLat = Number(g.originLat);
  const values = Array.isArray(g.values) ? g.values.map((v) => Number(v)) : null;
  const field = g.field === 'F' || g.field === 'deltaF' ? g.field : null;
  const unit = g.unit === 'nT' ? 'nT' : null;
  const crs = g.crs === 'EPSG:4326' ? 'EPSG:4326' : null;
  const rampId = typeof g.rampId === 'string' && g.rampId.trim() ? g.rampId.trim() : null;
  const origin = g.origin === 'sw' ? 'sw' : g.origin === 'center' || g.origin == null ? 'center' : null;
  if (
    !Number.isInteger(cols) ||
    !Number.isInteger(rows) ||
    cols < 2 ||
    rows < 2 ||
    !(cellM > 0) ||
    !Number.isFinite(originLon) ||
    !Number.isFinite(originLat) ||
    Math.abs(originLon) > 180 ||
    Math.abs(originLat) > 90 ||
    !values ||
    values.length !== cols * rows ||
    values.length > MAX_GRID_VALUES ||
    !field ||
    !unit ||
    !crs ||
    !rampId ||
    !origin
  ) {
    return null;
  }
  const grid: MagSurfaceGrid = {
    originLon,
    originLat,
    origin,
    cols,
    rows,
    cellM,
    values,
    field,
    unit,
    crs,
    rampId
  };
  const vMin = num(g.vMin);
  const vMax = num(g.vMax);
  if (vMin != null && vMax != null && vMax > vMin) {
    grid.vMin = vMin;
    grid.vMax = vMax;
  }
  const spike = num(g.spikeAbsNt);
  if (spike != null && spike > 0) grid.spikeAbsNt = spike;
  const zScale = num(g.zScale);
  if (zScale != null && zScale > 0) grid.zScale = zScale;
  if (typeof g.heightDatum === 'string') grid.heightDatum = g.heightDatum;
  if (typeof g.magFrame === 'string') grid.magFrame = g.magFrame;
  return grid;
}

export type SurfaceMesh = {
  centerLon: number;
  centerLat: number;
  cols: number;
  rows: number;
  cellM: number;
  /** 色标范围，尖峰判定用 hi */
  lo: number;
  hi: number;
  positions: Float64Array;
  normals: Float32Array;
  colors: Uint8Array;
  indices: Uint32Array;
};

/** 与 buildSurfaceMesh 相同的色标范围，供图例使用。 */
export function surfaceColorRange(grid: MagSurfaceGrid): { min: number; max: number } | null {
  if (grid.vMin != null && grid.vMax != null && grid.vMax > grid.vMin) {
    return { min: grid.vMin, max: grid.vMax };
  }
  const finite = grid.values.filter((v) => Number.isFinite(v)).sort((a, b) => a - b);
  if (!finite.length) return null;
  return { min: quantile(finite, 0.05), max: quantile(finite, 0.95) };
}

function gridCenter(grid: MagSurfaceGrid): { lon: number; lat: number } {
  if (grid.origin !== 'sw') return { lon: grid.originLon, lat: grid.originLat };
  const lat = grid.originLat + ((grid.rows - 1) * grid.cellM) / 2 / 111320;
  const lon =
    grid.originLon + ((grid.cols - 1) * grid.cellM) / 2 / (111320 * Math.cos((lat * Math.PI) / 180));
  return { lon, lat };
}

function pushVertex(
  positions: number[],
  normals: number[],
  colors: number[],
  x: number,
  y: number,
  z: number,
  nx: number,
  ny: number,
  nz: number,
  rgb: Rgb
) {
  positions.push(x, y, z);
  const len = Math.hypot(nx, ny, nz) || 1;
  normals.push(nx / len, ny / len, nz / len);
  colors.push(rgb[0], rgb[1], rgb[2], 255);
}

/**
 * 顶面 + 落到 z=0 的侧壁 + 超出色标上限的尖峰。
 * 坐标是相对网格中心的东北天米，z 只由场值的 zScale 决定。
 */
export function buildSurfaceMesh(grid: MagSurfaceGrid): SurfaceMesh {
  const finite = grid.values.filter((v) => Number.isFinite(v)).sort((a, b) => a - b);
  const lo = grid.vMin ?? quantile(finite, 0.05);
  const hi = grid.vMax ?? quantile(finite, 0.95);
  const span = Math.max(hi - lo, 1e-6);
  const height = grid.zScale ?? 36;
  const spikeCut = grid.spikeAbsNt ?? hi;
  const { cols, rows, cellM } = grid;
  const positions: number[] = [];
  const normals: number[] = [];
  const colors: number[] = [];
  const indices: number[] = [];

  const zAt = (v: number) => {
    if (!Number.isFinite(v)) return 4;
    const t = Math.max(0, Math.min(1, (v - lo) / span));
    return 4 + t * height;
  };
  const eastOf = (c: number) => (c - (cols - 1) / 2) * cellM;
  const northOf = (r: number) => (r - (rows - 1) / 2) * cellM;
  const vid = (r: number, c: number) => r * cols + c;

  for (let r = 0; r < rows; r++) {
    for (let c = 0; c < cols; c++) {
      const v = grid.values[vid(r, c)];
      const z = zAt(v);
      const zl = zAt(grid.values[vid(r, Math.max(0, c - 1))]);
      const zr = zAt(grid.values[vid(r, Math.min(cols - 1, c + 1))]);
      const zd = zAt(grid.values[vid(Math.max(0, r - 1), c)]);
      const zu = zAt(grid.values[vid(Math.min(rows - 1, r + 1), c)]);
      const dx = c === 0 || c === cols - 1 ? cellM : cellM * 2;
      const dy = r === 0 || r === rows - 1 ? cellM : cellM * 2;
      pushVertex(positions, normals, colors, eastOf(c), northOf(r), z, -(zr - zl) / dx, -(zu - zd) / dy, 1, sampleColor(v, lo, hi, SURFACE_STOPS));
    }
  }

  const emitTri = (a: number, b: number, c: number) => indices.push(a, b, c);
  for (let r = 0; r < rows - 1; r++) {
    for (let c = 0; c < cols - 1; c++) {
      const i00 = vid(r, c);
      const i10 = i00 + 1;
      const i01 = i00 + cols;
      const i11 = i01 + 1;
      const hole = [i00, i10, i01, i11].some((i) => !Number.isFinite(grid.values[i]));
      if (hole) continue;
      emitTri(i00, i10, i01);
      emitTri(i10, i11, i01);
    }
  }

  const addWall = (r0: number, c0: number, r1: number, c1: number, nx: number, ny: number) => {
    const v0 = grid.values[vid(r0, c0)];
    const v1 = grid.values[vid(r1, c1)];
    if (!Number.isFinite(v0) || !Number.isFinite(v1)) return;
    const base = positions.length / 3;
    const x0 = eastOf(c0);
    const y0 = northOf(r0);
    const x1 = eastOf(c1);
    const y1 = northOf(r1);
    pushVertex(positions, normals, colors, x0, y0, zAt(v0), nx, ny, 0, WALL_RGB);
    pushVertex(positions, normals, colors, x1, y1, zAt(v1), nx, ny, 0, WALL_RGB);
    pushVertex(positions, normals, colors, x0, y0, 0, nx, ny, 0, WALL_RGB);
    pushVertex(positions, normals, colors, x1, y1, 0, nx, ny, 0, WALL_RGB);
    emitTri(base, base + 1, base + 2);
    emitTri(base + 1, base + 3, base + 2);
  };
  for (let c = 0; c < cols - 1; c++) {
    addWall(0, c, 0, c + 1, 0, -1);
    addWall(rows - 1, c, rows - 1, c + 1, 0, 1);
  }
  for (let r = 0; r < rows - 1; r++) {
    addWall(r, 0, r + 1, 0, -1, 0);
    addWall(r, cols - 1, r + 1, cols - 1, 1, 0);
  }

  const half = cellM * 0.12;
  for (let r = 0; r < rows; r++) {
    for (let c = 0; c < cols; c++) {
      const v = grid.values[vid(r, c)];
      if (!Number.isFinite(v) || v <= spikeCut) continue;
      const z = zAt(v);
      const extra = Math.min(80, 16 + ((v - hi) / span) * 20);
      const x = eastOf(c);
      const y = northOf(r);
      const base = positions.length / 3;
      pushVertex(positions, normals, colors, x - half, y - half, z, 0, 0, 1, SPIKE_RGB);
      pushVertex(positions, normals, colors, x + half, y - half, z, 0, 0, 1, SPIKE_RGB);
      pushVertex(positions, normals, colors, x + half, y + half, z, 0, 0, 1, SPIKE_RGB);
      pushVertex(positions, normals, colors, x - half, y + half, z, 0, 0, 1, SPIKE_RGB);
      pushVertex(positions, normals, colors, x, y, z + extra, 0, 0, 1, SPIKE_RGB);
      const apex = base + 4;
      emitTri(base, base + 1, apex);
      emitTri(base + 1, base + 2, apex);
      emitTri(base + 2, base + 3, apex);
      emitTri(base + 3, base, apex);
    }
  }

  const center = gridCenter(grid);
  return {
    centerLon: center.lon,
    centerLat: center.lat,
    cols,
    rows,
    cellM,
    lo,
    hi,
    positions: Float64Array.from(positions),
    normals: Float32Array.from(normals),
    colors: Uint8Array.from(colors),
    indices: Uint32Array.from(indices)
  };
}

/**
 * 用航迹样本铺一块规则网格，让三维场景在没有磁图产品时也能看到起伏面。
 * 空格子用邻近样本补上，避免色面破洞。
 */
export function gridFromSamples(
  samples: Array<{ lon: number; lat: number; value: number | null }>,
  opts?: { field?: 'F' | 'deltaF'; legendTitle?: string; unit?: 'nT' | 'm' }
): MagSurfaceGrid | null {
  const ok = samples.filter(
    (s) => Number.isFinite(s.lon) && Number.isFinite(s.lat) && s.value != null && Number.isFinite(s.value)
  ) as Array<{ lon: number; lat: number; value: number }>;
  if (ok.length < 4) return null;
  let minLon = Infinity;
  let maxLon = -Infinity;
  let minLat = Infinity;
  let maxLat = -Infinity;
  for (const s of ok) {
    minLon = Math.min(minLon, s.lon);
    maxLon = Math.max(maxLon, s.lon);
    minLat = Math.min(minLat, s.lat);
    maxLat = Math.max(maxLat, s.lat);
  }
  const padLon = Math.max((maxLon - minLon) * 0.12, 0.0008);
  const padLat = Math.max((maxLat - minLat) * 0.12, 0.0008);
  minLon -= padLon;
  maxLon += padLon;
  minLat -= padLat;
  maxLat += padLat;
  const originLon = (minLon + maxLon) / 2;
  const originLat = (minLat + maxLat) / 2;
  const cols = 28;
  const rows = 20;
  const widthM = Math.max((maxLon - minLon) * 111320 * Math.cos((originLat * Math.PI) / 180), 20);
  const heightM = Math.max((maxLat - minLat) * 111320, 20);
  const cellM = Math.max(widthM / (cols - 1), heightM / (rows - 1));
  const mPerDegLon = 111320 * Math.cos((originLat * Math.PI) / 180);
  const values: number[] = [];
  let vMin = Infinity;
  let vMax = -Infinity;
  for (let r = 0; r < rows; r++) {
    for (let c = 0; c < cols; c++) {
      const east = (c - (cols - 1) / 2) * cellM;
      const north = (r - (rows - 1) / 2) * cellM;
      const lon = originLon + east / mPerDegLon;
      const lat = originLat + north / 111320;
      let acc = 0;
      let wsum = 0;
      let nearest = ok[0].value;
      let nearestD = Infinity;
      for (const s of ok) {
        const dx = (s.lon - lon) * mPerDegLon;
        const dy = (s.lat - lat) * 111320;
        const d2 = dx * dx + dy * dy;
        if (d2 < nearestD) {
          nearestD = d2;
          nearest = s.value;
        }
        if (d2 <= cellM * cellM * 4) {
          const w = 1 / (d2 + cellM * cellM * 0.05);
          acc += s.value * w;
          wsum += w;
        }
      }
      const value = wsum > 0 ? acc / wsum : nearest;
      values.push(value);
      vMin = Math.min(vMin, value);
      vMax = Math.max(vMax, value);
    }
  }
  if (!(vMax > vMin)) vMax = vMin + 1;
  const field = opts?.field ?? 'F';
  return {
    originLon,
    originLat,
    origin: 'center',
    cols,
    rows,
    cellM,
    values,
    field,
    unit: opts?.unit ?? (field === 'deltaF' ? 'nT' : 'm'),
    crs: 'EPSG:4326',
    rampId: field === 'deltaF' ? 'delta-track' : 'alt-track',
    legendTitle: opts?.legendTitle ?? (field === 'deltaF' ? 'ΔF' : '高度'),
    vMin,
    vMax,
    zScale: 80
  };
}

/**
 * 按**指定格距**把散点重采样成规则网格（产品级色面用）。
 *
 * 与 {@link gridFromSamples} 的区别：格距由调用方给（通常取产品的 resolution_m），
 * 格子数可以到几万，因此用格桶邻域搜索 + 反距离加权（IDW），复杂度近似 O(格子数)。
 * 邻域 3×3 格内无样本时才向外扩环，仍为空则用最近点，保证色面不出洞。
 */
export function gridFromPointsResampled(
  points: Array<{ lon: number; lat: number; value: number | null }>,
  opts: {
    cellM: number;
    maxCells?: number;
    padRatio?: number;
    field?: 'F' | 'deltaF';
    legendTitle?: string;
    unit?: 'nT' | 'm';
    zScale?: number;
  }
): MagSurfaceGrid | null {
  const ok = points.filter(
    (s) => Number.isFinite(s.lon) && Number.isFinite(s.lat) && s.value != null && Number.isFinite(s.value)
  ) as Array<{ lon: number; lat: number; value: number }>;
  if (ok.length < 8) return null;
  let minLon = Infinity;
  let maxLon = -Infinity;
  let minLat = Infinity;
  let maxLat = -Infinity;
  for (const s of ok) {
    minLon = Math.min(minLon, s.lon);
    maxLon = Math.max(maxLon, s.lon);
    minLat = Math.min(minLat, s.lat);
    maxLat = Math.max(maxLat, s.lat);
  }
  const pad = Math.max(0, opts.padRatio ?? 0.05);
  const padLon = Math.max((maxLon - minLon) * pad, 0.0004);
  const padLat = Math.max((maxLat - minLat) * pad, 0.0004);
  minLon -= padLon;
  maxLon += padLon;
  minLat -= padLat;
  maxLat += padLat;
  const originLon = (minLon + maxLon) / 2;
  const originLat = (minLat + maxLat) / 2;
  const mPerDegLon = 111320 * Math.cos((originLat * Math.PI) / 180) || 111320;
  const widthM = Math.max((maxLon - minLon) * mPerDegLon, opts.cellM);
  const heightM = Math.max((maxLat - minLat) * 111320, opts.cellM);
  const maxCells = Math.max(400, opts.maxCells ?? 60_000);
  let cellM = Math.max(opts.cellM, 0.5);
  let cols = Math.max(2, Math.min(1000, Math.ceil(widthM / cellM) + 1));
  let rows = Math.max(2, Math.min(1000, Math.ceil(heightM / cellM) + 1));
  // 超上限时按比例放大格距再算，保证 cols*rows <= maxCells
  while (cols * rows > maxCells && cellM < 100_000) {
    cellM *= Math.sqrt((cols * rows) / maxCells) * 1.02;
    cols = Math.max(2, Math.min(1000, Math.ceil(widthM / cellM) + 1));
    rows = Math.max(2, Math.min(1000, Math.ceil(heightM / cellM) + 1));
  }
  // 格桶：桶边长=格距，邻域 3×3 覆盖
  const bucket = new Map<string, number[]>();
  const bx = (lon: number) => Math.floor((lon - minLon) / (cellM / mPerDegLon));
  const by = (lat: number) => Math.floor((lat - minLat) / (cellM / 111320));
  ok.forEach((s, i) => {
    const k = `${bx(s.lon)}:${by(s.lat)}`;
    const arr = bucket.get(k);
    if (arr) arr.push(i);
    else bucket.set(k, [i]);
  });
  const values: number[] = new Array(cols * rows);
  const w2 = cellM * cellM;
  for (let r = 0; r < rows; r++) {
    const north = (r - (rows - 1) / 2) * cellM;
    const lat = originLat + north / 111320;
    for (let c = 0; c < cols; c++) {
      const east = (c - (cols - 1) / 2) * cellM;
      const lon = originLon + east / mPerDegLon;
      const kx = bx(lon);
      const ky = by(lat);
      let acc = 0;
      let wsum = 0;
      let found = false;
      for (let ring = 0; ring <= 2 && !found; ring++) {
        for (let dy = -ring; dy <= ring; dy++) {
          for (let dx = -ring; dx <= ring; dx++) {
            if (ring > 0 && Math.abs(dx) !== ring && Math.abs(dy) !== ring) continue;
            const idx = bucket.get(`${kx + dx}:${ky + dy}`);
            if (!idx) continue;
            for (const i of idx) {
              const s = ok[i];
              const ddx = (s.lon - lon) * mPerDegLon;
              const ddy = (s.lat - lat) * 111320;
              const d2 = ddx * ddx + ddy * ddy;
              const w = 1 / (d2 + w2 * 0.25);
              acc += s.value * w;
              wsum += w;
              found = true;
            }
          }
        }
      }
      values[r * cols + c] = found ? acc / wsum : Number.NaN;
    }
  }
  // 仍然空着的格子用邻居膨胀补齐（避免色面破洞），最多 8 轮
  const known = values.map((v) => Number.isFinite(v));
  for (let pass = 0; pass < 8; pass++) {
    let changed = 0;
    const snapshot = values.slice();
    for (let r = 0; r < rows; r++) {
      for (let c = 0; c < cols; c++) {
        const i = r * cols + c;
        if (known[i]) continue;
        let acc = 0;
        let n = 0;
        for (let dy = -1; dy <= 1; dy++) {
          for (let dx = -1; dx <= 1; dx++) {
            const rr = r + dy;
            const cc = c + dx;
            if (rr < 0 || cc < 0 || rr >= rows || cc >= cols) continue;
            const j = rr * cols + cc;
            if (known[j]) {
              acc += snapshot[j];
              n++;
            }
          }
        }
        if (n > 0) {
          values[i] = acc / n;
          changed++;
        }
      }
    }
    if (!changed) break;
    for (let i = 0; i < values.length; i++) known[i] = Number.isFinite(values[i]);
  }
  // 极端残留空值按 0 处理（膨胀 8 轮后基本不会有）
  let finiteCount = 0;
  for (let i = 0; i < values.length; i++) {
    if (!Number.isFinite(values[i])) values[i] = 0;
    else finiteCount++;
  }
  if (!finiteCount) return null;
  const sorted = values.slice().sort((a, b) => a - b);
  const field = opts.field ?? 'deltaF';
  return {
    originLon,
    originLat,
    origin: 'center',
    cols,
    rows,
    cellM,
    values,
    field,
    unit: opts.unit ?? (field === 'deltaF' ? 'nT' : 'm'),
    crs: 'EPSG:4326',
    rampId: field === 'deltaF' ? 'delta-surface' : 'alt-surface',
    legendTitle: opts.legendTitle ?? (field === 'deltaF' ? 'ΔF' : '高度'),
    vMin: quantile(sorted, 0.05),
    vMax: quantile(sorted, 0.95),
    zScale: opts.zScale ?? 80
  };
}

/** 用东北天局部坐标反算行列。越界返回 null。 */
export function gridIndexAt(grid: MagSurfaceGrid, east: number, north: number): { row: number; col: number } | null {
  const col = Math.round(east / grid.cellM + (grid.cols - 1) / 2);
  const row = Math.round(north / grid.cellM + (grid.rows - 1) / 2);
  if (col < 0 || row < 0 || col >= grid.cols || row >= grid.rows) return null;
  return { row, col };
}

/** 网格局部东北坐标（米，相对网格中心，与 buildSurfaceMesh 同一套）→ 经纬度。 */
export function localEnToLonLat(
  grid: MagSurfaceGrid,
  east: number,
  north: number
): { lon: number; lat: number } {
  const center = gridCenter(grid);
  const mPerDegLon = 111320 * Math.cos((center.lat * Math.PI) / 180);
  return {
    lon: center.lon + east / mPerDegLon,
    lat: center.lat + north / 111320
  };
}

/** 经纬度 → 该网格的局部东北坐标（米，相对网格中心）。与 localEnToLonLat 互逆。 */
export function lonLatToLocalEn(
  grid: MagSurfaceGrid,
  lon: number,
  lat: number
): { east: number; north: number } {
  const center = gridCenter(grid);
  const mPerDegLon = 111320 * Math.cos((center.lat * Math.PI) / 180);
  return {
    east: (lon - center.lon) * mPerDegLon,
    north: (lat - center.lat) * 111320
  };
}

/** 与 buildSurfaceMesh 相同的场值→高度（米）映射，用于剖面线贴着色面画。 */
export function gridZAt(grid: MagSurfaceGrid, value: number): number {
  if (!Number.isFinite(value)) return 4;
  const range = surfaceColorRange(grid);
  const lo = range?.min ?? 0;
  const hi = range?.max ?? 1;
  const span = Math.max(hi - lo, 1e-6);
  const t = Math.max(0, Math.min(1, (value - lo) / span));
  return 4 + t * (grid.zScale ?? 36);
}

/** 双线性采样网格场值（连续行列，非整格）。网格外或四邻全无效时返回 null。 */
export function sampleGridBilinear(grid: MagSurfaceGrid, east: number, north: number): number | null {
  const cf = east / grid.cellM + (grid.cols - 1) / 2;
  const rf = north / grid.cellM + (grid.rows - 1) / 2;
  if (cf < -0.5 || rf < -0.5 || cf > grid.cols - 0.5 || rf > grid.rows - 0.5) return null;
  const c0 = Math.max(0, Math.min(grid.cols - 1, Math.floor(cf)));
  const r0 = Math.max(0, Math.min(grid.rows - 1, Math.floor(rf)));
  const c1 = Math.min(grid.cols - 1, c0 + 1);
  const r1 = Math.min(grid.rows - 1, r0 + 1);
  const tc = Math.min(1, Math.max(0, cf - c0));
  const tr = Math.min(1, Math.max(0, rf - r0));
  const v = (r: number, c: number) => grid.values[r * grid.cols + c];
  const mix = (a: number, b: number, t: number) => {
    if (Number.isFinite(a) && Number.isFinite(b)) return a * (1 - t) + b * t;
    if (Number.isFinite(a)) return a;
    if (Number.isFinite(b)) return b;
    return NaN;
  };
  const out = mix(mix(v(r0, c0), v(r0, c1), tc), mix(v(r1, c0), v(r1, c1), tc), tr);
  return Number.isFinite(out) ? out : null;
}
