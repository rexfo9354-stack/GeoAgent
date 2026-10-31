/**
 * 无人机碰到电磁敏感区、管控区、管廊、建筑时，生成该区域的矩形面网格。
 * 网格在局部东北天坐标系里，着色和扫描动画由场景着色器完成。
 */

export type ZoneAlertKind = 'em' | 'control' | 'corridor' | 'building';

export type ZoneAlertInput = {
  id?: number | string;
  name?: string;
  objType?: string;
  geometry?: { type?: string; coordinates?: unknown } | null;
  altitudeMin?: number;
  altitudeMax?: number;
  widthM?: number;
};

export type DroneSample = { lon: number; lat: number; alt: number };

export type ZoneAlertMesh = {
  key: string;
  kind: ZoneAlertKind;
  name: string;
  centerLon: number;
  centerLat: number;
  positions: Float64Array;
  normals: Float32Array;
  sts: Float32Array;
  colors: Uint8Array;
  indices: Uint16Array;
};

const KIND_OF: Record<string, ZoneAlertKind> = {
  em_sensitive_zone: 'em',
  restricted_zone: 'control',
  temp_restricted_zone: 'control',
  airway_corridor: 'corridor',
  building: 'building',
  building_cluster: 'building'
};

const RGB: Record<ZoneAlertKind, [number, number, number]> = {
  em: [192, 38, 211],
  control: [248, 81, 73],
  corridor: [63, 185, 80],
  building: [88, 166, 255]
};

const LABEL: Record<ZoneAlertKind, string> = {
  em: '电磁敏感区',
  control: '管控区',
  corridor: '管廊',
  building: '建筑'
};

/** 贴边也算碰到，单位米 */
const EDGE_SLACK_M = 12;
const DEFAULT_CORRIDOR_WIDTH_M = 40;

export function zoneAlertKind(objType?: string): ZoneAlertKind | null {
  if (!objType) return null;
  return KIND_OF[objType] ?? null;
}

export function zoneAlertLabel(kind: ZoneAlertKind): string {
  return LABEL[kind];
}

function metersPerDegree(lat: number): { lon: number; lat: number } {
  const latM = 111320;
  return { lon: latM * Math.cos((lat * Math.PI) / 180), lat: latM };
}

function enu(lon: number, lat: number, originLon: number, originLat: number): [number, number] {
  const m = metersPerDegree(originLat);
  return [(lon - originLon) * m.lon, (lat - originLat) * m.lat];
}

function ringOf(geometry: ZoneAlertInput['geometry']): number[][] | null {
  if (!geometry || geometry.type !== 'Polygon' || !Array.isArray(geometry.coordinates)) return null;
  const ring = geometry.coordinates[0];
  if (!Array.isArray(ring)) return null;
  const pts = (ring as number[][])
    .filter((c) => Array.isArray(c) && c.length >= 2 && Number.isFinite(Number(c[0])) && Number.isFinite(Number(c[1])))
    .map((c) => [Number(c[0]), Number(c[1])]);
  if (pts.length >= 2) {
    const a = pts[0];
    const b = pts[pts.length - 1];
    if (a[0] === b[0] && a[1] === b[1]) pts.pop();
  }
  return pts.length >= 3 ? pts : null;
}

function lineOf(geometry: ZoneAlertInput['geometry']): number[][] | null {
  if (!geometry || geometry.type !== 'LineString' || !Array.isArray(geometry.coordinates)) return null;
  const pts = (geometry.coordinates as number[][])
    .filter((c) => Array.isArray(c) && c.length >= 2 && Number.isFinite(Number(c[0])) && Number.isFinite(Number(c[1])))
    .map((c) => [Number(c[0]), Number(c[1])]);
  return pts.length >= 2 ? pts : null;
}

function pointInRing(lon: number, lat: number, ring: number[][]): boolean {
  let inside = false;
  for (let i = 0, j = ring.length - 1; i < ring.length; j = i++) {
    const xi = ring[i][0];
    const yi = ring[i][1];
    const xj = ring[j][0];
    const yj = ring[j][1];
    const intersect = yi > lat !== yj > lat && lon < ((xj - xi) * (lat - yi)) / (yj - yi + 1e-12) + xi;
    if (intersect) inside = !inside;
  }
  return inside;
}

function distToSeg(px: number, py: number, ax: number, ay: number, bx: number, by: number): number {
  const dx = bx - ax;
  const dy = by - ay;
  const len2 = dx * dx + dy * dy;
  if (len2 < 1e-8) return Math.hypot(px - ax, py - ay);
  let t = ((px - ax) * dx + (py - ay) * dy) / len2;
  t = Math.max(0, Math.min(1, t));
  return Math.hypot(px - (ax + t * dx), py - (ay + t * dy));
}

function verticalSpan(zone: ZoneAlertInput): [number, number] {
  const a = Number(zone.altitudeMin ?? 0);
  const b = Number(zone.altitudeMax ?? 80);
  const low = Number.isFinite(a) ? a : 0;
  const high = Number.isFinite(b) ? b : 80;
  return low <= high ? [low, high] : [high, low];
}

function altHits(alt: number, low: number, high: number): boolean {
  return alt >= low - EDGE_SLACK_M && alt <= high + EDGE_SLACK_M;
}

type Xy = [number, number];

function pushQuad(
  bag: { pos: number[]; nrm: number[]; st: number[]; col: number[]; idx: number[] },
  corners: Array<[number, number, number]>,
  rgb: [number, number, number]
) {
  const base = bag.pos.length / 3;
  const [a, b, c] = corners;
  const ux = b[0] - a[0];
  const uy = b[1] - a[1];
  const uz = b[2] - a[2];
  const vx = c[0] - a[0];
  const vy = c[1] - a[1];
  const vz = c[2] - a[2];
  let nx = uy * vz - uz * vy;
  let ny = uz * vx - ux * vz;
  let nz = ux * vy - uy * vx;
  const len = Math.hypot(nx, ny, nz) || 1;
  nx /= len;
  ny /= len;
  nz /= len;
  const sts: Array<[number, number]> = [
    [0, 0],
    [1, 0],
    [1, 1],
    [0, 1]
  ];
  corners.forEach((p, i) => {
    bag.pos.push(p[0], p[1], p[2]);
    bag.nrm.push(nx, ny, nz);
    bag.st.push(sts[i][0], sts[i][1]);
    bag.col.push(rgb[0], rgb[1], rgb[2], 255);
  });
  bag.idx.push(base, base + 1, base + 2, base, base + 2, base + 3);
}

function pushBox(
  bag: { pos: number[]; nrm: number[]; st: number[]; col: number[]; idx: number[] },
  minE: number,
  maxE: number,
  minN: number,
  maxN: number,
  z0: number,
  z1: number,
  rgb: [number, number, number]
) {
  const p = (e: number, n: number, z: number): [number, number, number] => [e, n, z];
  pushQuad(bag, [p(minE, minN, z1), p(maxE, minN, z1), p(maxE, maxN, z1), p(minE, maxN, z1)], rgb);
  pushQuad(bag, [p(minE, minN, z0), p(minE, maxN, z0), p(maxE, maxN, z0), p(maxE, minN, z0)], rgb);
  pushQuad(bag, [p(minE, minN, z0), p(maxE, minN, z0), p(maxE, minN, z1), p(minE, minN, z1)], rgb);
  pushQuad(bag, [p(maxE, maxN, z0), p(minE, maxN, z0), p(minE, maxN, z1), p(maxE, maxN, z1)], rgb);
  pushQuad(bag, [p(maxE, minN, z0), p(maxE, maxN, z0), p(maxE, maxN, z1), p(maxE, minN, z1)], rgb);
  pushQuad(bag, [p(minE, maxN, z0), p(minE, minN, z0), p(minE, minN, z1), p(minE, maxN, z1)], rgb);
}

function pushSegmentBox(
  bag: { pos: number[]; nrm: number[]; st: number[]; col: number[]; idx: number[] },
  a: Xy,
  b: Xy,
  half: number,
  z0: number,
  z1: number,
  rgb: [number, number, number]
) {
  const dx = b[0] - a[0];
  const dy = b[1] - a[1];
  const len = Math.hypot(dx, dy);
  if (len < 0.5) return;
  const px = (-dy / len) * half;
  const py = (dx / len) * half;
  const c = (x: number, y: number, z: number): [number, number, number] => [x, y, z];
  const a0 = c(a[0] + px, a[1] + py, z0);
  const a1 = c(a[0] - px, a[1] - py, z0);
  const b0 = c(b[0] + px, b[1] + py, z0);
  const b1 = c(b[0] - px, b[1] - py, z0);
  const a0t = c(a[0] + px, a[1] + py, z1);
  const a1t = c(a[0] - px, a[1] - py, z1);
  const b0t = c(b[0] + px, b[1] + py, z1);
  const b1t = c(b[0] - px, b[1] - py, z1);
  pushQuad(bag, [a0t, b0t, b1t, a1t], rgb);
  pushQuad(bag, [a0, a1, b1, b0], rgb);
  pushQuad(bag, [a0, b0, b0t, a0t], rgb);
  pushQuad(bag, [b1, a1, a1t, b1t], rgb);
  pushQuad(bag, [b0, b1, b1t, b0t], rgb);
  pushQuad(bag, [a1, a0, a0t, a1t], rgb);
}

function toMesh(
  zone: ZoneAlertInput,
  kind: ZoneAlertKind,
  centerLon: number,
  centerLat: number,
  bag: { pos: number[]; nrm: number[]; st: number[]; col: number[]; idx: number[] }
): ZoneAlertMesh | null {
  if (bag.idx.length < 6) return null;
  const z0 = verticalSpan(zone)[0];
  const z1 = verticalSpan(zone)[1];
  return {
    key: `${zone.id ?? zone.name ?? kind}|${kind}|${centerLon.toFixed(5)}|${centerLat.toFixed(5)}|${z0}|${z1}|${bag.idx.length}`,
    kind,
    name: String(zone.name || LABEL[kind]),
    centerLon,
    centerLat,
    positions: Float64Array.from(bag.pos),
    normals: Float32Array.from(bag.nrm),
    sts: Float32Array.from(bag.st),
    colors: Uint8Array.from(bag.col),
    indices: Uint16Array.from(bag.idx)
  };
}

function polygonMesh(zone: ZoneAlertInput, kind: ZoneAlertKind, ring: number[][]): ZoneAlertMesh | null {
  let lon = 0;
  let lat = 0;
  for (const p of ring) {
    lon += p[0];
    lat += p[1];
  }
  lon /= ring.length;
  lat /= ring.length;
  const xy = ring.map((p) => enu(p[0], p[1], lon, lat));
  let minE = Infinity;
  let maxE = -Infinity;
  let minN = Infinity;
  let maxN = -Infinity;
  for (const [e, n] of xy) {
    minE = Math.min(minE, e);
    maxE = Math.max(maxE, e);
    minN = Math.min(minN, n);
    maxN = Math.max(maxN, n);
  }
  if (!(maxE > minE && maxN > minN)) return null;
  const [z0, z1] = verticalSpan(zone);
  const bag = { pos: [] as number[], nrm: [] as number[], st: [] as number[], col: [] as number[], idx: [] as number[] };
  pushBox(bag, minE, maxE, minN, maxN, z0, Math.max(z1, z0 + 4), RGB[kind]);
  return toMesh(zone, kind, lon, lat, bag);
}

function corridorMesh(zone: ZoneAlertInput, line: number[][]): ZoneAlertMesh | null {
  let lon = 0;
  let lat = 0;
  for (const p of line) {
    lon += p[0];
    lat += p[1];
  }
  lon /= line.length;
  lat /= line.length;
  const width = Number(zone.widthM);
  const half = (Number.isFinite(width) && width > 0 ? width : DEFAULT_CORRIDOR_WIDTH_M) / 2;
  const [z0, z1] = verticalSpan(zone);
  const bag = { pos: [] as number[], nrm: [] as number[], st: [] as number[], col: [] as number[], idx: [] as number[] };
  const xy = line.map((p) => enu(p[0], p[1], lon, lat));
  for (let i = 0; i < xy.length - 1; i++) {
    pushSegmentBox(bag, xy[i], xy[i + 1], half, z0, Math.max(z1, z0 + 4), RGB.corridor);
  }
  return toMesh(zone, 'corridor', lon, lat, bag);
}

function polygonTouches(drone: DroneSample, ring: number[][]): boolean {
  if (pointInRing(drone.lon, drone.lat, ring)) return true;
  const xy = ring.map((p) => enu(p[0], p[1], drone.lon, drone.lat));
  const origin: Xy = [0, 0];
  for (let i = 0; i < xy.length; i++) {
    const a = xy[i];
    const b = xy[(i + 1) % xy.length];
    if (distToSeg(origin[0], origin[1], a[0], a[1], b[0], b[1]) <= EDGE_SLACK_M) return true;
  }
  return false;
}

function corridorTouches(drone: DroneSample, line: number[][], widthM: number): boolean {
  const half = widthM / 2 + EDGE_SLACK_M;
  const xy = line.map((p) => enu(p[0], p[1], drone.lon, drone.lat));
  for (let i = 0; i < xy.length - 1; i++) {
    if (distToSeg(0, 0, xy[i][0], xy[i][1], xy[i + 1][0], xy[i + 1][1]) <= half) return true;
  }
  return false;
}

/** 返回当前飞机碰到的区域。没碰到时为空。 */
export function zoneAlertsAt(drone: DroneSample, zones: ZoneAlertInput[]): ZoneAlertMesh[] {
  if (!Number.isFinite(drone.lon) || !Number.isFinite(drone.lat) || !Number.isFinite(drone.alt)) return [];
  const hits: ZoneAlertMesh[] = [];
  for (const zone of zones) {
    const kind = zoneAlertKind(zone.objType);
    if (!kind) continue;
    const [low, high] = verticalSpan(zone);
    if (!altHits(drone.alt, low, high)) continue;
    if (kind === 'corridor') {
      const line = lineOf(zone.geometry);
      if (!line) continue;
      const width = Number(zone.widthM);
      const useWidth = Number.isFinite(width) && width > 0 ? width : DEFAULT_CORRIDOR_WIDTH_M;
      if (!corridorTouches(drone, line, useWidth)) continue;
      const mesh = corridorMesh(zone, line);
      if (mesh) hits.push(mesh);
      continue;
    }
    const ring = ringOf(zone.geometry);
    if (!ring || !polygonTouches(drone, ring)) continue;
    const mesh = polygonMesh(zone, kind, ring);
    if (mesh) hits.push(mesh);
  }
  hits.sort((a, b) => (a.key < b.key ? -1 : a.key > b.key ? 1 : 0));
  return hits;
}
