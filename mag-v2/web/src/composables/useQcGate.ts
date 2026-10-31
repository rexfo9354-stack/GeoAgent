/** 质检门禁结构化（与 quality_report.gate 对齐） */
export type QcGate = 'PASS' | 'FAIL' | 'WARN' | 'UNKNOWN';

export interface QcGateSummary {
  gate: QcGate;
  score: number | null;
  badPointRate: number | null;
  rmse: number | null;
  maxResidual: number | null;
  reviewer: string | null;
  reviewedAt: string | null;
  prodJobId: number | null;
  raw: Record<string, unknown>;
  /** 是否允许作为发布决策依据 */
  releaseOk: boolean;
  label: string;
}

function num(v: unknown): number | null {
  if (v == null || v === '') return null;
  const n = Number(v);
  return Number.isFinite(n) ? n : null;
}

function normalizeGate(v: unknown): QcGate {
  const s = String(v ?? '')
    .trim()
    .toUpperCase();
  if (s === 'PASS' || s === 'PASSED' || s === 'OK') return 'PASS';
  if (s === 'FAIL' || s === 'FAILED' || s === 'REJECT') return 'FAIL';
  if (s === 'WARN' || s === 'WARNING' || s === 'CONDITIONAL') return 'WARN';
  return 'UNKNOWN';
}

/**
 * 从质量报告 API 响应解析结构化门禁。
 * 兼容 { report: {...} } 与扁平字段。
 */
export function parseQcGate(payload: Record<string, unknown> | null | undefined): QcGateSummary {
  const raw = (payload ?? {}) as Record<string, unknown>;
  const report = ((raw.report as Record<string, unknown> | undefined) ?? raw) as Record<string, unknown>;
  const gate = normalizeGate(report.gate ?? report.qc_gate ?? report.result);
  const score = num(report.score);
  const releaseOk = gate === 'PASS' && (score == null || score >= 60);
  const label =
    gate === 'PASS' ? '门禁通过' : gate === 'FAIL' ? '门禁未过' : gate === 'WARN' ? '有条件通过' : '门禁未知';
  return {
    gate,
    score,
    badPointRate: num(report.bad_point_rate ?? report.badPointRate),
    rmse: num(report.rmse),
    maxResidual: num(report.max_residual ?? report.maxResidual),
    reviewer: report.reviewer != null ? String(report.reviewer) : null,
    reviewedAt: report.reviewed_at != null ? String(report.reviewed_at) : report.reviewedAt != null ? String(report.reviewedAt) : null,
    prodJobId: num(report.prod_job_id ?? report.prodJobId),
    raw: report,
    releaseOk,
    label
  };
}

export function gateTagType(gate: QcGate): 'success' | 'danger' | 'warning' | 'info' {
  if (gate === 'PASS') return 'success';
  if (gate === 'FAIL') return 'danger';
  if (gate === 'WARN') return 'warning';
  return 'info';
}
