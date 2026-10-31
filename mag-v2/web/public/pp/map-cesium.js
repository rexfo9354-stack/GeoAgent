/* Cesium 3D 视图 · P-11 高度层 extrusion（原型） */
'use strict';

const cesiumRegistry = {};
const CESIUM_LOCAL = '/cesium/';
const CESIUM_CANDIDATE_BASES = [
  '/cesium/',
  '/pp/node_modules/cesium/Build/Cesium/',
  './node_modules/cesium/Build/Cesium/',
];
const CESIUM_PROBE_ASSETS = ['Cesium.js', 'Workers/createGeometry.js'];

function getCesiumBaseUrl() {
  const configured = window.CESIUM_BASE_URL;
  if (configured && configured.indexOf('node_modules') < 0) {
    return configured.endsWith('/') ? configured : configured + '/';
  }
  return '/cesium/';
}

function configureCesium() {
  if (typeof Cesium === 'undefined') return false;
  const base = getCesiumBaseUrl();
  window.CESIUM_BASE_URL = base;
  if (Cesium.buildModuleUrl && typeof Cesium.buildModuleUrl.setBaseUrl === 'function') {
    Cesium.buildModuleUrl.setBaseUrl(window.CESIUM_BASE_URL);
  }
  const token = window.CESIUM_ION_TOKEN
    || (typeof state !== 'undefined' && state.cesiumIonToken)
    || '';
  if (Cesium.Ion && token) Cesium.Ion.defaultAccessToken = token;
  if (typeof state !== 'undefined' && token) state.cesiumIonToken = token;
  return true;
}

let _cesiumReadyPromise = null;

function probeCesiumBaseUrl(done) {
  if (window.__CESIUM_BASE_RESOLVED__) {
    window.CESIUM_BASE_URL = window.__CESIUM_BASE_RESOLVED__;
    configureCesium();
    done(window.__CESIUM_BASE_RESOLVED__);
    return;
  }
  if (typeof fetch !== 'function') {
    window.__CESIUM_BASE_RESOLVED__ = getCesiumBaseUrl();
    configureCesium();
    done(window.__CESIUM_BASE_RESOLVED__);
    return;
  }
  let baseIdx = 0;
  let assetIdx = 0;
  const tryNext = function() {
    if (baseIdx >= CESIUM_CANDIDATE_BASES.length) {
      window.__CESIUM_BASE_RESOLVED__ = getCesiumBaseUrl();
      configureCesium();
      done(window.__CESIUM_BASE_RESOLVED__);
      return;
    }
    const base = CESIUM_CANDIDATE_BASES[baseIdx];
    const asset = CESIUM_PROBE_ASSETS[assetIdx];
    const ctrl = typeof AbortController !== 'undefined' ? new AbortController() : null;
    const timer = ctrl ? setTimeout(function() { try { ctrl.abort(); } catch (e) { /* ignore */ } }, 2500) : null;
    fetch(base + asset, {
      method: 'GET',
      cache: 'no-cache',
      signal: ctrl ? ctrl.signal : undefined,
    }).then(function(res) {
      if (timer) clearTimeout(timer);
      if (res.ok) {
        window.__CESIUM_BASE_RESOLVED__ = base;
        window.CESIUM_BASE_URL = base;
        configureCesium();
        done(base);
        return;
      }
      assetIdx += 1;
      if (assetIdx >= CESIUM_PROBE_ASSETS.length) {
        assetIdx = 0;
        baseIdx += 1;
      }
      tryNext();
    }).catch(function() {
      if (timer) clearTimeout(timer);
      assetIdx += 1;
      if (assetIdx >= CESIUM_PROBE_ASSETS.length) {
        assetIdx = 0;
        baseIdx += 1;
      }
      tryNext();
    });
  };
  tryNext();
}

function loadCesiumGlobal() {
  if (typeof Cesium !== 'undefined') return Promise.resolve(true);
  if (window.__CESIUM_SCRIPT_P__) return window.__CESIUM_SCRIPT_P__;
  window.CESIUM_BASE_URL = '/cesium/';
  window.__CESIUM_SCRIPT_P__ = new Promise(function (resolve) {
    const s = document.createElement('script');
    s.src = '/cesium/Cesium.js';
    s.async = false;
    s.onload = function () { resolve(typeof Cesium !== 'undefined'); };
    s.onerror = function () { resolve(false); };
    document.head.appendChild(s);
  });
  return window.__CESIUM_SCRIPT_P__;
}

function ensureCesiumReady() {
  return loadCesiumGlobal().then(function (ok) {
    if (!ok) return Promise.reject(new Error('Cesium 未加载'));
    return ensureCesiumReadyAfterLoad();
  });
}

function ensureCesiumReadyAfterLoad() {
  if (typeof Cesium === 'undefined') {
    return Promise.reject(new Error('Cesium 未加载'));
  }
  if (window.__CESIUM_BASE_RESOLVED__) {
    configureCesium();
    return Promise.resolve(window.__CESIUM_BASE_RESOLVED__);
  }
  if (!_cesiumReadyPromise) {
    _cesiumReadyPromise = new Promise(function(resolve, reject) {
      probeCesiumBaseUrl(function(base) {
        if (base) resolve(base);
        else reject(new Error('Cesium 资源路径不可用'));
      });
    });
  }
  return _cesiumReadyPromise;
}

function waitForMapContainerSize(containerId, attempt) {
  attempt = attempt || 0;
  const outer = document.getElementById(containerId);
  if (!outer) return Promise.resolve(null);
  const h = outer.clientHeight || outer.offsetHeight || 0;
  const w = outer.clientWidth || outer.offsetWidth || 0;
  if (h > 24 && w > 24) return Promise.resolve(outer);
  if (attempt >= 24) return Promise.resolve(outer);
  return new Promise(function(resolve) {
    requestAnimationFrame(function() {
      waitForMapContainerSize(containerId, attempt + 1).then(resolve);
    });
  });
}

function ensureCesiumContainer(containerId) {
  const outer = document.getElementById(containerId);
  if (!outer) return null;
  if (!outer.style.position || outer.style.position === 'static') outer.style.position = 'relative';
  let el = outer.querySelector(':scope > .cesium-map-inner');
  if (!el) {
    el = document.createElement('div');
    el.className = 'cesium-map-inner';
    el.id = containerId + '-cesium';
    outer.appendChild(el);
  }
  el.style.width = '100%';
  el.style.height = '100%';
  return el;
}

function toggleOlToolbar(containerId, show) {
  const bar = document.getElementById(containerId)?.querySelector('.ol-map-toolbar');
  if (bar) bar.style.display = show ? 'flex' : 'none';
}

function resizeCesiumViewer(containerId) {
  const entry = cesiumRegistry[containerId];
  if (!entry || !entry.viewer) return;
  const outer = document.getElementById(containerId);
  if (outer && entry.target) {
    entry.target.style.width = (outer.clientWidth || 640) + 'px';
    entry.target.style.height = (outer.clientHeight || 480) + 'px';
  }
  try {
    entry.viewer.resize();
    entry.viewer.scene.requestRender();
  } catch (e) { /* ignore */ }
}

function ringToFlat(ring) {
  const out = [];
  ring.forEach(c => { out.push(c[0], c[1]); });
  return out;
}

function lineToHeights(coords, alt) {
  const out = [];
  coords.forEach(c => { out.push(c[0], c[1], alt || 100); });
  return out;
}

function cesiumGisProps(o) {
  return new Cesium.PropertyBag({
    gisCode: o && o.id ? String(o.id) : '',
    backendId: o && o._backendId != null ? Number(o._backendId) : 0,
  });
}

function buildCesiumEntities(viewer, objs, options) {
  options = options || {};
  if (options.clear !== false) viewer.entities.removeAll();
  const added = [];
  objs.forEach(o => {
    if (!o.checked || !o.geometry) return;
    const g = o.geometry;
    const op = o.opacity != null ? o.opacity : 1;
    const props = cesiumGisProps(o);
    if (g.kind === 'polygon') {
      let height = o.altMin != null ? Number(o.altMin) : 0;
      let extruded = o.altMax != null ? Number(o.altMax) : (height + 30);
      if (extruded < height) extruded = height;
      added.push(viewer.entities.add({
        name: o.name + ' 高程标注',
        position: Cesium.Cartesian3.fromDegrees(g.ring[0][0], g.ring[0][1], extruded + 8),
        properties: props,
        label: {
          text: o.name + '  ' + height + '–' + extruded + 'm',
          font: '11px sans-serif',
          fillColor: Cesium.Color.fromCssColorString('#d29922'),
          showBackground: true,
          backgroundColor: Cesium.Color.fromCssColorString('rgba(22,27,34,.85)'),
          disableDepthTestDistance: Number.POSITIVE_INFINITY,
        },
      }));
      const polyColors = {
        restricted_zone: '#f85149', temp_restricted_zone: '#ff5252', flyable_zone: '#00e676',
        em_sensitive_zone: '#b388ff', geo_fence: '#ffc107', flight_level: '#8b949e',
        map_note: '#e6edf3',
      };
      added.push(viewer.entities.add({
        name: o.name,
        properties: props,
        polygon: {
          hierarchy: Cesium.Cartesian3.fromDegreesArray(ringToFlat(g.ring)),
          height: height,
          extrudedHeight: extruded,
          material: Cesium.Color.fromCssColorString(polyColors[o.objType] || o.color || '#58a6ff').withAlpha(
            o.objType === 'flyable_zone' ? 0.2 * op : 0.45 * op
          ),
          outline: true,
          outlineColor: Cesium.Color.fromCssColorString(o.color || '#58a6ff'),
        },
      }));
    } else if (g.kind === 'line') {
      const alt0 = o.altMin != null ? Number(o.altMin) : 50;
      const alt1 = o.altMax != null ? Number(o.altMax) : alt0;
      const low = Math.min(alt0, alt1);
      const high = Math.max(alt0, alt1);
      const widthM = o.widthM != null ? Number(o.widthM) : 0;
      if (widthM > 0) {
        added.push(viewer.entities.add({
          name: o.name,
          properties: props,
          corridor: {
            positions: Cesium.Cartesian3.fromDegreesArray(ringToFlat(g.coords)),
            width: widthM,
            height: low,
            extrudedHeight: high === low ? low + 1 : high,
            material: Cesium.Color.fromCssColorString(o.objType === 'operation_route' ? '#d29922' : '#3fb950').withAlpha(0.35 * op),
            outline: true,
            outlineColor: Cesium.Color.fromCssColorString(o.objType === 'operation_route' ? '#d29922' : '#3fb950'),
          },
        }));
      } else {
        added.push(viewer.entities.add({
          name: o.name,
          properties: props,
          polyline: {
            positions: Cesium.Cartesian3.fromDegreesArrayHeights(lineToHeights(g.coords, (low + high) / 2)),
            width: o.objType === 'operation_route' ? 5 : 3,
            material: Cesium.Color.fromCssColorString(o.objType === 'operation_route' ? '#d29922' : '#3fb950').withAlpha(op),
            clampToGround: false,
            arcType: Cesium.ArcType.NONE,
          },
        }));
      }
    } else if (g.kind === 'point') {
      const h = o.altMax != null ? Number(o.altMax) : 0;
      added.push(viewer.entities.add({
        name: o.name,
        properties: props,
        position: Cesium.Cartesian3.fromDegrees(g.coord[0], g.coord[1], h),
        point: { pixelSize: o.objType === 'map_note' ? 10 : 12, color: Cesium.Color.fromCssColorString(o.objType === 'map_note' ? '#e6edf3' : '#3fb950'), outlineColor: Cesium.Color.WHITE, outlineWidth: 2 },
        label: { text: o.note || o.name, font: '12px sans-serif', pixelOffset: new Cesium.Cartesian2(0, -18), fillColor: Cesium.Color.WHITE, showBackground: true, backgroundColor: Cesium.Color.fromCssColorString('rgba(22,27,34,.8)'), disableDepthTestDistance: Number.POSITIVE_INFINITY },
      }));
      if (g.bufferM) {
        added.push(viewer.entities.add({
          name: o.name + ' 缓冲区',
          position: Cesium.Cartesian3.fromDegrees(g.coord[0], g.coord[1], 0),
          ellipse: {
            semiMajorAxis: g.bufferM,
            semiMinorAxis: g.bufferM,
            material: Cesium.Color.fromCssColorString('#3fb950').withAlpha(0.2 * op),
            outline: true,
            outlineColor: Cesium.Color.fromCssColorString('#3fb950'),
            height: 0,
          },
        }));
      }
    }
  });
  return added;
}

const pendingOlViewSync = {};

/** 各地图 3D 视角默认 OL 缩放级别（与 2D zoom 对齐） */
const CESIUM_DEFAULT_ZOOM = { planMap: 14 };

function getCesiumDefaultZoom(containerId) {
  return CESIUM_DEFAULT_ZOOM[containerId] != null ? CESIUM_DEFAULT_ZOOM[containerId] : 13;
}

function flyToScene(viewer, entities) {
  if (entities && entities.length) {
    viewer.flyTo(entities, {
      duration: 0.8,
      offset: new Cesium.HeadingPitchRange(0, Cesium.Math.toRadians(-40), 12000),
    });
  } else {
    viewer.camera.setView({
      destination: Cesium.Cartesian3.fromDegrees(121.47, 31.23, 12000),
      orientation: { pitch: Cesium.Math.toRadians(-45), heading: 0, roll: 0 },
    });
  }
}

function queueOlViewSync(containerId, viewState) {
  if (viewState) pendingOlViewSync[containerId] = viewState;
}

function olZoomToCameraHeight(zoom, lat, viewportWidthPx) {
  const tileSize = 256;
  const earthCircumference = 40075016.686;
  const resolution = earthCircumference * Math.cos(Cesium.Math.toRadians(lat)) / (tileSize * Math.pow(2, zoom));
  const visibleWidthM = resolution * viewportWidthPx;
  const fovy = Cesium.Math.toRadians(60);
  return Math.max(50, (visibleWidthM / 2) / Math.tan(fovy / 2));
}

function applyOlViewToCesium(viewer, viewState, containerId) {
  if (!viewer || !viewState || !viewState.center) return false;
  const lon = viewState.center[0];
  const lat = viewState.center[1];
  if (viewState.extentLonLat) {
    const e = viewState.extentLonLat;
    viewer.camera.setView({
      destination: Cesium.Rectangle.fromDegrees(
        Math.min(e[0], e[2]), Math.min(e[1], e[3]),
        Math.max(e[0], e[2]), Math.max(e[1], e[3])
      ),
    });
  } else {
    const zoom = viewState.zoom != null ? viewState.zoom : getCesiumDefaultZoom(containerId);
    const width = viewState.width || 512;
    viewer.camera.setView({
      destination: Cesium.Cartesian3.fromDegrees(lon, lat, olZoomToCameraHeight(zoom, lat, width)),
      orientation: {
        heading: 0,
        pitch: Cesium.Math.toRadians(-90),
        roll: 0,
      },
    });
  }
  try { viewer.scene.requestRender(); } catch (err) { /* ignore */ }
  return true;
}

function tryApplyPendingOlViewSync(containerId, viewer) {
  const viewState = pendingOlViewSync[containerId];
  if (!viewState || !viewer) return false;
  delete pendingOlViewSync[containerId];
  return applyOlViewToCesium(viewer, viewState, containerId);
}

function syncCesiumCameraFromOl(containerId) {
  containerId = containerId || 'gisMap';
  const entry = cesiumRegistry[containerId];
  if (!entry || !entry.viewer) return false;
  if (tryApplyPendingOlViewSync(containerId, entry.viewer)) return true;
  if (typeof captureOlViewState === 'function') {
    const live = captureOlViewState(containerId);
    if (live) return applyOlViewToCesium(entry.viewer, live, containerId);
  }
  return false;
}

/** 底图候选（国内优先高德，其次 Esri / OSM） */
const IMAGERY_CANDIDATES = [
  {
    name: '高德卫星',
    factory: function () {
      return new Cesium.UrlTemplateImageryProvider({
        url: 'https://webst0{s}.is.autonavi.com/appmaptile?style=6&x={x}&y={y}&z={z}',
        subdomains: ['1', '2', '3', '4'],
        maximumLevel: 18,
        credit: 'Gaode',
      });
    },
  },
  {
    name: 'Esri 卫星',
    factory: function () {
      return new Cesium.ArcGisMapServerImageryProvider({
        url: 'https://services.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer',
        enablePickFeatures: false,
      });
    },
  },
  {
    name: 'OpenStreetMap',
    factory: function () {
      return new Cesium.UrlTemplateImageryProvider({
        url: 'https://tile.openstreetmap.org/{z}/{x}/{y}.png',
        maximumLevel: 19,
        credit: 'OSM',
      });
    },
  },
];

let _imageryCandidateIdx = 0;
const _terrainByMap = { gisMap: true, replayMap: true, dashMap: true, monitorMap: true, planMap: true };

function getTerrainEnabledFor(containerId) {
  if (typeof state !== 'undefined') {
    if (containerId === 'gisMap') return state.gisTerrain !== false;
    if (containerId === 'replayMap') return state.replayTerrain !== false;
  }
  return _terrainByMap[containerId] !== false;
}

function setTerrainEnabledFor(containerId, enabled) {
  _terrainByMap[containerId] = !!enabled;
  if (typeof state !== 'undefined') {
    if (containerId === 'gisMap') state.gisTerrain = enabled;
    else if (containerId === 'replayMap') state.replayTerrain = enabled;
  }
}

function createImageryProvider() {
  return IMAGERY_CANDIDATES[_imageryCandidateIdx].factory();
}

function getIonToken() {
  return window.CESIUM_ION_TOKEN
    || (typeof state !== 'undefined' && state.cesiumIonToken)
    || '';
}

function getBuildingOpacity() {
  if (typeof state !== 'undefined' && state.gisBuildingOpacity != null) {
    return Math.max(0.1, Math.min(1, Number(state.gisBuildingOpacity)));
  }
  return 0.75;
}

/** 城市建筑白膜 · 3D Tiles 统一白色样式（透明度可调） */
function applyWhiteBuildingStyle(tileset, opacity) {
  if (!tileset || typeof Cesium === 'undefined') return;
  const alpha = opacity != null ? opacity : getBuildingOpacity();
  tileset.style = new Cesium.Cesium3DTileStyle({
    color: 'color("white", ' + alpha + ')',
    show: true,
  });
  if (typeof state !== 'undefined') state.gisBuildingOpacity = alpha;
}

function updateBuildingWhiteOpacity(opacity) {
  const alpha = Math.max(0.1, Math.min(1, Number(opacity)));
  if (typeof state !== 'undefined') state.gisBuildingOpacity = alpha;
  const entry = cesiumRegistry.gisMap;
  if (entry && entry.buildingTileset) {
    applyWhiteBuildingStyle(entry.buildingTileset, alpha);
    entry.viewer.scene.requestRender();
  }
  if (entry && entry.buildingFallbackEntities && entry.buildingFallbackEntities.length) {
    const white = Cesium.Color.WHITE.withAlpha(alpha);
    entry.buildingFallbackEntities.forEach(function(ent) {
      if (ent.rectangle) ent.rectangle.material = white;
    });
    entry.viewer.scene.requestRender();
  }
  const valEl = document.getElementById('gisBuildingOpacityVal');
  const sl = document.getElementById('gisBuildingOpacity');
  if (valEl) valEl.textContent = Math.round(alpha * 100) + '%';
  if (sl) sl.value = Math.round(alpha * 100);
}

async function alignBuildingTilesetToTerrain(viewer, tileset) {
  if (!viewer || !tileset) return;
  const provider = viewer.terrainProvider;
  if (!provider || provider instanceof Cesium.EllipsoidTerrainProvider) return;
  if (!getBuildingTilesetUrl()) return;

  try {
    if (tileset.readyPromise) await tileset.readyPromise;
  } catch (e) { /* ignore */ }

  const center = tileset.boundingSphere.center;
  const carto = Cesium.Cartographic.fromCartesian(center);
  if (!Cesium.sampleTerrainMostDetailed) return;

  try {
    const samples = await Cesium.sampleTerrainMostDetailed(provider, [carto.clone()]);
    const terrainHeight = samples[0].height;
    const ellipsoid = viewer.scene.globe.ellipsoid;
    const ellipsoidSurface = ellipsoid.cartographicToCartesian(
      new Cesium.Cartographic(carto.longitude, carto.latitude, 0)
    );
    const terrainSurface = ellipsoid.cartographicToCartesian(
      new Cesium.Cartographic(carto.longitude, carto.latitude, terrainHeight)
    );
    const translation = Cesium.Cartesian3.subtract(
      terrainSurface,
      ellipsoidSurface,
      new Cesium.Cartesian3()
    );
    if (Cesium.Cartesian3.magnitude(translation) > 0.3) {
      tileset.modelMatrix = Cesium.Matrix4.fromTranslation(translation);
    }
  } catch (e) {
    console.warn('[Cesium] 私有化白膜贴地校正失败', e);
  }
}

function getCesiumViewCenter(viewer) {
  if (viewer && viewer.camera) {
    const carto = viewer.camera.positionCartographic;
    if (carto && Number.isFinite(carto.longitude) && Number.isFinite(carto.latitude)) {
      return [Cesium.Math.toDegrees(carto.longitude), Cesium.Math.toDegrees(carto.latitude)];
    }
  }
  return typeof DEFAULT_CENTER !== 'undefined' ? DEFAULT_CENTER.slice() : [121.47, 31.23];
}

function isGlobalBuildingTileset(tileset) {
  return !!(tileset && tileset.boundingSphere && tileset.boundingSphere.radius > 1e6);
}

function flyToLocalBuildingView(viewer, lon, lat, heightM) {
  if (!viewer || !viewer.camera) return;
  viewer.camera.flyTo({
    destination: Cesium.Cartesian3.fromDegrees(lon, lat, heightM != null ? heightM : 2200),
    orientation: {
      heading: 0,
      pitch: Cesium.Math.toRadians(-48),
      roll: 0,
    },
    duration: 0.85,
  });
}

function recoverCesiumRenderLoop(viewer) {
  if (!viewer) return;
  try {
    if (viewer.cesiumWidget) viewer.cesiumWidget._useDefaultRenderLoop = true;
    if ('useDefaultRenderLoop' in viewer) viewer.useDefaultRenderLoop = true;
    viewer.scene.requestRender();
  } catch (e) { /* ignore */ }
}

async function configureBuildingTileset(viewer, tileset) {
  tileset.modelMatrix = Cesium.Matrix4.IDENTITY.clone();
  applyWhiteBuildingStyle(tileset, getBuildingOpacity());
  /* Ion OSM 为全球数据集，勿对全球 tileset 做贴地校正或强制 depthTest（易触发渲染异常） */
  if (getBuildingTilesetUrl()) {
    viewer.scene.globe.depthTestAgainstTerrain = true;
    await alignBuildingTilesetToTerrain(viewer, tileset);
  }
  viewer.scene.requestRender();
}

function getBuildingTilesetUrl() {
  if (typeof state !== 'undefined' && state.gisBuildingTilesetUrl) return state.gisBuildingTilesetUrl;
  if (window.GIS_BUILDING_TILESET_URL) return window.GIS_BUILDING_TILESET_URL;
  return '';
}

function waitForCesiumEntryReady(containerId, maxMs) {
  maxMs = maxMs || 15000;
  return new Promise(function(resolve, reject) {
    const start = Date.now();
    (function tick() {
      const entry = cesiumRegistry[containerId];
      if (entry && entry.viewer && entry.ready) return resolve(entry);
      if (Date.now() - start > maxMs) {
        return reject(new Error('3D 场景尚未就绪，请稍候再试'));
      }
      requestAnimationFrame(tick);
    })();
  });
}

async function createBuildingTilesetAsync() {
  configureCesium();
  const customUrl = getBuildingTilesetUrl();
  if (customUrl) {
    return Cesium.Cesium3DTileset.fromUrl(customUrl, { enableCollision: false });
  }
  const ionToken = getIonToken();
  if (!ionToken) {
    const err = new Error('NO_ION_TOKEN');
    err.hint = '请在 public/pp/cesium-config.js 配置 window.CESIUM_ION_TOKEN';
    throw err;
  }
  if (Cesium.Ion) Cesium.Ion.defaultAccessToken = ionToken;
  const alpha = getBuildingOpacity();
  if (typeof Cesium.createOsmBuildingsAsync === 'function') {
    try {
      return await Cesium.createOsmBuildingsAsync({
        defaultColor: Cesium.Color.WHITE.withAlpha(alpha),
      });
    } catch (e) {
      console.warn('[Cesium] createOsmBuildingsAsync 失败，尝试 Ion Asset 96188', e);
    }
  }
  if (typeof Cesium.Cesium3DTileset.fromIonAssetId === 'function') {
    const tileset = await Cesium.Cesium3DTileset.fromIonAssetId(96188, { enableCollision: false });
    applyWhiteBuildingStyle(tileset, alpha);
    return tileset;
  }
  const err = new Error('NO_BUILDING_SOURCE');
  err.hint = '配置 CESIUM_ION_TOKEN 或 state.gisBuildingTilesetUrl（私有化 tileset.json）';
  throw err;
}

function removeBuildingFallback(entry) {
  if (!entry || !entry.viewer || !entry.buildingFallbackEntities) return;
  entry.buildingFallbackEntities.forEach(function(ent) {
    try { entry.viewer.entities.remove(ent); } catch (e) { /* ignore */ }
  });
  entry.buildingFallbackEntities = null;
  entry.buildingFallbackMode = false;
}

/** Ion 不可用时：在当前视野中心生成演示白膜体块 */
function addFallbackWhiteBuildings(entry) {
  if (!entry || !entry.viewer) return [];
  removeBuildingFallback(entry);
  const center = getCesiumViewCenter(entry.viewer);
  const alpha = getBuildingOpacity();
  const white = Cesium.Color.WHITE.withAlpha(alpha);
  const offsets = [
    [0, 0], [0.003, 0], [0.0015, 0.002], [-0.0025, 0.001], [0.002, -0.002],
    [-0.001, -0.0025], [0.004, 0.0015], [-0.003, -0.001], [0.0005, 0.003], [0.0025, 0.0025],
  ];
  const entities = offsets.map(function(off, i) {
    const lon = center[0] + off[0];
    const lat = center[1] + off[1];
    const w = 0.00035 + (i % 3) * 0.00008;
    const h = 0.00028 + (i % 4) * 0.00006;
    const height = 25 + (i % 6) * 18;
    return entry.viewer.entities.add({
      name: 'white-building-demo-' + i,
      rectangle: {
        coordinates: Cesium.Rectangle.fromDegrees(lon - w, lat - h, lon + w, lat + h),
        height: 0,
        extrudedHeight: height,
        material: white,
        outline: false,
      },
    });
  });
  entry.buildingFallbackEntities = entities;
  entry.buildingFallbackMode = true;
  return entities;
}

async function flyToBuildingContent(viewer, tileset, entry) {
  if (!viewer) return;
  const center = getCesiumViewCenter(viewer);
  try {
    if (tileset) {
      if (tileset.readyPromise) await tileset.readyPromise;
      /* OSM Buildings 包围球覆盖全球，flyTo(tileset) 会把相机送入地心并卡死交互 */
      if (isGlobalBuildingTileset(tileset)) {
        flyToLocalBuildingView(viewer, center[0], center[1], 2200);
        return;
      }
      const radius = tileset.boundingSphere ? tileset.boundingSphere.radius : 800;
      await viewer.flyTo(tileset, {
        duration: 0.9,
        offset: new Cesium.HeadingPitchRange(0, Cesium.Math.toRadians(-50), Math.max(500, radius * 2.5)),
      });
      return;
    }
    if (entry && entry.buildingFallbackEntities && entry.buildingFallbackEntities.length) {
      await viewer.flyTo(entry.buildingFallbackEntities, {
        duration: 0.85,
        offset: new Cesium.HeadingPitchRange(0, Cesium.Math.toRadians(-45), 650),
      });
      return;
    }
    flyToLocalBuildingView(viewer, center[0], center[1], 2200);
  } catch (e) {
    console.warn('[Cesium] flyTo 白膜失败，回退当前视野', e);
    flyToLocalBuildingView(viewer, center[0], center[1], 2200);
  }
}

function removeBuildingTileset(entry) {
  if (!entry || !entry.viewer) return;
  removeBuildingFallback(entry);
  if (!entry.buildingTileset) return;
  try {
    entry.viewer.scene.primitives.remove(entry.buildingTileset);
    if (entry.buildingTileset.isDestroyed && !entry.buildingTileset.isDestroyed()) {
      entry.buildingTileset.destroy();
    }
  } catch (e) { /* ignore */ }
  entry.buildingTileset = null;
}

async function toggleCesiumBuildingWhite(containerId, enabled) {
  containerId = containerId || 'gisMap';
  let entry;
  try {
    entry = await waitForCesiumEntryReady(containerId);
  } catch (e) {
    entry = cesiumRegistry[containerId];
    if (!entry || !entry.viewer) {
      if (typeof toast === 'function') toast('请先切换到 3D 视图', 'warn');
      return false;
    }
  }
  if (typeof state !== 'undefined') state.gisBuildingWhite = !!enabled;

  removeBuildingTileset(entry);
  document.getElementById('gisBuildingWhiteBtn')?.classList.toggle('active', false);
  document.getElementById('gis3DTilesBtn')?.classList.toggle('active', false);

  if (!enabled) {
    entry.viewer.scene.requestRender();
    if (typeof toast === 'function') toast('建筑白膜已卸载', 'ok');
    return true;
  }

  try {
    configureCesium();
    ensureWgs84ImageryForBuildings(containerId, false);
    if (typeof toast === 'function') toast('正在加载建筑白膜…', 'ok');
    const tileset = await createBuildingTilesetAsync();
    entry.viewer.scene.primitives.add(tileset);
    entry.buildingTileset = tileset;
    await configureBuildingTileset(entry.viewer, tileset);
    await flyToBuildingContent(entry.viewer, tileset, entry);
    document.getElementById('gisBuildingWhiteBtn')?.classList.toggle('active', true);
    document.getElementById('gis3DTilesBtn')?.classList.toggle('active', true);
    if (typeof toast === 'function') toast('建筑白膜已叠加 · Cesium OSM Buildings', 'ok');
    return true;
  } catch (e) {
    console.warn('[Cesium] Ion 白膜加载失败，尝试本地演示白膜', e);
    try {
      addFallbackWhiteBuildings(entry);
      await flyToBuildingContent(entry.viewer, null, entry);
      document.getElementById('gisBuildingWhiteBtn')?.classList.toggle('active', true);
      document.getElementById('gis3DTilesBtn')?.classList.toggle('active', true);
      if (typeof toast === 'function') {
        toast('已加载演示白膜（Ion/OSM 不可用：' + (e.hint || e.message || '网络或 Token') + '）', 'warn');
      }
      return true;
    } catch (e2) {
      console.warn('[Cesium] 演示白膜也失败', e2);
      if (typeof state !== 'undefined') state.gisBuildingWhite = false;
      if (typeof toast === 'function') {
        toast('建筑白膜加载失败：' + (e.hint || e.message || '请检查 cesium-config.js 与网络'), 'err');
      }
      return false;
    }
  } finally {
    recoverCesiumRenderLoop(entry.viewer);
    try { entry.viewer.scene.requestRender(); } catch (e) { /* ignore */ }
  }
}

/** 关闭地球昼夜明暗，保持统一白天光照（地形/影像均不受太阳位置影响） */
function applyUniformGlobeLighting(viewer) {
  if (!viewer || !viewer.scene || !viewer.scene.globe) return;
  viewer.scene.globe.enableLighting = false;
  if (typeof Cesium !== 'undefined') {
    if ('dynamicAtmosphereLighting' in viewer.scene.globe) {
      viewer.scene.globe.dynamicAtmosphereLighting = false;
    }
    if ('dynamicAtmosphereLightingFromSun' in viewer.scene.globe) {
      viewer.scene.globe.dynamicAtmosphereLightingFromSun = false;
    }
    if (viewer.scene.light && Cesium.DirectionalLight) {
      viewer.scene.light = new Cesium.DirectionalLight({
        direction: new Cesium.Cartesian3(0.2, 0.5, -0.85),
        color: Cesium.Color.WHITE,
        intensity: 2.0,
      });
    }
  }
}

async function createTerrainProvider(containerId) {
  const ionToken = getIonToken();
  if (ionToken && typeof Cesium.createWorldTerrainAsync === 'function') {
    try {
      if (Cesium.Ion) Cesium.Ion.defaultAccessToken = ionToken;
      return await Cesium.createWorldTerrainAsync({ requestVertexNormals: true });
    } catch (e) {
      console.warn('[Cesium] Ion World Terrain 不可用，回退 ArcGIS', e);
    }
  }
  if (typeof Cesium.ArcGISTiledElevationTerrainProvider !== 'undefined'
    && Cesium.ArcGISTiledElevationTerrainProvider.fromUrl) {
    try {
      return await Cesium.ArcGISTiledElevationTerrainProvider.fromUrl(
        'https://elevation3d.arcgis.com/arcgis/rest/services/WorldElevation3D/Terrain3D/ImageServer'
      );
    } catch (e) {
      console.warn('[Cesium] ArcGIS 地形不可用', e);
    }
  }
  return new Cesium.EllipsoidTerrainProvider();
}

async function applyTerrainProvider(viewer, enabled, silent, containerId) {
  if (!viewer) return false;
  if (containerId) setTerrainEnabledFor(containerId, enabled);
  try {
    if (enabled) {
      const provider = await createTerrainProvider(containerId);
      viewer.terrainProvider = provider;
      viewer.scene.globe.depthTestAgainstTerrain = true;
      applyUniformGlobeLighting(viewer);
      if (!(provider instanceof Cesium.EllipsoidTerrainProvider)) {
        const terrainLabel = containerId === 'gisMap' && getIonToken()
          ? 'Cesium Ion World Terrain（白膜贴地）'
          : 'ArcGIS WorldElevation3D';
        if (!silent && typeof toast === 'function') toast('地形高程已开启 · ' + terrainLabel, 'ok');
        const entry = containerId && cesiumRegistry[containerId];
        if (entry && entry.buildingTileset) {
          entry.buildingTileset.modelMatrix = Cesium.Matrix4.IDENTITY.clone();
          await alignBuildingTilesetToTerrain(viewer, entry.buildingTileset);
        }
        return true;
      }
      if (!silent && typeof toast === 'function') toast('地形服务不可用，使用近似高程', 'warn');
    } else {
      viewer.terrainProvider = new Cesium.EllipsoidTerrainProvider();
      viewer.scene.globe.depthTestAgainstTerrain = false;
      applyUniformGlobeLighting(viewer);
      if (!silent && typeof toast === 'function') toast('地形高程已关闭', 'ok');
    }
    viewer.scene.requestRender();
  } catch (e) {
    console.warn('[Cesium] 地形切换失败', e);
    viewer.terrainProvider = new Cesium.EllipsoidTerrainProvider();
    viewer.scene.globe.depthTestAgainstTerrain = false;
  }
  return !!enabled;
}

function applyCesiumTerrainFor(containerId, enabled, silent) {
  containerId = containerId || 'gisMap';
  const entry = cesiumRegistry[containerId];
  if (!entry || !entry.viewer) return Promise.resolve(false);
  setTerrainEnabledFor(containerId, enabled);
  return applyTerrainProvider(entry.viewer, enabled, silent, containerId).then(function() {
    if (containerId === 'gisMap') {
      document.getElementById('gisTerrainBtn')?.classList.toggle('active', enabled);
    } else if (containerId === 'replayMap') {
      document.getElementById('replayTerrainBtn')?.classList.toggle('active', enabled);
    } else {
      document.getElementById(containerId + 'TerrainBtn')?.classList.toggle('active', enabled);
    }
    return enabled;
  });
}

function ensureCesiumElevHud(containerId) {
  const outer = document.getElementById(containerId);
  if (!outer) return null;
  let el = outer.querySelector('.cesium-elev-hud');
  if (!el) {
    el = document.createElement('div');
    el.className = 'cesium-elev-hud';
    el.textContent = '高程 —';
    outer.appendChild(el);
  }
  return el;
}

function setupCesiumElevationHud(viewer, containerId) {
  const entry = cesiumRegistry[containerId];
  if (!entry || entry.elevHandler) return;
  const hud = ensureCesiumElevHud(containerId);
  if (!hud) return;

  const handler = new Cesium.ScreenSpaceEventHandler(viewer.scene.canvas);
  let sampleToken = 0;

  handler.setInputAction(function(movement) {
    const ray = viewer.camera.getPickRay(movement.endPosition);
    const cartesian = viewer.scene.globe.pick(ray, viewer.scene);
    if (!cartesian) {
      hud.textContent = '高程 — · 移动鼠标查看';
      return;
    }
    const carto = Cesium.Cartographic.fromCartesian(cartesian);
    const lon = Cesium.Math.toDegrees(carto.longitude).toFixed(4);
    const lat = Cesium.Math.toDegrees(carto.latitude).toFixed(4);
    const pickedH = carto.height;
    hud.textContent = lon + '°E ' + lat + '°N · 海拔 ' + pickedH.toFixed(1) + 'm · 采样中…';

    const token = ++sampleToken;
    const provider = viewer.terrainProvider;
    const hasRealTerrain = provider && !(provider instanceof Cesium.EllipsoidTerrainProvider);

    if (hasRealTerrain && Cesium.sampleTerrainMostDetailed) {
      Cesium.sampleTerrainMostDetailed(provider, [carto.clone()]).then(function(updated) {
        if (token !== sampleToken) return;
        const terrainH = updated[0].height;
        const agl = pickedH - terrainH;
        hud.textContent = lon + '°E ' + lat + '°N · 地形 ' + terrainH.toFixed(1) + 'm · 海拔 ' + pickedH.toFixed(1) + 'm'
          + (Math.abs(agl) > 0.5 ? ' · 离地 ' + agl.toFixed(1) + 'm' : '');
      }).catch(function() {
        if (token === sampleToken) hud.textContent = lon + '°E ' + lat + '°N · 海拔 ' + pickedH.toFixed(1) + 'm';
      });
      return;
    }

    Cesium.ApproximateTerrainHeights.initialize().then(function() {
      if (token !== sampleToken) return;
      const rect = Cesium.Rectangle.fromDegrees(
        Cesium.Math.toDegrees(carto.longitude) - 0.02,
        Cesium.Math.toDegrees(carto.latitude) - 0.02,
        Cesium.Math.toDegrees(carto.longitude) + 0.02,
        Cesium.Math.toDegrees(carto.latitude) + 0.02
      );
      const mm = Cesium.ApproximateTerrainHeights.getMinimumMaximumHeights(rect);
      const approx = (mm.minimumTerrainHeight + mm.maximumTerrainHeight) / 2;
      hud.textContent = lon + '°E ' + lat + '°N · 地形≈' + approx.toFixed(0) + 'm · 海拔 ' + pickedH.toFixed(1) + 'm';
    }).catch(function() {
      if (token === sampleToken) hud.textContent = lon + '°E ' + lat + '°N · 海拔 ' + pickedH.toFixed(1) + 'm';
    });
  }, Cesium.ScreenSpaceEventType.MOUSE_MOVE);

  entry.elevHandler = handler;
  entry.elevHud = hud;
}

function toggleCesiumTerrain(containerId, enabled) {
  containerId = containerId || 'gisMap';
  const entry = cesiumRegistry[containerId];
  if (!entry || !entry.viewer) {
    if (typeof toast === 'function') toast('请先进入 3D 视图', 'warn');
    return;
  }
  applyCesiumTerrainFor(containerId, enabled);
}

function isCesiumTerrainEnabled(containerId) {
  return getTerrainEnabledFor(containerId || 'gisMap');
}

/** 高德为 GCJ-02，与 Ion OSM（WGS84）可能有数百米偏移；不强制切底图以免 Esri 加载失败导致灰屏 */
function ensureWgs84ImageryForBuildings(containerId, silent) {
  containerId = containerId || 'gisMap';
  if (_imageryCandidateIdx === 0 && !silent && typeof toast === 'function') {
    toast('提示：高德底图与白膜(WGS84)可能有偏移，可点「底图」切换 Esri', 'warn');
  }
  return false;
}

function applyImageryProvider(viewer, idx, silent) {
  if (!viewer || idx < 0 || idx >= IMAGERY_CANDIDATES.length) return;
  _imageryCandidateIdx = idx;
  const candidate = IMAGERY_CANDIDATES[idx];
  try {
    viewer.imageryLayers.removeAll();
    const layer = viewer.imageryLayers.addImageryProvider(candidate.factory());
    layer.alpha = 1;
    console.log('[Cesium] 底图 →', candidate.name);
    if (!silent && typeof toast === 'function') toast('3D 底图：' + candidate.name, 'ok');
    viewer.scene.requestRender();

    const provider = layer.imageryProvider;
    if (provider && provider.errorEvent && !layer._errorHooked) {
      layer._errorHooked = true;
      provider.errorEvent.addEventListener(function () {
        if (_imageryCandidateIdx < IMAGERY_CANDIDATES.length - 1) {
          console.warn('[Cesium] 底图加载失败，尝试备用源');
          applyImageryProvider(viewer, _imageryCandidateIdx + 1);
        }
      });
    }
  } catch (e) {
    console.warn('[Cesium] 底图切换失败:', candidate.name, e);
    if (idx < IMAGERY_CANDIDATES.length - 1) applyImageryProvider(viewer, idx + 1, silent);
  }
}

function cycleImageryProvider(containerId) {
  containerId = containerId || 'gisMap';
  const entry = cesiumRegistry[containerId];
  if (!entry) return;
  const next = (_imageryCandidateIdx + 1) % IMAGERY_CANDIDATES.length;
  applyImageryProvider(entry.viewer, next);
}

function whenImageryReady(viewer) {
  const layer = viewer.imageryLayers.get(0);
  const provider = layer && layer.imageryProvider;
  if (provider && provider.readyPromise) return provider.readyPromise;
  return Promise.resolve();
}

function scheduleCesiumSceneLoad(containerId) {
  const entry = cesiumRegistry[containerId];
  if (!entry) return;
  if (entry.loading) {
    if (!entry._loadWatchdog) {
      entry._loadWatchdog = setTimeout(function() {
        if (cesiumRegistry[containerId] && cesiumRegistry[containerId].loading) {
          cesiumRegistry[containerId].loading = false;
          scheduleCesiumSceneLoad(containerId);
        }
      }, 8000);
    }
    return;
  }
  entry.loading = true;

  whenImageryReady(entry.viewer).then(function() {
    if (!cesiumRegistry[containerId]) return;
    let entities = [];
    try {
      entities = typeof resolveCesiumScene === 'function'
        ? resolveCesiumScene(containerId, entry.viewer)
        : buildCesiumEntities(entry.viewer, typeof getVisibleMapGisObjects === 'function' ? getVisibleMapGisObjects() : (typeof filterGisObjects === 'function' ? filterGisObjects() : []));
    } catch (err) {
      console.error('[Cesium] 场景构建失败:', containerId, err);
      if (typeof toast === 'function') toast('3D 场景构建失败：' + (err.message || err), 'warn');
    }
    if (!tryApplyPendingOlViewSync(containerId, entry.viewer)) {
      const defZoom = getCesiumDefaultZoom(containerId);
      const center = typeof DEFAULT_CENTER !== 'undefined' ? DEFAULT_CENTER : [121.47, 31.23];
      const size = entry.viewer.canvas;
      const applied = applyOlViewToCesium(entry.viewer, {
        center: center,
        zoom: defZoom,
        width: size ? size.clientWidth : 512,
        height: size ? size.clientHeight : 512,
      }, containerId);
      if (!applied) flyToScene(entry.viewer, entities);
    }
    entry.ready = true;
    resizeCesiumViewer(containerId);
    requestAnimationFrame(function() { resizeCesiumViewer(containerId); });
  }).catch(function(err) {
    console.error('Cesium 影像加载失败:', err);
    if (typeof toast === 'function') toast('3D 影像加载失败，请检查网络', 'warn');
  }).finally(function() {
    if (cesiumRegistry[containerId]) {
      cesiumRegistry[containerId].loading = false;
      if (cesiumRegistry[containerId]._loadWatchdog) {
        clearTimeout(cesiumRegistry[containerId]._loadWatchdog);
        cesiumRegistry[containerId]._loadWatchdog = null;
      }
    }
  });
}

function initCesiumMap(containerId) {
  if (location.protocol === 'file:') {
    const msg = '请通过 HTTP 启动（双击 start.bat 或 npm start）';
    if (typeof toast === 'function') toast(msg, 'warn');
    return null;
  }
  if (typeof Cesium === 'undefined') {
    loadCesiumGlobal().then(function (ok) {
      if (ok) initCesiumMap(containerId);
      else if (typeof toast === 'function') toast('Cesium 资源未就绪（/cesium/）', 'warn');
    });
    return null;
  }
  if (!configureCesium()) return null;

  const target = ensureCesiumContainer(containerId);
  if (!target) return null;

  if (cesiumRegistry[containerId]) {
    const existing = cesiumRegistry[containerId];
    if (existing.loading && existing._loadStarted && (Date.now() - existing._loadStarted > 10000)) {
      existing.loading = false;
    }
    resizeCesiumViewer(containerId);
    applyUniformGlobeLighting(existing.viewer);
    if (!existing.ready) scheduleCesiumSceneLoad(containerId);
    applyCesiumTerrainFor(containerId, getTerrainEnabledFor(containerId), true);
    return existing;
  }

  try {
    const creditEl = document.createElement('div');
    creditEl.style.display = 'none';

    const viewer = new Cesium.Viewer(target, {
      animation: false,
      timeline: false,
      geocoder: false,
      homeButton: false,
      sceneModePicker: false,
      baseLayerPicker: false,
      navigationHelpButton: false,
      fullscreenButton: false,
      infoBox: false,
      selectionIndicator: false,
      scene3DOnly: true,
      /* 关键：直接传入 imageryProvider，避免 baseLayer:false 导致 getDerivedResource 崩溃 */
      imageryProvider: createImageryProvider(),
      terrainProvider: new Cesium.EllipsoidTerrainProvider(),
      creditContainer: creditEl,
      contextOptions: { webgl: { alpha: false } },
      /* 禁用 Cesium 内置 HTML 错误弹层；勿将 showErrorPanel 赋值为 false（其为方法，会导致 render 报错） */
      showRenderLoopErrors: false,
    });

    viewer.scene.globe.show = true;
    applyUniformGlobeLighting(viewer);
    viewer.scene.globe.baseColor = Cesium.Color.fromCssColorString('#2a3544');
    viewer.scene.skyAtmosphere.show = true;
    viewer.scene.backgroundColor = Cesium.Color.fromCssColorString('#0a0e14');
    viewer.scene.fog.enabled = true;
    viewer.scene.fog.density = 0.00008;

    const entry = { viewer: viewer, containerId: containerId, target: target, ready: false, loading: false, _loadStarted: Date.now() };
    cesiumRegistry[containerId] = entry;

    setupCesiumElevationHud(viewer, containerId);

    /* 初始化后再次应用底图（确保 layer 有效），失败自动 fallback */
    applyImageryProvider(viewer, _imageryCandidateIdx, true);

    const terrainOn = getTerrainEnabledFor(containerId);
    applyTerrainProvider(viewer, terrainOn, true, containerId);

    scheduleCesiumSceneLoad(containerId);
    setTimeout(function() { resizeCesiumViewer(containerId); }, 100);
    setTimeout(function() { resizeCesiumViewer(containerId); }, 400);

    return entry;
  } catch (err) {
    console.error('Cesium 初始化失败:', err);
    if (typeof toast === 'function') toast('3D 初始化失败：' + (err.message || err), 'warn');
    return null;
  }
}

function cesiumDrawParent(containerId) {
  const container = document.getElementById(containerId);
  return (container && container.closest('.map-box')) || container;
}

function setCesiumDrawBarVisible(containerId, show) {
  const parent = cesiumDrawParent(containerId);
  const bar = parent && parent.querySelector('.cesium-draw-toolbar');
  if (bar) bar.style.display = show ? 'flex' : 'none';
}

function clearCesiumSketch(entry) {
  if (entry && entry.sketchEntity) {
    try { entry.viewer.entities.remove(entry.sketchEntity); } catch (e) { /* ignore */ }
    entry.sketchEntity = null;
  }
  if (entry) entry.sketch = [];
}

function redrawCesiumSketch(entry) {
  if (!entry || !entry.viewer) return;
  if (entry.sketchEntity) entry.viewer.entities.remove(entry.sketchEntity);
  entry.sketchEntity = null;
  const pts = entry.sketch || [];
  if (!pts.length) return;
  const mode = entry.drawMode;
  if (mode === 'line' || mode === 'redraw' && entry.redrawKind === 'line') {
    entry.sketchEntity = entry.viewer.entities.add({
      polyline: {
        positions: Cesium.Cartesian3.fromDegreesArrayHeights(lineToHeights(pts, 80)),
        width: 3,
        material: Cesium.Color.fromCssColorString('#00d4ff'),
      },
    });
  } else if (pts.length >= 2) {
    const ring = pts.concat([pts[0]]);
    entry.sketchEntity = entry.viewer.entities.add({
      polygon: {
        hierarchy: Cesium.Cartesian3.fromDegreesArray(ringToFlat(ring)),
        material: Cesium.Color.fromCssColorString('#00d4ff').withAlpha(0.25),
        height: 40,
      },
    });
  }
}

function gisCodeFromPick(picked) {
  const ent = picked && picked.id;
  if (!ent || !ent.properties || !ent.properties.gisCode) return '';
  try { return ent.properties.gisCode.getValue(Cesium.JulianDate.now()) || ''; }
  catch (e) { return ''; }
}

async function commitCesiumSketch(containerId, kind, coords) {
  const entry = cesiumRegistry[containerId];
  clearCesiumSketch(entry);
  if (!window.MagApi) {
    if (typeof toast === 'function') toast('入库接口未就绪', 'warn');
    return;
  }
  const geometry = kind === 'line'
    ? { kind: 'line', coords: coords }
    : kind === 'poly'
      ? { kind: 'polygon', ring: coords.concat([coords[0]]) }
      : { kind: 'point', coord: coords[0] };
  const redraw = entry && entry.drawMode === 'redraw';
  const target = redraw && typeof drawTargetObject === 'function' ? drawTargetObject() : null;
  try {
    if (redraw) {
      if (!target || !target._backendId) {
        if (typeof toast === 'function') toast('请先在平移模式下点选已入库对象，再重绘', 'warn');
        return;
      }
      target.geometry = geometry;
      await MagApi.saveSpatial(target);
      if (typeof toast === 'function') toast('几何已入库：' + target.name);
    } else {
      await MagApi.createSpatialFromDraw(kind, geometry);
      if (typeof toast === 'function') toast('已写入数据库');
    }
    if (typeof MagApi.loadBackendGis === 'function') await MagApi.loadBackendGis();
    refreshCesiumScene(containerId);
    if (typeof drawMap === 'function') drawMap('gisMap', { editable: true, showConflict: true });
    if (typeof renderGisTree === 'function') renderGisTree();
  } catch (e) {
    if (e && e.code === 'cancel') {
      if (typeof toast === 'function') toast('已取消，未入库');
      return;
    }
    if (typeof toast === 'function') toast('入库失败：' + ((e && e.message) || e), 'warn');
  }
}

async function deleteCesiumObject(code) {
  if (!code || typeof GIS_OBJECTS === 'undefined' || !window.MagApi) return;
  const o = GIS_OBJECTS.find(function(x) { return x.id === code; });
  if (!o || !o._backendId) {
    if (typeof toast === 'function') toast('该对象没有库内编号', 'warn');
    return;
  }
  if (!window.confirm('从数据库删除「' + o.name + '」？')) return;
  try {
    await MagApi.deleteSpatial(o);
    if (typeof toast === 'function') toast('已从数据库删除 ' + o.name, 'warn');
    if (typeof MagApi.loadBackendGis === 'function') await MagApi.loadBackendGis();
    refreshCesiumScene('gisMap');
    if (typeof drawMap === 'function') drawMap('gisMap', { editable: true, showConflict: true });
    if (typeof renderGisTree === 'function') renderGisTree();
  } catch (e) {
    if (typeof toast === 'function') toast('删除失败：' + ((e && e.message) || e), 'warn');
  }
}

function ensureCesiumDrawBar(containerId) {
  const parent = cesiumDrawParent(containerId);
  if (!parent) return null;
  let bar = parent.querySelector('.cesium-draw-toolbar');
  if (!bar) {
    bar = document.createElement('div');
    bar.className = 'cesium-draw-toolbar';
    parent.appendChild(bar);
  }
  const entry = cesiumRegistry[containerId];
  const mode = (entry && entry.drawMode) || 'pan';
  const tools = [
    { id: 'pan', title: '平移 / 点选' },
    { id: 'point', title: '绘点入库' },
    { id: 'line', title: '绘线入库' },
    { id: 'poly', title: '绘面入库' },
    { id: 'note', title: '标注入库' },
    { id: 'redraw', title: '重绘选中并入库' },
    { id: 'erase', title: '点选删除' },
  ];
  bar.innerHTML = tools.map(function(t) {
    return '<button type="button" class="ol-tool-btn' + (mode === t.id ? ' active' : '') + '" data-cmode="' + t.id + '" title="' + t.title + '">' + t.title + '</button>';
  }).join('') + '<button type="button" class="ol-tool-btn" data-cfinish="1" title="结束线或面并入库">完成</button>';
  bar.querySelectorAll('[data-cmode]').forEach(function(btn) {
    btn.onclick = function(e) {
      e.stopPropagation();
      const cur = cesiumRegistry[containerId];
      if (!cur) return;
      cur.drawMode = btn.dataset.cmode;
      clearCesiumSketch(cur);
      if (cur.drawMode === 'redraw') {
        const target = typeof drawTargetObject === 'function' ? drawTargetObject() : null;
        cur.redrawKind = target && target.geometry ? target.geometry.kind : 'poly';
        if (typeof toast === 'function') toast(target ? ('重绘 ' + target.name + '，双击或点完成入库') : '请先点选对象');
      } else if (typeof toast === 'function') {
        toast(btn.title);
      }
      ensureCesiumDrawBar(containerId);
    };
  });
  const finish = bar.querySelector('[data-cfinish]');
  if (finish) {
    finish.onclick = function(e) {
      e.stopPropagation();
      const cur = cesiumRegistry[containerId];
      if (!cur) return;
      const modeNow = cur.drawMode === 'redraw' ? (cur.redrawKind === 'line' ? 'line' : cur.redrawKind === 'point' ? 'point' : 'poly') : cur.drawMode;
      const pts = (cur.sketch || []).slice();
      if (modeNow === 'line' && pts.length >= 2) commitCesiumSketch(containerId, 'line', pts);
      else if (modeNow === 'poly' && pts.length >= 3) commitCesiumSketch(containerId, 'poly', pts);
      else if (typeof toast === 'function') toast('线至少 2 点，面至少 3 点', 'warn');
    };
  }
  return bar;
}

function setupCesiumSketch(containerId) {
  if (containerId !== 'gisMap') return;
  const entry = cesiumRegistry[containerId];
  if (!entry || !entry.viewer) return;
  ensureCesiumDrawBar(containerId);
  setCesiumDrawBarVisible(containerId, true);
  if (entry.sketchHandler) return;
  entry.drawMode = entry.drawMode || 'pan';
  entry.sketch = [];
  const handler = new Cesium.ScreenSpaceEventHandler(entry.viewer.scene.canvas);

  function lonLat(screen) {
    const ray = entry.viewer.camera.getPickRay(screen);
    const cartesian = entry.viewer.scene.globe.pick(ray, entry.viewer.scene);
    if (!cartesian) return null;
    const c = Cesium.Cartographic.fromCartesian(cartesian);
    return [+Cesium.Math.toDegrees(c.longitude).toFixed(6), +Cesium.Math.toDegrees(c.latitude).toFixed(6)];
  }

  handler.setInputAction(function(click) {
    if (entry._skipClick) { entry._skipClick = false; return; }
    const ll = lonLat(click.position);
    if (!ll) return;
    const mode = entry.drawMode || 'pan';
    if (mode === 'pan' || mode === 'erase') {
      const code = gisCodeFromPick(entry.viewer.scene.pick(click.position));
      if (mode === 'erase') { deleteCesiumObject(code); return; }
      if (code && typeof GIS_OBJECTS !== 'undefined' && typeof state !== 'undefined') {
        const idx = GIS_OBJECTS.findIndex(function(o) { return o.id === code; });
        if (idx >= 0) {
          state.selectedGis = idx;
          state.selectedGisId = code;
          state.gisDrawTarget = 'selected';
        }
        if (typeof toast === 'function') toast('已选中 ' + code);
        if (typeof renderGisProps === 'function') renderGisProps();
      }
      return;
    }
    const kind = mode === 'redraw' ? (entry.redrawKind === 'line' ? 'line' : entry.redrawKind === 'point' ? 'point' : 'poly') : mode;
    if (kind === 'point' || kind === 'note') {
      commitCesiumSketch(containerId, kind === 'note' ? 'note' : 'point', [ll]);
      return;
    }
    entry.sketch.push(ll);
    redrawCesiumSketch(entry);
  }, Cesium.ScreenSpaceEventType.LEFT_CLICK);

  handler.setInputAction(function() {
    entry._skipClick = true;
    const mode = entry.drawMode || 'pan';
    const kind = mode === 'redraw' ? (entry.redrawKind === 'line' ? 'line' : 'poly') : mode;
    const pts = (entry.sketch || []).slice();
    if (kind === 'line' && pts.length >= 2) commitCesiumSketch(containerId, 'line', pts);
    else if (kind === 'poly' && pts.length >= 3) commitCesiumSketch(containerId, 'poly', pts);
  }, Cesium.ScreenSpaceEventType.LEFT_DOUBLE_CLICK);

  entry.sketchHandler = handler;
}

function refreshCesiumScene(containerId) {
  containerId = containerId || 'gisMap';
  const entry = cesiumRegistry[containerId];
  if (!entry || !entry.ready) {
    scheduleCesiumSceneLoad(containerId);
    return;
  }
  if (typeof resolveCesiumScene === 'function') {
    resolveCesiumScene(containerId, entry.viewer);
  } else {
    buildCesiumEntities(entry.viewer, typeof getVisibleMapGisObjects === 'function' ? getVisibleMapGisObjects() : (typeof filterGisObjects === 'function' ? filterGisObjects() : []));
  }
  try { entry.viewer.scene.requestRender(); } catch (e) { /* ignore */ }
  resizeCesiumViewer(containerId);
  if (typeof state !== 'undefined' && state.routePreview && state.routePreview.active) {
    entry.previewUav = null;
    entry.previewTrailDone = null;
    entry.previewTrailTodo = null;
    if (typeof updateRoutePreviewFrame === 'function') updateRoutePreviewFrame();
  }
}

function finalizeCesiumShow(containerId) {
  resizeCesiumViewer(containerId);
  refreshCesiumScene(containerId);
  const entry = cesiumRegistry[containerId];
  if (entry && entry.viewer) tryApplyPendingOlViewSync(containerId, entry.viewer);
  applyCesiumTerrainFor(containerId, getTerrainEnabledFor(containerId), true);
  if (containerId === 'gisMap' && typeof state !== 'undefined' && state.gisBuildingWhite) {
    toggleCesiumBuildingWhite(containerId, true);
  }
  setupCesiumSketch(containerId);
}

function revealCesiumMap(containerId, olInner) {
  if (olInner) olInner.style.display = 'none';
  const inner = ensureCesiumContainer(containerId);
  if (inner) inner.style.display = 'block';
  const entry = initCesiumMap(containerId);
  if (!entry) {
    if (typeof resetMapViewModeOnFail === 'function') resetMapViewModeOnFail(containerId);
    else if (typeof state !== 'undefined') state.gisViewMode = '2d';
    if (olInner) olInner.style.display = 'block';
    if (inner) inner.style.display = 'none';
    toggleOlToolbar(containerId, true);
    if (typeof resetMapViewModeOnFail !== 'function') {
      document.getElementById('gisView2d')?.classList.add('active');
      document.getElementById('gisView3d')?.classList.remove('active');
    }
    return false;
  }
  setTimeout(function() { finalizeCesiumShow(containerId); }, 120);
  setTimeout(function() { finalizeCesiumShow(containerId); }, 420);
  return true;
}

function showCesiumMap(containerId, show) {
  containerId = containerId || 'gisMap';
  const outer = document.getElementById(containerId);
  if (!outer) return false;
  const olInner = outer.querySelector('.ol-map-inner');
  const cesiumInner = outer.querySelector('.cesium-map-inner');

  toggleOlToolbar(containerId, !show);
  setCesiumDrawBarVisible(containerId, !!show && containerId === 'gisMap');

  if (show) {
    if (typeof Cesium === 'undefined') {
      loadCesiumGlobal().then(function (ok) {
        if (ok) showCesiumMap(containerId, true);
        else {
          if (typeof toast === 'function') toast('Cesium 资源未就绪（/cesium/）', 'warn');
          if (typeof resetMapViewModeOnFail === 'function') resetMapViewModeOnFail(containerId);
        }
      });
      return false;
    }

    if (typeof captureOlViewState === 'function') {
      const olView = captureOlViewState(containerId);
      if (olView) {
        if (containerId === 'planMap' && olView.zoom === 13 && !olView.extentLonLat) {
          olView.zoom = getCesiumDefaultZoom('planMap');
        }
        queueOlViewSync(containerId, olView);
      }
    }

    const startReveal = function() {
      configureCesium();
      revealCesiumMap(containerId, olInner);
    };

    const ready = window.__CESIUM_BASE_RESOLVED__
      ? Promise.resolve(window.__CESIUM_BASE_RESOLVED__)
      : ensureCesiumReady();

    ready.then(function() {
      return waitForMapContainerSize(containerId);
    }).then(function() {
      startReveal();
    }).catch(function(err) {
      console.warn('[Cesium] ensure ready failed, fallback init', err);
      configureCesium();
      revealCesiumMap(containerId, olInner);
    });
    return true;
  }

  if (olInner) olInner.style.display = 'block';
  if (cesiumInner) cesiumInner.style.display = 'none';
  toggleOlToolbar(containerId, true);
  setCesiumDrawBarVisible(containerId, false);
  const olEntry = typeof mapRegistry !== 'undefined' ? mapRegistry[containerId] : null;
  if (olEntry && olEntry.map) olEntry.map.updateSize();
  return true;
}

function destroyCesiumMap(containerId) {
  const entry = cesiumRegistry[containerId];
  if (!entry) return;
  removeBuildingTileset(entry);
  entry.viewer.destroy();
  delete cesiumRegistry[containerId];
}

window.waitForMapContainerSize = waitForMapContainerSize;
window.buildCesiumEntities = buildCesiumEntities;
window.configureCesium = configureCesium;
window.probeCesiumBaseUrl = probeCesiumBaseUrl;
window.ensureCesiumReady = ensureCesiumReady;
window.initCesiumMap = initCesiumMap;
window.refreshCesiumScene = refreshCesiumScene;
window.showCesiumMap = showCesiumMap;
window.destroyCesiumMap = destroyCesiumMap;
window.resizeCesiumViewer = resizeCesiumViewer;
window.cycleImageryProvider = cycleImageryProvider;
window.queueOlViewSync = queueOlViewSync;
window.syncCesiumCameraFromOl = syncCesiumCameraFromOl;
window.applyOlViewToCesium = applyOlViewToCesium;
window.getCesiumDefaultZoom = getCesiumDefaultZoom;
window.applyUniformGlobeLighting = applyUniformGlobeLighting;
window.cesiumRegistry = cesiumRegistry;
window.toggleCesiumTerrain = toggleCesiumTerrain;
window.applyCesiumTerrainFor = applyCesiumTerrainFor;
window.applyTerrainProvider = applyTerrainProvider;
window.isCesiumTerrainEnabled = isCesiumTerrainEnabled;
window.getTerrainEnabledFor = getTerrainEnabledFor;
window.toggleCesiumBuildingWhite = toggleCesiumBuildingWhite;
window.updateBuildingWhiteOpacity = updateBuildingWhiteOpacity;
window.ensureWgs84ImageryForBuildings = ensureWgs84ImageryForBuildings;
window.applyWhiteBuildingStyle = applyWhiteBuildingStyle;
