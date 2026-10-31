/**
 * IGRF-14 acceptance: frozen reference table + WMM2025 family + analytic n=1.
 */
import { describe, expect, it } from 'vitest';
import { computeIgrf } from './igrf-model';
import { IGRF14_G, IGRF14_H, IGRF14_META } from './igrf14-coefficients';
import { IGRF14_REF_POINTS, WMM2025_FAMILY_CHECKS } from './igrf14-reference-points';
import { geodeticToGeocentric, geocentricToNed } from './coordinate-transform';
import { synthesizeGeocentricField } from './spherical-harmonics';

describe('IGRF-14 computeIgrf', () => {
  it('meta identifies IGRF-14 / 2025.0', () => {
    expect(IGRF14_META.version).toBe('IGRF-14');
    expect(IGRF14_META.epoch).toBe(2025.0);
    expect(IGRF14_G[1][0]).toBeCloseTo(-29350.0, 5);
    expect(IGRF14_H[1][1]).toBeCloseTo(4545.5, 5);
  });

  for (const p of IGRF14_REF_POINTS) {
    it(`ref ${p.id}: regression within 0.5 nT / 0.02°`, () => {
      const r = computeIgrf({
        latDeg: p.latDeg,
        lonDeg: p.lonDeg,
        altKm: p.altKm,
        date: p.date
      });
      expect(r.x).toBeCloseTo(p.X, 1);
      expect(r.y).toBeCloseTo(p.Y, 1);
      expect(r.z).toBeCloseTo(p.Z, 1);
      expect(r.h).toBeCloseTo(p.H, 1);
      expect(r.f).toBeCloseTo(p.F, 1);
      expect(r.d).toBeCloseTo(p.D, 2);
      expect(r.i).toBeCloseTo(p.I, 2);
      expect(Math.hypot(r.h, r.z)).toBeCloseTo(r.f, 6);
    });
  }

  for (const c of WMM2025_FAMILY_CHECKS) {
    it(`WMM2025 family ${c.latDeg},${c.lonDeg}: |ΔF|<${c.familyTolNt} nT`, () => {
      const r = computeIgrf({
        latDeg: c.latDeg,
        lonDeg: c.lonDeg,
        altKm: c.altKm,
        date: c.date
      });
      expect(Math.abs(r.f - c.wmmF)).toBeLessThan(c.familyTolNt);
    });
  }

  it('degree-1 truncation matches analytic dipole Br/Bt/Bp', () => {
    const latDeg = 45;
    const lonDeg = 30;
    const altKm = 0;
    const geo = geodeticToGeocentric(latDeg, lonDeg, altKm);
    const g = Array.from({ length: 14 }, () => Array(14).fill(0));
    const h = Array.from({ length: 14 }, () => Array(14).fill(0));
    g[1][0] = IGRF14_G[1][0];
    g[1][1] = IGRF14_G[1][1];
    h[1][1] = IGRF14_H[1][1];
    const syn = synthesizeGeocentricField(geo.rKm, geo.thetaRad, geo.lonRad, IGRF14_META.earthRadiusKm, {
      g,
      h,
      maxDegree: 1
    });

    const a = IGRF14_META.earthRadiusKm;
    const ar = (a / geo.rKm) ** 3;
    const ct = Math.cos(geo.thetaRad);
    const st = Math.sin(geo.thetaRad);
    const g10 = g[1][0];
    const g11 = g[1][1];
    const h11 = h[1][1];
    const cl = Math.cos(geo.lonRad);
    const sl = Math.sin(geo.lonRad);
    const br = 2 * ar * (g10 * ct + (g11 * cl + h11 * sl) * st);
    const bt = ar * (g10 * st - (g11 * cl + h11 * sl) * ct);
    const bp = ar * (g11 * sl - h11 * cl);

    expect(syn.br).toBeCloseTo(br, 0);
    expect(syn.bt).toBeCloseTo(bt, 0);
    expect(syn.bp).toBeCloseTo(bp, 0);
    const ned = geocentricToNed(syn.br, syn.bt, syn.bp, geo.psiRad);
    expect(Number.isFinite(ned.x + ned.y + ned.z)).toBe(true);
  });
});
