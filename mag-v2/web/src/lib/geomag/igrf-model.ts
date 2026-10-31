/**
 * IGRF-14 evaluation: geodetic input → geodetic NED components + derived elements.
 */
import {
  IGRF14_G,
  IGRF14_G_SV,
  IGRF14_H,
  IGRF14_H_SV,
  IGRF14_META
} from './igrf14-coefficients';
import { geocentricToNed, geodeticToGeocentric } from './coordinate-transform';
import { declinationDeg, hypot3, inclinationDeg } from './magnetic-units';
import { synthesizeGeocentricField } from './spherical-harmonics';

export type IgrfInput = {
  /** geodetic latitude, degrees [-90, 90] */
  latDeg: number;
  /** geodetic longitude, degrees [-180, 180] or [0, 360] */
  lonDeg: number;
  /** height above WGS84 ellipsoid, km */
  altKm: number;
  /** decimal year, e.g. 2025.0 or Date */
  date?: Date | number;
};

export type IgrfResult = {
  x: number;
  y: number;
  z: number;
  h: number;
  f: number;
  d: number;
  i: number;
  meta: {
    version: string;
    epochUsed: number;
    modelEpoch: number;
    svEnd: number;
    heightDatum: string;
    earthRadiusKm: number;
    source: string;
    extrapolated: boolean;
  };
};

/** Convert Date or decimal-year number → decimal year (approx, ignores leap seconds). */
export function toDecimalYear(date?: Date | number): number {
  if (typeof date === 'number' && Number.isFinite(date)) return date;
  const d = date instanceof Date ? date : new Date();
  const y = d.getUTCFullYear();
  const start = Date.UTC(y, 0, 1);
  const next = Date.UTC(y + 1, 0, 1);
  return y + (d.getTime() - start) / (next - start);
}

function coeffsAtEpoch(decimalYear: number): { g: number[][]; h: number[][]; extrapolated: boolean } {
  const dt = decimalYear - IGRF14_META.epoch;
  const extrapolated = decimalYear < IGRF14_META.epoch || decimalYear > IGRF14_META.svEnd;
  const maxN = IGRF14_META.maxDegree;
  const g = Array.from({ length: maxN + 1 }, () => Array(maxN + 1).fill(0));
  const h = Array.from({ length: maxN + 1 }, () => Array(maxN + 1).fill(0));
  for (let n = 1; n <= maxN; n++) {
    for (let m = 0; m <= n; m++) {
      g[n][m] = (IGRF14_G[n]?.[m] ?? 0) + dt * (IGRF14_G_SV[n]?.[m] ?? 0);
      h[n][m] = (IGRF14_H[n]?.[m] ?? 0) + dt * (IGRF14_H_SV[n]?.[m] ?? 0);
    }
  }
  return { g, h, extrapolated };
}

/** Compute IGRF-14 field at a geodetic location. */
export function computeIgrf(input: IgrfInput): IgrfResult {
  const latDeg = Math.max(-90, Math.min(90, input.latDeg));
  let lonDeg = input.lonDeg;
  while (lonDeg > 180) lonDeg -= 360;
  while (lonDeg < -180) lonDeg += 360;
  const altKm = input.altKm;
  const decimalYear = toDecimalYear(input.date);

  const { g, h, extrapolated } = coeffsAtEpoch(decimalYear);
  const geo = geodeticToGeocentric(latDeg, lonDeg, altKm);
  const { br, bt, bp } = synthesizeGeocentricField(
    geo.rKm,
    geo.thetaRad,
    geo.lonRad,
    IGRF14_META.earthRadiusKm,
    { g, h, maxDegree: IGRF14_META.maxDegree }
  );
  const { x, y, z } = geocentricToNed(br, bt, bp, geo.psiRad);
  const hh = Math.hypot(x, y);
  const f = hypot3(x, y, z);

  return {
    x,
    y,
    z,
    h: hh,
    f,
    d: declinationDeg(x, y),
    i: inclinationDeg(hh, z),
    meta: {
      version: IGRF14_META.version,
      epochUsed: decimalYear,
      modelEpoch: IGRF14_META.epoch,
      svEnd: IGRF14_META.svEnd,
      heightDatum: IGRF14_META.heightDatum,
      earthRadiusKm: IGRF14_META.earthRadiusKm,
      source: IGRF14_META.source,
      extrapolated
    }
  };
}
