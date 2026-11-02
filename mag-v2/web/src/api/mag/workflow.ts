import request from '@/utils/request';
import { postSse } from '@/utils/sse';
import type { ApiResult } from '@/types/api';

// ---------- LLM 工作流：节点图 + DAG 执行 + 校验 + 流式运行 ----------

export type WorkflowNodeType =
  | 'start'
  | 'llm'
  | 'knowledge'
  | 'condition'
  | 'if-else'
  | 'template'
  | 'http'
  | 'tool'
  | 'agent-app'
  | 'duty-briefing'
  | 'supervisor'
  | 'aggregator'
  | 'question-classifier'
  | 'iteration'
  | 'loop'
  | 'end';

export type WorkflowNode = {
  id: string;
  type: WorkflowNodeType;
  name?: string;
  /** 画布坐标（后端存 graph JSON 时原样保留，仅前端用） */
  x?: number;
  y?: number;
  config?: Record<string, any>;
};

export type WorkflowEdge = {
  id?: string;
  from: string;
  to: string;
  /** always=无条件；分支节点用 caseId / classId / else / true / false */
  condition?: string;
};

export type WorkflowGraph = {
  nodes: WorkflowNode[];
  edges: WorkflowEdge[];
};

export type LlmWorkflow = {
  id: number;
  workflowKey: string;
  name: string;
  description?: string;
  /** 后端存 JSON 字符串；读时可能已是对象 */
  graph: string | WorkflowGraph;
  status: string;
  /** 已发布为 MCP 工具 */
  published?: boolean;
  tenantId: number;
  createdBy?: string;
  createdAt?: string;
  updatedAt?: string;
};

export type WorkflowTraceItem = {
  nodeId: string;
  type: string;
  name?: string;
  status: string;
  ms?: number;
  attempts?: number;
  retried?: boolean;
  /** 节点解析后的输入（prompt/query/url 等） */
  input?: any;
  /** 节点完整输出（超长会被截断并标记） */
  output?: any;
  error?: string;
  branch?: string;
};

export type WorkflowRunResult = {
  runId: string;
  workflowKey?: string;
  status: string;
  /** 同步执行返回的是字符串；执行明细（runs/{runId}）返回的是解析后的对象 */
  output?: any;
  trace?: WorkflowTraceItem[];
  durationMs?: number;
  /** 运行接口用 error；执行明细用 errorMsg */
  error?: string;
  errorMsg?: string;
  input?: Record<string, any>;
  graph?: string | WorkflowGraph;
  createdAt?: string;
  finishedAt?: string;
};

export type WorkflowRunRow = {
  runId: string;
  workflowKey: string;
  status: string;
  durationMs?: number;
  createdAt?: string;
  errorMsg?: string;
};

export type WorkflowIssue = { level: string; nodeId?: string; message: string };

export type WorkflowValidation = {
  ok: boolean;
  errors: WorkflowIssue[];
  warnings: WorkflowIssue[];
  types: string[];
};

export function workflowList() {
  return request.get<any, ApiResult<LlmWorkflow[]>>('/mag/workflow/list');
}

export function workflowGet(key: string) {
  return request.get<any, ApiResult<LlmWorkflow>>(`/mag/workflow/${encodeURIComponent(key)}`);
}

export function workflowCreate(body: {
  workflowKey: string;
  name: string;
  description?: string;
  graph: WorkflowGraph;
}) {
  return request.post<any, ApiResult<LlmWorkflow>>('/mag/workflow', body);
}

export function workflowUpdate(key: string, body: {
  name?: string;
  description?: string;
  graph?: WorkflowGraph;
}) {
  return request.put<any, ApiResult<void>>(`/mag/workflow/${encodeURIComponent(key)}`, body);
}

export function workflowDisable(key: string) {
  return request.put<any, ApiResult<void>>(`/mag/workflow/${encodeURIComponent(key)}/disable`);
}

/** 发布 / 取消发布为 MCP 工具 */
export function workflowPublish(key: string, published = true) {
  return request.put<any, ApiResult<LlmWorkflow>>(
    `/mag/workflow/${encodeURIComponent(key)}/publish`,
    null,
    { params: { published } }
  );
}

/** 图校验（不运行）；不传 graph 则校验已保存版本 */
export function workflowValidate(key: string, graph?: WorkflowGraph) {
  return request.post<any, ApiResult<WorkflowValidation>>(
    `/mag/workflow/${encodeURIComponent(key)}/validate`,
    { graph }
  );
}

export function workflowRun(key: string, variables: Record<string, any>) {
  return request.post<any, ApiResult<WorkflowRunResult>>(
    `/mag/workflow/${encodeURIComponent(key)}/run`,
    { variables },
    { timeout: 180000 }
  );
}

/** 流式运行：node_started / node_finished / run_finished 实时事件 */
export function workflowRunStream(
  key: string,
  variables: Record<string, any>,
  onEvent: (name: string, data: any) => void,
  signal?: AbortSignal
) {
  return postSse(
    `/mag/workflow/${encodeURIComponent(key)}/run/stream`,
    { variables },
    onEvent,
    signal
  );
}

export type WorkflowNodeRunResult = {
  nodeId: string;
  status: string;
  output?: any;
  trace?: WorkflowTraceItem[];
  ms?: number;
  error?: string;
};

/** 单节点试运行：上游节点以 mock 输出补齐变量上下文 */
export function workflowRunNode(
  key: string,
  nodeId: string,
  variables: Record<string, any>,
  upstream: Record<string, Record<string, any>> = {}
) {
  return request.post<any, ApiResult<WorkflowNodeRunResult>>(
    `/mag/workflow/${encodeURIComponent(key)}/run-node`,
    { nodeId, variables, upstream },
    { timeout: 180000 }
  );
}

export function workflowCancel(runId: string) {
  return request.put<any, ApiResult<{ runId: string; status: string }>>(
    `/mag/workflow/runs/${encodeURIComponent(runId)}/cancel`
  );
}

export function workflowRecentRuns(limit = 20) {
  return request.get<any, ApiResult<WorkflowRunRow[]>>('/mag/workflow/runs/recent', { params: { limit } });
}

export function workflowRunDetail(runId: string) {
  return request.get<any, ApiResult<WorkflowRunResult>>(
    `/mag/workflow/runs/${encodeURIComponent(runId)}`
  );
}
