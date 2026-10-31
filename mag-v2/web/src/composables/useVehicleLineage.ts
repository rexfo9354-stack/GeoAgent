import { useRouter } from 'vue-router';

/**
 * 载具专题血缘跳转：类别决策卡 ↔ 磁力设备 / 终端 / 算法 / 生产
 */
export function useVehicleLineage() {
  const router = useRouter();

  function toLedger(opts?: { id?: string | null; type?: string | null }) {
    const query: Record<string, string> = {};
    if (opts?.id) query.id = opts.id;
    if (opts?.type) query.type = opts.type;
    return router.push({ path: '/pp/vehicle-ledger', query });
  }

  function toMagDevice(opts?: { sensor?: string | null }) {
    const query: Record<string, string> = {};
    if (opts?.sensor) query.sensor = opts.sensor;
    return router.push({ path: '/pp/mag-device', query });
  }

  function toDevices(opts?: { vehicleType?: string | null }) {
    const query: Record<string, string> = {};
    if (opts?.vehicleType) query.vehicleType = opts.vehicleType;
    return router.push({ path: '/pp/devices', query });
  }

  function toAlgo(opts?: { q?: string | null }) {
    const query: Record<string, string> = {};
    if (opts?.q) query.q = opts.q;
    return router.push({ path: '/pp/algo', query });
  }

  function toProduction() {
    return router.push({ path: '/pp/mag-production' });
  }

  function toTasks() {
    return router.push({ path: '/pp/tasks' });
  }

  /** 从「光泵、磁通门」取第一个可搜索关键字 */
  function firstSensorKeyword(sensors?: string | null): string | undefined {
    if (!sensors) return undefined;
    const part = sensors.split(/[、,+]/).map((s) => s.trim()).find(Boolean);
    return part || undefined;
  }

  return { toLedger, toMagDevice, toDevices, toAlgo, toProduction, toTasks, firstSensorKeyword };
}
