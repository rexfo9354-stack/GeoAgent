/**
 * GEOMAG LAB UI + WebGL — uses geomag-engine.js for dipole / IGRF-14.
 */
import {
  computeIgrf,
  toDecimalYear,
  dipoleEarthField,
  mainMoment,
  add,
  sub,
  mul,
  norm,
  unit,
  DIPOLE_R_KM,
  IGRF14_META,
  parseMagCsv,
  correctMainField,
  anomalyStats,
  anomalyToCsv,
  geodeticToCartesianKm
} from './geomag-engine.js';

const $ = (id) => document.getElementById(id);
const R = DIPOLE_R_KM;

const state = {
  model: 'dipole',
  strength: 1,
  tilt: 11,
  seeds: 18,
  moment: 0.35,
  anomalyEnabled: true,
  ax: 1800,
  ay: -700,
  az: 500,
  size: 500,
  showEarth: true,
  showLines: true,
  showVectors: false,
  showDtCloud: true,
  showIgrfGrid: true,
  showGrid: false,
  showAnom: true,
  profileSpan: 2500,
  sx: 6371,
  sy: 0,
  sz: 0,
  igrfLat: 39.9,
  igrfLon: 116.4,
  igrfAlt: 0.05,
  igrfDate: '2025-01-01'
};

let gl, program, buffer;
let earthProg, atmosProg, earthBuf, atmosBuf, starBuf, earthTex;
let earthVertCount = 0;
let atmosVertCount = 0;
let starCount = 0;
let cam = { yaw: 0.55, pitch: 0.22, zoom: 1, panX: 0, panY: 0 };
let drag = null;
let profileData = [];
let lastIgrf = null;
let importedSamples = [];
let anomalyRows = [];
/** Hefei IGRF-14 static grid (from IAGA pipeline CSV). */
let igrfGridRows = [];
let igrfGridMeta = { fMin: 0, fMax: 0, meanF: 0 };
/** Cached IGRF surface vector segments (rebuilt on calculate, not every frame). */
let igrfVectorCache = { lines: [], points: [] };

const VERT = `attribute vec3 aPos; attribute vec3 aColor; uniform mat4 uMVP; uniform float uPointSize; varying vec3 vColor; void main(){gl_Position=uMVP*vec4(aPos,1.0); gl_PointSize=uPointSize; vColor=aColor;}`;
const FRAG = `precision mediump float; varying vec3 vColor; uniform float uAlpha; void main(){gl_FragColor=vec4(vColor,uAlpha);}`;

const EARTH_VERT = `
attribute vec3 aPos;
attribute vec3 aNormal;
attribute vec2 aUv;
uniform mat4 uMVP;
varying vec3 vN;
varying vec3 vW;
varying vec2 vUv;
void main(){
  vN = normalize(aNormal);
  vW = aPos;
  vUv = aUv;
  gl_Position = uMVP * vec4(aPos, 1.0);
}`;

const EARTH_FRAG = `
precision mediump float;
uniform sampler2D uTex;
uniform vec3 uLight;
uniform vec3 uEye;
uniform float uAlpha;
varying vec3 vN;
varying vec3 vW;
varying vec2 vUv;
void main(){
  vec3 N = normalize(vN);
  vec3 L = normalize(uLight);
  vec3 V = normalize(uEye - vW);
  vec3 albedo = texture2D(uTex, vUv).rgb;
  float ocean = step(length(albedo - vec3(0.12, 0.35, 0.55)), 0.42);
  float ndl = max(dot(N, L), 0.0);
  float wrap = ndl * 0.75 + 0.25;
  vec3 H = normalize(L + V);
  float specPow = mix(32.0, 96.0, ocean);
  float spec = pow(max(dot(N, H), 0.0), specPow) * mix(0.12, 0.55, ocean) * ndl;
  float fres = pow(clamp(1.0 - max(dot(N, V), 0.0), 0.0, 1.0), 3.0);
  vec3 ambient = albedo * 0.12;
  vec3 day = albedo * wrap + vec3(0.75, 0.88, 1.0) * spec;
  vec3 night = albedo * vec3(0.05, 0.07, 0.12) + vec3(0.02, 0.04, 0.08);
  float dayAmt = smoothstep(-0.05, 0.42, ndl);
  vec3 col = mix(night, day, dayAmt) + ambient * (1.0 - dayAmt * 0.5);
  col += vec3(0.40, 0.70, 1.0) * fres * 0.22;
  // soft terminator bloom
  col += vec3(1.0, 0.55, 0.25) * exp(-abs(ndl) * 8.0) * 0.08;
  gl_FragColor = vec4(col, uAlpha);
}`;

const ATMOS_VERT = `
attribute vec3 aPos;
uniform mat4 uMVP;
varying vec3 vN;
varying vec3 vW;
void main(){
  vN = normalize(aPos);
  vW = aPos;
  gl_Position = uMVP * vec4(aPos, 1.0);
}`;

const ATMOS_FRAG = `
precision mediump float;
uniform vec3 uEye;
uniform vec3 uLight;
varying vec3 vN;
varying vec3 vW;
void main(){
  vec3 N = normalize(vN);
  vec3 V = normalize(uEye - vW);
  float fres = pow(clamp(1.0 - abs(dot(N, V)), 0.0, 1.0), 2.6);
  float lit = 0.4 + 0.6 * max(dot(N, normalize(uLight)), 0.0);
  vec3 col = mix(vec3(0.15, 0.35, 0.95), vec3(0.55, 0.85, 1.0), fres) * fres * lit;
  gl_FragColor = vec4(col, fres * 0.42);
}`;

function dipoleState() {
  return {
    strength: state.strength,
    tiltDeg: state.tilt,
    anomalyEnabled: state.anomalyEnabled,
    moment: state.moment,
    ax: state.ax,
    ay: state.ay,
    az: state.az
  };
}

function field(pos, includeAnomaly = true) {
  return dipoleEarthField(pos, dipoleState(), includeAnomaly);
}

function fmt(n, d = 0) {
  return Number(n).toLocaleString('en-US', { maximumFractionDigits: d, minimumFractionDigits: d });
}

function compile(type, src) {
  const s = gl.createShader(type);
  gl.shaderSource(s, src);
  gl.compileShader(s);
  if (!gl.getShaderParameter(s, gl.COMPILE_STATUS)) throw Error(gl.getShaderInfoLog(s));
  return s;
}

function linkProgram(vsSrc, fsSrc) {
  const p = gl.createProgram();
  gl.attachShader(p, compile(gl.VERTEX_SHADER, vsSrc));
  gl.attachShader(p, compile(gl.FRAGMENT_SHADER, fsSrc));
  gl.linkProgram(p);
  if (!gl.getProgramParameter(p, gl.LINK_STATUS)) throw Error(gl.getProgramInfoLog(p));
  return p;
}

function hash2(x, y) {
  const s = Math.sin(x * 127.1 + y * 311.7) * 43758.5453;
  return s - Math.floor(s);
}
function noise2(x, y) {
  const xi = Math.floor(x);
  const yi = Math.floor(y);
  const xf = x - xi;
  const yf = y - yi;
  const u = xf * xf * (3 - 2 * xf);
  const v = yf * yf * (3 - 2 * yf);
  const a = hash2(xi, yi);
  const b = hash2(xi + 1, yi);
  const c = hash2(xi, yi + 1);
  const d = hash2(xi + 1, yi + 1);
  return a + (b - a) * u + (c - a) * v + (a - b - c + d) * u * v;
}
function fbm2(x, y) {
  let a = 0;
  let amp = 0.5;
  let f = 1;
  for (let i = 0; i < 5; i++) {
    a += amp * noise2(x * f, y * f);
    f *= 2.05;
    amp *= 0.5;
  }
  return a;
}

/** Procedural equirectangular Earth albedo (ocean / land / ice). */
function buildEarthTexture() {
  const tw = 1024;
  const th = 512;
  const cvs = document.createElement('canvas');
  cvs.width = tw;
  cvs.height = th;
  const ctx = cvs.getContext('2d');
  const img = ctx.createImageData(tw, th);
  const d = img.data;
  // Soft continent seeds (lon, lat, rx, ry, strength) — approximate mass distribution
  const blobs = [
    [-100, 45, 55, 28, 1.1],
    [-60, -10, 25, 35, 0.9],
    [15, 15, 30, 40, 1.0],
    [20, 55, 40, 18, 0.85],
    [80, 45, 50, 22, 1.05],
    [100, 20, 35, 25, 0.95],
    [135, -25, 40, 22, 1.0],
    [35, -20, 25, 30, 0.8]
  ];
  for (let y = 0; y < th; y++) {
    const lat = 90 - (y / (th - 1)) * 180;
    for (let x = 0; x < tw; x++) {
      const lon = (x / (tw - 1)) * 360 - 180;
      let land = 0;
      for (const [cx, cy, rx, ry, s] of blobs) {
        const dx = ((lon - cx + 540) % 360) - 180;
        const dy = lat - cy;
        const e = 1 - (dx * dx) / (rx * rx) - (dy * dy) / (ry * ry);
        if (e > 0) land = Math.max(land, e * s);
      }
      const n = fbm2(lon * 0.045 + 3.1, lat * 0.07 + 1.7);
      land = land * 0.72 + n * 0.55 - 0.22;
      const ice = Math.max(0, (Math.abs(lat) - 62) / 28);
      const i = (y * tw + x) * 4;
      let r;
      let g;
      let b;
      if (ice > 0.15 && land < 0.35) {
        const t = Math.min(1, ice);
        r = 210 + 35 * t;
        g = 225 + 25 * t;
        b = 240;
      } else if (land > 0.28) {
        const elev = Math.min(1, (land - 0.28) * 1.6);
        const arid = fbm2(lon * 0.08, lat * 0.08 + 9);
        if (arid > 0.62 && Math.abs(lat) < 35) {
          r = 168 + 40 * elev;
          g = 140 + 20 * elev;
          b = 95;
        } else {
          r = 52 + 70 * elev;
          g = 95 + 55 * elev;
          b = 48 + 20 * elev;
        }
      } else {
        const deep = 1 - Math.max(0, land + 0.1);
        r = 8 + 18 * deep;
        g = 45 + 55 * (1 - deep * 0.4);
        b = 90 + 70 * (1 - deep * 0.3);
      }
      // Subtle cloud streak
      const cloud = Math.max(0, fbm2(lon * 0.12 + 20, lat * 0.2) - 0.58) * 0.35;
      r = r * (1 - cloud) + 235 * cloud;
      g = g * (1 - cloud) + 240 * cloud;
      b = b * (1 - cloud) + 245 * cloud;
      d[i] = Math.max(0, Math.min(255, r));
      d[i + 1] = Math.max(0, Math.min(255, g));
      d[i + 2] = Math.max(0, Math.min(255, b));
      d[i + 3] = 255;
    }
  }
  ctx.putImageData(img, 0, 0);
  const tex = gl.createTexture();
  gl.bindTexture(gl.TEXTURE_2D, tex);
  gl.pixelStorei(gl.UNPACK_FLIP_Y_WEBGL, 0);
  gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, gl.RGBA, gl.UNSIGNED_BYTE, cvs);
  gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR);
  gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.LINEAR);
  gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE);
  gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE);
  return tex;
}

function buildSphereMesh(radius, latStep, lonStep, out) {
  let n = 0;
  for (let lat = -90; lat < 90; lat += latStep) {
    for (let lon = 0; lon < 360; lon += lonStep) {
      const corners = [
        [lat, lon],
        [lat, lon + lonStep],
        [lat + latStep, lon],
        [lat + latStep, lon + lonStep]
      ].map(([la, lo]) => {
        const p = spherePoint((la * Math.PI) / 180, (lo * Math.PI) / 180, radius);
        const u = lo >= 360 ? 1 : Math.max(0, Math.min(1, lo / 360));
        const v = 1 - (la + 90) / 180;
        const nn = unit(p);
        return { p, n: nn, u, v };
      });
      const tri = [0, 2, 1, 1, 2, 3];
      for (const idx of tri) {
        const c = corners[idx];
        out.push(c.p[0], c.p[1], c.p[2], c.n[0], c.n[1], c.n[2], c.u, c.v);
        n++;
      }
    }
  }
  return n;
}

function buildStarfield(count) {
  const arr = [];
  for (let i = 0; i < count; i++) {
    const z = Math.random() * 2 - 1;
    const a = Math.random() * Math.PI * 2;
    const r = Math.sqrt(Math.max(0, 1 - z * z));
    const dist = R * (8 + Math.random() * 10);
    const p = [r * Math.cos(a) * dist, r * Math.sin(a) * dist, z * dist];
    const b = 0.45 + Math.random() * 0.55;
    const tint = Math.random();
    const c =
      tint > 0.7
        ? [0.7 * b, 0.85 * b, b]
        : tint > 0.4
          ? [b, 0.95 * b, 0.85 * b]
          : [b, b, b];
    addVertex(arr, p, c);
  }
  return arr;
}

function initGlobeMeshes() {
  earthTex = buildEarthTexture();
  const earth = [];
  earthVertCount = buildSphereMesh(R * 0.999, 2.5, 2.5, earth);
  earthBuf = gl.createBuffer();
  gl.bindBuffer(gl.ARRAY_BUFFER, earthBuf);
  gl.bufferData(gl.ARRAY_BUFFER, new Float32Array(earth), gl.STATIC_DRAW);

  const atmos = [];
  atmosVertCount = buildSphereMesh(R * 1.035, 4, 4, atmos);
  // atmos only needs pos (first 3 of stride 8) — pack as pos+dummy to reuse layout, or separate
  const atmosPos = [];
  for (let i = 0; i < atmos.length; i += 8) {
    atmosPos.push(atmos[i], atmos[i + 1], atmos[i + 2]);
  }
  atmosVertCount = atmosPos.length / 3;
  atmosBuf = gl.createBuffer();
  gl.bindBuffer(gl.ARRAY_BUFFER, atmosBuf);
  gl.bufferData(gl.ARRAY_BUFFER, new Float32Array(atmosPos), gl.STATIC_DRAW);

  const stars = buildStarfield(900);
  starCount = stars.length / 6;
  starBuf = gl.createBuffer();
  gl.bindBuffer(gl.ARRAY_BUFFER, starBuf);
  gl.bufferData(gl.ARRAY_BUFFER, new Float32Array(stars), gl.STATIC_DRAW);
}

function initGL() {
  const scene = $('scene');
  gl = scene.getContext('webgl', {
    alpha: false,
    antialias: true,
    preserveDrawingBuffer: true,
    depth: true
  });
  if (!gl) {
    $('footerStatus').textContent = 'WebGL 不可用';
    $('modelStatus').textContent = '当前浏览器不支持 WebGL';
    return false;
  }
  program = linkProgram(VERT, FRAG);
  program.aPos = gl.getAttribLocation(program, 'aPos');
  program.aColor = gl.getAttribLocation(program, 'aColor');
  program.uMVP = gl.getUniformLocation(program, 'uMVP');
  program.uPointSize = gl.getUniformLocation(program, 'uPointSize');
  program.uAlpha = gl.getUniformLocation(program, 'uAlpha');

  earthProg = linkProgram(EARTH_VERT, EARTH_FRAG);
  earthProg.aPos = gl.getAttribLocation(earthProg, 'aPos');
  earthProg.aNormal = gl.getAttribLocation(earthProg, 'aNormal');
  earthProg.aUv = gl.getAttribLocation(earthProg, 'aUv');
  earthProg.uMVP = gl.getUniformLocation(earthProg, 'uMVP');
  earthProg.uTex = gl.getUniformLocation(earthProg, 'uTex');
  earthProg.uLight = gl.getUniformLocation(earthProg, 'uLight');
  earthProg.uEye = gl.getUniformLocation(earthProg, 'uEye');
  earthProg.uAlpha = gl.getUniformLocation(earthProg, 'uAlpha');

  atmosProg = linkProgram(ATMOS_VERT, ATMOS_FRAG);
  atmosProg.aPos = gl.getAttribLocation(atmosProg, 'aPos');
  atmosProg.uMVP = gl.getUniformLocation(atmosProg, 'uMVP');
  atmosProg.uEye = gl.getUniformLocation(atmosProg, 'uEye');
  atmosProg.uLight = gl.getUniformLocation(atmosProg, 'uLight');

  buffer = gl.createBuffer();
  initGlobeMeshes();
  gl.enable(gl.DEPTH_TEST);
  gl.enable(gl.BLEND);
  gl.blendFunc(gl.SRC_ALPHA, gl.ONE_MINUS_SRC_ALPHA);
  return true;
}

function rgb(hex) {
  const h = hex.replace('#', '');
  return [parseInt(h.slice(0, 2), 16) / 255, parseInt(h.slice(2, 4), 16) / 255, parseInt(h.slice(4, 6), 16) / 255];
}
function addVertex(arr, p, c) {
  arr.push(p[0], p[1], p[2], c[0], c[1], c[2]);
}
function line(arr, a, b, c) {
  addVertex(arr, a, c);
  addVertex(arr, b, c);
}
function spherePoint(lat, lon, r) {
  return [r * Math.cos(lat) * Math.cos(lon), r * Math.cos(lat) * Math.sin(lon), r * Math.sin(lat)];
}

/** Diverging color for ΔT (nT): blue (−) → cyan (0) → orange/red (+). */
function colorForDeltaT(dt, absScale) {
  const s = Math.max(absScale, 1);
  const t = Math.max(-1, Math.min(1, dt / s));
  if (t < 0) {
    const u = -t;
    return [0.15 + 0.2 * (1 - u), 0.45 + 0.35 * (1 - u), 0.95];
  }
  return [0.95, 0.55 + 0.25 * (1 - t), 0.2 + 0.35 * (1 - t)];
}

/** Sequential color for main-field F: deep blue (low) → cyan → amber (high). */
function colorForFieldF(f, fMin, fMax) {
  const span = Math.max(1, fMax - fMin);
  const t = Math.max(0, Math.min(1, (f - fMin) / span));
  if (t < 0.5) {
    const u = t * 2;
    return [0.12 + 0.25 * u, 0.35 + 0.45 * u, 0.85 + 0.1 * u];
  }
  const u = (t - 0.5) * 2;
  return [0.37 + 0.58 * u, 0.8 - 0.25 * u, 0.95 - 0.75 * u];
}

/** Parse IAGA unified IGRF grid CSV (point_id + 14 physical columns). */
function parseIgrfGridCsv(text) {
  const lines = String(text || '')
    .replace(/^\uFEFF/, '')
    .trim()
    .split(/\r?\n/);
  if (lines.length < 2) return [];
  const header = lines[0].split(',').map((h) => h.trim());
  const col = (name) => header.indexOf(name);
  const iLat = col('latitude_deg');
  const iLon = col('longitude_deg');
  const iAlt = col('altitude_km');
  const iF = col('F_nT');
  const iId = col('point_id');
  if (iLat < 0 || iLon < 0 || iF < 0) {
    throw new Error('CSV 缺少 latitude_deg / longitude_deg / F_nT');
  }
  const rows = [];
  for (let i = 1; i < lines.length; i++) {
    const parts = lines[i].split(',');
    if (parts.length < header.length) continue;
    const latDeg = Number(parts[iLat]);
    const lonDeg = Number(parts[iLon]);
    const f = Number(parts[iF]);
    if (!Number.isFinite(latDeg) || !Number.isFinite(lonDeg) || !Number.isFinite(f)) continue;
    rows.push({
      pointId: iId >= 0 ? Number(parts[iId]) : i,
      latDeg,
      lonDeg,
      altKm: iAlt >= 0 && Number.isFinite(Number(parts[iAlt])) ? Number(parts[iAlt]) : 0,
      f
    });
  }
  return rows;
}

function refreshIgrfGridStats() {
  const el = $('igrfGridStats');
  if (!el) return;
  if (!igrfGridRows.length) {
    el.textContent = '尚未加载合肥网格';
    return;
  }
  el.textContent = `n=${igrfGridRows.length} · F ${igrfGridMeta.fMin.toFixed(0)}–${igrfGridMeta.fMax.toFixed(0)} nT · mean ${igrfGridMeta.meanF.toFixed(0)} nT · 2025.0`;
}

function frameCameraOnGrid(rows) {
  if (!rows.length) return;
  let lat = 0;
  let lon = 0;
  for (const r of rows) {
    lat += r.latDeg;
    lon += r.lonDeg;
  }
  lat /= rows.length;
  lon /= rows.length;
  cam.yaw = (lon * Math.PI) / 180;
  cam.pitch = Math.max(-1.2, Math.min(1.2, (lat * Math.PI) / 180 * 0.85));
  cam.zoom = 2.4;
  cam.panX = 0;
  cam.panY = 0;
  $('igrfLat').value = String(lat.toFixed(4));
  $('igrfLon').value = String(lon.toFixed(4));
  state.igrfLat = lat;
  state.igrfLon = lon;
}

function applyIgrfGridRows(rows, opts = {}) {
  igrfGridRows = rows;
  let fMin = Infinity;
  let fMax = -Infinity;
  let sum = 0;
  for (const r of rows) {
    fMin = Math.min(fMin, r.f);
    fMax = Math.max(fMax, r.f);
    sum += r.f;
  }
  igrfGridMeta = {
    fMin: Number.isFinite(fMin) ? fMin : 0,
    fMax: Number.isFinite(fMax) ? fMax : 0,
    meanF: rows.length ? sum / rows.length : 0
  };
  refreshIgrfGridStats();
  state.model = 'igrf';
  document.querySelectorAll('[data-model]').forEach((x) =>
    x.classList.toggle('active', x.dataset.model === 'igrf')
  );
  if ($('showIgrfGrid')) $('showIgrfGrid').checked = true;
  state.showIgrfGrid = true;
  if (opts.frame !== false) frameCameraOnGrid(rows);
  calculate();
  toast(`合肥 IGRF 网格：${rows.length} 点已上球（按 F 着色）`);
}

async function loadHefeiIgrfGrid(url) {
  const src = url || './geomag/hefei_igrf14_grid.csv';
  const res = await fetch(src);
  if (!res.ok) throw new Error(`加载失败 HTTP ${res.status}`);
  const text = await res.text();
  const rows = parseIgrfGridCsv(text);
  if (!rows.length) throw new Error('网格 CSV 无有效行');
  applyIgrfGridRows(rows);
}

/** NED → ECEF-ish direction at geodetic lat/lon (matches lab sphere axes). */
function nedToEcefDir(latDeg, lonDeg, xn, ye, zd) {
  const la = (latDeg * Math.PI) / 180;
  const lo = (lonDeg * Math.PI) / 180;
  const cla = Math.cos(la);
  const sla = Math.sin(la);
  const clo = Math.cos(lo);
  const slo = Math.sin(lo);
  const n = [-sla * clo, -sla * slo, cla];
  const e = [-slo, clo, 0];
  const d = [-cla * clo, -cla * slo, -sla];
  return [xn * n[0] + ye * e[0] + zd * d[0], xn * n[1] + ye * e[1] + zd * d[1], xn * n[2] + ye * e[2] + zd * d[2]];
}

function buildGeometry() {
  const lines = [];
  const points = [];
  if (state.showGrid) {
    // Sparse, low-contrast meridians / parallels — don't dominate the globe
    const gridCol = [0.22, 0.38, 0.48];
    for (let lat = -60; lat <= 60; lat += 30) {
      let prev = null;
      for (let lon = 0; lon <= 360; lon += 6) {
        const p = spherePoint((lat * Math.PI) / 180, (lon * Math.PI) / 180, R * 1.002);
        if (prev) line(lines, prev, p, gridCol);
        prev = p;
      }
    }
    for (let lon = 0; lon < 360; lon += 30) {
      let prev = null;
      for (let lat = -80; lat <= 80; lat += 4) {
        const p = spherePoint((lat * Math.PI) / 180, (lon * Math.PI) / 180, R * 1.002);
        if (prev) line(lines, prev, p, gridCol);
        prev = p;
      }
    }
  }
  // Equator accent (subtle)
  for (let i = 0; i < 360; i += 4) {
    line(
      lines,
      spherePoint(0, (i * Math.PI) / 180, R * 1.003),
      spherePoint(0, ((i + 4) * Math.PI) / 180, R * 1.003),
      [0.28, 0.55, 0.62]
    );
  }
  // Streamlines always from dipole preview (documented in UI for IGRF mode)
  if (state.showLines) {
    const axis = unit(mainMoment(state.tilt));
    const u = unit([axis[2], 0, -axis[0]]);
    const v = unit([0, 1, 0]);
    const count = state.seeds;
    for (let i = 0; i < count; i++) {
      const a = (2 * Math.PI * i) / count;
      const start = add(mul(u, R * 1.08 * Math.cos(a)), mul(v, R * 1.08 * Math.sin(a)));
      let path = [start];
      let p = start;
      for (let k = 0; k < 520; k++) {
        const f = field(p, false);
        const dir = unit(f);
        if (norm(dir) < 0.1) break;
        p = add(p, mul(dir, R * 0.018));
        if (norm(p) > R * 2.7 || norm(p) < R * 0.99) break;
        path.push(p);
      }
      p = start;
      const rev = [];
      for (let k = 0; k < 520; k++) {
        const dir = unit(field(p, false));
        p = sub(p, mul(dir, R * 0.018));
        if (norm(p) > R * 2.7 || norm(p) < R * 0.99) break;
        rev.push(p);
      }
      path = rev.reverse().concat(path);
      for (let j = 1; j < path.length; j++) {
        const t = j / path.length;
        const c = [0.55 + 0.2 * t, 0.45 + 0.15 * (1 - t), 0.95];
        line(lines, path[j - 1], path[j], c);
      }
    }
  }
  if (state.showAnom && state.anomalyEnabled && state.model !== 'igrf') {
    const center = [state.ax, state.ay, state.az];
    const rad = Math.max(80, state.size);
    for (let axis = 0; axis < 3; axis++) {
      for (let a = 0; a < 360; a += 5) {
        const t = (a * Math.PI) / 180;
        const t2 = ((a + 5) * Math.PI) / 180;
        let p1, p2;
        if (axis === 0) {
          p1 = [center[0], center[1] + rad * Math.cos(t), center[2] + rad * Math.sin(t)];
          p2 = [center[0], center[1] + rad * Math.cos(t2), center[2] + rad * Math.sin(t2)];
        } else if (axis === 1) {
          p1 = [center[0] + rad * Math.cos(t), center[1], center[2] + rad * Math.sin(t)];
          p2 = [center[0] + rad * Math.cos(t2), center[1], center[2] + rad * Math.sin(t2)];
        } else {
          p1 = [center[0] + rad * Math.cos(t), center[1] + rad * Math.sin(t), center[2]];
          p2 = [center[0] + rad * Math.cos(t2), center[1] + rad * Math.sin(t2), center[2]];
        }
        line(lines, p1, p2, rgb('#ffb45e'));
      }
    }
    line(lines, sub(center, [rad * 1.5, 0, 0]), add(center, [rad * 1.5, 0, 0]), rgb('#ffb45e'));
    line(lines, sub(center, [0, rad * 1.5, 0]), add(center, [0, rad * 1.5, 0]), rgb('#ffb45e'));
    line(lines, sub(center, [0, 0, rad * 1.5]), add(center, [0, 0, rad * 1.5]), rgb('#ffb45e'));
  }
  if (state.showVectors) {
    if (state.model === 'igrf') {
      for (let i = 0; i < igrfVectorCache.lines.length; i++) lines.push(igrfVectorCache.lines[i]);
      for (let i = 0; i < igrfVectorCache.points.length; i++) points.push(igrfVectorCache.points[i]);
    } else {
      for (let lon = 0; lon < 360; lon += 20) {
        const p = spherePoint(0, (lon * Math.PI) / 180, R * 1.04);
        const d = unit(field(p));
        line(lines, p, add(p, mul(d, R * 0.17)), rgb('#55d8e8'));
        addVertex(points, p, rgb('#d7f8ff'));
      }
    }
  }
  // Mark IGRF sample location on globe
  if (state.model === 'igrf') {
    const p0 = geodeticToCartesianKm(state.igrfLat, state.igrfLon, R * 1.02);
    const tip = geodeticToCartesianKm(state.igrfLat, state.igrfLon, R * 1.12);
    const c = rgb('#55d8e8');
    line(lines, p0, tip, c);
    addVertex(points, p0, c);
  }
  // ΔT survey cloud (corrected samples)
  const dtPoints = [];
  if (state.showDtCloud && anomalyRows.length) {
    const absMax = Math.max(
      1,
      ...anomalyRows.map((r) => (Number.isFinite(r.deltaT) ? Math.abs(r.deltaT) : 0))
    );
    for (const row of anomalyRows) {
      if (!Number.isFinite(row.latDeg) || !Number.isFinite(row.lonDeg) || !Number.isFinite(row.deltaT)) continue;
      const elev = R * (1.025 + Math.min(0.08, Math.abs(row.deltaT) / absMax) * 0.06);
      const p = geodeticToCartesianKm(row.latDeg, row.lonDeg, elev);
      addVertex(dtPoints, p, colorForDeltaT(row.deltaT, absMax));
    }
  }
  // Hefei IGRF-14 main-field grid (static CSV)
  const igrfGridPoints = [];
  if (state.showIgrfGrid && igrfGridRows.length) {
    const { fMin, fMax } = igrfGridMeta;
    for (const row of igrfGridRows) {
      const elev = R * (1.018 + Math.min(0.05, Math.max(0, row.altKm) / 2) * 0.02);
      const p = geodeticToCartesianKm(row.latDeg, row.lonDeg, elev);
      addVertex(igrfGridPoints, p, colorForFieldF(row.f, fMin, fMax));
    }
  }
  return { lines, points, dtPoints, igrfGridPoints };
}

function matMul(a, b) {
  const o = new Array(16);
  for (let c = 0; c < 4; c++)
    for (let r = 0; r < 4; r++)
      o[c * 4 + r] = a[r] * b[c * 4] + a[4 + r] * b[c * 4 + 1] + a[8 + r] * b[c * 4 + 2] + a[12 + r] * b[c * 4 + 3];
  return o;
}
function perspective(fovy, aspect, near, far) {
  const f = 1 / Math.tan(fovy / 2);
  const nf = 1 / (near - far);
  return [f / aspect, 0, 0, 0, 0, f, 0, 0, 0, 0, (far + near) * nf, -1, 0, 0, 2 * far * near * nf, 0];
}
function lookAt(eye, center, up) {
  const z = unit(sub(eye, center));
  const x = unit([up[1] * z[2] - up[2] * z[1], up[2] * z[0] - up[0] * z[2], up[0] * z[1] - up[1] * z[0]]);
  const y = [z[1] * x[2] - z[2] * x[1], z[2] * x[0] - z[0] * x[2], z[0] * x[1] - z[1] * x[0]];
  return [x[0], y[0], z[0], 0, x[1], y[1], z[1], 0, x[2], y[2], z[2], 0, -x[0] * eye[0] - x[1] * eye[1] - x[2] * eye[2], -y[0] * eye[0] - y[1] * eye[1] - y[2] * eye[2], -z[0] * eye[0] - z[1] * eye[1] - z[2] * eye[2], 1];
}
function scaleMat(s) {
  return [s, 0, 0, 0, 0, s, 0, 0, 0, 0, s, 0, 0, 0, 0, 1];
}

function uploadDraw(data, mode) {
  if (!data.length) return;
  gl.bindBuffer(gl.ARRAY_BUFFER, buffer);
  gl.bufferData(gl.ARRAY_BUFFER, new Float32Array(data), gl.DYNAMIC_DRAW);
  gl.enableVertexAttribArray(program.aPos);
  gl.vertexAttribPointer(program.aPos, 3, gl.FLOAT, false, 24, 0);
  gl.enableVertexAttribArray(program.aColor);
  gl.vertexAttribPointer(program.aColor, 3, gl.FLOAT, false, 24, 12);
  gl.drawArrays(mode, 0, data.length / 6);
}

/** Keep backing-store size in sync with CSS box (call every frame). */
function ensureCanvasSize() {
  const c = $('scene');
  const rect = c.getBoundingClientRect();
  const dpr = Math.min(devicePixelRatio || 1, 2);
  const w = Math.max(1, Math.floor(rect.width * dpr));
  const h = Math.max(1, Math.floor(rect.height * dpr));
  if (c.width !== w || c.height !== h) {
    c.width = w;
    c.height = h;
  }
  return { w: c.width, h: c.height, cssW: rect.width, cssH: rect.height };
}

function render() {
  if (!gl) return;
  const { w, h } = ensureCanvasSize();
  if (w < 2 || h < 2) return;
  gl.viewport(0, 0, w, h);
  gl.clearColor(0.012, 0.018, 0.035, 1);
  gl.clear(gl.COLOR_BUFFER_BIT | gl.DEPTH_BUFFER_BIT);
  gl.enable(gl.DEPTH_TEST);
  gl.depthMask(true);
  // World units = km (camera & geometry same scale).
  const dist = (R * 3.45) / cam.zoom;
  const eye = [
    Math.cos(cam.pitch) * Math.cos(cam.yaw) * dist + cam.panX,
    Math.cos(cam.pitch) * Math.sin(cam.yaw) * dist + cam.panY,
    Math.sin(cam.pitch) * dist
  ];
  const light = unit([0.72, -0.18, 0.42]);
  const proj = perspective(0.68, w / h, R * 0.05, R * 40);
  const view = lookAt(eye, [cam.panX, cam.panY, 0], [0, 0, 1]);
  const mvp = matMul(proj, view);
  const mvpArr = new Float32Array(mvp);

  // Stars (far background)
  gl.useProgram(program);
  gl.uniformMatrix4fv(program.uMVP, false, mvpArr);
  gl.uniform1f(program.uPointSize, 1.6 * (devicePixelRatio || 1));
  gl.uniform1f(program.uAlpha, 1);
  gl.depthMask(false);
  gl.bindBuffer(gl.ARRAY_BUFFER, starBuf);
  gl.enableVertexAttribArray(program.aPos);
  gl.vertexAttribPointer(program.aPos, 3, gl.FLOAT, false, 24, 0);
  gl.enableVertexAttribArray(program.aColor);
  gl.vertexAttribPointer(program.aColor, 3, gl.FLOAT, false, 24, 12);
  gl.drawArrays(gl.POINTS, 0, starCount);
  gl.depthMask(true);

  if (state.showEarth && earthBuf) {
    gl.useProgram(earthProg);
    gl.uniformMatrix4fv(earthProg.uMVP, false, mvpArr);
    gl.uniform3fv(earthProg.uLight, new Float32Array(light));
    gl.uniform3fv(earthProg.uEye, new Float32Array(eye));
    gl.uniform1f(earthProg.uAlpha, 1);
    gl.activeTexture(gl.TEXTURE0);
    gl.bindTexture(gl.TEXTURE_2D, earthTex);
    gl.uniform1i(earthProg.uTex, 0);
    gl.bindBuffer(gl.ARRAY_BUFFER, earthBuf);
    const stride = 32;
    gl.enableVertexAttribArray(earthProg.aPos);
    gl.vertexAttribPointer(earthProg.aPos, 3, gl.FLOAT, false, stride, 0);
    gl.enableVertexAttribArray(earthProg.aNormal);
    gl.vertexAttribPointer(earthProg.aNormal, 3, gl.FLOAT, false, stride, 12);
    gl.enableVertexAttribArray(earthProg.aUv);
    gl.vertexAttribPointer(earthProg.aUv, 2, gl.FLOAT, false, stride, 24);
    gl.drawArrays(gl.TRIANGLES, 0, earthVertCount);

    // Atmosphere rim (additive)
    gl.depthMask(false);
    gl.blendFunc(gl.SRC_ALPHA, gl.ONE);
    gl.useProgram(atmosProg);
    gl.uniformMatrix4fv(atmosProg.uMVP, false, mvpArr);
    gl.uniform3fv(atmosProg.uEye, new Float32Array(eye));
    gl.uniform3fv(atmosProg.uLight, new Float32Array(light));
    gl.bindBuffer(gl.ARRAY_BUFFER, atmosBuf);
    gl.enableVertexAttribArray(atmosProg.aPos);
    gl.vertexAttribPointer(atmosProg.aPos, 3, gl.FLOAT, false, 12, 0);
    gl.drawArrays(gl.TRIANGLES, 0, atmosVertCount);
    gl.blendFunc(gl.SRC_ALPHA, gl.ONE_MINUS_SRC_ALPHA);
    gl.depthMask(true);
  }

  const g = buildGeometry();
  gl.useProgram(program);
  gl.uniformMatrix4fv(program.uMVP, false, mvpArr);
  gl.uniform1f(program.uPointSize, 6 * (devicePixelRatio || 1));
  gl.uniform1f(program.uAlpha, 0.92);
  // Field overlays: depth-test against globe, no depth write so they layer cleanly
  gl.depthMask(false);
  uploadDraw(g.lines, gl.LINES);
  gl.uniform1f(program.uAlpha, 1);
  if (g.points.length) uploadDraw(g.points, gl.POINTS);
  if (g.igrfGridPoints && g.igrfGridPoints.length) {
    gl.uniform1f(program.uPointSize, 3.2 * (devicePixelRatio || 1));
    gl.uniform1f(program.uAlpha, 0.88);
    uploadDraw(g.igrfGridPoints, gl.POINTS);
  }
  if (g.dtPoints && g.dtPoints.length) {
    gl.uniform1f(program.uPointSize, 11 * (devicePixelRatio || 1));
    gl.uniform1f(program.uAlpha, 1);
    uploadDraw(g.dtPoints, gl.POINTS);
  }
  gl.uniform1f(program.uPointSize, 6 * (devicePixelRatio || 1));
  gl.uniform1f(program.uAlpha, 1);
  gl.depthMask(true);
}

function resize() {
  if (!gl) return;
  ensureCanvasSize();
  render();
}

function drawCanvasChart(canvas, draw) {
  const rect = canvas.getBoundingClientRect();
  const dpr = Math.min(devicePixelRatio || 1, 2);
  canvas.width = Math.max(1, Math.floor(rect.width * dpr));
  canvas.height = Math.max(1, Math.floor(rect.height * dpr));
  const ctx = canvas.getContext('2d');
  ctx.scale(dpr, dpr);
  draw(ctx, rect.width, rect.height);
}

function drawProfile(arr, xLabel) {
  drawCanvasChart($('profileChart'), (ctx, w, h) => {
    ctx.clearRect(0, 0, w, h);
    const pad = { l: 45, r: 12, t: 12, b: 25 };
    const cw = w - pad.l - pad.r;
    const ch = h - pad.t - pad.b;
    const vals = arr.map((d) => d.mag);
    let min = Math.min(...vals);
    let max = Math.max(...vals);
    if (max - min < 1) max = min + 1;
    ctx.strokeStyle = '#24384b';
    ctx.lineWidth = 1;
    ctx.fillStyle = '#8298ad';
    ctx.font = '10px Arial';
    for (let i = 0; i < 5; i++) {
      const y = pad.t + (ch * i) / 4;
      ctx.beginPath();
      ctx.moveTo(pad.l, y);
      ctx.lineTo(w - pad.r, y);
      ctx.stroke();
      const v = max - ((max - min) * i) / 4;
      ctx.fillText((v / 1000).toFixed(1), 3, y + 3);
    }
    ctx.fillText('×10³ nT', 4, 10);
    ctx.fillText(xLabel(arr[0]), pad.l, h - 6);
    ctx.fillText(xLabel(arr[arr.length - 1]), w - 70, h - 6);
    ctx.beginPath();
    arr.forEach((d, i) => {
      const x = pad.l + (cw * i) / (arr.length - 1);
      const y = pad.t + (ch * (max - d.mag)) / (max - min);
      i ? ctx.lineTo(x, y) : ctx.moveTo(x, y);
    });
    ctx.strokeStyle = '#55d8e8';
    ctx.lineWidth = 2;
    ctx.stroke();
    if (arr[0].main != null) {
      ctx.beginPath();
      arr.forEach((d, i) => {
        const x = pad.l + (cw * i) / (arr.length - 1);
        const y = pad.t + (ch * (max - d.main)) / (max - min);
        i ? ctx.lineTo(x, y) : ctx.moveTo(x, y);
      });
      ctx.strokeStyle = '#ffb45e';
      ctx.lineWidth = 1.3;
      ctx.setLineDash([4, 3]);
      ctx.stroke();
      ctx.setLineDash([]);
    }
  });
}

function drawComponentChart(b) {
  drawCanvasChart($('componentChart'), (ctx, w, h) => {
    ctx.clearRect(0, 0, w, h);
    const vals = [b[0], b[1], b[2]];
    const names = ['X', 'Y', 'Z'];
    const colors = ['#55d8e8', '#a28bff', '#ffb45e'];
    const pad = { l: 22, r: 12, t: 15, b: 27 };
    const cw = w - pad.l - pad.r;
    const ch = h - pad.t - pad.b;
    const max = Math.max(...vals.map(Math.abs), 1) * 1.15;
    ctx.strokeStyle = '#24384b';
    for (let i = 0; i < 4; i++) {
      const y = pad.t + (ch * i) / 3;
      ctx.beginPath();
      ctx.moveTo(pad.l, y);
      ctx.lineTo(w - pad.r, y);
      ctx.stroke();
    }
    const bw = Math.min(40, cw / 5);
    const gap = cw / 6;
    vals.forEach((v, i) => {
      const x = pad.l + gap * (i + 1) - bw / 2;
      const barh = (Math.abs(v) / max) * ch;
      const y = v >= 0 ? pad.t + ch - barh : pad.t + ch;
      ctx.fillStyle = colors[i];
      ctx.fillRect(x, y, bw, barh);
      ctx.fillStyle = '#a8bacb';
      ctx.font = '10px Arial';
      ctx.textAlign = 'center';
      ctx.fillText(names[i], x + bw / 2, h - 8);
      ctx.fillText((v / 1000).toFixed(1), x + bw / 2, Math.max(10, y - 4));
    });
    ctx.textAlign = 'left';
    ctx.fillStyle = '#8298ad';
    ctx.fillText('×10³ nT', 2, 10);
  });
}

/** Along-track ΔT chart after main-field correction. */
function drawDeltaTChart() {
  const head = $('profileChartHead');
  const info = $('profileInfo');
  if (!anomalyRows.length) {
    if (head) head.textContent = state.model === 'igrf' ? '沿经度 IGRF 总场剖面' : '沿 X 轴磁场剖面';
    return false;
  }
  if (head) head.textContent = '磁异常 ΔT 沿程';
  const st = anomalyStats(anomalyRows);
  if (info) {
    info.textContent = `n=${st.n} · mean=${st.meanDt.toFixed(1)} · rms=${st.rmsDt.toFixed(1)} nT`;
  }
  drawCanvasChart($('profileChart'), (ctx, w, h) => {
    ctx.clearRect(0, 0, w, h);
    const pad = { l: 48, r: 12, t: 14, b: 26 };
    const cw = w - pad.l - pad.r;
    const ch = h - pad.t - pad.b;
    const vals = anomalyRows.map((r) => r.deltaT).filter(Number.isFinite);
    if (!vals.length) return;
    let min = Math.min(...vals, 0);
    let max = Math.max(...vals, 0);
    if (max - min < 1) {
      max += 1;
      min -= 1;
    }
    ctx.strokeStyle = '#24384b';
    ctx.fillStyle = '#8298ad';
    ctx.font = '10px Arial';
    for (let i = 0; i < 5; i++) {
      const y = pad.t + (ch * i) / 4;
      ctx.beginPath();
      ctx.moveTo(pad.l, y);
      ctx.lineTo(w - pad.r, y);
      ctx.stroke();
      const v = max - ((max - min) * i) / 4;
      ctx.fillText(v.toFixed(0), 2, y + 3);
    }
    // zero line
    const y0 = pad.t + (ch * (max - 0)) / (max - min);
    ctx.strokeStyle = '#3a5568';
    ctx.setLineDash([3, 3]);
    ctx.beginPath();
    ctx.moveTo(pad.l, y0);
    ctx.lineTo(w - pad.r, y0);
    ctx.stroke();
    ctx.setLineDash([]);
    const xs = [];
    const ys = [];
    anomalyRows.forEach((r, i) => {
      if (!Number.isFinite(r.deltaT)) return;
      xs.push(pad.l + (cw * i) / Math.max(1, anomalyRows.length - 1));
      ys.push(pad.t + (ch * (max - r.deltaT)) / (max - min));
    });
    if (xs.length) {
      ctx.beginPath();
      ctx.moveTo(xs[0], y0);
      xs.forEach((x, i) => ctx.lineTo(x, ys[i]));
      ctx.lineTo(xs[xs.length - 1], y0);
      ctx.closePath();
      ctx.fillStyle = 'rgba(255,180,94,0.12)';
      ctx.fill();
      ctx.beginPath();
      xs.forEach((x, i) => (i ? ctx.lineTo(x, ys[i]) : ctx.moveTo(x, ys[i])));
      ctx.strokeStyle = '#ffb45e';
      ctx.lineWidth = 2;
      ctx.stroke();
    }
    ctx.fillStyle = '#8298ad';
    ctx.fillText('nT', 4, 10);
    ctx.fillText('#0', pad.l, h - 6);
    ctx.fillText('#' + (anomalyRows.length - 1), w - 40, h - 6);
  });
  return true;
}

function syncPanels() {
  const igrf = state.model === 'igrf';
  $('igrfPanel').style.display = igrf ? '' : 'none';
  $('dipolePanel').style.display = igrf ? 'none' : '';
  $('anomalyPanel').style.display = igrf ? 'none' : '';
  $('dipoleSample').style.display = igrf ? 'none' : '';
  $('igrfSampleNote').style.display = igrf ? '' : 'none';
  $('enginePill').textContent = igrf ? 'IGRF-14 CONNECTED' : 'DIPOLE PREVIEW';
}

function igrfDecimalYear() {
  const raw = $('igrfDate').value;
  if (!raw) return 2025.0;
  return toDecimalYear(new Date(raw + 'T00:00:00Z'));
}

/** Sparse IGRF NED→ECEF surface arrows (rebuilt on calculate only). */
function rebuildIgrfVectorCache() {
  const lines = [];
  const points = [];
  const date = igrfDecimalYear();
  for (let lat = -60; lat <= 60; lat += 30) {
    for (let lon = -150; lon <= 180; lon += 30) {
      const r = computeIgrf({ latDeg: lat, lonDeg: lon, altKm: 0, date });
      const p = geodeticToCartesianKm(lat, lon, R * 1.03);
      const dir = unit(nedToEcefDir(lat, lon, r.x, r.y, r.z));
      if (norm(dir) < 0.1) continue;
      line(lines, p, add(p, mul(dir, R * 0.14)), rgb('#55d8e8'));
      addVertex(points, p, rgb('#d7f8ff'));
    }
  }
  igrfVectorCache = { lines, points };
}

function buildDipoleProfile() {
  const span = Math.max(100, Math.min(8000, state.profileSpan));
  const n = 81;
  const arr = [];
  for (let i = 0; i < n; i++) {
    const x = state.sx - span + (2 * span * i) / (n - 1);
    const p = [x, state.sy, state.sz];
    const b = field(p);
    arr.push({ x, b, mag: norm(b), main: norm(field(p, false)) });
  }
  profileData = arr;
  drawProfile(arr, (d) => fmt(d.x / 1000, 1) + ' Mm');
  $('profileInfo').textContent = `Z = ${state.sz} km · ${arr.length} 点 · 偶极`;
}

function buildIgrfProfile() {
  const n = 81;
  const arr = [];
  const lat = state.igrfLat;
  const alt = state.igrfAlt;
  const date = igrfDecimalYear();
  for (let i = 0; i < n; i++) {
    const lon = -180 + (360 * i) / (n - 1);
    const r = computeIgrf({ latDeg: lat, lonDeg: lon, altKm: alt, date });
    arr.push({ x: lon, b: [r.x, r.y, r.z], mag: r.f, main: r.f });
  }
  profileData = arr;
  drawProfile(arr, (d) => fmt(d.x, 0) + '°');
  $('profileInfo').textContent = `lat=${lat}° alt=${alt} km · IGRF-14 · ${arr.length} 点`;
}

function calcMetrics() {
  syncPanels();
  if (state.model === 'igrf') {
    const r = computeIgrf({
      latDeg: state.igrfLat,
      lonDeg: state.igrfLon,
      altKm: state.igrfAlt,
      date: igrfDecimalYear()
    });
    lastIgrf = r;
    $('bTotal').innerHTML = fmt(r.f, 1) + '<span class="unit">nT</span>';
    $('bX').innerHTML = fmt(r.x, 1) + '<span class="unit">nT</span>';
    $('bY').innerHTML = fmt(r.y, 1) + '<span class="unit">nT</span>';
    $('bZ').innerHTML = fmt(r.z, 1) + '<span class="unit">nT</span>';
    $('bH').innerHTML = fmt(r.h, 1) + '<span class="unit">nT</span>';
    $('declination').innerHTML = fmt(r.d, 2) + '<span class="unit">°</span>';
    $('inclination').innerHTML = fmt(r.i, 2) + '<span class="unit">°</span>';
    $('topField').textContent = fmt(r.f, 0) + ' nT';
    $('modeBadge').textContent = 'IGRF-14';
    $('sceneMode').textContent = 'IGRF-14 · STREAMLINES=DIPOLE PREVIEW';
    $('modelDescription').textContent =
      '已加载 IGRF-14 官方高斯系数（历元 2025.0 + SV）。数值面板为球谐计算结果；三维磁力线仍为偶极预览。';
    $('modelStatus').textContent = r.meta.extrapolated ? 'IGRF-14（历元外推）' : 'IGRF-14 已计算';
    $('calculationTime').textContent =
      `完成于 ${new Date().toLocaleTimeString()} · epoch ${r.meta.epochUsed.toFixed(3)}`;
    $('validationNote').textContent =
      `F=${fmt(r.f, 1)} nT · ${r.meta.heightDatum} · 地壳异常/人工干扰未包含。`;
    $('modelMeta').textContent =
      `${r.meta.version} · epoch ${r.meta.epochUsed.toFixed(3)} · ${r.meta.heightDatum}`;
    $('scienceWarning').innerHTML =
      '<b>科学性提示</b><br>IGRF-14 主场已接入。模型不含地壳磁性结构与人工磁干扰；结果可用于主场改正演示，不能直接作为导航/测绘权威产品。';
    if (!drawDeltaTChart()) buildIgrfProfile();
    drawComponentChart([r.x, r.y, r.z]);
    render();
    $('footerStatus').textContent =
      anomalyRows.length > 0
        ? `IGRF-14 · ΔT n=${anomalyRows.length} · ${fmt(r.f, 0)} nT`
        : `IGRF-14 · ${fmt(r.f, 0)} nT · ${IGRF14_META.source.includes('ngdc') ? 'NOAA coeffs' : 'coeffs'}`;
    return;
  }

  const p = [state.sx, state.sy, state.sz];
  const b = field(p, state.model === 'anomaly' || state.anomalyEnabled);
  const mag = norm(b);
  const decl = (Math.atan2(b[1], b[0]) * 180) / Math.PI;
  $('bTotal').innerHTML = fmt(mag, 1) + '<span class="unit">nT*</span>';
  $('bX').innerHTML = fmt(b[0], 1) + '<span class="unit">nT</span>';
  $('bY').innerHTML = fmt(b[1], 1) + '<span class="unit">nT</span>';
  $('bZ').innerHTML = fmt(b[2], 1) + '<span class="unit">nT</span>';
  $('bH').innerHTML = '—<span class="unit">nT</span>';
  $('declination').innerHTML = fmt(decl, 2) + '<span class="unit">°*</span>';
  $('inclination').innerHTML = '—<span class="unit">°</span>';
  $('topField').textContent = fmt(mag, 0) + ' nT*';
  $('modeBadge').textContent = state.model === 'anomaly' ? '局部异常叠加' : '偶极子近似';
  $('sceneMode').textContent = state.anomalyEnabled ? 'DIPOLE + ANOMALY' : 'MAIN FIELD';
  $('modelDescription').textContent =
    state.model === 'anomaly'
      ? '显示背景场与局部理想磁偶极子叠加，适合演示异常扰动概念。'
      : '使用倾斜磁偶极子近似地球主磁场。该模型可执行，但不等价于 IGRF/WMM 标准预测。';
  $('modelStatus').textContent = '本地物理近似已计算';
  $('calculationTime').textContent = '完成于 ' + new Date().toLocaleTimeString() + ' · 采样点 1';
  $('validationNote').textContent =
    'B = B主场 + B异常；当前总场 ' + fmt(mag, 1) + ' nT。星号表示理想化模型值。';
  $('modelMeta').textContent = 'dipole-approx-0.1 · geocentric Cartesian km';
  $('scienceWarning').innerHTML =
    '<b>科学性提示</b><br>偶极/异常模式为理想化演示。切换 IGRF-14 后数值面板使用官方系数球谐计算；地壳磁性与人工干扰不在主场模型内。';
  lastIgrf = null;
  if (!drawDeltaTChart()) buildDipoleProfile();
  drawComponentChart(b);
  render();
  $('footerStatus').textContent =
    anomalyRows.length > 0
      ? `ΔT n=${anomalyRows.length} · 偶极预览场线`
      : 'Calculated · ' + fmt(mag, 0) + ' nT · 本地偶极';
}

function updateState() {
  state.strength = +$('mainStrength').value;
  state.tilt = +$('tilt').value;
  state.seeds = +$('fieldLines').value;
  state.moment = +$('anomalyMoment').value;
  state.anomalyEnabled = $('anomalyEnabled').checked;
  state.ax = +$('ax').value || 0;
  state.ay = +$('ay').value || 0;
  state.az = +$('az').value || 0;
  state.size = +$('anomSize').value || 500;
  state.showEarth = $('showEarth').checked;
  state.showLines = $('showLines').checked;
  state.showVectors = $('showVectors').checked;
  state.showDtCloud = $('showDtCloud') ? $('showDtCloud').checked : true;
  state.showIgrfGrid = $('showIgrfGrid') ? $('showIgrfGrid').checked : true;
  state.showGrid = $('showGrid').checked;
  state.showAnom = $('showAnom').checked;
  state.sx = +$('sx').value || 0;
  state.sy = +$('sy').value || 0;
  state.sz = +$('sz').value || 0;
  state.profileSpan = +$('profileSpan').value || 2500;
  state.igrfLat = +$('igrfLat').value;
  state.igrfLon = +$('igrfLon').value;
  state.igrfAlt = +$('igrfAlt').value;
  state.igrfDate = $('igrfDate').value;
  $('mainStrengthOut').textContent = state.strength.toFixed(2) + '×';
  $('tiltOut').textContent = state.tilt.toFixed(1) + '°';
  $('fieldLinesOut').textContent = String(state.seeds);
  $('anomalyMomentOut').textContent = state.moment.toFixed(2) + '×';
}

function calculate() {
  updateState();
  if (state.model === 'igrf' && state.showVectors) rebuildIgrfVectorCache();
  else igrfVectorCache = { lines: [], points: [] };
  calcMetrics();
  toast(
    anomalyRows.length
      ? `已刷新 · ΔT ${anomalyRows.length} 点上球`
      : state.model === 'igrf'
        ? 'IGRF-14 计算完成'
        : '计算完成：已更新三维场景与剖面'
  );
}

function toast(s) {
  const t = $('toast');
  t.textContent = s;
  t.classList.add('show');
  setTimeout(() => t.classList.remove('show'), 1800);
}

function download(name, content, type) {
  const blob = new Blob([content], { type });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = name;
  a.click();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}

document.querySelectorAll('[data-model]').forEach((b) =>
  b.addEventListener('click', () => {
    document.querySelectorAll('[data-model]').forEach((x) => x.classList.remove('active'));
    b.classList.add('active');
    state.model = b.dataset.model;
    if (state.model === 'anomaly') state.anomalyEnabled = true;
    calculate();
  })
);

[
  'mainStrength',
  'tilt',
  'fieldLines',
  'anomalyMoment',
  'anomalyEnabled',
  'ax',
  'ay',
  'az',
  'anomSize',
  'showEarth',
  'showLines',
  'showVectors',
  'showDtCloud',
  'showIgrfGrid',
  'showGrid',
  'showAnom',
  'sx',
  'sy',
  'sz',
  'profileSpan',
  'igrfLat',
  'igrfLon',
  'igrfAlt',
  'igrfDate'
].forEach((id) => $(id).addEventListener('change', calculate));

$('calculateBtn').addEventListener('click', calculate);
$('resetBtn').addEventListener('click', () => {
  cam = { yaw: 0.55, pitch: 0.22, zoom: 1, panX: 0, panY: 0 };
  $('mainStrength').value = 1;
  $('tilt').value = 11;
  $('fieldLines').value = 18;
  $('anomalyMoment').value = 0.35;
  $('anomalyEnabled').checked = true;
  $('ax').value = 1800;
  $('ay').value = -700;
  $('az').value = 500;
  $('anomSize').value = 500;
  $('showEarth').checked = true;
  $('showLines').checked = true;
  $('showVectors').checked = false;
  if ($('showDtCloud')) $('showDtCloud').checked = true;
  $('showGrid').checked = true;
  $('showAnom').checked = true;
  anomalyRows = [];
  importedSamples = [];
  refreshAnomalyStats();
  $('sx').value = 6371;
  $('sy').value = 0;
  $('sz').value = 0;
  $('profileSpan').value = 2500;
  $('igrfLat').value = 39.9;
  $('igrfLon').value = 116.4;
  $('igrfAlt').value = 0.05;
  $('igrfDate').value = '2025-01-01';
  state.model = 'dipole';
  document.querySelectorAll('[data-model]').forEach((x) => x.classList.toggle('active', x.dataset.model === 'dipole'));
  calculate();
});
$('cameraReset').addEventListener('click', () => {
  cam = { yaw: 0.55, pitch: 0.22, zoom: 1, panX: 0, panY: 0 };
  render();
  toast('视角已重置');
});
$('viewXY').addEventListener('click', () => {
  cam.pitch = 1.35;
  cam.yaw = 0;
  document.querySelectorAll('.viewbuttons button').forEach((x) => x.classList.remove('active'));
  $('viewXY').classList.add('active');
  render();
});
$('viewXZ').addEventListener('click', () => {
  cam.pitch = 0.02;
  cam.yaw = 0;
  document.querySelectorAll('.viewbuttons button').forEach((x) => x.classList.remove('active'));
  $('viewXZ').classList.add('active');
  render();
});
$('view3D').addEventListener('click', () => {
  cam.pitch = 0.22;
  cam.yaw = 0.55;
  document.querySelectorAll('.viewbuttons button').forEach((x) => x.classList.remove('active'));
  $('view3D').classList.add('active');
  render();
});

const canvas = $('scene');
canvas.addEventListener('pointerdown', (e) => {
  drag = { x: e.clientX, y: e.clientY, cam: { ...cam }, pan: e.shiftKey };
  canvas.setPointerCapture(e.pointerId);
});
canvas.addEventListener('pointermove', (e) => {
  if (!drag) return;
  const dx = e.clientX - drag.x;
  const dy = e.clientY - drag.y;
  if (drag.pan) {
    cam.panX = drag.cam.panX - (dx * R) / Math.max(canvas.clientWidth, 1) * 2;
    cam.panY = drag.cam.panY + (dy * R) / Math.max(canvas.clientHeight, 1) * 2;
  } else {
    cam.yaw = drag.cam.yaw + dx * 0.008;
    cam.pitch = Math.max(-1.48, Math.min(1.48, drag.cam.pitch + dy * 0.008));
  }
  render();
});
canvas.addEventListener('pointerup', () => (drag = null));
canvas.addEventListener('pointercancel', () => (drag = null));
canvas.addEventListener(
  'wheel',
  (e) => {
    e.preventDefault();
    cam.zoom = Math.max(0.45, Math.min(3.5, cam.zoom * (e.deltaY > 0 ? 0.92 : 1.08)));
    render();
  },
  { passive: false }
);

$('exportCsv').addEventListener('click', () => {
  if (!profileData.length) {
    updateState();
    if (state.model === 'igrf') buildIgrfProfile();
    else buildDipoleProfile();
  }
  const header =
    state.model === 'igrf'
      ? 'lon_deg,bx_nT,by_nT,bz_nT,total_nT,modelVersion,epoch,heightDatum\n'
      : 'x_km,bx_nT,by_nT,bz_nT,total_nT,main_only_nT,modelVersion\n';
  const rows = profileData
    .map((d) => {
      if (state.model === 'igrf') {
        const meta = lastIgrf?.meta;
        return [d.x, d.b[0], d.b[1], d.b[2], d.mag, IGRF14_META.version, meta?.epochUsed ?? '', IGRF14_META.heightDatum]
          .map((v) => (typeof v === 'number' ? v.toFixed(4) : v))
          .join(',');
      }
      return [d.x, d.b[0], d.b[1], d.b[2], d.mag, d.main, 'dipole-approx-0.1']
        .map((v) => (typeof v === 'number' ? Number(v).toFixed(4) : v))
        .join(',');
    })
    .join('\n');
  download('geomag_profile.csv', header + rows, 'text/csv');
  toast('剖面 CSV 已导出');
});

$('saveConfig').addEventListener('click', () => {
  updateState();
  const payload = {
    app: 'GEOMAG LAB',
    version: '0.2.0-igrf14',
    model: state.model,
    parameters: state,
    igrf:
      state.model === 'igrf' && lastIgrf
        ? {
            result: { F: lastIgrf.f, X: lastIgrf.x, Y: lastIgrf.y, Z: lastIgrf.z, H: lastIgrf.h, D: lastIgrf.d, I: lastIgrf.i },
            meta: lastIgrf.meta
          }
        : null,
    scientificStatus:
      state.model === 'igrf'
        ? 'IGRF-14 spherical harmonic main field; crustal/anomaly not included'
        : 'Idealized dipole approximation'
  };
  download('geomag_config.json', JSON.stringify(payload, null, 2), 'application/json');
  toast('配置 JSON 已导出');
});

$('randomAnomaly').addEventListener('click', () => {
  $('ax').value = Math.round((Math.random() - 0.5) * 5000);
  $('ay').value = Math.round((Math.random() - 0.5) * 5000);
  $('az').value = Math.round((Math.random() - 0.5) * 1500);
  $('anomalyMoment').value = (Math.random() * 2 - 1).toFixed(2);
  calculate();
});

function refreshAnomalyStats() {
  const st = anomalyStats(anomalyRows);
  if (!st.n) {
    $('anomalyStats').textContent = importedSamples.length
      ? `已导入 ${importedSamples.length} 点，尚未改正`
      : '尚未导入测点';
    return;
  }
  $('anomalyStats').textContent = `n=${st.n} · mean ΔT=${st.meanDt.toFixed(1)} nT · rms=${st.rmsDt.toFixed(1)} · [${st.minDt.toFixed(1)}, ${st.maxDt.toFixed(1)}]`;
}

function runAnomalyCorrection(samples, frame) {
  importedSamples = samples || importedSamples;
  if (!importedSamples.length) {
    toast('请先导入 CSV 或从业务页拉取测点');
    return;
  }
  const fr = frame || $('frameSelect').value || 'total';
  anomalyRows = correctMainField(importedSamples, {
    frame: fr,
    defaultDate: igrfDecimalYear()
  });
  refreshAnomalyStats();
  // Jump UI to IGRF and first sample; frame globe on survey
  const s0 = importedSamples[0];
  if (s0) {
    $('igrfLat').value = String(s0.latDeg);
    $('igrfLon').value = String(s0.lonDeg);
    $('igrfAlt').value = String(s0.altKm ?? 0);
    state.model = 'igrf';
    document.querySelectorAll('[data-model]').forEach((x) =>
      x.classList.toggle('active', x.dataset.model === 'igrf')
    );
    const mid = anomalyRows[Math.floor(anomalyRows.length / 2)] || s0;
    const lat = mid.latDeg ?? s0.latDeg;
    const lon = mid.lonDeg ?? s0.lonDeg;
    cam.yaw = (lon * Math.PI) / 180;
    cam.pitch = Math.max(-1.2, Math.min(1.2, (lat * Math.PI) / 180 * 0.85));
    cam.zoom = 1.35;
    cam.panX = 0;
    cam.panY = 0;
  }
  calculate();
  toast(`主场改正完成：${anomalyRows.length} 点 · 已上球/曲线`);
}

$('csvFile')?.addEventListener('change', async (e) => {
  const file = e.target.files?.[0];
  if (!file) return;
  const text = await file.text();
  const { samples, warnings } = parseMagCsv(text);
  if (warnings.length) toast(warnings[0]);
  importedSamples = samples;
  anomalyRows = [];
  refreshAnomalyStats();
  if (samples.length) toast(`已导入 ${samples.length} 个测点`);
});

$('runAnomalyBtn')?.addEventListener('click', () => runAnomalyCorrection());

$('loadSampleCsv')?.addEventListener('click', async () => {
  try {
    const res = await fetch('./geomag/sample_mag.csv');
    const text = await res.text();
    const { samples, warnings } = parseMagCsv(text);
    if (warnings.length) toast(warnings[0]);
    importedSamples = samples;
    anomalyRows = [];
    refreshAnomalyStats();
    toast(`示例 CSV：${samples.length} 点`);
  } catch {
    toast('示例 CSV 加载失败');
  }
});

$('exportAnomalyCsv')?.addEventListener('click', () => {
  if (!anomalyRows.length) {
    toast('请先执行主场改正');
    return;
  }
  download('geomag_anomaly_dt.csv', anomalyToCsv(anomalyRows), 'text/csv');
  toast('ΔT CSV 已导出');
});

$('loadHefeiIgrfGrid')?.addEventListener('click', async () => {
  try {
    await loadHefeiIgrfGrid();
  } catch (e) {
    toast(e instanceof Error ? e.message : '合肥网格加载失败');
  }
});

window.addEventListener('message', (ev) => {
  if (ev.origin !== window.location.origin) return;
  const data = ev.data;
  if (!data || data.source !== 'mag-web-geomag-lab') return;
  if (data.type === 'ingest-samples' && Array.isArray(data.samples)) {
    importedSamples = data.samples;
    anomalyRows = [];
    refreshAnomalyStats();
    runAnomalyCorrection(importedSamples, data.frame || 'ned');
  }
  if (data.type === 'load-igrf-grid') {
    loadHefeiIgrfGrid(data.url).catch((e) => toast(e instanceof Error ? e.message : '网格加载失败'));
  }
  if (data.type === 'ingest-igrf-grid' && Array.isArray(data.rows)) {
    applyIgrfGridRows(data.rows, { frame: data.frame !== false });
  }
});

if (initGL()) {
  window.addEventListener('resize', resize);
  const vp = $('viewport');
  if (vp && typeof ResizeObserver !== 'undefined') {
    new ResizeObserver(() => resize()).observe(vp);
  }
  resize();
  calculate();
  requestAnimationFrame(() => {
    resize();
    requestAnimationFrame(resize);
  });
} else {
  $('viewport').insertAdjacentHTML(
    'beforeend',
    '<div class="tag" style="position:absolute;left:20px;top:70px">WebGL 初始化失败。请使用较新的 Chrome、Edge 或 Firefox 浏览器。</div>'
  );
}
