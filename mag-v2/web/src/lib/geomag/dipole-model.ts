/**
 * Ideal tilted-dipole + optional local anomaly dipole (lab preview model).
 * Not equivalent to IGRF/WMM.
 */

export type Vec3 = [number, number, number];

export type DipoleState = {
  strength: number;
  tiltDeg: number;
  anomalyEnabled: boolean;
  moment: number;
  ax: number;
  ay: number;
  az: number;
};

const R = 6371;
const B0 = 30000;

export function add(a: Vec3, b: Vec3): Vec3 {
  return [a[0] + b[0], a[1] + b[1], a[2] + b[2]];
}
export function sub(a: Vec3, b: Vec3): Vec3 {
  return [a[0] - b[0], a[1] - b[1], a[2] - b[2]];
}
export function mul(a: Vec3, s: number): Vec3 {
  return [a[0] * s, a[1] * s, a[2] * s];
}
export function dot(a: Vec3, b: Vec3): number {
  return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
}
export function norm(a: Vec3): number {
  return Math.sqrt(dot(a, a));
}
export function unit(a: Vec3): Vec3 {
  const n = norm(a) || 1;
  return mul(a, 1 / n);
}

export function dipoleField(pos: Vec3, origin: Vec3, moment: Vec3): Vec3 {
  const r = sub(pos, origin);
  const rr = norm(r);
  if (rr < 1) return [0, 0, 0];
  const rh = mul(r, 1 / rr);
  const md = dot(moment, rh);
  return mul(sub(mul(rh, 3 * md), moment), 1 / (rr * rr * rr));
}

export function mainMoment(tiltDeg: number): Vec3 {
  const t = (tiltDeg * Math.PI) / 180;
  return [Math.sin(t), 0, Math.cos(t)];
}

export function dipoleEarthField(pos: Vec3, state: DipoleState, includeAnomaly = true): Vec3 {
  const main = dipoleField(
    pos,
    [0, 0, 0],
    mul(mainMoment(state.tiltDeg), B0 * R * R * R * state.strength)
  );
  if (!(includeAnomaly && state.anomalyEnabled)) return main;
  const m = mul(unit([0.25, 0.1, 1]), B0 * R * R * R * 0.16 * state.moment);
  return add(main, dipoleField(pos, [state.ax, state.ay, state.az], m));
}

export const DIPOLE_R_KM = R;
export const DIPOLE_B0_NT = B0;
