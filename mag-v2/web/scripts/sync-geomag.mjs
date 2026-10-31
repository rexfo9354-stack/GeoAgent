/**
 * Bundle src/lib/geomag → public/pp/geomag for geomag_lab.html (ESM).
 * Invoked from predev/prebuild via sync-pp.mjs.
 */
import esbuild from 'esbuild';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const here = path.dirname(fileURLToPath(import.meta.url));
const root = path.resolve(here, '..');
const outDir = path.join(root, 'public/pp/geomag');
fs.mkdirSync(outDir, { recursive: true });

await esbuild.build({
  entryPoints: [path.join(root, 'src/lib/geomag/index.ts')],
  bundle: true,
  format: 'esm',
  platform: 'browser',
  target: ['es2020'],
  outfile: path.join(outDir, 'geomag-engine.js'),
  logLevel: 'info'
});

// Keep raw coeffs text for provenance next to the bundle
const coeffSrc = path.join(root, 'src/lib/geomag/igrf14coeffs.txt');
if (fs.existsSync(coeffSrc)) {
  fs.copyFileSync(coeffSrc, path.join(outDir, 'igrf14coeffs.txt'));
}

// Hefei IGRF-14 grid from IAGA pipeline (optional; skip if not present)
const iagaGrid = path.resolve(root, '../../../参考资料/IAGA/data/processed/hefei_igrf14_grid.csv');
const gridOut = path.join(outDir, 'hefei_igrf14_grid.csv');
if (fs.existsSync(iagaGrid)) {
  fs.copyFileSync(iagaGrid, gridOut);
  console.log('[sync-geomag] copied hefei_igrf14_grid.csv from IAGA pipeline');
} else if (!fs.existsSync(gridOut)) {
  console.warn('[sync-geomag] WARN: hefei_igrf14_grid.csv missing (IAGA path not found)');
}

console.log('[sync-geomag] wrote public/pp/geomag/geomag-engine.js');
