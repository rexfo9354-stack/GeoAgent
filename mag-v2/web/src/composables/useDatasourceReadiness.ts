import type { MagDataSource } from '@/api/mag/types';

export interface ReadinessCheck {
  key: string;
  label: string;
  pass: boolean;
  detail: string;
}

const READY_STATUS = new Set(['ONLINE', 'ACTIVE', 'READY']);

/**
 * 数据源「可入产」前端预检（不改后端契约）。
 * 通过后才允许从批次开生产作业。
 */
export function evaluateDatasourceReadiness(ds: MagDataSource | null | undefined): {
  ready: boolean;
  checks: ReadinessCheck[];
} {
  if (!ds) {
    return {
      ready: false,
      checks: [{ key: 'exist', label: '数据源存在', pass: false, detail: '未选择数据源' }]
    };
  }
  const checks: ReadinessCheck[] = [
    {
      key: 'batch',
      label: '批次号',
      pass: !!ds.batchNo?.trim(),
      detail: ds.batchNo?.trim() || '缺少 batchNo'
    },
    {
      key: 'status',
      label: '状态可入产',
      pass: READY_STATUS.has(String(ds.status || '').toUpperCase()),
      detail: ds.status ? `当前 ${ds.status}` : '状态为空'
    },
    {
      key: 'records',
      label: '有采集记录',
      pass: Number(ds.recordCount ?? 0) > 0,
      detail: `记录数 ${ds.recordCount ?? 0}`
    },
    {
      key: 'size',
      label: '有数据量',
      pass: Number(ds.totalSize ?? 0) > 0,
      detail: ds.totalSize != null ? `${ds.totalSize} 字节` : '未登记数据量'
    }
  ];
  return { ready: checks.every((c) => c.pass), checks };
}
