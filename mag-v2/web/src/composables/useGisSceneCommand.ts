/**
 * 受控 GIS 场景命令桥接器（前端二次校验 + 分派执行）。
 *
 * 安全边界：Agent 不直接操作 Cesium/OpenLayers 对象；本桥接器只接受受白名单约束的命令，
 * 校验通过后才调用地图能力，绝不 eval、不用 Function 构造器、不执行任意脚本。
 *
 * 接入点说明（重要）：
 * 本仓现有 Agent 对话消息通道有两类，均**不含** type === 'gis_command' 的消息：
 *   1) GisMapAskPanel.vue → gisAsk() → GisAskResult.sceneCommands → useMapSceneBridge.applyCommands
 *      （另一套 op/sn/bbox 结构，本桥接器不改动、不接管）；
 *   2) agentChatStream() → postSse → SseHandler(name, data)，事件为 meta/delta/result/error。
 * 按约束不臆造新的消息协议：本模块只导出 execute 与显式接入适配器 installGisCommandBridge，
 * 调用方在既有通道中真正收到受控命令消息时，把消息体交给 execute / 适配器即可。例如：
 *
 *   const { execute } = useGisSceneCommand(mapRef);
 *   const onGisCommand = installGisCommandBridge(execute);
 *   // 在既有 SSE/WS 回调里：onGisCommand(message)
 */
import type { Map as OlMap } from 'ol';
import { fromLonLat, transformExtent } from 'ol/proj';
import Select from 'ol/interaction/Select';
import { ElMessage } from 'element-plus';
import { isRef } from 'vue';
import { createBaseLayer, type BaseMapKind } from '@/config/gis-basemap';
import {
  parseGisSceneCommand,
  type GisSceneCommandType,
  type GisScenePayload
} from './gisSceneCommandSchema';

/** 地图引用：支持 Vue Ref / getter / 直接实例，便于对接各视图现有 map 变量 */
export type GisMapRef =
  | OlMap
  | null
  | undefined
  | { readonly value?: OlMap | null }
  | (() => OlMap | null | undefined);

/** 可选业务钩子：优先复用现有图层 / data source 能力；未提供时回落到 OpenLayers 原生视图操作 */
export type GisSceneCommandHooks = {
  /** 返回 true 表示已定位成功，桥接器不再回落 */
  locateDevice?: (deviceId: string | number) => boolean;
  locateMission?: (missionId: string | number) => boolean;
  /** 返回 true 表示已处理该图层 */
  setLayerVisible?: (layerId: string | number, visible: boolean) => boolean;
  /** 返回 true 表示已切换 */
  switchBasemap?: (basemap: string) => boolean;
  /** 返回 true 表示已触发现有查询逻辑 */
  querySpatialObject?: (objectId: string | number) => boolean;
  clearSelection?: () => void;
  /** 覆盖默认 toast（默认 ElMessage.info） */
  onNotice?: (message: string) => void;
};

const BASE_MAP_KINDS: BaseMapKind[] = ['dark', 'imagery', 'street', 'none'];

function asRecord(value: unknown): Record<string, unknown> | null {
  return value != null && typeof value === 'object' && !Array.isArray(value)
    ? (value as Record<string, unknown>)
    : null;
}

function resolveMap(ref: GisMapRef): OlMap | null {
  if (typeof ref === 'function') {
    return ref() ?? null;
  }
  if (isRef(ref)) {
    return (ref.value as OlMap | null | undefined) ?? null;
  }
  return (ref as OlMap | null | undefined) ?? null;
}

function notify(hooks: GisSceneCommandHooks, message: string) {
  if (hooks.onNotice) {
    hooks.onNotice(message);
  } else {
    ElMessage.info(message);
  }
}

/** 以 center/zoom/bbox 调整视图；返回是否执行了视图操作 */
function applyView(map: OlMap, payload: GisScenePayload): boolean {
  const view = map.getView();
  const bbox = payload.bbox;
  if (Array.isArray(bbox) && bbox.length === 4) {
    const extent = transformExtent(bbox as [number, number, number, number], 'EPSG:4326', 'EPSG:3857');
    view.fit(extent, { padding: [48, 48, 48, 48], duration: 600, maxZoom: 16 });
    return true;
  }
  const center = payload.center;
  if (Array.isArray(center) && center.length === 2) {
    view.animate({
      center: fromLonLat([center[0], center[1]]),
      zoom: payload.zoom ?? view.getZoom(),
      duration: 600
    });
    return true;
  }
  if (typeof payload.zoom === 'number') {
    view.animate({ zoom: payload.zoom, duration: 400 });
    return true;
  }
  return false;
}

function switchBasemap(map: OlMap, basemap: string, hooks: GisSceneCommandHooks) {
  if (hooks.switchBasemap?.(basemap)) {
    return;
  }
  if (!BASE_MAP_KINDS.includes(basemap as BaseMapKind)) {
    notify(hooks, `底图「${basemap}」未配置，已忽略`);
    return;
  }
  const next = createBaseLayer(basemap as BaseMapKind);
  const collection = map.getLayers();
  const index = collection.getArray().findIndex((layer) => layer.get('zIndex') === 0);
  if (next) {
    if (index >= 0) {
      collection.setAt(index, next);
    } else {
      collection.insertAt(0, next);
    }
    notify(hooks, `底图已切换为 ${basemap}`);
  } else if (index >= 0) {
    collection.removeAt(index);
    notify(hooks, '底图已关闭');
  } else {
    notify(hooks, '当前没有可关闭的底图');
  }
}

function setLayerVisible(
  map: OlMap,
  layerId: string | number,
  visible: boolean,
  hooks: GisSceneCommandHooks
) {
  if (hooks.setLayerVisible?.(layerId, visible)) {
    return;
  }
  const target = map
    .getLayers()
    .getArray()
    .find((layer) => {
      const id = layer.get('layerId') ?? layer.get('id');
      return id != null && String(id) === String(layerId);
    });
  if (!target) {
    notify(hooks, `未找到图层「${String(layerId)}」`);
    return;
  }
  target.setVisible(visible);
  notify(hooks, `图层「${String(layerId)}」已${visible ? '显示' : '隐藏'}`);
}

function clearSelection(map: OlMap, hooks: GisSceneCommandHooks) {
  if (hooks.clearSelection) {
    hooks.clearSelection();
    notify(hooks, '已清除选择');
    return;
  }
  let cleared = false;
  map
    .getInteractions()
    .getArray()
    .forEach((interaction) => {
      if (interaction instanceof Select) {
        interaction.getFeatures().clear();
        cleared = true;
      }
    });
  notify(hooks, cleared ? '已清除选择' : '当前地图没有可清除的选择集');
}

/** 按命令分派到处理器；所有分支均为受控能力，无动态代码执行 */
function dispatch(
  map: OlMap,
  command: GisSceneCommandType,
  payload: GisScenePayload,
  hooks: GisSceneCommandHooks
) {
  switch (command) {
    case 'LOCATE_DEVICE': {
      const deviceId = payload.deviceId;
      if (deviceId != null && hooks.locateDevice?.(deviceId)) {
        return;
      }
      if (applyView(map, payload)) {
        notify(hooks, `未直接定位到设备 ${String(deviceId ?? '')}，已按范围/坐标调整视图`);
      } else {
        notify(hooks, `未定位到设备 ${String(deviceId ?? '')}（缺少 bbox/center，或未接入设备图层）`);
      }
      return;
    }
    case 'LOCATE_MISSION': {
      const missionId = payload.missionId;
      if (missionId != null && hooks.locateMission?.(missionId)) {
        return;
      }
      if (applyView(map, payload)) {
        notify(hooks, `未直接定位到任务 ${String(missionId ?? '')}，已按范围/坐标调整视图`);
      } else {
        notify(hooks, `未定位到任务 ${String(missionId ?? '')}（缺少 bbox/center，或未接入任务图层）`);
      }
      return;
    }
    case 'SET_MAP_LAYER': {
      if (payload.layerId == null || payload.visible === undefined) {
        notify(hooks, 'SET_MAP_LAYER 缺少 layerId 或 visible');
        return;
      }
      setLayerVisible(map, payload.layerId, payload.visible, hooks);
      return;
    }
    case 'SWITCH_BASEMAP': {
      if (!payload.basemap) {
        notify(hooks, 'SWITCH_BASEMAP 缺少 basemap');
        return;
      }
      switchBasemap(map, payload.basemap, hooks);
      return;
    }
    case 'SET_MAP_VIEW': {
      if (!applyView(map, payload)) {
        notify(hooks, 'SET_MAP_VIEW 缺少 center/zoom/bbox');
      }
      return;
    }
    case 'QUERY_SPATIAL_OBJECT': {
      const objectId = payload.objectId;
      if (objectId != null && hooks.querySpatialObject?.(objectId)) {
        return;
      }
      if (applyView(map, payload)) {
        notify(hooks, `空间对象 ${String(objectId ?? '')} 查询未接入，已按范围/坐标调整视图`);
      } else {
        notify(hooks, `空间对象查询 ${String(objectId ?? '')} 尚未接入现有查询逻辑`);
      }
      return;
    }
    case 'CLEAR_SELECTION': {
      clearSelection(map, hooks);
      return;
    }
    default:
      // 理论上不可达：白名单已在 parse 阶段拦截
      return;
  }
}

export function useGisSceneCommand(mapRef: GisMapRef, hooks: GisSceneCommandHooks = {}) {
  /**
   * 执行一条原始命令；返回是否真正进入执行流程。
   * 未知命令/校验失败：console.warn + ElMessage.warning，绝不触碰地图。
   */
  function execute(raw: unknown): boolean {
    const parsed = parseGisSceneCommand(raw);
    if (!parsed.ok) {
      const message = `GIS 命令校验失败：${parsed.reason}`;
      console.warn('[gis-command]', message, raw);
      ElMessage.warning(message);
      return false;
    }
    const map = resolveMap(mapRef);
    if (!map) {
      console.warn('[gis-command] 地图未就绪，忽略命令', parsed.value);
      ElMessage.warning('地图未就绪，无法执行 GIS 命令');
      return false;
    }
    try {
      dispatch(map, parsed.value.command, parsed.value.payload, hooks);
      return true;
    } catch (error) {
      console.warn('[gis-command] 执行异常', error);
      ElMessage.warning('GIS 命令执行异常');
      return false;
    }
  }

  return { execute };
}

/**
 * 显式接入适配器：只识别既有消息中的 type === 'gis_command'，不注册任何全局事件、不新增协议。
 * 兼容两种封装：
 *   { type:'gis_command', command, payload }
 *   { type:'gis_command', payload:{ command, payload } }
 */
export function installGisCommandBridge(execute: (raw: unknown) => boolean) {
  return function onGisMessage(message: unknown): void {
    const record = asRecord(message);
    if (!record || record.type !== 'gis_command') {
      return;
    }
    const inner = asRecord(record.payload);
    const command = inner && 'command' in inner ? inner : record;
    execute(command);
  };
}
