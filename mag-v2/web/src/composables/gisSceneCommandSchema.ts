/**
 * 受控 GIS 场景命令白名单 —— 前端独立实现，不信任后端返回值。
 *
 * 与后端 org.mag.agentsvc.gis.GisSceneCommandValidator 同规则：
 * 未知命令、payload 非对象、未授权键、类型不符（visible/zoom/center/bbox/ID/basemap）一律拒绝。
 * 本模块零依赖，便于单元测试；地图侧执行逻辑见 useGisSceneCommand.ts。
 */

/** 允许的命令（与后端 GisSceneCommandType 一致） */
export const GIS_COMMAND_TYPES = [
  'LOCATE_DEVICE',
  'LOCATE_MISSION',
  'SET_MAP_LAYER',
  'SWITCH_BASEMAP',
  'SET_MAP_VIEW',
  'QUERY_SPATIAL_OBJECT',
  'CLEAR_SELECTION',
  'SELECT_TWIN',
  'SET_SCENE_CLOCK',
  'SET_TWIN_POSE'
] as const;

export type GisSceneCommandType = (typeof GIS_COMMAND_TYPES)[number];

/** 允许的 payload 字段（与后端 ALLOWED_KEYS 一致） */
export const GIS_PAYLOAD_KEYS = [
  'deviceId',
  'missionId',
  'layerId',
  'visible',
  'basemap',
  'center',
  'zoom',
  'bbox',
  'objectId',
  'sceneTime',
  'pose'
] as const;

export type GisPayloadKey = (typeof GIS_PAYLOAD_KEYS)[number];

/** zoom 合理范围（与后端一致） */
export const ZOOM_MIN = 0;
export const ZOOM_MAX = 28;

/** ID 类字段允许的取值 */
export type GisId = string | number;

/** 校验通过后的 payload：键仅在白名单内，值类型已收窄 */
export type GisScenePayload = Partial<{
  deviceId: GisId;
  missionId: GisId;
  layerId: GisId;
  visible: boolean;
  basemap: string;
  center: number[];
  zoom: number;
  bbox: number[];
  objectId: GisId;
  sceneTime: number;
  pose: number[];
}>;

export type ParsedGisSceneCommand = {
  command: GisSceneCommandType;
  payload: GisScenePayload;
};

export type GisSceneParseResult =
  | { ok: true; value: ParsedGisSceneCommand }
  | { ok: false; reason: string };

function asRecord(value: unknown): Record<string, unknown> | null {
  return value != null && typeof value === 'object' && !Array.isArray(value)
    ? (value as Record<string, unknown>)
    : null;
}

function isFiniteNumber(value: unknown): value is number {
  return typeof value === 'number' && Number.isFinite(value);
}

function isId(value: unknown): value is GisId {
  return isFiniteNumber(value) || (typeof value === 'string' && value.trim() !== '');
}

function isNumberArray(value: unknown, size: number): value is number[] {
  return Array.isArray(value) && value.length === size && value.every(isFiniteNumber);
}

function isCommandType(value: string): value is GisSceneCommandType {
  return (GIS_COMMAND_TYPES as readonly string[]).includes(value);
}

function isPayloadKey(value: string): value is GisPayloadKey {
  return (GIS_PAYLOAD_KEYS as readonly string[]).includes(value);
}

/** 单字段类型校验；返回 null 表示通过，否则返回可读原因 */
function checkValue(key: GisPayloadKey, value: unknown): string | null {
  if (value === null || value === undefined) {
    return `字段「${key}」不允许为 null`;
  }
  switch (key) {
    case 'visible':
      return typeof value === 'boolean' ? null : '字段「visible」必须是 boolean（true/false）';
    case 'zoom':
      if (!isFiniteNumber(value)) {
        return '字段「zoom」必须是数值';
      }
      if (value < ZOOM_MIN || value > ZOOM_MAX) {
        return `字段「zoom」超出合理范围 [${ZOOM_MIN}, ${ZOOM_MAX}]，实际为 ${value}`;
      }
      return null;
    case 'center':
      return isNumberArray(value, 2) ? null : '字段「center」必须是 2 元数值数组';
    case 'bbox':
      return isNumberArray(value, 4) ? null : '字段「bbox」必须是 4 元数值数组';
    case 'sceneTime':
      if (!isFiniteNumber(value)) return '字段「sceneTime」必须是数值';
      if (value < 946684800000 || value > 4102444800000) return '字段「sceneTime」必须是 2000–2100 年的毫秒时间戳';
      return null;
    case 'pose':
      if (!isNumberArray(value, 3)) return '字段「pose」必须是经度、纬度、椭球高';
      if (value[0] < -180 || value[0] > 180 || value[1] < -90 || value[1] > 90) return '字段「pose」经纬度超出范围';
      if (value[2] < -500 || value[2] > 100000) return '字段「pose」高度超出范围';
      return null;
    case 'basemap':
      return typeof value === 'string' && value.trim() !== '' ? null : '字段「basemap」必须是非空字符串';
    // deviceId / missionId / layerId / objectId
    default:
      return isId(value) ? null : `字段「${key}」必须是字符串或数值 ID`;
  }
}

/**
 * 解析并严格校验一条原始命令。
 * 成功返回 { ok:true, value:{ command, payload } }；失败返回 { ok:false, reason }。
 * 空 payload 视为无参命令（如 CLEAR_SELECTION），任何未知字段都会被拒绝。
 */
export function parseGisSceneCommand(raw: unknown): GisSceneParseResult {
  const record = asRecord(raw);
  if (!record) {
    return { ok: false, reason: '命令必须是 JSON 对象' };
  }

  const command = record.command;
  if (typeof command !== 'string' || !isCommandType(command)) {
    return {
      ok: false,
      reason: `未知命令「${String(command ?? '')}」，仅允许：${GIS_COMMAND_TYPES.join('/')}`
    };
  }

  const rawPayload = record.payload;
  if (rawPayload !== undefined && rawPayload !== null && asRecord(rawPayload) === null) {
    return { ok: false, reason: 'payload 必须是 JSON 对象' };
  }
  const payloadRecord = rawPayload == null ? {} : (asRecord(rawPayload) as Record<string, unknown>);

  // 1) 先拦截所有未授权键，避免额外字段透传
  for (const key of Object.keys(payloadRecord)) {
    if (!isPayloadKey(key)) {
      return {
        ok: false,
        reason: `payload 含未授权字段「${key}」，仅允许：${GIS_PAYLOAD_KEYS.join('/')}`
      };
    }
  }

  // 2) 按白名单顺序校验类型并收窄
  const payload: GisScenePayload = {};
  for (const key of GIS_PAYLOAD_KEYS) {
    if (!(key in payloadRecord)) {
      continue;
    }
    const value = payloadRecord[key];
    const error = checkValue(key, value);
    if (error) {
      return { ok: false, reason: error };
    }
    (payload as Record<string, unknown>)[key] = value;
  }

  return { ok: true, value: { command, payload } };
}
