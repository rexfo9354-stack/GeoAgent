/**
 * 把已授权设备、标定和位姿收成一条可查询的孪生，并给出直播/回放/钉住时刻共用的场景时间。
 * 位姿回写只改场景里的预览，不下发飞行指令。
 */

export type TwinPose = { lon: number; lat: number; alt: number };

export type TwinRecord = {
  deviceId: number;
  sn: string;
  vehicle: string;
  sensors: string[];
  payload: string;
  calib: string;
  pose: TwinPose | null;
  allowed: boolean;
};

export function authorizeTwin(deviceId: number, scopedIds: Iterable<number>): boolean {
  for (const id of scopedIds) {
    if (id === deviceId) return true;
  }
  return false;
}

export function buildTwin(input: {
  deviceId: number;
  sn?: string | null;
  model?: string | null;
  capabilities?: unknown;
  calibLabel?: string | null;
  pose?: TwinPose | null;
  scopedIds: Iterable<number>;
}): TwinRecord {
  const allowed = authorizeTwin(input.deviceId, input.scopedIds);
  const caps = parseCaps(input.capabilities);
  return {
    deviceId: input.deviceId,
    sn: input.sn || `#${input.deviceId}`,
    vehicle: input.model || '载具未登记',
    sensors: caps.sensors,
    payload: caps.payload,
    calib: input.calibLabel || '无生效标定',
    pose: input.pose ?? null,
    allowed
  };
}

export function twinLine(twin: TwinRecord | null): string {
  if (!twin) return '未选择孪生对象';
  if (!twin.allowed) return `设备 ${twin.deviceId} 不在当前数据范围内`;
  const sensors = twin.sensors.length ? twin.sensors.join('、') : '传感器未登记';
  const pose = twin.pose
    ? `${twin.pose.lon.toFixed(5)}, ${twin.pose.lat.toFixed(5)}, ${Math.round(twin.pose.alt)} m`
    : '无位姿';
  return `${twin.vehicle} · ${twin.sn} · ${sensors} · 载荷 ${twin.payload} · ${twin.calib} · ${pose}`;
}

function parseCaps(raw: unknown): { sensors: string[]; payload: string } {
  let value = raw;
  if (typeof raw === 'string' && raw.trim()) {
    try {
      value = JSON.parse(raw);
    } catch {
      return { sensors: [], payload: '载荷未登记' };
    }
  }
  if (value == null || typeof value !== 'object') return { sensors: [], payload: '载荷未登记' };
  const record = value as { sensors?: unknown; payload?: unknown };
  const sensors = Array.isArray(record.sensors) ? record.sensors.map((item) => String(item)).filter(Boolean) : [];
  const payload =
    record.payload == null || record.payload === ''
      ? '载荷未登记'
      : typeof record.payload === 'string'
        ? record.payload
        : JSON.stringify(record.payload);
  return { sensors, payload };
}

/** 钉住的时刻优先，否则回放点，否则直播钟。磁图生效和标定生效都读这个结果。 */
export function sceneInstant(input: {
  liveMs: number;
  replayMs?: number | null;
  pinnedMs?: number | null;
  replaying: boolean;
}): number {
  if (input.pinnedMs != null && Number.isFinite(input.pinnedMs)) return input.pinnedMs;
  if (input.replaying && input.replayMs != null && Number.isFinite(input.replayMs)) return input.replayMs;
  return input.liveMs;
}
