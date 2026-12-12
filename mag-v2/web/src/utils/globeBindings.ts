import { localEnToLonLat, lonLatToLocalEn, parseSurfaceGrid, type MagSurfaceGrid } from './magScene';

export type MapProductLike = {
  id?: number | null;
  name?: string | null;
  version?: string | null;
  status?: string | null;
  validFrom?: string | null;
  validTo?: string | null;
  uncertaintyM?: number | string | null;
  driftParams?: string | null;
  resolutionM?: number | string | null;
  metaJson?: unknown;
};

export type CalibLike = {
  id?: number | null;
  deviceId?: number | null;
  version?: string | null;
  status?: string | null;
  method?: string | null;
  residualRms?: number | string | null;
  validFrom?: string | null;
  validTo?: string | null;
  rejectReason?: string | null;
};

export type CoverageCellLike = {
  id?: number | null;
  cellX?: number | null;
  cellY?: number | null;
  lonMin?: number | null;
  lonMax?: number | null;
  latMin?: number | null;
  latMax?: number | null;
  covered?: boolean | number | null;
  sigmaNt?: number | string | null;
};

export type CellOverlay = {
  id: number;
  name: string;
  objType: 'coverage_sigma' | 'coverage_live';
  color: string;
  altitudeMin: number;
  altitudeMax: number;
  geometry: { type: 'Polygon'; coordinates: number[][][] };
};

export type DriftInfo = { model: string; rate: string; base: string };

export type CoastFix = {
  lon: number;
  lat: number;
  estimated: boolean;
  stalled: boolean;
  ageSec: number;
};

export type SceneFacts = {
  product: string;
  uncertainty: string;
  drift: string;
  frames: string;
  calib: string;
  field: string;
  kp: string;
  kpStorm: boolean;
  coverage: string;
  fix: string;
  scope: string;
  twin: string;
};

const PUBLISHED = new Set(['CURRENT', 'RELEASED', 'PUBLISHED', 'GRAY']);

export function parseTimeMs(value: unknown): number | null {
  if (typeof value === 'number' && Number.isFinite(value)) {
    return value < 1e12 ? value * 1000 : value;
  }
  if (typeof value !== 'string' || !value.trim()) return null;
  const asNum = Number(value);
  if (Number.isFinite(asNum) && asNum > 1e11) return asNum;
  const parsed = Date.parse(value.includes('T') ? value : value.replace(' ', 'T'));
  return Number.isFinite(parsed) ? parsed : null;
}

function covers(row: { validFrom?: string | null; validTo?: string | null }, atMs: number): boolean {
  const from = parseTimeMs(row.validFrom);
  const to = parseTimeMs(row.validTo);
  if (from == null && to == null) return false;
  if (from != null && atMs < from) return false;
  if (to != null && atMs > to) return false;
  return true;
}

/** 场景时刻落在生效区间内的磁图优先；否则用 CURRENT。 */
export function pickMapProduct<T extends MapProductLike>(rows: T[], atMs: number): T | null {
  if (!rows.length) return null;
  const covering = rows.filter((row) => covers(row, atMs));
  const withGrid = covering.filter((row) => parseSurfaceGrid(row.metaJson));
  const pool = withGrid.length ? withGrid : covering;
  if (pool.length) {
    return [...pool].sort((a, b) => (parseTimeMs(b.validFrom) ?? 0) - (parseTimeMs(a.validFrom) ?? 0))[0];
  }
  return (
    rows.find((row) => String(row.status ?? '').toUpperCase() === 'CURRENT') ??
    rows.find((row) => PUBLISHED.has(String(row.status ?? '').toUpperCase())) ??
    rows[0]
  );
}

export function parseDrift(raw: unknown): DriftInfo | null {
  let value = raw;
  if (typeof raw === 'string') {
    const text = raw.trim();
    if (!text) return null;
    try {
      value = JSON.parse(text);
    } catch {
      return null;
    }
  }
  if (!value || typeof value !== 'object') return null;
  const row = value as Record<string, unknown>;
  const model = typeof row.model === 'string' ? row.model.trim() : '';
  const rate = row.rate == null || row.rate === '' ? '' : String(row.rate);
  const baseRaw = row.base_version ?? row.baseVersion;
  const base = baseRaw == null ? '' : String(baseRaw).trim();
  if (!model && !rate && !base) return null;
  return { model: model || '未命名', rate, base };
}

function rejected(row: CalibLike): boolean {
  const status = String(row.status ?? '').toUpperCase();
  return status === 'REJECTED' || status === 'DEPRECATED' || !!row.rejectReason;
}

/** 该设备在场景时刻仍生效的标定。校正矩阵由 fieldChain 作用到三分量。 */
export function pickCalib<T extends CalibLike>(rows: T[], deviceId: number | null, atMs: number): T | null {
  if (deviceId == null) return null;
  const mine = rows.filter((row) => Number(row.deviceId) === deviceId && !rejected(row));
  const open = mine.filter((row) => covers(row, atMs) || (parseTimeMs(row.validFrom) == null && parseTimeMs(row.validTo) == null));
  const pool = open.length ? open : mine.filter((row) => covers(row, atMs));
  if (!pool.length) return null;
  return [...pool].sort((a, b) => (parseTimeMs(b.validFrom) ?? 0) - (parseTimeMs(a.validFrom) ?? 0))[0];
}

export function sigmaColor(cell: CoverageCellLike): string {
  if (cell.covered === false || cell.covered === 0) return '#484f58';
  const sigma = Number(cell.sigmaNt);
  if (!Number.isFinite(sigma)) return '#3fb950';
  if (sigma <= 5) return '#238636';
  if (sigma <= 15) return '#3fb950';
  if (sigma <= 30) return '#d29922';
  return '#f85149';
}

export function coverageCellsToOverlays(cells: CoverageCellLike[]): CellOverlay[] {
  const out: CellOverlay[] = [];
  for (const cell of cells) {
    const lon0 = Number(cell.lonMin);
    const lon1 = Number(cell.lonMax);
    const lat0 = Number(cell.latMin);
    const lat1 = Number(cell.latMax);
    if (![lon0, lon1, lat0, lat1].every(Number.isFinite)) continue;
    out.push({
      id: -1_000_000 - out.length,
      name: `σ ${cell.cellX ?? ''},${cell.cellY ?? ''}`,
      objType: 'coverage_sigma',
      color: sigmaColor(cell),
      altitudeMin: 1,
      altitudeMax: 6,
      geometry: {
        type: 'Polygon',
        coordinates: [
          [
            [lon0, lat0],
            [lon1, lat0],
            [lon1, lat1],
            [lon0, lat1],
            [lon0, lat0]
          ]
        ]
      }
    });
    if (out.length >= 400) break;
  }
  return out;
}

function anchorGrid(originLon: number, originLat: number, cellM: number): MagSurfaceGrid {
  return {
    originLon,
    originLat,
    origin: 'center',
    cols: 2,
    rows: 2,
    cellM,
    values: [0, 0, 0, 0],
    field: 'deltaF',
    unit: 'nT',
    crs: 'EPSG:4326',
    rampId: 'coverage-live'
  };
}

/** 实测点落入的格，随航迹增长。与计划覆盖分开。 */
export function visitedCellOverlays(
  samples: Array<{ lon: number; lat: number }>,
  originLon: number,
  originLat: number,
  cellM: number
): CellOverlay[] {
  if (!(cellM > 0) || !Number.isFinite(originLon) || !Number.isFinite(originLat)) return [];
  const grid = anchorGrid(originLon, originLat, cellM);
  const seen = new Set<string>();
  const out: CellOverlay[] = [];
  for (const sample of samples) {
    if (!Number.isFinite(sample.lon) || !Number.isFinite(sample.lat)) continue;
    const en = lonLatToLocalEn(grid, sample.lon, sample.lat);
    const ix = Math.floor(en.east / cellM);
    const iy = Math.floor(en.north / cellM);
    const key = `${ix}:${iy}`;
    if (seen.has(key)) continue;
    seen.add(key);
    const sw = localEnToLonLat(grid, ix * cellM, iy * cellM);
    const se = localEnToLonLat(grid, (ix + 1) * cellM, iy * cellM);
    const ne = localEnToLonLat(grid, (ix + 1) * cellM, (iy + 1) * cellM);
    const nw = localEnToLonLat(grid, ix * cellM, (iy + 1) * cellM);
    out.push({
      id: -2_000_000 - out.length,
      name: '实测覆盖',
      objType: 'coverage_live',
      color: '#79c0ff',
      altitudeMin: 8,
      altitudeMax: 12,
      geometry: {
        type: 'Polygon',
        coordinates: [
          [
            [sw.lon, sw.lat],
            [se.lon, se.lat],
            [ne.lon, ne.lat],
            [nw.lon, nw.lat],
            [sw.lon, sw.lat]
          ]
        ]
      }
    });
    if (out.length >= 240) break;
  }
  return out;
}

/** 短时丢点沿航向外推，超时停在最后实测点并标成中断。 */
export function coastFix(input: {
  lon: number;
  lat: number;
  headingDeg: number;
  speedMs: number;
  fixMs: number;
  nowMs: number;
  maxSec?: number;
}): CoastFix {
  const maxSec = input.maxSec ?? 20;
  const ageSec = Math.max(0, (input.nowMs - input.fixMs) / 1000);
  const base = { lon: input.lon, lat: input.lat, ageSec };
  if (ageSec <= 3) return { ...base, estimated: false, stalled: false };
  if (ageSec > maxSec) return { ...base, estimated: false, stalled: true };
  if (!(input.speedMs >= 1) || !Number.isFinite(input.headingDeg)) {
    return { ...base, estimated: false, stalled: false };
  }
  const dist = input.speedMs * ageSec;
  const rad = (input.headingDeg * Math.PI) / 180;
  const north = dist * Math.cos(rad);
  const east = dist * Math.sin(rad);
  const dLat = north / 111320;
  const dLon = east / (111320 * Math.cos((input.lat * Math.PI) / 180) || 1);
  return {
    lon: input.lon + dLon,
    lat: input.lat + dLat,
    estimated: true,
    stalled: false,
    ageSec
  };
}

export function describeScene(input: {
  product: MapProductLike | null;
  grid: MagSurfaceGrid | null;
  calib: CalibLike | null;
  kp: { latestKp?: number | null; stormWindow?: boolean | null; observedAt?: string | null; error?: string | null } | null;
  sigmaCount: number;
  sigmaSkipped: number;
  liveCells: number;
  diurnalStations: number;
  fix: CoastFix | null;
  scope: string;
  fieldLine?: string | null;
  twin?: string | null;
}): SceneFacts {
  const product = input.product;
  const grid = input.grid;
  const drift = parseDrift(product?.driftParams);
  const uncertainty = Number(product?.uncertaintyM);
  const frames = [
    grid?.crs || 'EPSG:4326',
    grid?.heightDatum ? `高程 ${grid.heightDatum}` : '高程基准未登记',
    grid?.magFrame ? `磁坐标 ${grid.magFrame}` : '机体/传感器坐标未登记'
  ].join(' · ');
  const calib = input.calib;
  const rms = Number(calib?.residualRms);
  const fieldBits = [
    grid?.field === 'deltaF' ? '主场已扣 IGRF' : '当前色面不是磁异常，未扣主场',
    input.diurnalStations > 0
      ? `日变站 ${input.diurnalStations} 台在线，日变改正仍未计算`
      : '日变改正未接入',
    calib
      ? `平台补偿未计算，标定残差 ${Number.isFinite(rms) ? rms.toFixed(2) : '—'} nT`
      : '平台补偿未计算，且没有生效标定'
  ];
  let kp = 'Kp 暂不可用';
  let kpStorm = false;
  if (input.kp?.error) kp = String(input.kp.error);
  else if (input.kp && input.kp.latestKp != null && Number.isFinite(Number(input.kp.latestKp))) {
    const value = Number(input.kp.latestKp);
    kpStorm = !!input.kp.stormWindow || value >= 5;
    const when = input.kp.observedAt ? String(input.kp.observedAt).replace('T', ' ').slice(0, 16) : '';
    kp = `Kp ${value.toFixed(2)}${when ? ' · ' + when : ''}${kpStorm ? ' · 磁暴窗口，这段场不宜当安静日' : ' · 安静'}`;
  }
  let fix = '定位实时';
  if (input.fix?.stalled) fix = `定位中断 ${Math.round(input.fix.ageSec)} s，停在最后实测点`;
  else if (input.fix?.estimated) fix = `定位推估 ${Math.round(input.fix.ageSec)} s`;
  return {
    product: product
      ? `${product.name || '磁图'} ${product.version || '未标版本'} · ${product.status || '无状态'}`
      : '没有可上球的磁图产品',
    uncertainty: Number.isFinite(uncertainty) ? `定位不确定度 ${uncertainty} m` : '产品未填不确定度',
    drift: drift
      ? `漂移 ${drift.model}${drift.rate ? ' · 速率 ' + drift.rate : ''}${drift.base ? ' · 基版 ' + drift.base : ''}`
      : '未填漂移参数',
    frames,
    calib: calib
      ? `标定 ${calib.version || calib.method || '#' + calib.id} · 残差 ${Number.isFinite(rms) ? rms.toFixed(2) + ' nT' : '未填'}`
      : '该设备没有生效标定',
    field: input.fieldLine || fieldBits.join('；'),
    kp,
    kpStorm,
    coverage: `σ 格 ${input.sigmaCount} 块上球${input.sigmaSkipped ? `，${input.sigmaSkipped} 块缺坐标` : ''} · 实测覆盖 ${input.liveCells} 格`,
    fix,
    scope: input.scope,
    twin: input.twin || '未选择孪生对象'
  };
}
