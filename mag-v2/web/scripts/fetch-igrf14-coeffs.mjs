/**
 * Fetch official IGRF-14 coefficient file from NOAA NCEI / IAGA.
 * Primary: https://www.ngdc.noaa.gov/IAGA/vmod/coeffs/igrf14coeffs.txt
 * Fallback: Zenodo IGRF-14 release (same official table).
 *
 * Usage: node scripts/fetch-igrf14-coeffs.mjs
 * Then:  node scripts/gen-igrf14-coeffs.mjs && node scripts/sync-geomag.mjs
 */
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const here = path.dirname(fileURLToPath(import.meta.url));
const out = path.resolve(here, '../src/lib/geomag/igrf14coeffs.txt');

const URLS = [
  'https://www.ngdc.noaa.gov/IAGA/vmod/coeffs/igrf14coeffs.txt',
  'https://zenodo.org/records/14218973/files/igrf14coeffs.txt?download=1'
];

function looksValid(text) {
  return (
    text.includes('14th Generation') &&
    text.includes('2025.0') &&
    /\bg\s+1\s+0\b/.test(text) &&
    text.length > 5000
  );
}

let lastErr = null;
for (const url of URLS) {
  try {
    console.log(`[fetch-igrf14] GET ${url}`);
    const res = await fetch(url, {
      headers: { 'User-Agent': 'mag-web-geomag/1.0 (IGRF-14 coeff sync)' },
      signal: AbortSignal.timeout(90000)
    });
    if (!res.ok) throw new Error(`HTTP ${res.status}`);
    const text = await res.text();
    if (!looksValid(text)) throw new Error('response failed validation');
    fs.mkdirSync(path.dirname(out), { recursive: true });
    fs.writeFileSync(out, text, 'utf8');
    console.log(`[fetch-igrf14] wrote ${out} (${text.length} bytes) from ${url}`);
    process.exit(0);
  } catch (e) {
    lastErr = e;
    console.warn(`[fetch-igrf14] failed: ${e.message || e}`);
  }
}

console.error('[fetch-igrf14] all sources failed', lastErr?.message || lastErr);
process.exit(1);
