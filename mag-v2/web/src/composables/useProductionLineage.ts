import { useRouter } from 'vue-router';

/**
 * 生产域五页血缘跳转：datasource → mag-production → algo/python → magmap
 * 只做路由与查询参数约定，不改后端契约。
 */
export function useProductionLineage() {
  const router = useRouter();

  function toProduction(opts?: {
    jobId?: number | null;
    batch?: string | null;
    magMapId?: number | null;
    create?: boolean;
    missionId?: number | null;
  }) {
    const query: Record<string, string> = {};
    if (opts?.jobId != null) query.jobId = String(opts.jobId);
    if (opts?.batch) query.sourceBatch = opts.batch;
    if (opts?.magMapId != null) query.magMapId = String(opts.magMapId);
    if (opts?.missionId != null) query.missionId = String(opts.missionId);
    if (opts?.create) query.create = '1';
    return router.push({ path: '/pp/mag-production', query });
  }

  function toAlgo(opts?: { prodJobId?: number | null; missionId?: number | null; taskId?: number | null }) {
    const query: Record<string, string> = {};
    if (opts?.prodJobId != null) query.prodJobId = String(opts.prodJobId);
    if (opts?.missionId != null) query.missionId = String(opts.missionId);
    if (opts?.taskId != null) query.taskId = String(opts.taskId);
    return router.push({ path: '/pp/algo', query });
  }

  function toPython(opts?: { prodJobId?: number | null }) {
    const query: Record<string, string> = {};
    if (opts?.prodJobId != null) query.prodJobId = String(opts.prodJobId);
    return router.push({ path: '/pp/python', query });
  }

  function toMagmap(opts?: { id?: number | null; sourceTaskId?: number | null }) {
    const query: Record<string, string> = {};
    if (opts?.id != null) query.id = String(opts.id);
    if (opts?.sourceTaskId != null) query.sourceTaskId = String(opts.sourceTaskId);
    return router.push({ path: '/pp/magmap', query });
  }

  function toDatasource(opts?: { batchNo?: string | null; id?: number | null }) {
    const query: Record<string, string> = {};
    if (opts?.batchNo) query.batchNo = opts.batchNo;
    if (opts?.id != null) query.id = String(opts.id);
    return router.push({ path: '/pp/datasource', query });
  }

  function toMission(missionId?: number | null) {
    if (missionId == null) return Promise.resolve();
    return router.push({ path: '/pp/tasks', query: { id: String(missionId) } });
  }

  return { toProduction, toAlgo, toPython, toMagmap, toDatasource, toMission };
}

/** Worker 流水线阶段顺序（与 MagAlgoPipelineExecutor 一致） */
export const PROD_PIPELINE_STAGES = ['preprocess', 'solve', 'qc', 'product'] as const;

export function pipelineStageIndex(stage?: string | null): number {
  if (!stage) return -1;
  const i = (PROD_PIPELINE_STAGES as readonly string[]).indexOf(stage);
  return i;
}
