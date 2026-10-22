import { ElMessage, ElMessageBox } from 'element-plus';

/** 管理页通用交互：确认删除 / 成功提示 / 错误提示 */
export async function confirmDelete(message = '确认删除所选数据？'): Promise<boolean> {
  try {
    await ElMessageBox.confirm(message, '提示', { type: 'warning' });
    return true;
  } catch {
    return false;
  }
}

export function toastOk(msg = '操作成功') {
  ElMessage.success(msg);
}

export function toastErr(err: unknown, fallback = '操作失败') {
  const msg = err instanceof Error ? err.message : fallback;
  ElMessage.error(msg || fallback);
}

/** 日期范围 → beginTime/endTime 参数 */
export function applyDateRange(params: Record<string, any>, range: [string, string] | null) {
  if (range && range.length === 2) {
    params.beginTime = range[0];
    params.endTime = range[1];
  } else {
    delete params.beginTime;
    delete params.endTime;
  }
}
