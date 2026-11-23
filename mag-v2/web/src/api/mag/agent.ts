import request from '@/utils/request';
import { postSse, type SseHandler } from '@/utils/sse';
import type { ApiResult } from '@/types/api';

export type AgentChatMessage = {
  role: 'user' | 'assistant' | 'system';
  content: string;
  source?: string;
};

export type AgentIntent = {
  intent?: string;
  missionId?: number | null;
  deviceSn?: string | null;
  timeRange?: string | null;
  needClarify?: boolean;
  clarifyQuestion?: string | null;
  confidence?: number;
  rationale?: string | null;
};

export type AgentChatResult = {
  runId: string;
  status: string;
  planner: string;
  intent?: AgentIntent;
  plan?: {
    rationale?: string;
    intent?: AgentIntent;
    steps?: Array<{ tool: string; missionId?: number; limit?: number }>;
  };
  observations?: Array<{ seq: number; tool: string; ok: boolean; data?: unknown; error?: string }>;
  dify?: { status: string; note?: string; snippet?: string };
  /** 断言级忠实度（仅引用校验通过且有知识命中时出现） */
  faithfulness?: {
    claimCount: number;
    supported: number;
    partial: number;
    unsupported: number;
    uncited: number;
    supportRate: number;
    groundedRate: number;
    mode: string;
    verdict: 'OK' | 'LOW_FAITHFULNESS' | 'EMPTY';
    claims?: Array<{ text: string; refs: number[]; label: string; coverage: number; reason: string }>;
  };
  answer: string;
  messages?: AgentChatMessage[];
  durationMs?: number;
};

export type AgentRunRow = {
  runId: string;
  question: string;
  status: string;
  planner: string;
  difyStatus: string;
  answer?: string;
  durationMs?: number;
  createdAt?: string;
  operator?: string;
};

export type DashboardChatTurn = {
  status: string;
  note?: string;
  answer?: string;
  conversationId?: string;
};

export type AgentChatHistoryTurn = {
  role: 'user' | 'assistant';
  content: string;
};

export function agentChat(
  question: string,
  opts?: { history?: AgentChatHistoryTurn[]; conversationId?: string; appKey?: string }
) {
  return request.post<any, ApiResult<AgentChatResult>>('/mag/agent/chat', {
    question,
    history: opts?.history ?? [],
    conversationId: opts?.conversationId,
    appKey: opts?.appKey
  });
}

/** 提问（流式）：事件 meta{runId} / delta{text} / result{全量} / error{message}。走 LangChain4j AiServices。 */
export function agentChatStream(
  question: string,
  onEvent: SseHandler,
  signal?: AbortSignal,
  opts?: { history?: AgentChatHistoryTurn[]; conversationId?: string; appKey?: string }
) {
  return postSse(
    '/mag/agent/chat/stream',
    {
      question,
      history: opts?.history ?? [],
      conversationId: opts?.conversationId,
      appKey: opts?.appKey
    },
    onEvent,
    signal
  );
}

export function dashboardChat(question: string, conversationId?: string) {
  return request.post<any, ApiResult<DashboardChatTurn>>(
    '/mag/agent/dashboard-chat',
    { question, conversationId },
    { timeout: 120000 }
  );
}

export type GisMapContext = {
  view?: string;
  projectId?: number;
  selectedId?: number | null;
  bbox?: number[] | null;
};

export type GisSceneCommand = {
  op?: string;
  command?: string;
  payload?: Record<string, unknown>;
  view?: string;
  lon?: number;
  lat?: number;
  height?: number;
  bbox?: number[];
  id?: number;
  deviceId?: number;
  sceneTime?: number;
  sn?: string;
  layer?: string;
  visible?: boolean;
  basemap?: string;
};

export type GisAskResult = {
  intent?: string;
  answer?: string;
  conversationId?: string;
  citations?: Array<{ title?: string; source?: string; score?: number; snippet?: string; link?: string }>;
  business?: {
    devices?: Array<Record<string, unknown>>;
    missions?: Array<Record<string, unknown>>;
    observations?: unknown[];
  };
  sceneCommands?: GisSceneCommand[];
  channel?: string;
};

export function gisAsk(
  question: string,
  opts?: { conversationId?: string; forceMode?: string; mapContext?: GisMapContext }
) {
  return request.post<any, ApiResult<GisAskResult>>(
    '/mag/agent/gis-ask',
    {
      question,
      conversationId: opts?.conversationId,
      forceMode: opts?.forceMode,
      mapContext: opts?.mapContext
    },
    { timeout: 120000 }
  );
}

export function agentRecentRuns(limit = 20) {
  return request.get<any, ApiResult<AgentRunRow[]>>('/mag/agent/runs/recent', { params: { limit } });
}

export type AgentMultiResult = {
  answer: string;
  mode: string;
  trace?: Array<{ agent: string; ms: number }>;
  routedAgents?: string[];
  elapsedMs?: number;
  degraded?: boolean;
  error?: string;
  runId?: string;
};

/** 阶段7：Supervisor 路由式多智能体（设备运维/知识检索/空间天气 动态路由 + 汇总） */
export function agentMultiRun(question: string) {
  return request.post<any, ApiResult<AgentMultiResult>>(
    '/mag/agent/multi/run',
    { question },
    { timeout: 120000 }
  );
}

export function agentRunDetail(runId: string) {
  return request.get<any, ApiResult<{ run: AgentRunRow; toolCalls: unknown[] }>>(
    `/mag/agent/runs/${encodeURIComponent(runId)}`
  );
}
