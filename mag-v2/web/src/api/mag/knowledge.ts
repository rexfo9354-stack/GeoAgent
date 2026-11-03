import request from '@/utils/request';
import type { ApiResult } from '@/types/api';

export type KnowledgeDocument = {
  id: number;
  title: string;
  source?: string;
  docType: string;
  embeddingModel: string;
  embeddingDim: number;
  chunkCount: number;
  status: string;
  createdBy?: string;
  createdAt?: string;
  updatedAt?: string;
};

export type KnowledgeIngestResult = {
  taskId: number;
  documentId: number;
  chunkCount: number;
  embeddingModel: string;
  durationMs: number;
};

export type KnowledgeHit = {
  documentId: number;
  title: string;
  source?: string;
  page?: number;
  seqNo: number;
  content: string;
  score: number;
};

export type KnowledgeSearchResult = {
  status: string;
  query: string;
  tenantId: number;
  embeddingModel: string;
  tookMs: number;
  hits: KnowledgeHit[];
};

export type KnowledgeTask = {
  id: number;
  tenantId: number;
  documentId?: number;
  status: string;
  chunkCount: number;
  errorMsg?: string;
  durationMs?: number;
  createdAt?: string;
  finishedAt?: string;
};

export function knowledgeIngest(title: string, content: string, source?: string) {
  return request.post<any, ApiResult<KnowledgeIngestResult>>('/mag/knowledge/documents', {
    title,
    content,
    source: source || 'console',
    docType: 'text'
  }, { timeout: 120000 });
}

/** dense=向量 / sparse=trgm / bm25=全文 ts_rank_cd / hybrid=三路 RRF */
export type KnowledgeSearchMode = 'dense' | 'sparse' | 'bm25' | 'hybrid';

export function knowledgeSearch(
  query: string,
  topK = 5,
  mode?: KnowledgeSearchMode,
  collectionCodes?: string[],
  rerank?: boolean
) {
  return request.post<any, ApiResult<KnowledgeSearchResult>>('/mag/knowledge/search', {
    query,
    topK,
    mode,
    collectionCodes,
    rerank
  });
}

export type KnowledgeCollection = {
  id: number;
  code: string;
  name: string;
  description?: string;
  chunkStrategy?: string;
  status?: string;
};

export function knowledgeCollections() {
  return request.get<any, ApiResult<KnowledgeCollection[]>>('/mag/knowledge/collections');
}

export function knowledgeCreateCollection(body: {
  code: string;
  name?: string;
  description?: string;
  chunkStrategy?: string;
}) {
  return request.post<any, ApiResult<{ id: number; code: string }>>('/mag/knowledge/collections', body);
}

/** 文件上传入库：Tika 解析 → 异步入库，返回 taskId（轮询 knowledgeTask） */
export function knowledgeUpload(file: File, title?: string, source?: string) {
  const fd = new FormData();
  fd.append('file', file);
  if (title) fd.append('title', title);
  if (source) fd.append('source', source);
  return request.post<any, ApiResult<{ taskId: number; status: string; message: string }>>(
    '/mag/knowledge/documents/upload',
    fd,
    { timeout: 180000 }
  );
}

/** 重新向量化：保留分块，按当前 Embedding 模型重算 */
export function knowledgeReembed(id: number) {
  return request.post<any, ApiResult<{
    documentId: number; chunkCount: number; embeddingModel: string; durationMs: number;
  }>>(`/mag/knowledge/documents/${id}/reembed`, {}, { timeout: 300000 });
}

/** 混合检索调试：稠密 / 稀疏 / RRF 融合三路对照 */
export type KnowledgeDebugHit = KnowledgeHit & {
  denseRank?: number;
  sparseRank?: number;
  denseScore?: number;
  sparseScore?: number;
  matchedBy?: 'DENSE' | 'SPARSE' | 'BOTH';
};

export type KnowledgeDebugResult = {
  status: string;
  query: string;
  tenantId: number;
  tookMs: number;
  config: {
    topK: number;
    candidateK: number;
    sparseMinScore: number;
    rrfK: number;
    embeddingModel: string;
  };
  timings: { denseMs: number; sparseMs: number; fuseMs: number };
  dense: KnowledgeDebugHit[];
  sparse: KnowledgeDebugHit[];
  hybrid: KnowledgeDebugHit[];
};

export function knowledgeSearchDebug(query: string, topK = 5, candidateK?: number) {
  return request.post<any, ApiResult<KnowledgeDebugResult>>('/mag/knowledge/search/debug', {
    query,
    topK,
    candidateK
  });
}

/** 文档分块预览 */
export type KnowledgeChunk = {
  seq_no: number;
  page?: number;
  content: string;
  char_count: number;
};

export type KnowledgeChunkResult = {
  document: KnowledgeDocument;
  chunkCount: number;
  chunks: KnowledgeChunk[];
};

export function knowledgeChunks(id: number) {
  return request.get<any, ApiResult<KnowledgeChunkResult>>(`/mag/knowledge/documents/${id}/chunks`);
}

/**
 * 知识库服务实际返回 snake_case（doc_type / chunk_count / created_at...），
 * 与上面的类型声明不一致——在 API 层统一归一，避免每个调用方各修一次。
 * （此前工作台与知识库页的「总切片数」都因读到 undefined 而恒为 0）
 */
function normalizeDoc(d: Record<string, unknown>): KnowledgeDocument {
  const r = d as Record<string, any>;
  return {
    id: r.id,
    title: r.title,
    source: r.source,
    docType: r.docType ?? r.doc_type,
    embeddingModel: r.embeddingModel ?? r.embedding_model,
    embeddingDim: r.embeddingDim ?? r.embedding_dim,
    chunkCount: r.chunkCount ?? r.chunk_count ?? 0,
    status: r.status,
    createdBy: r.createdBy ?? r.created_by,
    createdAt: r.createdAt ?? r.created_at,
    updatedAt: r.updatedAt ?? r.updated_at
  };
}

export function knowledgeList() {
  return request.get<any, ApiResult<KnowledgeDocument[]>>('/mag/knowledge/documents').then((res) => {
    if (Array.isArray(res?.data)) res.data = res.data.map(normalizeDoc);
    return res;
  });
}

export function knowledgeDelete(id: number) {
  return request.delete<any, ApiResult<Map<string, unknown>>>(`/mag/knowledge/documents/${id}`);
}

export function knowledgeTask(id: number) {
  return request.get<any, ApiResult<KnowledgeTask>>(`/mag/knowledge/tasks/${id}`);
}

// ---------- 检索评测（阶段4-F） ----------

export type EvalCase = {
  id: number;
  tenantId: number;
  question: string;
  expectedTitle: string;
  /** 多正例标题（V7）；非空时优先于 expectedTitle */
  expectedTitles?: string[];
  negative?: boolean;
  expectedDocumentId?: number | null;
  expectedDocumentIds?: number[];
  createdAt?: string;
};

export type EvalRunItem = {
  question: string;
  expected: string;
  actual: string;
  score: number;
  hit: boolean;
  rank?: number;
  ranks?: number[];
  /** 逐题的 recall@k / nDCG@k 明细，键为 k */
  recall?: Record<string, number>;
  ndcg?: Record<string, number>;
  error?: string;
};

/** 指标快照：recall/ndcg 是 k→分值 的曲线，其余是单值 */
export type EvalMetrics = {
  positiveTotal?: number;
  negativeTotal?: number;
  hitRate?: number;
  recallAtK?: number;
  mrr?: number;
  ndcg?: number;
  refusalRate?: number;
  ks?: number[];
  recall?: Record<string, number>;
  ndcgAtK?: Record<string, number>;
};

export type EvalRun = {
  id: number;
  tenantId: number;
  total: number;
  top1Hits: number;
  hitRate: number;
  recallAtK?: number;
  mrr?: number;
  ndcg?: number;
  refusalRate?: number;
  mode?: string | null;
  rerank?: boolean;
  topK?: number;
  batchId?: string | null;
  /** JSON 字符串（服务端原样返回） */
  metrics?: string;
  createdAt?: string;
  detail?: string;
};

export type EvalRunResult = {
  runId: number;
  total: number;
  positiveTotal?: number;
  negativeTotal?: number;
  top1Hits: number;
  hitRate: number;
  recallAtK?: number;
  mrr?: number;
  ndcg?: number;
  refusalRate?: number;
  mode?: string;
  rerank?: boolean;
  topK?: number;
  ks?: number[];
  recallCurve?: Record<string, number>;
  ndcgCurve?: Record<string, number>;
  batchId?: string;
  config?: Record<string, unknown>;
  detail: EvalRunItem[];
};

export type EvalMatrixRow = EvalRunResult & { error?: string };

export type EvalMatrixResult = {
  batchId: string;
  total: number;
  ks: number[];
  /** 重排服务是否真的可用；false 时 rerank 开关是空转的 */
  rerankActive?: boolean;
  runs: EvalMatrixRow[];
  best?: { mode?: string; rerank?: boolean; runId?: number; recallCurve?: Record<string, number> };
};

export type EvalRunOptions = {
  mode?: 'dense' | 'sparse' | 'bm25' | 'hybrid';
  rerank?: boolean;
  topK?: number;
  ks?: number[];
  minScore?: number;
};

export function evalCases() {
  return request.get<any, ApiResult<EvalCase[]>>('/mag/knowledge/eval/cases');
}

export function evalCaseCreate(question: string, expectedTitle: string) {
  return request.post<any, ApiResult<{ ok: boolean }>>('/mag/knowledge/eval/cases', {
    question,
    expectedTitle
  });
}

export function evalCaseDelete(id: number) {
  return request.delete<any, ApiResult<{ deleted: number }>>(`/mag/knowledge/eval/cases/${id}`);
}

export function evalRun(opts?: EvalRunOptions) {
  return request.post<any, ApiResult<EvalRunResult>>(
    '/mag/knowledge/eval/run',
    opts ?? {},
    { timeout: 300000 }
  );
}

/** 配置矩阵：一次跑 modes × rerankOptions，结果共享 batchId */
export function evalRunMatrix(opts?: EvalRunOptions & {
  modes?: EvalRunOptions['mode'][];
  rerankOptions?: boolean[];
}) {
  return request.post<any, ApiResult<EvalMatrixResult>>(
    '/mag/knowledge/eval/run/matrix',
    opts ?? {},
    { timeout: 600000 }
  );
}

export function evalBatch(batchId: string) {
  return request.get<any, ApiResult<EvalRun[]>>(`/mag/knowledge/eval/runs/batch/${batchId}`);
}

export function evalRuns() {
  return request.get<any, ApiResult<EvalRun[]>>('/mag/knowledge/eval/runs');
}

export function evalRunDetail(id: number) {
  return request.get<any, ApiResult<EvalRun>>(`/mag/knowledge/eval/runs/${id}`);
}
