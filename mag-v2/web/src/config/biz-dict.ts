/**
 * 地磁业务字典：状态 → 中文 + Element Plus tag 类型。
 * 集中维护，各业务页复用。
 */
export type DictItem = { label: string; tag: 'primary' | 'success' | 'info' | 'warning' | 'danger' };

export const MISSION_STATUS: Record<string, DictItem> = {
  DRAFT: { label: '草稿', tag: 'info' },
  PENDING_REVIEW: { label: '待审核', tag: 'warning' },
  APPROVED: { label: '已审核', tag: 'primary' },
  REJECTED: { label: '已驳回', tag: 'danger' },
  PUBLISHED: { label: '已发布', tag: 'primary' },
  DISPATCHED: { label: '已下发', tag: 'primary' },
  ACKED: { label: '已接收', tag: 'primary' },
  EXECUTING: { label: '执行中', tag: 'success' },
  SAMPLING: { label: '采样中', tag: 'success' },
  PAUSED: { label: '已暂停', tag: 'warning' },
  COMPLETED: { label: '已完成', tag: 'success' },
  CANCELLED: { label: '已取消', tag: 'info' },
  FAILED: { label: '失败', tag: 'danger' }
};

export const MISSION_TYPE: Record<string, string> = {
  mapping: '磁测建图',
  calibration: '磁标定',
  recheck: '复测',
  gnss_denied_nav: '拒止导航',
  patrol: '巡检测绘',
  relay: '中继保障',
  training: '训练飞行'
};

/** 与 mission 表 chk_mission_type 一致，新建时只提供这四项 */
export const MISSION_TYPE_CREATABLE = ['mapping', 'recheck', 'gnss_denied_nav', 'calibration'] as const;

export const PRIORITY: Record<string, DictItem> = {
  high: { label: '高', tag: 'danger' },
  normal: { label: '中', tag: 'primary' },
  low: { label: '低', tag: 'info' }
};

export const PLAN_STATUS: Record<string, DictItem> = {
  DRAFT: { label: '草稿', tag: 'info' },
  VALIDATED: { label: '已校验', tag: 'success' },
  INVALID: { label: '校验未过', tag: 'danger' },
  SUBMITTED: { label: '已提交', tag: 'primary' },
  CONVERTED: { label: '已转任务', tag: 'success' }
};

export const PROD_STATUS: Record<string, DictItem> = {
  PENDING: { label: '排队中', tag: 'info' },
  QUEUED: { label: '排队中', tag: 'info' },
  RUNNING: { label: '执行中', tag: 'success' },
  RETRYING: { label: '重试中', tag: 'warning' },
  SUCCEEDED: { label: '已成功', tag: 'success' },
  FAILED: { label: '失败', tag: 'danger' },
  ABORTED: { label: '已中止', tag: 'info' }
};

export const PROD_STAGE: Record<string, string> = {
  preprocess: '预处理',
  solve: '解算',
  qc: '质检',
  product: '成图',
  publish: '发布',
  ingest: '入库'
};

/** 磁图产品 SM-3（与 MagMapProdStateService 一致） */
export const MAP_PROD_STATUS: Record<string, DictItem> = {
  PROCESSING: { label: '处理中', tag: 'primary' },
  QUALITY_CHECK: { label: '质检中', tag: 'warning' },
  GRAY: { label: '灰度中', tag: 'warning' },
  CURRENT: { label: '当前发布', tag: 'success' },
  RELEASED: { label: '已发布', tag: 'success' },
  DEPRECATED: { label: '已作废', tag: 'danger' },
  // 兼容历史种子/旧前端值（展示用，操作门禁按 SM-3）
  DRAFT: { label: '草稿(旧)', tag: 'info' },
  TESTING: { label: '测试中(旧)', tag: 'warning' },
  PUBLISHED: { label: '已发布(旧)', tag: 'success' },
  EXPIRED: { label: '已过期(旧)', tag: 'info' }
};

export const GW_STATUS: Record<string, DictItem> = {
  ONLINE: { label: '在线', tag: 'success' },
  BUSY: { label: '繁忙', tag: 'warning' },
  OFFLINE: { label: '离线', tag: 'info' },
  UPDATING: { label: '升级中', tag: 'primary' },
  FAULT: { label: '故障', tag: 'danger' },
  REGISTERED: { label: '已注册', tag: 'info' },
  ERROR: { label: '异常', tag: 'danger' }
};

export const TRANSFER_STATUS: Record<string, DictItem> = {
  PENDING: { label: '待传输', tag: 'info' },
  TRANSFERRING: { label: '传输中', tag: 'primary' },
  PAUSED: { label: '已暂停', tag: 'warning' },
  DONE: { label: '已完成', tag: 'success' },
  FAILED: { label: '失败', tag: 'danger' }
};

export const ALARM_LEVEL: Record<string, DictItem> = {
  critical: { label: '严重', tag: 'danger' },
  major: { label: '重要', tag: 'warning' },
  minor: { label: '次要', tag: 'primary' },
  info: { label: '提示', tag: 'info' }
};

export const ALARM_STATUS: Record<string, DictItem> = {
  OPEN: { label: '未处理', tag: 'danger' },
  ACKED: { label: '已确认', tag: 'warning' },
  CLOSED: { label: '已关闭', tag: 'success' },
  OPENED: { label: '未处理', tag: 'danger' }
};

export const NODE_HEALTH: Record<string, DictItem> = {
  healthy: { label: '健康', tag: 'success' },
  degraded: { label: '降级', tag: 'warning' },
  down: { label: '离线', tag: 'danger' },
  unknown: { label: '未知', tag: 'info' }
};

export const SERVICE_STATUS: Record<string, DictItem> = {
  healthy: { label: '健康', tag: 'success' },
  degraded: { label: '降级', tag: 'warning' },
  down: { label: '宕机', tag: 'danger' },
  unknown: { label: '未知', tag: 'info' }
};

export const PROBE_STATUS: Record<string, DictItem> = {
  online: { label: '在线', tag: 'success' },
  offline: { label: '离线', tag: 'info' },
  error: { label: '异常', tag: 'danger' }
};

export const CALIB_STATUS: Record<string, DictItem> = {
  DRAFT: { label: '草稿', tag: 'info' },
  PENDING: { label: '待审核', tag: 'warning' },
  APPROVED: { label: '已生效', tag: 'success' },
  REJECTED: { label: '已驳回', tag: 'danger' },
  EXPIRED: { label: '已过期', tag: 'info' }
};

export const CERT_STATUS: Record<string, DictItem> = {
  ACTIVE: { label: '有效', tag: 'success' },
  EXPIRING: { label: '即将到期', tag: 'warning' },
  REVOKED: { label: '已吊销', tag: 'danger' },
  EXPIRED: { label: '已过期', tag: 'info' }
};

export const GAP_STATUS: Record<string, DictItem> = {
  done: { label: '已完成', tag: 'success' },
  pending: { label: '待实现', tag: 'warning' },
  wip: { label: '进行中', tag: 'primary' },
  blocked: { label: '受阻', tag: 'danger' }
};

/** 通用取值 */
export function dictOf(map: Record<string, DictItem>, key?: string | null): DictItem {
  if (!key) return { label: '—', tag: 'info' };
  return map[key] ?? { label: key, tag: 'info' };
}
export function textOf(map: Record<string, string>, key?: string | null, fallback = '—') {
  if (!key) return fallback;
  return map[key] ?? key;
}
