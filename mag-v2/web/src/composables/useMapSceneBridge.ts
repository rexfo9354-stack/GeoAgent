import type { Map as OlMap } from 'ol';
import { fromLonLat, transformExtent } from 'ol/proj';
import type { GisSceneCommand } from '@/api/mag/agent';

export type MapSceneBridgeApi = {
  getView: () => string;
  setView: (view: string) => void;
  getOlMap: () => OlMap | null;
  getMonitorMap: () => OlMap | null;
  getIframe?: () => HTMLIFrameElement | null;
  flyCesium?: (lon: number, lat: number, height?: number) => void;
  getSelectedId: () => number | null;
  findDeviceLonLat?: (sn: string) => { lon: number; lat: number } | null;
  findSpatialLonLat?: (id: number) => { lon: number; lat: number; extent?: number[] } | null;
  highlightSpatial?: (id: number | null) => void;
};

export function useMapSceneBridge(api: MapSceneBridgeApi) {
  function flyCesium(lon: number, lat: number, height = 1200) {
    api.flyCesium?.(lon, lat, height);
  }

  function flyOl(map: OlMap | null, lon: number, lat: number, zoom = 14) {
    if (!map) return;
    const view = map.getView();
    view.animate({ center: fromLonLat([lon, lat]), zoom, duration: 600 });
  }

  function fitOlExtent(map: OlMap | null, extent3857: number[]) {
    if (!map || !extent3857 || extent3857.length !== 4) return;
    map.getView().fit(extent3857, { padding: [48, 48, 48, 48], duration: 600, maxZoom: 16 });
  }

  function applyOne(cmd: GisSceneCommand): string {
    const viewMode = api.getView();
    const useOl = viewMode === 'layers' || viewMode === 'monitor';
    const olMap = viewMode === 'monitor' ? api.getMonitorMap() : api.getOlMap();

    switch (cmd.op) {
      case 'switchView': {
        if (cmd.view) api.setView(cmd.view);
        return `切换视图→${cmd.view}`;
      }
      case 'flyToLonLat': {
        if (cmd.lon == null || cmd.lat == null) return '';
        if (useOl) flyOl(olMap, cmd.lon, cmd.lat);
        else flyCesium(cmd.lon, cmd.lat, cmd.height ?? 1200);
        return `飞到 ${cmd.lon}, ${cmd.lat}`;
      }
      case 'flyToBbox': {
        if (!cmd.bbox || cmd.bbox.length !== 4) return '';
        if (useOl) {
          const ext = transformExtent(cmd.bbox, 'EPSG:4326', 'EPSG:3857');
          fitOlExtent(olMap, ext);
        } else {
          const [w, s, e, n] = cmd.bbox;
          flyCesium((w + e) / 2, (s + n) / 2, cmd.height ?? 18000);
        }
        return '缩放到范围';
      }
      case 'flyToDevice': {
        const sn = cmd.sn;
        if (!sn) return '';
        const pos = api.findDeviceLonLat?.(sn);
        if (!pos) return `未找到设备 ${sn}`;
        if (useOl) flyOl(olMap, pos.lon, pos.lat, 15);
        else flyCesium(pos.lon, pos.lat, cmd.height ?? 800);
        return `聚焦设备 ${sn}`;
      }
      case 'flyToSpatial': {
        const id = cmd.id ?? api.getSelectedId();
        if (id == null) return '缺少空间对象 ID';
        const pos = api.findSpatialLonLat?.(id);
        if (!pos) return `未找到空间对象 #${id}`;
        if (pos.extent && useOl) {
          fitOlExtent(olMap, pos.extent);
        } else if (useOl) {
          flyOl(olMap, pos.lon, pos.lat, 15);
        } else {
          flyCesium(pos.lon, pos.lat, cmd.height ?? 1200);
        }
        return `定位空间对象 #${id}`;
      }
      case 'highlightSpatial': {
        const id = cmd.id ?? api.getSelectedId();
        api.highlightSpatial?.(id ?? null);
        return id != null ? `高亮 #${id}` : '高亮当前选中';
      }
      case 'clearFocus': {
        return '清除聚焦';
      }
      case 'setLayerVisible': {
        return `图层 ${cmd.layer} → ${cmd.visible ? '显示' : '隐藏'}`;
      }
      default:
        return '';
    }
  }

  function applyCommands(cmds: GisSceneCommand[] | undefined | null): string[] {
    if (!cmds?.length) return [];
    const done: string[] = [];
    let switched = false;
    for (const cmd of cmds) {
      if (cmd.op === 'switchView') {
        const label = applyOne(cmd);
        if (label) done.push(label);
        switched = true;
        continue;
      }
      if (switched) {
        const deferred = { ...cmd };
        window.setTimeout(() => applyOne(deferred), 400);
        done.push(cmd.op === 'flyToDevice' ? `聚焦设备 ${cmd.sn || ''}` : cmd.op);
      } else {
        const label = applyOne(cmd);
        if (label) done.push(label);
      }
    }
    return done;
  }

  return { applyCommands, applyOne };
}
