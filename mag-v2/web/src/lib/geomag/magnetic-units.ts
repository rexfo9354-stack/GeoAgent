/** nT / angle helpers and IGRF component conventions (X north, Y east, Z down). */

export function hypot3(x: number, y: number, z: number): number {
  return Math.hypot(x, y, z);
}

export function declinationDeg(x: number, y: number): number {
  return (Math.atan2(y, x) * 180) / Math.PI;
}

export function inclinationDeg(h: number, z: number): number {
  return (Math.atan2(z, h) * 180) / Math.PI;
}

export function fmtNt(n: number, digits = 1): string {
  return n.toLocaleString('en-US', {
    maximumFractionDigits: digits,
    minimumFractionDigits: digits
  });
}

export function fmtDeg(n: number, digits = 2): string {
  return n.toFixed(digits);
}
