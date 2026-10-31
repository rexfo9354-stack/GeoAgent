/**
 * Schmidt semi-normalised associated Legendre + geomagnetic SH synthesis.
 * Recurrence follows NOAA geomag / IAGA IGRF reference software (public domain).
 */

export type GhArrays = {
  g: number[][];
  h: number[][];
  maxDegree: number;
};

/**
 * Flatten g/h matrices into geomag-style gh[]:
 * index layout: g10, g11, h11, g20, g21, h21, g22, h22, ...
 */
export function flattenGh(g: number[][], h: number[][], maxDegree: number): number[] {
  const gh: number[] = [0]; // 1-based like classic geomag
  for (let n = 1; n <= maxDegree; n++) {
    for (let m = 0; m <= n; m++) {
      gh.push(g[n]?.[m] ?? 0);
      if (m !== 0) gh.push(h[n]?.[m] ?? 0);
    }
  }
  return gh;
}

/**
 * Geocentric spherical field components (nT):
 * Br radial outward, Bt +θ (south), Bp +φ (east).
 */
export function synthesizeGeocentricField(
  rKm: number,
  thetaRad: number,
  lonRad: number,
  earthRadiusKm: number,
  gh: GhArrays
): { br: number; bt: number; bp: number } {
  const nmax = gh.maxDegree;
  const flat = flattenGh(gh.g, gh.h, nmax);

  const ct = Math.cos(thetaRad);
  const st = Math.sin(thetaRad);

  // Schmidt normalization factors snorm[n][m] and Pbar via geomag recurrence
  const snorm: number[] = new Array(((nmax + 1) * (nmax + 2)) / 2 + 1).fill(0);
  snorm[0] = 1; // unused (0-based pad); classic uses 1-based n*(n+1)/2+m

  // Use 2D for clarity
  const p = Array.from({ length: nmax + 2 }, () => Array(nmax + 2).fill(0));
  const dp = Array.from({ length: nmax + 2 }, () => Array(nmax + 2).fill(0));
  const sn = Array.from({ length: nmax + 2 }, () => Array(nmax + 2).fill(0));

  sn[0][0] = 1;
  for (let n = 1; n <= nmax; n++) {
    sn[n][0] = (sn[n - 1][0] * (2 * n - 1)) / n;
    for (let m = 1; m <= n; m++) {
      sn[n][m] = sn[n][m - 1] * Math.sqrt(((n - m + 1) * (m === 1 ? 2 : 1)) / (n + m));
    }
  }

  // Unnormalized associated Legendre (standard), then multiply sn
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
  // Explicit n=1
  p[1][0] = ct;
  dp[1][0] = -st;
  p[1][1] = st;
  dp[1][1] = ct;

  // Rebuild n>=2 with correct recurrence after n=1 seed
  for (let n = 2; n <= nmax; n++) {
    for (let m = 0; m <= n; m++) {
      if (m === n) {
        p[n][n] = st * p[n - 1][n - 1];
        dp[n][n] = st * dp[n - 1][n - 1] + ct * p[n - 1][n - 1];
      } else {
        const k =
          n - 1 === 0
            ? 0
            : ((n - 1) * (n - 1) - m * m) / ((2 * n - 1) * (2 * n - 3));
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
  let arPower = aOr * aOr; // will become (a/r)^{n+2}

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
        bp += (m * arPower * (gm * sm - hm * cm) * pn) / st;
      }
    }
  }

  return { br, bt, bp };
}
