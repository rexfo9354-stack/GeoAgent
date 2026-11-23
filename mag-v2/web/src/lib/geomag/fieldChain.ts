/**
 * 公式页里已经写明、并且输入齐了就能算的改正。
 * C01 线性校正、C02/C03 椭球还原、O03/O04 日变、O06 大地坐标、P01 Tolles–Lawson 求值。
 * 缺系数、缺日均值或上一时刻方向余弦时，对应项不进入结果，并在 skipped 里写明原因。
 */

export type Vec3 = [number, number, number];
export type Mat3 = [Vec3, Vec3, Vec3];

export type FieldChainInput = {
  meas?: Vec3 | null;
  prevMeas?: Vec3 | null;
  dtSec?: number | null;
  coefficient?: unknown;
  fIgrf?: number | null;
  altM?: number | null;
  at?: { lon: number; lat: number } | null;
  bases?: Array<{ lon: number; lat: number; fNt: number; meanNt?: number | null }>;
};

export type FieldChainResult = {
  applied: string[];
  skipped: string[];
  bCorr: Vec3 | null;
  fNt: number | null;
  diurnalNt: number | null;
  platformNt: number | null;
  deltaT: number | null;
  ecef: { x: number; y: number; z: number } | null;
  line: string;
};

const WGS84_A_M = 6378137;
const WGS84_F = 1 / 298.257223563;
const WGS84_E2 = WGS84_F * (2 - WGS84_F);

export function geodeticToEcef(latDeg: number, lonDeg: number, altM = 0): { x: number; y: number; z: number } {
  const lat = (latDeg * Math.PI) / 180;
  const lon = (lonDeg * Math.PI) / 180;
  const sinLat = Math.sin(lat);
  const cosLat = Math.cos(lat);
  const n = WGS84_A_M / Math.sqrt(1 - WGS84_E2 * sinLat * sinLat);
  return {
    x: (n + altM) * cosLat * Math.cos(lon),
    y: (n + altM) * cosLat * Math.sin(lon),
    z: (n * (1 - WGS84_E2) + altM) * sinLat
  };
}

function asVec3(value: unknown): Vec3 | null {
  if (!Array.isArray(value) || value.length !== 3) return null;
  const nums = value.map((item) => Number(item));
  if (nums.some((n) => !Number.isFinite(n))) return null;
  return nums as Vec3;
}

function asMat3(value: unknown): Mat3 | null {
  if (!Array.isArray(value) || value.length !== 3) return null;
  const rows = value.map(asVec3);
  if (rows.some((row) => row == null)) return null;
  return rows as Mat3;
}

function matVec(m: Mat3, v: Vec3): Vec3 {
  return [
    m[0][0] * v[0] + m[0][1] * v[1] + m[0][2] * v[2],
    m[1][0] * v[0] + m[1][1] * v[1] + m[1][2] * v[2],
    m[2][0] * v[0] + m[2][1] * v[1] + m[2][2] * v[2]
  ];
}

function sub(a: Vec3, b: Vec3): Vec3 {
  return [a[0] - b[0], a[1] - b[1], a[2] - b[2]];
}

function hypot(v: Vec3): number {
  return Math.hypot(v[0], v[1], v[2]);
}

function det3(m: Mat3): number {
  return (
    m[0][0] * (m[1][1] * m[2][2] - m[1][2] * m[2][1]) -
    m[0][1] * (m[1][0] * m[2][2] - m[1][2] * m[2][0]) +
    m[0][2] * (m[1][0] * m[2][1] - m[1][1] * m[2][0])
  );
}

function inv3(m: Mat3): Mat3 | null {
  const d = det3(m);
  if (!Number.isFinite(d) || Math.abs(d) < 1e-12) return null;
  const c00 = m[1][1] * m[2][2] - m[1][2] * m[2][1];
  const c01 = m[1][2] * m[2][0] - m[1][0] * m[2][2];
  const c02 = m[1][0] * m[2][1] - m[1][1] * m[2][0];
  const c10 = m[0][2] * m[2][1] - m[0][1] * m[2][2];
  const c11 = m[0][0] * m[2][2] - m[0][2] * m[2][0];
  const c12 = m[0][1] * m[2][0] - m[0][0] * m[2][1];
  const c20 = m[0][1] * m[1][2] - m[0][2] * m[1][1];
  const c21 = m[0][2] * m[1][0] - m[0][0] * m[1][2];
  const c22 = m[0][0] * m[1][1] - m[0][1] * m[1][0];
  return [
    [c00 / d, c10 / d, c20 / d],
    [c01 / d, c11 / d, c21 / d],
    [c02 / d, c12 / d, c22 / d]
  ];
}

/** 对称 3×3 的平方根。特征值非正时返回 null。 */
export function sqrtSym3(m: Mat3): Mat3 | null {
  const a = m.map((row) => [...row]) as Mat3;
  const v: Mat3 = [
    [1, 0, 0],
    [0, 1, 0],
    [0, 0, 1]
  ];
  for (let iter = 0; iter < 24; iter++) {
    const pairs: Array<[number, number]> = [
      [0, 1],
      [0, 2],
      [1, 2]
    ];
    let p = 0;
    let q = 1;
    let max = 0;
    for (const [i, j] of pairs) {
      const value = Math.abs(a[i][j]);
      if (value > max) {
        max = value;
        p = i;
        q = j;
      }
    }
    if (max < 1e-12) break;
    const app = a[p][p];
    const aqq = a[q][q];
    const apq = a[p][q];
    const tau = (aqq - app) / (2 * apq || 1e-18);
    const t = Math.sign(tau || 1) / (Math.abs(tau) + Math.sqrt(1 + tau * tau));
    const c = 1 / Math.sqrt(1 + t * t);
    const s = t * c;
    a[p][p] = c * c * app - 2 * s * c * apq + s * s * aqq;
    a[q][q] = s * s * app + 2 * s * c * apq + c * c * aqq;
    a[p][q] = 0;
    a[q][p] = 0;
    for (let r = 0; r < 3; r++) {
      if (r === p || r === q) continue;
      const arp = a[r][p];
      const arq = a[r][q];
      a[r][p] = c * arp - s * arq;
      a[p][r] = a[r][p];
      a[r][q] = s * arp + c * arq;
      a[q][r] = a[r][q];
    }
    for (let r = 0; r < 3; r++) {
      const vip = v[r][p];
      const viq = v[r][q];
      v[r][p] = c * vip - s * viq;
      v[r][q] = s * vip + c * viq;
    }
  }
  const ev = [a[0][0], a[1][1], a[2][2]];
  if (ev.some((value) => value <= 1e-12)) return null;
  const root = ev.map((value) => Math.sqrt(value));
  const out: Mat3 = [
    [0, 0, 0],
    [0, 0, 0],
    [0, 0, 0]
  ];
  for (let i = 0; i < 3; i++) {
    for (let j = 0; j < 3; j++) {
      let sum = 0;
      for (let k = 0; k < 3; k++) sum += v[i][k] * root[k] * v[j][k];
      out[i][j] = sum;
    }
  }
  return out;
}

function solve(aIn: number[][], bIn: number[]): number[] | null {
  const n = bIn.length;
  const m = aIn.map((row, i) => [...row, bIn[i]]);
  for (let col = 0; col < n; col++) {
    let pivot = col;
    for (let row = col + 1; row < n; row++) {
      if (Math.abs(m[row][col]) > Math.abs(m[pivot][col])) pivot = row;
    }
    if (Math.abs(m[pivot][col]) < 1e-10) return null;
    [m[col], m[pivot]] = [m[pivot], m[col]];
    const div = m[col][col];
    for (let c = col; c <= n; c++) m[col][c] /= div;
    for (let row = 0; row < n; row++) {
      if (row === col) continue;
      const factor = m[row][col];
      for (let c = col; c <= n; c++) m[row][c] -= factor * m[col][c];
    }
  }
  return m.map((row) => row[n]);
}

/** C02：bᵀQb + pᵀb = 1，至少 9 个不共面样本。 */
export function fitEllipsoid(samples: Vec3[]): { Q: Mat3; p: Vec3; b0: Vec3 } | null {
  if (samples.length < 9) return null;
  const design = samples.map((b) => [
    b[0] * b[0],
    b[1] * b[1],
    b[2] * b[2],
    2 * b[0] * b[1],
    2 * b[0] * b[2],
    2 * b[1] * b[2],
    b[0],
    b[1],
    b[2]
  ]);
  const ata = Array.from({ length: 9 }, () => Array(9).fill(0));
  const atb = Array(9).fill(0);
  for (const row of design) {
    for (let i = 0; i < 9; i++) {
      atb[i] += row[i];
      for (let j = 0; j < 9; j++) ata[i][j] += row[i] * row[j];
    }
  }
  const theta = solve(ata, atb);
  if (!theta) return null;
  const Q: Mat3 = [
    [theta[0], theta[3], theta[4]],
    [theta[3], theta[1], theta[5]],
    [theta[4], theta[5], theta[2]]
  ];
  const p = asVec3(theta.slice(6)) as Vec3;
  const inv = inv3(Q);
  if (!inv) return null;
  const b0 = matVec(inv, p).map((value) => -0.5 * value) as Vec3;
  return { Q, p, b0 };
}

export function calibrationRms(corrected: Vec3[], bref: number): number | null {
  if (!corrected.length || !Number.isFinite(bref)) return null;
  const sum = corrected.reduce((acc, vector) => acc + (hypot(vector) - bref) ** 2, 0);
  return Math.sqrt(sum / corrected.length);
}

function parseCoeff(raw: unknown): Record<string, unknown> | null {
  if (raw == null) return null;
  if (typeof raw === 'string') {
    const text = raw.trim();
    if (!text) return null;
    try {
      const parsed = JSON.parse(text) as unknown;
      return parsed != null && typeof parsed === 'object' && !Array.isArray(parsed)
        ? (parsed as Record<string, unknown>)
        : null;
    } catch {
      return null;
    }
  }
  return typeof raw === 'object' && !Array.isArray(raw) ? (raw as Record<string, unknown>) : null;
}

/** C01：b_true = A⁻¹(b_meas − b₀)。C03：b_corr = M½(b_meas − b₀)，M 取 Q。 */
export function correctVector(meas: Vec3, coefficient: unknown): { vector: Vec3; kind: 'C01' | 'C03' } | null {
  const coeff = parseCoeff(coefficient);
  if (!coeff) return null;
  const bias = asVec3(coeff.b0);
  const linear = asMat3(coeff.A);
  if (bias && linear) {
    const inv = inv3(linear);
    if (!inv) return null;
    return { vector: matVec(inv, sub(meas, bias)), kind: 'C01' };
  }
  let matrix = asMat3(coeff.M);
  let center = bias;
  let quadric = asMat3(coeff.Q);
  let linearTerm = asVec3(coeff.p);
  if (!center && quadric && linearTerm) {
    const trace = quadric[0][0] + quadric[1][1] + quadric[2][2];
    if (trace < 0) {
      quadric = quadric.map((row) => row.map((value) => -value)) as Mat3;
      linearTerm = linearTerm.map((value) => -value) as Vec3;
    }
    const inv = inv3(quadric);
    if (!inv) return null;
    center = matVec(inv, linearTerm).map((value) => -0.5 * value) as Vec3;
    matrix = quadric;
  }
  if (!center || !matrix) return null;
  const root = sqrtSym3(matrix);
  if (!root) return null;
  return { vector: matVec(root, sub(meas, center)), kind: 'C03' };
}

function metersBetween(lon1: number, lat1: number, lon2: number, lat2: number): number {
  const r = 6378137;
  const p1 = (lat1 * Math.PI) / 180;
  const p2 = (lat2 * Math.PI) / 180;
  const dp = ((lat2 - lat1) * Math.PI) / 180;
  const dl = ((lon2 - lon1) * Math.PI) / 180;
  const h = Math.sin(dp / 2) ** 2 + Math.cos(p1) * Math.cos(p2) * Math.sin(dl / 2) ** 2;
  return 2 * r * Math.asin(Math.min(1, Math.sqrt(h)));
}

/** O03 单站，O04 多站按距离倒数归一。缺日均值的站不参与。 */
export function diurnalAt(
  at: { lon: number; lat: number },
  bases: Array<{ lon: number; lat: number; fNt: number; meanNt?: number | null }>
): { value: number; stations: number } | null {
  const ready = bases.filter(
    (base) => Number.isFinite(base.fNt) && base.meanNt != null && Number.isFinite(base.meanNt)
  );
  if (!ready.length) return null;
  if (ready.length === 1) {
    return { value: ready[0].fNt - Number(ready[0].meanNt), stations: 1 };
  }
  const weights = ready.map((base) => 1 / Math.max(1, metersBetween(at.lon, at.lat, base.lon, base.lat)));
  const sum = weights.reduce((acc, weight) => acc + weight, 0);
  const value = ready.reduce((acc, base, index) => acc + (weights[index] / sum) * (base.fNt - Number(base.meanNt)), 0);
  return { value, stations: ready.length };
}

function unit(v: Vec3): Vec3 | null {
  const n = hypot(v);
  if (!(n > 0)) return null;
  return [v[0] / n, v[1] / n, v[2] / n];
}

function asNine(value: unknown): number[] | null {
  if (!Array.isArray(value) || value.length !== 9) return null;
  const nums = value.map((item) => Number(item));
  return nums.every((n) => Number.isFinite(n)) ? nums : null;
}

/** P01。没有上一时刻时涡流项记 0，由调用方说明。 */
export function tollesLawson(direction: Vec3, rate: Vec3 | null, coeff: unknown): number | null {
  const parsed = parseCoeff(coeff);
  const source = parsed?.tolles ?? parsed?.platform ?? coeff;
  const body = parseCoeff(source) ?? (source != null && typeof source === 'object' ? (source as Record<string, unknown>) : null);
  if (!body) return null;
  const a = asVec3(body.a);
  const b = asNine(body.b);
  if (!a || !b) return null;
  const c = asNine(body.c);
  const l = unit(direction);
  if (!l) return null;
  let delta = a[0] * l[0] + a[1] * l[1] + a[2] * l[2];
  for (let i = 0; i < 3; i++) {
    for (let j = 0; j < 3; j++) delta += b[i * 3 + j] * l[i] * l[j];
  }
  if (c && rate) {
    for (let i = 0; i < 3; i++) {
      for (let j = 0; j < 3; j++) delta += c[i * 3 + j] * l[i] * rate[j];
    }
  }
  return delta;
}

export function reduceField(input: FieldChainInput): FieldChainResult {
  const applied: string[] = [];
  const skipped: string[] = [];
  let ecef: FieldChainResult['ecef'] = null;
  if (input.at && Number.isFinite(input.at.lon) && Number.isFinite(input.at.lat)) {
    ecef = geodeticToEcef(input.at.lat, input.at.lon, input.altM ?? 0);
    applied.push('椭球坐标已换算到 ECEF');
  } else {
    skipped.push('缺经纬度，椭球坐标未换算');
  }

  let vector = input.meas ?? null;
  if (vector) {
    const corrected = correctVector(vector, input.coefficient);
    if (corrected) {
      vector = corrected.vector;
      applied.push(corrected.kind === 'C01' ? '标定按 A⁻¹(b−b₀) 校正' : '标定按 M½(b−b₀) 校正');
    } else if (input.coefficient) {
      skipped.push('标定系数里没有可用的 A 或 Q/M');
    } else {
      skipped.push('没有生效标定系数，原始三分量未校正');
    }
  } else {
    skipped.push('没有三分量，校正矩阵未作用到场值');
  }

  const fNt = vector ? hypot(vector) : null;
  let diurnalNt: number | null = null;
  if (input.at && input.bases?.length) {
    const diurnal = diurnalAt(input.at, input.bases);
    if (diurnal) {
      diurnalNt = diurnal.value;
      applied.push(`日变 ${diurnal.stations} 站，改正 ${diurnal.value.toFixed(2)} nT`);
    } else {
      skipped.push('日变站没有日均值，日变项未减');
    }
  } else {
    skipped.push('没有带读数的日变站');
  }

  let platformNt: number | null = null;
  const coeff = parseCoeff(input.coefficient);
  const tolles = coeff?.tolles ?? coeff?.platform;
  if (vector && tolles) {
    const current = unit(vector);
    const previous = input.prevMeas ? unit(correctVector(input.prevMeas, input.coefficient)?.vector ?? input.prevMeas) : null;
    let rate: Vec3 | null = null;
    if (current && previous && input.dtSec != null && input.dtSec > 0) {
      rate = [
        (current[0] - previous[0]) / input.dtSec,
        (current[1] - previous[1]) / input.dtSec,
        (current[2] - previous[2]) / input.dtSec
      ];
    }
    const delta = current ? tollesLawson(current, rate, tolles) : null;
    if (delta != null) {
      platformNt = delta;
      applied.push(rate ? `平台补偿 ${delta.toFixed(2)} nT` : `平台补偿 ${delta.toFixed(2)} nT，涡流项缺上一时刻记 0`);
    } else {
      skipped.push('平台系数不是 a[3]+b[9]');
    }
  } else if (!tolles) {
    skipped.push('标定记录没有 Tolles–Lawson 系数');
  }

  let deltaT: number | null = null;
  if (fNt != null && input.fIgrf != null && Number.isFinite(input.fIgrf)) {
    deltaT = fNt - input.fIgrf - (diurnalNt ?? 0) - (platformNt ?? 0);
    applied.push(`ΔT ${deltaT.toFixed(2)} nT`);
  } else if (fNt != null) {
    skipped.push('没有 IGRF 总场，ΔT 未减主场');
  }

  const line = [...applied, ...skipped.map((item) => `未算：${item}`)].join('；');
  return {
    applied,
    skipped,
    bCorr: vector && input.meas ? vector : null,
    fNt,
    diurnalNt,
    platformNt,
    deltaT,
    ecef,
    line: line || '场改正没有输入'
  };
}
