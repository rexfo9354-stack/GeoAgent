/**
 * Measurement CSV parse + IGRF main-field correction → magnetic anomaly ΔT / residuals.
 *
 * Convention (explicit):
 * - Positions: geodetic lat/lon (deg), altKm above WGS84 (or alt_m → /1000)
 * - mag_x/y/z: assumed NED (north/east/down) in nT when frame='ned'
 * - For frame='total': only total intensity is used: ΔT = F_meas − F_igrf
 * - Crustal/artificial signals remain in residual; not geological inversion
 */
import { computeIgrf, toDecimalYear } from './igrf-model';
import { hypot3 } from './magnetic-units';

export type MagFrame = 'ned' | 'total';

export type MagSampleIn = {
  timestamp?: string;
  latDeg: number;
  lonDeg: number;
  altKm: number;
  magX?: number;
  magY?: number;
  magZ?: number;
  /** measured total intensity if provided or derived */
  fMeas?: number;
};

export type MagAnomalyOut = MagSampleIn & {
  fMain: number;
  xMain: number;
  yMain: number;
  zMain: number;
  fMeas: number;
  /** ΔT = F_meas − F_IGRF (nT) */
  deltaT: number;
  dx?: number;
  dy?: number;
  dz?: number;
  epochUsed: number;
  modelVersion: string;
  quality: 'ok' | 'no_position' | 'no_field' | 'extrapolated';
};

const COL_ALIASES: Record<string, string[]> = {
  timestamp: ['timestamp', 'time', 'ts', 'datetime'],
  latDeg: ['latitude', 'lat', 'lat_deg'],
  lonDeg: ['longitude', 'lon', 'lng', 'lon_deg'],
  altKm: ['altitude_km', 'alt_km', 'height_km'],
  altM: ['altitude_m', 'alt_m', 'height_m', 'altitude', 'alt'],
  magX: ['mag_x_nt', 'mag_x', 'bx', 'bx_nt', 'x_nt'],
  magY: ['mag_y_nt', 'mag_y', 'by', 'by_nt', 'y_nt'],
  magZ: ['mag_z_nt', 'mag_z', 'bz', 'bz_nt', 'z_nt'],
  fMeas: ['f_nt', 'f_meas', 'total_nt', 'mag_f', 'f']
};

function normKey(k: string): string {
  return k.trim().toLowerCase().replace(/^\ufeff/, '');
}

function mapHeader(headers: string[]): Record<string, number> {
  const idx: Record<string, number> = {};
  headers.forEach((h, i) => {
    const key = normKey(h);
    for (const [canon, aliases] of Object.entries(COL_ALIASES)) {
      if (aliases.includes(key)) idx[canon] = i;
    }
  });
  return idx;
}

function cell(parts: string[], i: number | undefined): string {
  if (i == null || i < 0 || i >= parts.length) return '';
  return parts[i].trim();
}

function num(s: string): number | undefined {
  if (!s) return undefined;
  const n = Number(s);
  return Number.isFinite(n) ? n : undefined;
}

/** Parse first-sheet-style CSV (comma/semicolon). Returns samples + parse warnings. */
export function parseMagCsv(text: string): { samples: MagSampleIn[]; warnings: string[] } {
  const warnings: string[] = [];
  const lines = text
    .replace(/^\ufeff/, '')
    .split(/\r?\n/)
    .map((l) => l.trim())
    .filter((l) => l && !l.startsWith('#'));
  if (lines.length < 2) {
    warnings.push('CSV 至少需要表头与一行数据');
    return { samples: [], warnings };
  }
  const delim = lines[0].includes(';') && !lines[0].includes(',') ? ';' : ',';
  const headers = lines[0].split(delim).map((h) => h.trim());
  const idx = mapHeader(headers);
  if (idx.latDeg == null || idx.lonDeg == null) {
    warnings.push('缺少 latitude/longitude 列');
    return { samples: [], warnings };
  }
  const samples: MagSampleIn[] = [];
  for (let r = 1; r < lines.length; r++) {
    const parts = lines[r].split(delim);
    const lat = num(cell(parts, idx.latDeg));
    const lon = num(cell(parts, idx.lonDeg));
    if (lat == null || lon == null) {
      warnings.push(`第 ${r + 1} 行经纬度无效，已跳过`);
      continue;
    }
    let altKm = num(cell(parts, idx.altKm));
    if (altKm == null) {
      const altM = num(cell(parts, idx.altM));
      altKm = altM != null ? altM / 1000 : 0;
    }
    const magX = num(cell(parts, idx.magX));
    const magY = num(cell(parts, idx.magY));
    const magZ = num(cell(parts, idx.magZ));
    let fMeas = num(cell(parts, idx.fMeas));
    if (fMeas == null && magX != null && magY != null && magZ != null) {
      fMeas = hypot3(magX, magY, magZ);
    }
    samples.push({
      timestamp: cell(parts, idx.timestamp) || undefined,
      latDeg: lat,
      lonDeg: lon,
      altKm,
      magX,
      magY,
      magZ,
      fMeas
    });
  }
  if (!samples.length) warnings.push('未解析到有效测点');
  return { samples, warnings };
}

/** Apply IGRF-14 main-field correction to a list of samples. */
export function correctMainField(
  samples: MagSampleIn[],
  opts?: { frame?: MagFrame; defaultDate?: Date | number }
): MagAnomalyOut[] {
  const frame = opts?.frame ?? 'total';
  const fallbackDate = opts?.defaultDate ?? 2025.0;
  return samples.map((s) => {
    const date =
      s.timestamp != null && s.timestamp !== ''
        ? toDecimalYear(new Date(s.timestamp))
        : toDecimalYear(fallbackDate);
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
        modelVersion: 'IGRF-14',
        quality: 'no_position'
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
        quality: 'no_field'
      };
    }
    const out: MagAnomalyOut = {
      ...s,
      fMeas,
      fMain: main.f,
      xMain: main.x,
      yMain: main.y,
      zMain: main.z,
      deltaT: fMeas - main.f,
      epochUsed: main.meta.epochUsed,
      modelVersion: main.meta.version,
      quality: main.meta.extrapolated ? 'extrapolated' : 'ok'
    };
    if (frame === 'ned' && s.magX != null && s.magY != null && s.magZ != null) {
      out.dx = s.magX - main.x;
      out.dy = s.magY - main.y;
      out.dz = s.magZ - main.z;
    }
    return out;
  });
}

export function anomalyStats(rows: MagAnomalyOut[]): {
  n: number;
  meanDt: number;
  rmsDt: number;
  minDt: number;
  maxDt: number;
} {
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

export function anomalyToCsv(rows: MagAnomalyOut[]): string {
  const head =
    'timestamp,latitude,longitude,altitude_km,f_meas_nT,f_igrf_nT,delta_t_nT,bx_nT,by_nT,bz_nT,dx_nT,dy_nT,dz_nT,epoch,model,quality';
  const lines = rows.map((r) =>
    [
      r.timestamp ?? '',
      r.latDeg,
      r.lonDeg,
      r.altKm,
      r.fMeas,
      r.fMain,
      r.deltaT,
      r.magX ?? '',
      r.magY ?? '',
      r.magZ ?? '',
      r.dx ?? '',
      r.dy ?? '',
      r.dz ?? '',
      r.epochUsed,
      r.modelVersion,
      r.quality
    ].join(',')
  );
  return [head, ...lines].join('\n');
}
