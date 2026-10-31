/**
 * Generate SQL seed: UAV-004 mag_raw + imu_gnss aligned for GEOMAG LAB pull.
 */
import { computeIgrf } from '../public/pp/geomag/geomag-engine.js';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const outSql = path.resolve(__dirname, '../../../sql/product/seed_geomag_lab_uav004.sql');

const deviceId = 504;
const tenantId = 1;
const taskId = 1107;
const altM = 85;
// Asia/Shanghai wall times stored in DATETIME; generate via UTC+8 offsets
// 05:00–15:20 CST covers: UI「近 N 小时」+ 误用 UTC 字符串时 end≈07:07 仍有早段点
const start = new Date(Date.UTC(2026, 9, 27, 21, 0, 0)); // 05:00 CST
const end = new Date(Date.UTC(2026, 9, 28, 7, 20, 0)); // 15:20 CST
const stepMs = 60_000;
const lat0 = 39.9042;
const lon0 = 116.4074;

function fmtTs(d) {
  const cst = new Date(d.getTime() + 8 * 3600_000);
  const p = (n, w = 2) => String(n).padStart(w, '0');
  return (
    `${p(cst.getUTCFullYear(), 4)}-${p(cst.getUTCMonth() + 1)}-${p(cst.getUTCDate())} ` +
    `${p(cst.getUTCHours())}:${p(cst.getUTCMinutes())}:${p(cst.getUTCSeconds())}.000`
  );
}

const magRows = [];
const gnssRows = [];
let i = 0;
for (let t = start.getTime(); t <= end.getTime(); t += stepMs, i++) {
  const frac = (t - start.getTime()) / (end.getTime() - start.getTime() || 1);
  const lat = lat0 + frac * 0.045;
  const lon = lon0 + frac * 0.055;
  const date = new Date(t);
  const main = computeIgrf({ latDeg: lat, lonDeg: lon, altKm: altM / 1000, date });
  const mid = 0.55;
  const amp = 160 * Math.exp(-0.5 * ((frac - mid) / 0.08) ** 2);
  const nx = ((Math.sin(i * 12.989) * 43758.5453) % 1) * 3 - 1.5;
  const ny = ((Math.sin(i * 78.233) * 43758.5453) % 1) * 3 - 1.5;
  const nz = ((Math.sin(i * 39.425) * 43758.5453) % 1) * 3 - 1.5;
  const x = +(main.x + nx).toFixed(2);
  const y = +(main.y + ny).toFixed(2);
  const z = +(main.z + amp + nz).toFixed(2);
  const ts = fmtTs(date);
  const tsG = fmtTs(new Date(t + 120));
  magRows.push(
    `(${tenantId},${deviceId},${taskId},'${ts}',${x},${y},${z},0,${lat.toFixed(6)},${lon.toFixed(6)},${altM})`
  );
  gnssRows.push(
    `(${tenantId},${deviceId},${taskId},'${tsG}',${lat.toFixed(6)},${lon.toFixed(6)},${altM},4,${(45 + frac * 30).toFixed(1)})`
  );
}

const lines = [
  '-- GEOMAG LAB: UAV-004 (device_id=504) aligned mag_raw + imu_gnss',
  '-- for GET /mag/stream/mag-frames/magnetic?sn=UAV-004',
  '-- Epoch: 2026-10-28 05:00-15:20 Asia/Shanghai, 1/min, NED nT + mid ~+160 nT Z bump',
  '-- GNSS delayed +120ms (within default toleranceMs=500)',
  'SET NAMES utf8mb4;',
  '',
  "DELETE FROM mag_raw WHERE device_id = 504 AND ts >= '2026-10-28 05:00:00' AND ts <= '2026-10-28 15:30:00';",
  "DELETE FROM imu_gnss WHERE device_id = 504 AND ts >= '2026-10-28 05:00:00' AND ts <= '2026-10-28 15:30:00';",
  '',
  'INSERT INTO mag_raw (tenant_id, device_id, task_id, ts, mag_x, mag_y, mag_z, quality, lat, lon, alt) VALUES',
  magRows.join(',\n') + ';',
  '',
  'INSERT INTO imu_gnss (tenant_id, device_id, task_id, ts, gnss_lat, gnss_lon, gnss_alt, gnss_fix, heading) VALUES',
  gnssRows.join(',\n') + ';',
  '',
  "SELECT 'UAV-004 seed' AS tag,",
  "  (SELECT COUNT(*) FROM mag_raw WHERE device_id=504 AND ts>='2026-10-28 05:00:00') AS mag_n,",
  "  (SELECT COUNT(*) FROM imu_gnss WHERE device_id=504 AND ts>='2026-10-28 05:00:00') AS gnss_n;",
  ''
];

fs.mkdirSync(path.dirname(outSql), { recursive: true });
fs.writeFileSync(outSql, lines.join('\n'), 'utf8');
console.log(`points=${magRows.length} -> ${outSql}`);
