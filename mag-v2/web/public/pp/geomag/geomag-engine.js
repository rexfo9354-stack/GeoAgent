// src/lib/geomag/igrf14-coefficients.ts
var IGRF14_META = {
  version: "IGRF-14",
  epoch: 2025,
  svEnd: 2030,
  maxDegree: 13,
  earthRadiusKm: 6371.2,
  heightDatum: "WGS84 geodetic altitude",
  source: "https://www.ngdc.noaa.gov/IAGA/vmod/coeffs/igrf14coeffs.txt"
};
var IGRF14_G = [[0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0], [-29350, -1410.3, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0], [-2556.2, 2950.9, 1648.7, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0], [1360.9, -2404.2, 1243.8, 453.4, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0], [894.7, 799.6, 55.8, -281.1, 12, 0, 0, 0, 0, 0, 0, 0, 0, 0], [-232.9, 369, 187.2, -138.7, -141.9, 20.9, 0, 0, 0, 0, 0, 0, 0, 0], [64.3, 63.8, 76.7, -115.7, -40.9, 14.9, -60.8, 0, 0, 0, 0, 0, 0, 0], [79.6, -76.9, -8.8, 59.3, 15.8, 2.5, -11.2, 14.3, 0, 0, 0, 0, 0, 0], [23.1, 10.9, -17.5, 2, -21.8, 16.9, 14.9, -16.8, 1, 0, 0, 0, 0, 0], [4.7, 8, 3, -0.2, -2.5, -13.1, 2.4, 8.6, -8.7, -12.8, 0, 0, 0, 0], [-1.3, -6.4, 0.2, 2, -1, -0.5, -0.9, 1.5, 0.9, -2.6, -3.9, 0, 0, 0], [3, -1.4, -2.5, 2.4, -0.6, 0, -0.6, -0.1, 1.1, -1, -0.1, 2.6, 0, 0], [-2, -0.1, 0.4, 1.2, -1.2, 0.6, 0.5, 0.5, -0.1, -0.5, -0.2, -1.2, -0.7, 0], [0.2, -0.9, 0.6, 0.7, -0.2, 0.5, 0.1, 0.7, 0, 0.3, 0.2, 0.4, -0.5, -0.4]];
var IGRF14_H = [[0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0], [0, 4545.5, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0], [0, -3133.6, -814.2, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0], [0, -56.9, 237.6, -549.6, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0], [0, 278.6, -134, 212, -375.4, 0, 0, 0, 0, 0, 0, 0, 0, 0], [0, 45.3, 220, -122.9, 42.9, 106.2, 0, 0, 0, 0, 0, 0, 0, 0], [0, -18.4, 16.8, 48.9, -59.8, 10.9, 72.8, 0, 0, 0, 0, 0, 0, 0], [0, -48.9, -14.4, -1, 23.5, -7.4, -25.1, -2.2, 0, 0, 0, 0, 0, 0], [0, 7.2, -12.6, 11.5, -9.7, 12.7, 0.7, -5.2, 3.9, 0, 0, 0, 0, 0], [0, -24.8, 12.1, 8.3, -3.4, -5.3, 7.2, -0.6, 0.8, 9.8, 0, 0, 0, 0], [0, 3.3, 0.1, 2.5, 5.4, -9, 0.4, -4.2, -3.8, 0.9, -9, 0, 0, 0], [0, 0, 2.8, -0.6, 0.1, 0.5, -0.3, -1.2, -1.7, -2.9, -1.8, -2.3, 0, 0], [0, -1.2, 0.6, 1, -1.5, 0, 0.6, -0.2, 0.8, 0.1, -0.9, 0.1, 0.2, 0], [0, -0.9, 0.7, 1.2, -0.3, -1.3, -0.1, 0.2, -0.2, 0.5, 0.6, -0.6, -0.3, -0.5]];
var IGRF14_G_SV = [[0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0], [12.6, 10, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0], [-11.2, -5.3, -8.3, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0], [-1.5, -4.4, 0.4, -15.6, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0], [-1.7, -2.3, -5.8, 5.4, -6.8, 0, 0, 0, 0, 0, 0, 0, 0, 0], [0.6, 1.3, 0, 0.7, 2.3, 1, 0, 0, 0, 0, 0, 0, 0, 0], [-0.2, -0.3, 0.8, 1.2, -0.8, 0.4, 0.9, 0, 0, 0, 0, 0, 0, 0], [-0.1, -0.1, -0.1, 0.5, -0.1, -0.8, -0.8, 0.9, 0, 0, 0, 0, 0, 0], [-0.1, 0.2, 0, 0.4, -0.1, 0.3, 0.1, 0, 0.3, 0, 0, 0, 0, 0], [0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0], [0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0], [0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0], [0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0], [0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0]];
var IGRF14_H_SV = [[0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0], [0, -21.5, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0], [0, -27.3, -11.1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0], [0, 3.8, -0.2, -3.9, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0], [0, -1.3, 4.1, 1.6, -4.1, 0, 0, 0, 0, 0, 0, 0, 0, 0], [0, -0.5, 2.1, 0.5, 1.7, 1.9, 0, 0, 0, 0, 0, 0, 0, 0], [0, 0.3, -1.6, -0.4, 0.8, 0.7, 0.9, 0, 0, 0, 0, 0, 0, 0], [0, 0.6, 0.5, -0.7, 0, -0.9, 0.5, -0.3, 0, 0, 0, 0, 0, 0], [0, -0.3, 0.4, -0.3, 0.4, -0.5, -0.6, 0.3, 0.2, 0, 0, 0, 0, 0], [0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0], [0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0], [0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0], [0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0], [0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0]];

// src/lib/geomag/igrf14-reference-points.ts
var IGRF14_REF_POINTS = [
  {
    id: "eq_0_0_0",
    latDeg: 0,
    lonDeg: 0,
    altKm: 0,
    date: 2025,
    X: 27456.62,
    Y: -1926.55,
    Z: -15997.35,
    H: 27524.13,
    F: 31835.4,
    D: -4.014,
    I: -30.166
  },
  {
    id: "eq_0_120_0",
    latDeg: 0,
    lonDeg: 120,
    altKm: 0,
    date: 2025,
    X: 39676.19,
    Y: -111.16,
    Z: -10576.08,
    H: 39676.34,
    F: 41061.73,
    D: -0.161,
    I: -14.926
  },
  {
    id: "n80_0_0",
    latDeg: 80,
    lonDeg: 0,
    altKm: 0,
    date: 2025,
    X: 6527.4,
    Y: 141.6,
    Z: 54782.53,
    H: 6528.93,
    F: 55170.22,
    D: 1.243,
    I: 83.204
  },
  {
    id: "beijing",
    latDeg: 39.9,
    lonDeg: 116.4,
    altKm: 0.05,
    date: 2025,
    X: 27783.78,
    Y: -3654.97,
    Z: 47191.32,
    H: 28023.15,
    F: 54884.59,
    D: -7.494,
    I: 59.297
  },
  {
    id: "london",
    latDeg: 51.5,
    lonDeg: -0.1,
    altKm: 0,
    date: 2025,
    X: 19546.84,
    Y: 309.99,
    Z: 45001.16,
    H: 19549.29,
    F: 49064.04,
    D: 0.909,
    I: 66.519
  },
  {
    id: "s80_0_0",
    latDeg: -80,
    lonDeg: 0,
    altKm: 0,
    date: 2025,
    X: 17528.58,
    Y: -7694.52,
    Z: -41931.14,
    H: 19143.06,
    F: 46094.22,
    D: -23.7,
    I: -65.462
  },
  {
    id: "n40_116_100",
    latDeg: 40,
    lonDeg: 116,
    altKm: 100,
    date: 2025,
    X: 26431.25,
    Y: -3304.39,
    Z: 44831.41,
    H: 26637.01,
    F: 52147.73,
    D: -7.126,
    I: 59.283
  },
  {
    id: "n0_0_2027",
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
var WMM2025_FAMILY_CHECKS = [
  { latDeg: 0, lonDeg: 120, altKm: 0, date: 2025, wmmF: 41064.3, familyTolNt: 20 },
  { latDeg: 80, lonDeg: 0, altKm: 0, date: 2025, wmmF: 55178.5, familyTolNt: 20 }
];

// src/lib/geomag/magnetic-units.ts
function hypot3(x, y, z) {
  return Math.hypot(x, y, z);
}
function declinationDeg(x, y) {
  return Math.atan2(y, x) * 180 / Math.PI;
}
function inclinationDeg(h, z) {
  return Math.atan2(z, h) * 180 / Math.PI;
}
function fmtNt(n, digits = 1) {
  return n.toLocaleString("en-US", {
    maximumFractionDigits: digits,
    minimumFractionDigits: digits
  });
}
function fmtDeg(n, digits = 2) {
  return n.toFixed(digits);
}

// src/lib/geomag/coordinate-transform.ts
var WGS84_A_KM = 6378.137;
var WGS84_F = 1 / 298.257223563;
var WGS84_B_KM = WGS84_A_KM * (1 - WGS84_F);
var IGRF_A_KM = 6371.2;
var DEG2RAD = Math.PI / 180;
function geodeticToGeocentric(latDeg, lonDeg, altKm) {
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
function geocentricToNed(br, bt, bp, psiRad) {
  const c = Math.cos(psiRad);
  const s = Math.sin(psiRad);
  return {
    x: -bt * c - br * s,
    y: bp,
    z: bt * s - br * c
  };
}
function geodeticToCartesianKm(latDeg, lonDeg, rKm) {
  const la = latDeg * DEG2RAD;
  const lo = lonDeg * DEG2RAD;
  return [rKm * Math.cos(la) * Math.cos(lo), rKm * Math.cos(la) * Math.sin(lo), rKm * Math.sin(la)];
}

// src/lib/geomag/spherical-harmonics.ts
function flattenGh(g, h, maxDegree) {
  const gh = [0];
  for (let n = 1; n <= maxDegree; n++) {
    for (let m = 0; m <= n; m++) {
      gh.push(g[n]?.[m] ?? 0);
      if (m !== 0) gh.push(h[n]?.[m] ?? 0);
    }
  }
  return gh;
}
function synthesizeGeocentricField(rKm, thetaRad, lonRad, earthRadiusKm, gh) {
  const nmax = gh.maxDegree;
  const flat = flattenGh(gh.g, gh.h, nmax);
  const ct = Math.cos(thetaRad);
  const st = Math.sin(thetaRad);
  const snorm = new Array((nmax + 1) * (nmax + 2) / 2 + 1).fill(0);
  snorm[0] = 1;
  const p = Array.from({ length: nmax + 2 }, () => Array(nmax + 2).fill(0));
  const dp = Array.from({ length: nmax + 2 }, () => Array(nmax + 2).fill(0));
  const sn = Array.from({ length: nmax + 2 }, () => Array(nmax + 2).fill(0));
  sn[0][0] = 1;
  for (let n = 1; n <= nmax; n++) {
    sn[n][0] = sn[n - 1][0] * (2 * n - 1) / n;
    for (let m = 1; m <= n; m++) {
      sn[n][m] = sn[n][m - 1] * Math.sqrt((n - m + 1) * (m === 1 ? 2 : 1) / (n + m));
    }
  }
  p[0][0] = 1;
  dp[0][0] = 0;
  for (let n = 1; n <= nmax; n++) {
    for (let m = 0; m <= n; m++) {
      if (n === m) {
        p[n][m] = st * p[n - 1][m - 1];
        dp[n][m] = st * dp[n - 1][m - 1] + ct * p[n - 1][m - 1];
      } else if (n === 1 && m === 0) {
        p[1][0] = ct;
        dp[1][0] = -st;
      } else if (n > 1 && m < n) {
        const k = n - 1 >= m ? ((n - 1) * (n - 1) - m * m) / ((2 * n - 1) * (2 * n - 3)) : 0;
        if (n - 2 >= 0 && n - 2 >= m) {
          p[n][m] = ct * p[n - 1][m] - k * p[n - 2][m];
          dp[n][m] = ct * dp[n - 1][m] - st * p[n - 1][m] - k * dp[n - 2][m];
        } else {
          p[n][m] = ct * p[n - 1][m];
          dp[n][m] = ct * dp[n - 1][m] - st * p[n - 1][m];
        }
      }
    }
  }
  p[1][0] = ct;
  dp[1][0] = -st;
  p[1][1] = st;
  dp[1][1] = ct;
  for (let n = 2; n <= nmax; n++) {
    for (let m = 0; m <= n; m++) {
      if (m === n) {
        p[n][n] = st * p[n - 1][n - 1];
        dp[n][n] = st * dp[n - 1][n - 1] + ct * p[n - 1][n - 1];
      } else {
        const k = n - 1 === 0 ? 0 : ((n - 1) * (n - 1) - m * m) / ((2 * n - 1) * (2 * n - 3));
        if (m <= n - 2) {
          p[n][m] = ct * p[n - 1][m] - k * p[n - 2][m];
          dp[n][m] = ct * dp[n - 1][m] - st * p[n - 1][m] - k * dp[n - 2][m];
        } else {
          p[n][m] = ct * p[n - 1][m];
          dp[n][m] = ct * dp[n - 1][m] - st * p[n - 1][m];
        }
      }
    }
  }
  let br = 0;
  let bt = 0;
  let bp = 0;
  const aOr = earthRadiusKm / rKm;
  let arPower = aOr * aOr;
  let idx = 1;
  for (let n = 1; n <= nmax; n++) {
    arPower *= aOr;
    for (let m = 0; m <= n; m++) {
      const gm = flat[idx++];
      const hm = m === 0 ? 0 : flat[idx++];
      const cm = Math.cos(m * lonRad);
      const sm = Math.sin(m * lonRad);
      const pn = sn[n][m] * p[n][m];
      const dpn = sn[n][m] * dp[n][m];
      const s = gm * cm + hm * sm;
      br += (n + 1) * arPower * s * pn;
      bt += -arPower * s * dpn;
      if (st > 1e-10) {
        bp += m * arPower * (gm * sm - hm * cm) * pn / st;
      }
    }
  }
  return { br, bt, bp };
}

// src/lib/geomag/igrf-model.ts
function toDecimalYear(date) {
  if (typeof date === "number" && Number.isFinite(date)) return date;
  const d = date instanceof Date ? date : /* @__PURE__ */ new Date();
  const y = d.getUTCFullYear();
  const start = Date.UTC(y, 0, 1);
  const next = Date.UTC(y + 1, 0, 1);
  return y + (d.getTime() - start) / (next - start);
}
function coeffsAtEpoch(decimalYear) {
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
function computeIgrf(input) {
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

// src/lib/geomag/dipole-model.ts
var R = 6371;
var B0 = 3e4;
function add(a, b) {
  return [a[0] + b[0], a[1] + b[1], a[2] + b[2]];
}
function sub(a, b) {
  return [a[0] - b[0], a[1] - b[1], a[2] - b[2]];
}
function mul(a, s) {
  return [a[0] * s, a[1] * s, a[2] * s];
}
function dot(a, b) {
  return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
}
function norm(a) {
  return Math.sqrt(dot(a, a));
}
function unit(a) {
  const n = norm(a) || 1;
  return mul(a, 1 / n);
}
function dipoleField(pos, origin, moment) {
  const r = sub(pos, origin);
  const rr = norm(r);
  if (rr < 1) return [0, 0, 0];
  const rh = mul(r, 1 / rr);
  const md = dot(moment, rh);
  return mul(sub(mul(rh, 3 * md), moment), 1 / (rr * rr * rr));
}
function mainMoment(tiltDeg) {
  const t = tiltDeg * Math.PI / 180;
  return [Math.sin(t), 0, Math.cos(t)];
}
function dipoleEarthField(pos, state, includeAnomaly = true) {
  const main = dipoleField(
    pos,
    [0, 0, 0],
    mul(mainMoment(state.tiltDeg), B0 * R * R * R * state.strength)
  );
  if (!(includeAnomaly && state.anomalyEnabled)) return main;
  const m = mul(unit([0.25, 0.1, 1]), B0 * R * R * R * 0.16 * state.moment);
  return add(main, dipoleField(pos, [state.ax, state.ay, state.az], m));
}
var DIPOLE_R_KM = R;
var DIPOLE_B0_NT = B0;

// src/lib/geomag/field-engine.ts
function sampleDipole(posKm, state, includeAnomaly) {
  const b = dipoleEarthField(posKm, state, includeAnomaly);
  return {
    model: includeAnomaly && state.anomalyEnabled ? "anomaly" : "dipole",
    x: b[0],
    y: b[1],
    z: b[2],
    f: norm(b),
    note: "Ideal tilted dipole (+ optional local anomaly). Not IGRF/WMM.",
    modelVersion: "dipole-approx-0.1"
  };
}
function sampleIgrf(geo) {
  const r = computeIgrf(geo);
  return {
    model: "igrf",
    x: r.x,
    y: r.y,
    z: r.z,
    f: r.f,
    h: r.h,
    d: r.d,
    i: r.i,
    igrf: r,
    note: r.meta.extrapolated ? `IGRF-14 with SV extrapolation (epoch ${r.meta.epochUsed.toFixed(3)} outside ${IGRF14_META.epoch}\u2013${IGRF14_META.svEnd}).` : "IGRF-14 Schmidt spherical harmonic main field.",
    modelVersion: IGRF14_META.version
  };
}

// src/lib/geomag/anomaly.ts
var COL_ALIASES = {
  timestamp: ["timestamp", "time", "ts", "datetime"],
  latDeg: ["latitude", "lat", "lat_deg"],
  lonDeg: ["longitude", "lon", "lng", "lon_deg"],
  altKm: ["altitude_km", "alt_km", "height_km"],
  altM: ["altitude_m", "alt_m", "height_m", "altitude", "alt"],
  magX: ["mag_x_nt", "mag_x", "bx", "bx_nt", "x_nt"],
  magY: ["mag_y_nt", "mag_y", "by", "by_nt", "y_nt"],
  magZ: ["mag_z_nt", "mag_z", "bz", "bz_nt", "z_nt"],
  fMeas: ["f_nt", "f_meas", "total_nt", "mag_f", "f"]
};
function normKey(k) {
  return k.trim().toLowerCase().replace(/^\ufeff/, "");
}
function mapHeader(headers) {
  const idx = {};
  headers.forEach((h, i) => {
    const key = normKey(h);
    for (const [canon, aliases] of Object.entries(COL_ALIASES)) {
      if (aliases.includes(key)) idx[canon] = i;
    }
  });
  return idx;
}
function cell(parts, i) {
  if (i == null || i < 0 || i >= parts.length) return "";
  return parts[i].trim();
}
function num(s) {
  if (!s) return void 0;
  const n = Number(s);
  return Number.isFinite(n) ? n : void 0;
}
function parseMagCsv(text) {
  const warnings = [];
  const lines = text.replace(/^\ufeff/, "").split(/\r?\n/).map((l) => l.trim()).filter((l) => l && !l.startsWith("#"));
  if (lines.length < 2) {
    warnings.push("CSV \u81F3\u5C11\u9700\u8981\u8868\u5934\u4E0E\u4E00\u884C\u6570\u636E");
    return { samples: [], warnings };
  }
  const delim = lines[0].includes(";") && !lines[0].includes(",") ? ";" : ",";
  const headers = lines[0].split(delim).map((h) => h.trim());
  const idx = mapHeader(headers);
  if (idx.latDeg == null || idx.lonDeg == null) {
    warnings.push("\u7F3A\u5C11 latitude/longitude \u5217");
    return { samples: [], warnings };
  }
  const samples = [];
  for (let r = 1; r < lines.length; r++) {
    const parts = lines[r].split(delim);
    const lat = num(cell(parts, idx.latDeg));
    const lon = num(cell(parts, idx.lonDeg));
    if (lat == null || lon == null) {
      warnings.push(`\u7B2C ${r + 1} \u884C\u7ECF\u7EAC\u5EA6\u65E0\u6548\uFF0C\u5DF2\u8DF3\u8FC7`);
      continue;
    }
    let altKm = num(cell(parts, idx.altKm));
    if (altKm == null) {
      const altM = num(cell(parts, idx.altM));
      altKm = altM != null ? altM / 1e3 : 0;
    }
    const magX = num(cell(parts, idx.magX));
    const magY = num(cell(parts, idx.magY));
    const magZ = num(cell(parts, idx.magZ));
    let fMeas = num(cell(parts, idx.fMeas));
    if (fMeas == null && magX != null && magY != null && magZ != null) {
      fMeas = hypot3(magX, magY, magZ);
    }
    samples.push({
      timestamp: cell(parts, idx.timestamp) || void 0,
      latDeg: lat,
      lonDeg: lon,
      altKm,
      magX,
      magY,
      magZ,
      fMeas
    });
  }
  if (!samples.length) warnings.push("\u672A\u89E3\u6790\u5230\u6709\u6548\u6D4B\u70B9");
  return { samples, warnings };
}
function correctMainField(samples, opts) {
  const frame = opts?.frame ?? "total";
  const fallbackDate = opts?.defaultDate ?? 2025;
  return samples.map((s) => {
    const date = s.timestamp != null && s.timestamp !== "" ? toDecimalYear(new Date(s.timestamp)) : toDecimalYear(fallbackDate);
    if (!Number.isFinite(s.latDeg) || !Number.isFinite(s.lonDeg)) {
      return {
        ...s,
        fMeas: s.fMeas ?? NaN,
        fMain: NaN,
        xMain: NaN,
        yMain: NaN,
        zMain: NaN,
        deltaT: NaN,
        epochUsed: date,
        modelVersion: "IGRF-14",
        quality: "no_position"
      };
    }
    const main = computeIgrf({
      latDeg: s.latDeg,
      lonDeg: s.lonDeg,
      altKm: s.altKm ?? 0,
      date
    });
    let fMeas = s.fMeas;
    if (fMeas == null && s.magX != null && s.magY != null && s.magZ != null) {
      fMeas = hypot3(s.magX, s.magY, s.magZ);
    }
    if (fMeas == null || !Number.isFinite(fMeas)) {
      return {
        ...s,
        fMeas: NaN,
        fMain: main.f,
        xMain: main.x,
        yMain: main.y,
        zMain: main.z,
        deltaT: NaN,
        epochUsed: main.meta.epochUsed,
        modelVersion: main.meta.version,
        quality: "no_field"
      };
    }
    const out = {
      ...s,
      fMeas,
      fMain: main.f,
      xMain: main.x,
      yMain: main.y,
      zMain: main.z,
      deltaT: fMeas - main.f,
      epochUsed: main.meta.epochUsed,
      modelVersion: main.meta.version,
      quality: main.meta.extrapolated ? "extrapolated" : "ok"
    };
    if (frame === "ned" && s.magX != null && s.magY != null && s.magZ != null) {
      out.dx = s.magX - main.x;
      out.dy = s.magY - main.y;
      out.dz = s.magZ - main.z;
    }
    return out;
  });
}
function anomalyStats(rows) {
  const vals = rows.map((r) => r.deltaT).filter((v) => Number.isFinite(v));
  if (!vals.length) return { n: 0, meanDt: NaN, rmsDt: NaN, minDt: NaN, maxDt: NaN };
  const mean = vals.reduce((a, b) => a + b, 0) / vals.length;
  const rms = Math.sqrt(vals.reduce((a, b) => a + (b - mean) ** 2, 0) / vals.length);
  return {
    n: vals.length,
    meanDt: mean,
    rmsDt: rms,
    minDt: Math.min(...vals),
    maxDt: Math.max(...vals)
  };
}
function anomalyToCsv(rows) {
  const head = "timestamp,latitude,longitude,altitude_km,f_meas_nT,f_igrf_nT,delta_t_nT,bx_nT,by_nT,bz_nT,dx_nT,dy_nT,dz_nT,epoch,model,quality";
  const lines = rows.map(
    (r) => [
      r.timestamp ?? "",
      r.latDeg,
      r.lonDeg,
      r.altKm,
      r.fMeas,
      r.fMain,
      r.deltaT,
      r.magX ?? "",
      r.magY ?? "",
      r.magZ ?? "",
      r.dx ?? "",
      r.dy ?? "",
      r.dz ?? "",
      r.epochUsed,
      r.modelVersion,
      r.quality
    ].join(",")
  );
  return [head, ...lines].join("\n");
}
export {
  DIPOLE_B0_NT,
  DIPOLE_R_KM,
  IGRF14_G,
  IGRF14_G_SV,
  IGRF14_H,
  IGRF14_H_SV,
  IGRF14_META,
  IGRF14_REF_POINTS,
  IGRF_A_KM,
  WGS84_A_KM,
  WGS84_B_KM,
  WGS84_F,
  WMM2025_FAMILY_CHECKS,
  add,
  anomalyStats,
  anomalyToCsv,
  computeIgrf,
  correctMainField,
  declinationDeg,
  dipoleEarthField,
  dipoleField,
  dot,
  flattenGh,
  fmtDeg,
  fmtNt,
  geocentricToNed,
  geodeticToCartesianKm,
  geodeticToGeocentric,
  hypot3,
  inclinationDeg,
  mainMoment,
  mul,
  norm,
  parseMagCsv,
  sampleDipole,
  sampleIgrf,
  sub,
  synthesizeGeocentricField,
  toDecimalYear,
  unit
};
