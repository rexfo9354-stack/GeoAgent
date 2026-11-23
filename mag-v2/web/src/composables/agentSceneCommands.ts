/**
 * 把 LangChain4j 白名单命令和地图助手的 op 命令都展开成桥接器可执行的操作。
 * 不执行脚本，未知命令直接丢弃。
 */

export type SceneOp = {
  op: string;
  view?: string;
  lon?: number;
  lat?: number;
  height?: number;
  sceneTime?: number;
  bbox?: number[];
  id?: number;
  sn?: string;
  deviceId?: number;
  layer?: string;
  visible?: boolean;
  basemap?: string;
};

function asRecord(value: unknown): Record<string, unknown> | null {
  return value != null && typeof value === 'object' && !Array.isArray(value)
    ? (value as Record<string, unknown>)
    : null;
}

function num(value: unknown): number | null {
  return typeof value === 'number' && Number.isFinite(value) ? value : null;
}

function idOf(value: unknown): number | undefined {
  const n = num(value);
  if (n != null) return n;
  if (typeof value === 'string' && value.trim() !== '' && Number.isFinite(Number(value))) {
    return Number(value);
  }
  return undefined;
}

function pair(value: unknown): [number, number] | null {
  if (!Array.isArray(value) || value.length < 2) return null;
  const lon = num(value[0]);
  const lat = num(value[1]);
  return lon == null || lat == null ? null : [lon, lat];
}

function box(value: unknown): number[] | null {
  if (!Array.isArray(value) || value.length !== 4) return null;
  const nums = value.map(num);
  return nums.some((n) => n == null) ? null : (nums as number[]);
}

function fromWhitelist(command: string, payload: Record<string, unknown>): SceneOp[] {
  switch (command) {
    case 'LOCATE_DEVICE': {
      const deviceId = idOf(payload.deviceId);
      const center = pair(payload.center);
      if (deviceId == null && !center) return [];
      return [{
        op: 'flyToDevice',
        deviceId,
        lon: center?.[0],
        lat: center?.[1],
        height: 800
      }];
    }
    case 'LOCATE_MISSION': {
      const id = idOf(payload.missionId);
      return id == null ? [] : [{ op: 'focusMission', id }];
    }
    case 'QUERY_SPATIAL_OBJECT': {
      const id = idOf(payload.objectId);
      if (id == null) return [];
      const center = pair(payload.center);
      return [
        { op: 'flyToSpatial', id, lon: center?.[0], lat: center?.[1], height: 1200 },
        { op: 'highlightSpatial', id }
      ];
    }
    case 'SET_MAP_VIEW': {
      const bbox = box(payload.bbox);
      if (bbox) return [{ op: 'flyToBbox', bbox, height: 18000 }];
      const center = pair(payload.center);
      if (!center) return [];
      return [{ op: 'flyToLonLat', lon: center[0], lat: center[1], height: 1200 }];
    }
    case 'SET_MAP_LAYER': {
      const layer = payload.layerId;
      if ((typeof layer !== 'string' && typeof layer !== 'number') || typeof payload.visible !== 'boolean') {
        return [];
      }
      return [{ op: 'setLayerVisible', layer: String(layer), visible: payload.visible }];
    }
    case 'SWITCH_BASEMAP': {
      return typeof payload.basemap === 'string' && payload.basemap
        ? [{ op: 'switchBasemap', basemap: payload.basemap }]
        : [];
    }
    case 'CLEAR_SELECTION':
      return [{ op: 'clearFocus' }];
    case 'SELECT_TWIN': {
      const deviceId = idOf(payload.deviceId);
      return deviceId == null ? [] : [{ op: 'selectTwin', deviceId }];
    }
    case 'SET_SCENE_CLOCK': {
      const sceneTime = num(payload.sceneTime);
      return sceneTime == null ? [] : [{ op: 'setSceneClock', sceneTime }];
    }
    case 'SET_TWIN_POSE': {
      const deviceId = idOf(payload.deviceId);
      const pose = Array.isArray(payload.pose) ? payload.pose.map(num) : [];
      if (deviceId == null || pose.length !== 3 || pose.some((item) => item == null)) return [];
      return [{
        op: 'setTwinPose',
        deviceId,
        lon: pose[0] as number,
        lat: pose[1] as number,
        height: pose[2] as number
      }];
    }
    default:
      return [];
  }
}

/** 展开一条原始命令；已经是 op 结构时原样保留。 */
export function expandSceneCommand(raw: unknown): SceneOp[] {
  const record = asRecord(raw);
  if (!record) return [];
  if (typeof record.command === 'string') {
    return fromWhitelist(record.command, asRecord(record.payload) ?? {});
  }
  if (typeof record.op !== 'string' || !record.op) return [];
  const op: SceneOp = { op: record.op };
  if (typeof record.view === 'string') op.view = record.view;
  if (typeof record.basemap === 'string') op.basemap = record.basemap;
  const lon = num(record.lon);
  const lat = num(record.lat);
  const height = num(record.height);
  if (lon != null) op.lon = lon;
  if (lat != null) op.lat = lat;
  if (height != null) op.height = height;
  const bbox = box(record.bbox);
  if (bbox) op.bbox = bbox;
  const id = idOf(record.id);
  const deviceId = idOf(record.deviceId);
  if (id != null) op.id = id;
  if (deviceId != null) op.deviceId = deviceId;
  if (typeof record.sn === 'string') op.sn = record.sn;
  if (typeof record.layer === 'string') op.layer = record.layer;
  if (typeof record.visible === 'boolean') op.visible = record.visible;
  const sceneTime = num(record.sceneTime);
  if (sceneTime != null) op.sceneTime = sceneTime;
  return [op];
}

export function expandSceneCommands(raw: unknown[] | undefined | null): SceneOp[] {
  if (!raw?.length) return [];
  return raw.flatMap(expandSceneCommand);
}
