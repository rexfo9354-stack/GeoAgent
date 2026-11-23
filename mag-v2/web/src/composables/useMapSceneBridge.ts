import type { Map as OlMap } from 'ol';
import { fromLonLat, transformExtent } from 'ol/proj';
import type { GisSceneCommand } from '@/api/mag/agent';
import { expandSceneCommands, type SceneOp } from './agentSceneCommands';

export type MapSceneBridgeApi = {
  getView: () => string;
  setView: (view: string) => void;
  getOlMap: () => OlMap | null;
  getMonitorMap: () => OlMap | null;
  getIframe?: () => HTMLIFrameElement | null;
  flyCesium?: (lon: number, lat: number, height?: number) => void;
  getSelectedId: () => number | null;
  findDeviceLonLat?: (sn: string) => { lon: number; lat: number } | null;
  findDeviceById?: (deviceId: number) => { lon: number; lat: number } | null;
  findSpatialLonLat?: (id: number) => { lon: number; lat: number; extent?: number[] } | null;
  highlightSpatial?: (id: number | null) => void;
  setBaseMap?: (basemap: string) => boolean;
  setLayerVisible?: (layerId: string, visible: boolean) => boolean;
  focusMission?: (missionId: number) => boolean;
  selectTwin?: (deviceId: number) => boolean;
  setSceneClock?: (timeMs: number) => boolean;
  setTwinPose?: (deviceId: number, lon: number, lat: number, alt: number) => boolean;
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

  function applyOne(cmd: SceneOp): string {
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
        const pos = cmd.deviceId != null
          ? api.findDeviceById?.(cmd.deviceId) ?? null
          : cmd.sn
            ? api.findDeviceLonLat?.(cmd.sn) ?? null
            : cmd.lon != null && cmd.lat != null
              ? { lon: cmd.lon, lat: cmd.lat }
              : null;
        if (!pos && cmd.lon != null && cmd.lat != null) {
          if (useOl) flyOl(olMap, cmd.lon, cmd.lat, 15);
          else flyCesium(cmd.lon, cmd.lat, cmd.height ?? 800);
          return `聚焦设备 ${cmd.deviceId ?? ''}`;
        }
        if (!pos) return `未找到设备 ${cmd.deviceId ?? cmd.sn ?? ''}`;
        if (useOl) flyOl(olMap, pos.lon, pos.lat, 15);
        else flyCesium(pos.lon, pos.lat, cmd.height ?? 800);
        return `聚焦设备 ${cmd.deviceId ?? cmd.sn ?? ''}`;
      }
      case 'flyToSpatial': {
        const id = cmd.id ?? api.getSelectedId();
        if (id == null) return '缺少空间对象 ID';
        const pos = api.findSpatialLonLat?.(id);
        if (pos) {
          if (pos.extent && useOl) {
            fitOlExtent(olMap, pos.extent);
          } else if (useOl) {
            flyOl(olMap, pos.lon, pos.lat, 15);
          } else {
            flyCesium(pos.lon, pos.lat, cmd.height ?? 1200);
          }
          return `定位空间对象 #${id}`;
        }
        if (cmd.lon != null && cmd.lat != null) {
          if (useOl) flyOl(olMap, cmd.lon, cmd.lat, 15);
          else flyCesium(cmd.lon, cmd.lat, cmd.height ?? 1200);
          return `定位空间对象 #${id}`;
        }
        return `未找到空间对象 #${id}`;
      }
      case 'highlightSpatial': {
        const id = cmd.id ?? api.getSelectedId();
        api.highlightSpatial?.(id ?? null);
        return id != null ? `高亮 #${id}` : '高亮当前选中';
      }
      case 'clearFocus': {
        api.highlightSpatial?.(null);
        return '清除聚焦';
      }
      case 'setLayerVisible': {
        if (cmd.layer != null && cmd.visible != null && api.setLayerVisible?.(cmd.layer, cmd.visible)) {
          return `图层 ${cmd.layer} → ${cmd.visible ? '显示' : '隐藏'}`;
        }
        return `图层 ${cmd.layer ?? ''} 未切换`;
      }
      case 'switchBasemap': {
        const kind = cmd.basemap || cmd.view;
        if (kind && api.setBaseMap?.(kind)) return `底图→${kind}`;
        return `底图 ${kind ?? ''} 未切换`;
      }
      case 'focusMission': {
        const id = cmd.id;
        if (id != null && api.focusMission?.(id)) return `聚焦任务 #${id}`;
        return '未找到任务';
      }
      case 'selectTwin': {
        if (cmd.deviceId == null) return '缺少孪生设备';
        return api.selectTwin?.(cmd.deviceId) ? `选中孪生 #${cmd.deviceId}` : `设备 #${cmd.deviceId} 不在授权范围`;
      }
      case 'setSceneClock': {
        if (cmd.sceneTime == null) return '缺少场景时刻';
        return api.setSceneClock?.(cmd.sceneTime) ? `场景时钟 ${new Date(cmd.sceneTime).toISOString()}` : '场景时钟未写入';
      }
      case 'setTwinPose': {
        if (cmd.deviceId == null || cmd.lon == null || cmd.lat == null || cmd.height == null) return '孪生位姿不完整';
        const ok = api.setTwinPose?.(cmd.deviceId, cmd.lon, cmd.lat, cmd.height);
        return ok ? `场景位姿 #${cmd.deviceId}` : `设备 #${cmd.deviceId} 不在授权范围`;
      }
      default:
        return '';
    }
  }

  function applyCommands(cmds: GisSceneCommand[] | undefined | null): string[] {
    const expanded = expandSceneCommands(cmds as unknown[]);
    if (!expanded.length) return [];
    const done: string[] = [];
    let switched = false;
    for (const cmd of expanded) {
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
