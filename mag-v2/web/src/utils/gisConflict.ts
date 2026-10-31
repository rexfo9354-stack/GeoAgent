/** 航线点 vs 禁飞/围栏面的简易冲突检测（射线法） */

export const RESTRICT_OBJ_TYPES = [
  'restricted_zone',
  'temp_restricted_zone',
  'safety_boundary',
  'em_sensitive_zone',
  'geo_fence'
] as const;

export type ConflictZone = {
  id?: number | string;
  name?: string;
  objType?: string;
  ring: number[][];
};

export type ConflictHit = {
  zone: ConflictZone;
  waypoint: number;
  lon: number;
  lat: number;
};

export type ConflictResult = {
  hasConflict: boolean;
  conflicts: Array<{ zone: ConflictZone; waypoints: number[] }>;
  waypointIds: number[];
  message: string;
};

export function pointInRing(lon: number, lat: number, ring: number[][]): boolean {
  if (!ring?.length || ring.length < 3) return false;
  const lons = ring.map((c) => c[0]);
  const lats = ring.map((c) => c[1]);
  if (lon < Math.min(...lons) || lon > Math.max(...lons)) return false;
  if (lat < Math.min(...lats) || lat > Math.max(...lats)) return false;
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

export function polygonOuterRing(geometry: { type?: string; coordinates?: unknown } | null | undefined): number[][] | null {
  if (!geometry || geometry.type !== 'Polygon' || !Array.isArray(geometry.coordinates)) return null;
  const ring = geometry.coordinates[0];
  if (!Array.isArray(ring) || ring.length < 3) return null;
  return (ring as number[][]).filter((c) => Array.isArray(c) && c.length >= 2).map((c) => [Number(c[0]), Number(c[1])]);
}

export function checkRouteNfzConflict(
  route: Array<[number, number] | { lon: number; lat: number }>,
  zones: ConflictZone[]
): ConflictResult {
  const hits: ConflictHit[] = [];
  route.forEach((pt, idx) => {
    const lon = Array.isArray(pt) ? Number(pt[0]) : Number(pt.lon);
    const lat = Array.isArray(pt) ? Number(pt[1]) : Number(pt.lat);
    if (!Number.isFinite(lon) || !Number.isFinite(lat)) return;
    for (const z of zones) {
      if (pointInRing(lon, lat, z.ring)) {
        hits.push({ zone: z, waypoint: idx + 1, lon, lat });
      }
    }
  });
  const byZone = new Map<string, { zone: ConflictZone; waypoints: number[] }>();
  for (const h of hits) {
    const key = String(h.zone.id ?? h.zone.name ?? '');
    let bag = byZone.get(key);
    if (!bag) {
      bag = { zone: h.zone, waypoints: [] };
      byZone.set(key, bag);
    }
    if (!bag.waypoints.includes(h.waypoint)) bag.waypoints.push(h.waypoint);
  }
  const conflicts = [...byZone.values()];
  const waypointIds = [...new Set(conflicts.flatMap((c) => c.waypoints))].sort((a, b) => a - b);
  const names = conflicts.map((c) => `「${c.zone.name || c.zone.id}」`).join('、');
  return {
    hasConflict: conflicts.length > 0,
    conflicts,
    waypointIds,
    message: conflicts.length
      ? `航线与禁飞/围栏相交：${names} · 冲突航点 #${waypointIds.join(', #')}`
      : '未发现禁飞/临时禁飞/电子围栏冲突'
  };
}
