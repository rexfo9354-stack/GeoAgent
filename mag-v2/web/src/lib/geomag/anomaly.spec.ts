import { describe, expect, it } from 'vitest';
import { anomalyStats, correctMainField, parseMagCsv } from './anomaly';
import { computeIgrf } from './igrf-model';

describe('parseMagCsv + correctMainField', () => {
  it('parses canonical columns and computes ΔT ≈ 0 for synthetic IGRF field', () => {
    const main = computeIgrf({ latDeg: 39.9, lonDeg: 116.4, altKm: 0.05, date: 2025.0 });
    const csv = [
      'timestamp,latitude,longitude,altitude_m,mag_x_nt,mag_y_nt,mag_z_nt',
      `2025-01-01T00:00:00Z,39.9,116.4,50,${main.x},${main.y},${main.z}`
    ].join('\n');
    const { samples, warnings } = parseMagCsv(csv);
    expect(warnings).toEqual([]);
    expect(samples).toHaveLength(1);
    expect(samples[0].altKm).toBeCloseTo(0.05, 6);
    const out = correctMainField(samples, { frame: 'ned' });
    expect(out[0].quality).toBe('ok');
    expect(Math.abs(out[0].deltaT)).toBeLessThan(0.05);
    expect(Math.abs(out[0].dx!)).toBeLessThan(0.05);
  });

  it('maps alternate headers and altitude_km', () => {
    const csv = 'lat,lon,alt_km,f_nt\n0,120,0,41061.73\n';
    const { samples } = parseMagCsv(csv);
    const out = correctMainField(samples, { defaultDate: 2025.0 });
    expect(out[0].deltaT).toBeCloseTo(0, 0);
  });

  it('stats over residual series', () => {
    const csv = [
      'latitude,longitude,altitude_km,f_nt',
      '0,0,0,31835.4',
      '0,0,0,31935.4'
    ].join('\n');
    const { samples } = parseMagCsv(csv);
    const out = correctMainField(samples, { defaultDate: 2025.0 });
    const st = anomalyStats(out);
    expect(st.n).toBe(2);
    expect(st.meanDt).toBeCloseTo(50, 0);
  });
});
