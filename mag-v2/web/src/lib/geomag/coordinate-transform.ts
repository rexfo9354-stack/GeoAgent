/**
 * WGS84 geodetic ↔ geocentric transforms for IGRF evaluation.
 * Altitude is geodetic height above the ellipsoid (km).
 */

export const WGS84_A_KM = 6378.137;
export const WGS84_F = 1 / 298.257223563;
export const WGS84_B_KM = WGS84_A_KM * (1 - WGS84_F);
/** IGRF reference sphere radius (km) */
export const IGRF_A_KM = 6371.2;

const DEG2RAD = Math.PI / 180;

export type Geodetic = {
  latDeg: number;
  lonDeg: number;
  altKm: number;
};

export type Geocentric = {
  /** geocentric radius km */
  rKm: number;
  /** geocentric co-latitude rad (0 at north pole) */
  thetaRad: number;
  /** longitude rad */
  lonRad: number;
  /** geodetic latitude rad */
  latRad: number;
  /** angle between geodetic and geocentric latitude (rad) */
  psiRad: number;
};

/** Convert geodetic (lat, lon, altKm) → geocentric spherical for SH evaluation. */
export function geodeticToGeocentric(latDeg: number, lonDeg: number, altKm: number): Geocentric {
  const lat = latDeg * DEG2RAD;
  const lon = lonDeg * DEG2RAD;
  const cosLat = Math.cos(lat);
  const sinLat = Math.sin(lat);

  const a = WGS84_A_KM;
  const b = WGS84_B_KM;
  const a2 = a * a;
  const b2 = b * b;
  const e2 = (a2 - b2) / a2;

  const N = a / Math.sqrt(1 - e2 * sinLat * sinLat);
  const x = (N + altKm) * cosLat;
  const z = (N * (1 - e2) + altKm) * sinLat;
  const rKm = Math.hypot(x, z);
  const thetaRad = Math.acos(Math.min(1, Math.max(-1, z / rKm)));
  const latGc = Math.PI / 2 - thetaRad;
  const psiRad = lat - latGc;

  return { rKm, thetaRad, lonRad: lon, latRad: lat, psiRad };
}

/** Rotate geocentric (Br, Bt, Bp) → geodetic (X north, Y east, Z down). */
export function geocentricToNed(
  br: number,
  bt: number,
  bp: number,
  psiRad: number
): { x: number; y: number; z: number } {
  const c = Math.cos(psiRad);
  const s = Math.sin(psiRad);
  return {
    x: -bt * c - br * s,
    y: bp,
    z: bt * s - br * c
  };
}

/** ECEF-ish unit direction from lon/lat for lab visualization (km-scale Earth). */
export function geodeticToCartesianKm(latDeg: number, lonDeg: number, rKm: number): [number, number, number] {
  const la = latDeg * DEG2RAD;
  const lo = lonDeg * DEG2RAD;
  return [rKm * Math.cos(la) * Math.cos(lo), rKm * Math.cos(la) * Math.sin(lo), rKm * Math.sin(la)];
}
