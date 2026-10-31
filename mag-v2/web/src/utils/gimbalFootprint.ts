/** 机载云台视场与地面拍摄范围。二维、三维共用同一组交点。 */

export type LonLat = [number, number];

const A = 6378137;
const F = 1 / 298.257223563;
const B = A * (1 - F);
const E2 = F * (2 - F);
const ASPECT = 4 / 3;

type Vec3 = [number, number, number];

function add(a: Vec3, b: Vec3): Vec3 {
  return [a[0] + b[0], a[1] + b[1], a[2] + b[2]];
}

function scale(a: Vec3, s: number): Vec3 {
  return [a[0] * s, a[1] * s, a[2] * s];
}

function norm(a: Vec3): Vec3 {
  const n = Math.hypot(a[0], a[1], a[2]) || 1;
  return [a[0] / n, a[1] / n, a[2] / n];
}

/** 变焦 1 约 62° 水平视场，变焦越大视场越窄。返回水平、垂直视场角（度）。 */
export function fovFromZoom(zoom: number): { hfov: number; vfov: number } {
  const z = Math.min(8, Math.max(1, zoom));
  const hfov = 62 / z;
  const vfov = (2 * Math.atan(Math.tan((hfov * Math.PI) / 180 / 2) / ASPECT) * 180) / Math.PI;
  return { hfov, vfov };
}

/** 正北为 0，顺时针。 */
export function bearingDeg(lon1: number, lat1: number, lon2: number, lat2: number): number {
  const φ1 = (lat1 * Math.PI) / 180;
  const φ2 = (lat2 * Math.PI) / 180;
  const Δλ = ((lon2 - lon1) * Math.PI) / 180;
  const y = Math.sin(Δλ) * Math.cos(φ2);
  const x = Math.cos(φ1) * Math.sin(φ2) - Math.sin(φ1) * Math.cos(φ2) * Math.cos(Δλ);
  return (Math.atan2(y, x) * 180) / Math.PI;
}

export function normalizeHeading(deg: number): number {
  const h = deg % 360;
  return h < 0 ? h + 360 : h;
}

/** 回放点为空时，把任务航线加密成可播放的轨迹。 */
export function trackFromRoute(
  route: string | null | undefined,
  altitude: number
): Array<{ id: number; lon: number; lat: number; altitude: number; heading: null }> {
  if (!route) return [];
  let parsed: { type?: string; coordinates?: number[][]; geometry?: { type?: string; coordinates?: number[][] } };
  try {
    parsed = JSON.parse(route);
  } catch {
    return [];
  }
  const coords =
    parsed?.type === 'LineString'
      ? parsed.coordinates
      : parsed?.geometry?.type === 'LineString'
        ? parsed.geometry.coordinates
        : undefined;
  if (!Array.isArray(coords) || coords.length < 2) return [];
  const alt = Number.isFinite(altitude) && altitude > 2 ? altitude : 80;
  const steps = 16;
  const out: Array<{ id: number; lon: number; lat: number; altitude: number; heading: null }> = [];
  for (let i = 0; i < coords.length - 1; i++) {
    const a = coords[i];
    const b = coords[i + 1];
    if (!a || !b || a.length < 2 || b.length < 2) continue;
    for (let s = 0; s < steps; s++) {
      const t = s / steps;
      out.push({
        id: out.length + 1,
        lon: a[0] + (b[0] - a[0]) * t,
        lat: a[1] + (b[1] - a[1]) * t,
        altitude: alt,
        heading: null
      });
    }
  }
  const last = coords[coords.length - 1];
  if (last && last.length >= 2) {
    out.push({ id: out.length + 1, lon: last[0], lat: last[1], altitude: alt, heading: null });
  }
  return out;
}

/** 优先用点上的 heading；没有则取相邻点方位角。 */
export function headingFromTrack(
  points: Array<{ lon?: number | null; lat?: number | null; heading?: number | null }>,
  index: number
): number {
  const cur = points[index];
  if (!cur) return 0;
  if (cur.heading != null && Number.isFinite(Number(cur.heading))) return normalizeHeading(Number(cur.heading));
  const next = points[index + 1];
  const prev = points[index - 1];
  const lon = Number(cur.lon);
  const lat = Number(cur.lat);
  if (next && Number.isFinite(Number(next.lon)) && Number.isFinite(Number(next.lat)) && Number.isFinite(lon)) {
    return normalizeHeading(bearingDeg(lon, lat, Number(next.lon), Number(next.lat)));
  }
  if (prev && Number.isFinite(Number(prev.lon)) && Number.isFinite(Number(prev.lat)) && Number.isFinite(lon)) {
    return normalizeHeading(bearingDeg(Number(prev.lon), Number(prev.lat), lon, lat));
  }
  return 0;
}

export type TrackPose = { lon: number; lat: number; alt: number; heading: number };

/**
 * 按浮点游标在相邻航点间线性插值（含航向最短角插值）。
 * 用于飞行预览连续位姿，避免整型 index 跳点造成路径/相机抖动。
 */
export function poseAtTrack(
  points: Array<{
    lon?: number | null;
    lat?: number | null;
    altitude?: number | null;
    heading?: number | null;
  }>,
  cursor: number
): TrackPose | null {
  if (!points.length) return null;
  const max = points.length - 1;
  const c = Math.max(0, Math.min(max, cursor));
  const i0 = Math.floor(c);
  const i1 = Math.min(max, i0 + 1);
  const t = c - i0;
  const a = points[i0];
  const b = points[i1] ?? a;
  const lon0 = Number(a.lon);
  const lat0 = Number(a.lat);
  if (!Number.isFinite(lon0) || !Number.isFinite(lat0)) return null;
  const lon1 = Number(b.lon);
  const lat1 = Number(b.lat);
  const lon = Number.isFinite(lon1) ? lon0 + (lon1 - lon0) * t : lon0;
  const lat = Number.isFinite(lat1) ? lat0 + (lat1 - lat0) * t : lat0;
  const alt0Raw = Number(a.altitude);
  const alt1Raw = Number(b.altitude);
  const alt0 = Number.isFinite(alt0Raw) && alt0Raw > 2 ? alt0Raw : 80;
  const alt1 = Number.isFinite(alt1Raw) && alt1Raw > 2 ? alt1Raw : alt0;
  const alt = alt0 + (alt1 - alt0) * t;
  const h0 = headingFromTrack(points, i0);
  const h1 = headingFromTrack(points, i1);
  let dh = h1 - h0;
  while (dh > 180) dh -= 360;
  while (dh < -180) dh += 360;
  return { lon, lat, alt, heading: normalizeHeading(h0 + dh * t) };
}

function geodeticToEcef(lonDeg: number, latDeg: number, h: number): Vec3 {
  const lon = (lonDeg * Math.PI) / 180;
  const lat = (latDeg * Math.PI) / 180;
  const sinL = Math.sin(lat);
  const cosL = Math.cos(lat);
  const n = A / Math.sqrt(1 - E2 * sinL * sinL);
  return [(n + h) * cosL * Math.cos(lon), (n + h) * cosL * Math.sin(lon), (n * (1 - E2) + h) * sinL];
}

function ecefToLonLat(x: number, y: number, z: number): LonLat {
  const lon = Math.atan2(y, x);
  const p = Math.hypot(x, y);
  let lat = Math.atan2(z, p * (1 - E2));
  for (let i = 0; i < 6; i++) {
    const sinL = Math.sin(lat);
    const n = A / Math.sqrt(1 - E2 * sinL * sinL);
    lat = Math.atan2(z + E2 * n * sinL, p);
  }
  return [(lon * 180) / Math.PI, (lat * 180) / Math.PI];
}

function enuBasis(lonDeg: number, latDeg: number): { east: Vec3; north: Vec3; up: Vec3 } {
  const lon = (lonDeg * Math.PI) / 180;
  const lat = (latDeg * Math.PI) / 180;
  const sl = Math.sin(lon);
  const cl = Math.cos(lon);
  const sp = Math.sin(lat);
  const cp = Math.cos(lat);
  return {
    east: [-sl, cl, 0],
    north: [-sp * cl, -sp * sl, cp],
    up: [cp * cl, cp * sl, sp]
  };
}

function rayEllipsoid(origin: Vec3, dir: Vec3): Vec3 | null {
  const ox = origin[0] / A;
  const oy = origin[1] / A;
  const oz = origin[2] / B;
  const dx = dir[0] / A;
  const dy = dir[1] / A;
  const dz = dir[2] / B;
  const a = dx * dx + dy * dy + dz * dz;
  const b = 2 * (ox * dx + oy * dy + oz * dz);
  const c = ox * ox + oy * oy + oz * oz - 1;
  const disc = b * b - 4 * a * c;
  if (disc < 0 || a === 0) return null;
  const s = Math.sqrt(disc);
  const t1 = (-b - s) / (2 * a);
  const t2 = (-b + s) / (2 * a);
  const t = t1 > 1 ? t1 : t2 > 1 ? t2 : -1;
  if (t < 0) return null;
  return [origin[0] + dir[0] * t, origin[1] + dir[1] * t, origin[2] + dir[2] * t];
}

export type FootprintInput = {
  lon: number;
  lat: number;
  alt: number;
  /** 机头航向，正北 0，顺时针 */
  heading: number;
  /** 相对机头的平移角，度 */
  pan: number;
  /** 俯仰，0 为水平，负值朝下 */
  tilt: number;
  hfov: number;
  vfov: number;
};

/**
 * 云台四条射线与椭球的交点，顺序为左上、右上、右下、左下。
 * 射线不落地时返回空数组。
 */
export function gimbalFootprint(input: FootprintInput): LonLat[] {
  const alt = Number(input.alt);
  if (!Number.isFinite(input.lon) || !Number.isFinite(input.lat) || !Number.isFinite(alt) || alt < 2) return [];
  const hfov = Math.min(120, Math.max(2, input.hfov));
  const vfov = Math.min(100, Math.max(2, input.vfov));
  const heading = ((input.heading + input.pan) * Math.PI) / 180;
  const pitch = (input.tilt * Math.PI) / 180;
  const basis = enuBasis(input.lon, input.lat);
  const toEcef = (e: number, n: number, u: number): Vec3 =>
    add(add(scale(basis.east, e), scale(basis.north, n)), scale(basis.up, u));
  const forward = toEcef(Math.sin(heading) * Math.cos(pitch), Math.cos(heading) * Math.cos(pitch), Math.sin(pitch));
  const right = toEcef(Math.cos(heading), -Math.sin(heading), 0);
  const up = toEcef(-Math.sin(heading) * Math.sin(pitch), -Math.cos(heading) * Math.sin(pitch), Math.cos(pitch));
  const hx = Math.tan((hfov * Math.PI) / 180 / 2);
  const hy = Math.tan((vfov * Math.PI) / 180 / 2);
  const origin = geodeticToEcef(input.lon, input.lat, alt);
  const corners: Array<[number, number]> = [
    [-1, 1],
    [1, 1],
    [1, -1],
    [-1, -1]
  ];
  const ring: LonLat[] = [];
  for (const [sx, sy] of corners) {
    const dir = norm(add(add(forward, scale(right, sx * hx)), scale(up, sy * hy)));
    const hit = rayEllipsoid(origin, dir);
    if (!hit) return [];
    ring.push(ecefToLonLat(hit[0], hit[1], hit[2]));
  }
  // 东向航段的角点是顺时针。Cesium 从上空看会剔除背面，这一段绿色覆盖就不会画出来。
  return ringFacesUp(ring);
}

/** 经纬度平面上的有符号面积。正值为逆时针（从上空看朝上）。 */
function ringArea(ring: LonLat[]): number {
  let area = 0;
  for (let i = 0; i < ring.length; i++) {
    const [x1, y1] = ring[i];
    const [x2, y2] = ring[(i + 1) % ring.length];
    area += x1 * y2 - x2 * y1;
  }
  return area / 2;
}

function ringFacesUp(ring: LonLat[]): LonLat[] {
  if (ring.length < 3 || ringArea(ring) >= 0) return ring;
  return [...ring].reverse();
}
