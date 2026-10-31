/**
 * Unified field engine for GEOMAG LAB: dipole preview | IGRF-14 | anomaly overlay label.
 */
import { computeIgrf, toDecimalYear, type IgrfResult } from './igrf-model';
import {
  DIPOLE_R_KM,
  dipoleEarthField,
  type DipoleState,
  type Vec3,
  norm
} from './dipole-model';
import { IGRF14_META } from './igrf14-coefficients';

export type FieldModelKind = 'dipole' | 'igrf' | 'anomaly';

export type EngineSampleGeodetic = {
  latDeg: number;
  lonDeg: number;
  altKm: number;
  date?: Date | number;
};

export type EngineSampleCartesian = {
  /** geocentric Cartesian km (lab frame) */
  posKm: Vec3;
};

export type EngineOutput = {
  model: FieldModelKind;
  /** geodetic NED when IGRF; otherwise Cartesian dipole components mapped loosely */
  x: number;
  y: number;
  z: number;
  f: number;
  h?: number;
  d?: number;
  i?: number;
  igrf?: IgrfResult;
  note: string;
  modelVersion: string;
};

export function sampleDipole(posKm: Vec3, state: DipoleState, includeAnomaly: boolean): EngineOutput {
  const b = dipoleEarthField(posKm, state, includeAnomaly);
  return {
    model: includeAnomaly && state.anomalyEnabled ? 'anomaly' : 'dipole',
    x: b[0],
    y: b[1],
    z: b[2],
    f: norm(b),
    note: 'Ideal tilted dipole (+ optional local anomaly). Not IGRF/WMM.',
    modelVersion: 'dipole-approx-0.1'
  };
}

export function sampleIgrf(geo: EngineSampleGeodetic): EngineOutput {
  const r = computeIgrf(geo);
  return {
    model: 'igrf',
    x: r.x,
    y: r.y,
    z: r.z,
    f: r.f,
    h: r.h,
    d: r.d,
    i: r.i,
    igrf: r,
    note: r.meta.extrapolated
      ? `IGRF-14 with SV extrapolation (epoch ${r.meta.epochUsed.toFixed(3)} outside ${IGRF14_META.epoch}–${IGRF14_META.svEnd}).`
      : 'IGRF-14 Schmidt spherical harmonic main field.',
    modelVersion: IGRF14_META.version
  };
}

export { toDecimalYear, DIPOLE_R_KM, IGRF14_META };
