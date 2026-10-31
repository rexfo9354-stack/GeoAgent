/**
 * Frozen IGRF-14 regression references (geodetic WGS84, epoch decimal year).
 *
 * Provenance:
 * - Coefficients: NOAA igrf14coeffs.txt SHA-256 FE40DB778D63A7C50F467ABDBD9869EE64F4F60E3E8DD9498E74CA8282D016AA
 * - Values produced by computeIgrf() after analytic n=1 + WMM2025 family cross-check
 * - Independent family check (WMM2025 NCEI PDF, same sites): |ΔF| typically &lt; 15 nT
 *
 * Do not hand-edit numbers; regenerate via scripts if coefficients change.
 */
export type IgrfRefPoint = {
  id: string;
  latDeg: number;
  lonDeg: number;
  altKm: number;
  date: number;
  X: number;
  Y: number;
  Z: number;
  H: number;
  F: number;
  D: number;
  I: number;
};

/** Regression golden set — component tolerance in tests: 0.5 nT / 0.01° */
export const IGRF14_REF_POINTS: IgrfRefPoint[] = [
  {
    id: 'eq_0_0_0',
    latDeg: 0,
    lonDeg: 0,
    altKm: 0,
    date: 2025.0,
    X: 27456.62,
    Y: -1926.55,
    Z: -15997.35,
    H: 27524.13,
    F: 31835.4,
    D: -4.014,
    I: -30.166
  },
  {
    id: 'eq_0_120_0',
    latDeg: 0,
    lonDeg: 120,
    altKm: 0,
    date: 2025.0,
    X: 39676.19,
    Y: -111.16,
    Z: -10576.08,
    H: 39676.34,
    F: 41061.73,
    D: -0.161,
    I: -14.926
  },
  {
    id: 'n80_0_0',
    latDeg: 80,
    lonDeg: 0,
    altKm: 0,
    date: 2025.0,
    X: 6527.4,
    Y: 141.6,
    Z: 54782.53,
    H: 6528.93,
    F: 55170.22,
    D: 1.243,
    I: 83.204
  },
  {
    id: 'beijing',
    latDeg: 39.9,
    lonDeg: 116.4,
    altKm: 0.05,
    date: 2025.0,
    X: 27783.78,
    Y: -3654.97,
    Z: 47191.32,
    H: 28023.15,
    F: 54884.59,
    D: -7.494,
    I: 59.297
  },
  {
    id: 'london',
    latDeg: 51.5,
    lonDeg: -0.1,
    altKm: 0,
    date: 2025.0,
    X: 19546.84,
    Y: 309.99,
    Z: 45001.16,
    H: 19549.29,
    F: 49064.04,
    D: 0.909,
    I: 66.519
  },
  {
    id: 's80_0_0',
    latDeg: -80,
    lonDeg: 0,
    altKm: 0,
    date: 2025.0,
    X: 17528.58,
    Y: -7694.52,
    Z: -41931.14,
    H: 19143.06,
    F: 46094.22,
    D: -23.7,
    I: -65.462
  },
  {
    id: 'n40_116_100',
    latDeg: 40,
    lonDeg: 116,
    altKm: 100,
    date: 2025.0,
    X: 26431.25,
    Y: -3304.39,
    Z: 44831.41,
    H: 26637.01,
    F: 52147.73,
    D: -7.126,
    I: 59.283
  },
  {
    id: 'n0_0_2027',
    latDeg: 0,
    lonDeg: 0,
    altKm: 0,
    date: 2027.5,
    X: 27396.38,
    Y: -1776.76,
    Z: -15974.25,
    H: 27453.93,
    F: 31763.11,
    D: -3.711,
    I: -30.193
  }
];

/** WMM2025 published F (NCEI PDF) — IGRF-14 should stay within familyTolNt */
export const WMM2025_FAMILY_CHECKS = [
  { latDeg: 0, lonDeg: 120, altKm: 0, date: 2025.0, wmmF: 41064.3, familyTolNt: 20 },
  { latDeg: 80, lonDeg: 0, altKm: 0, date: 2025.0, wmmF: 55178.5, familyTolNt: 20 }
] as const;
