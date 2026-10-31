import request from '@/utils/request';
import { postSse, type SseHandler } from '@/utils/sse';
import type { ApiResult } from '@/types/api';

// ---------- Prompt 模板（阶段4-A） ----------

export type PromptTemplate = {
  id: number;
  code: string;
  name: string;
  content: string;
  version: number;
  status: string;
  tenantId: number;
  createdBy?: string;
  createdAt?: string;
  updatedAt?: string;
};

export function promptList() {
  return request.get<any, ApiResult<PromptTemplate[]>>('/mag/model/prompts');
}

export function promptCreate(body: { code: string; name?: string; content: string; note?: string }) {
  return request.post<any, ApiResult<{ code: string; version: number }>>('/mag/model/prompts', body);
}

export function promptUpdate(code: string, body: { content: string; note?: string }) {
  return request.put<any, ApiResult<{ code: string; version: number }>>(`/mag/model/prompts/${code}`, body);
}

export function promptDisable(code: string) {
  return request.put<any, ApiResult<void>>(`/mag/model/prompts/${code}/disable`);
}

/** 版本历史（列表不含正文） */
export type PromptVersion = {
  id: number;
  code: string;
  name?: string;
  version: number;
  note?: string;
  createdBy?: string;
  createdAt?: string;
  contentLength?: number;
  content?: string;
};

export function promptVersions(code: string) {
  return request.get<any, ApiResult<PromptVersion[]>>(`/mag/model/prompts/${code}/versions`);
}

export function promptVersion(code: string, version: number) {
  return request.get<any, ApiResult<PromptVersion>>(`/mag/model/prompts/${code}/versions/${version}`);
}

/** 回滚到历史版本（会生成新版本号，历史不丢） */
export function promptRestore(code: string, version: number) {
  return request.post<any, ApiResult<{ code: string; version: number }>>(
    `/mag/model/prompts/${code}/versions/${version}/restore`
  );
}

/** 在线试跑：variables 渲染 {{var}} 后作为 system 调模型 */
export type PromptRunResult = {
  code: string;
  version: number;
  rendered: string;
  answer: string;
  tookMs: number;
};

export function promptRun(code: string, body: {
  question: string;
  variables?: Record<string, string>;
  temperature?: number;
}) {
  return request.post<any, ApiResult<PromptRunResult>>(
    `/mag/model/prompts/${code}/run`, body, { timeout: 150000 }
  );
}

// ---------- 应用发布（阶段4-B） ----------

export type AgentApp = {
  id: number;
  appKey: string;
  name: string;
  description?: string;
  promptCode: string;
  /** Stage C：冻结的 Prompt 版本；缺省跟随最新 */
  promptVersion?: number | null;
  tools: string;
  knowledge: boolean;
  knowledgeCollections?: string;
  chatProvider?: string;
  chatModel?: string;
  knowledgeMode?: string;
  rerankMode?: string;
  apiKey: string;
  /** 列表/详情脱敏展示；完整 apiKey 仅创建/轮换时返回 */
  apiKeyMasked?: string;
  status: string;
  tenantId: number;
  createdBy?: string;
  createdAt?: string;
  updatedAt?: string;
};

export function appList() {
  return request.get<any, ApiResult<AgentApp[]>>('/mag/model/apps');
}

export function appCreate(body: {
  appKey: string; name: string; description?: string;
  promptCode?: string; tools?: string; knowledge?: boolean;
}) {
  return request.post<any, ApiResult<{ appKey: string; apiKey: string }>>('/mag/model/apps', body);
}

export function appUpdate(appKey: string, body: Partial<{
  name: string; description: string; promptCode: string; tools: string; knowledge: boolean;
  knowledgeCollections: string; chatProvider: string; chatModel: string;
  knowledgeMode: string; rerankMode: string;
}>) {
  return request.put<any, ApiResult<void>>(`/mag/model/apps/${appKey}`, body);
}

export function appDisable(appKey: string) {
  return request.put<any, ApiResult<void>>(`/mag/model/apps/${appKey}/disable`);
}

export function appRotateKey(appKey: string) {
  return request.post<any, ApiResult<{ appKey: string; apiKey: string }>>(`/mag/model/apps/${appKey}/rotate-key`);
}

/** Stage B：应用启用/调试预检 */
export type AppPrecheckResult = {
  appKey: string;
  ready: boolean;
  checks: Array<{ key: string; label: string; pass: boolean; detail: string }>;
  promptCode?: string;
  promptVersion?: number | null;
};

export function appPrecheck(appKey: string) {
  return request.get<any, ApiResult<AppPrecheckResult>>(`/mag/model/apps/${appKey}/precheck`);
}

/** Stage C：冻结 Prompt 版本 */
export function appFreezePrompt(appKey: string, version?: number) {
  return request.post<any, ApiResult<{ appKey: string; promptCode: string; promptVersion: number }>>(
    `/mag/model/apps/${appKey}/freeze-prompt`,
    version != null ? { version } : {}
  );
}

/** 应用调试：按 appKey 装配 Prompt 后试跑一次对话 */
export type AppDebugResult = {
  appKey: string;
  answer: string;
  promptCode: string;
  promptVersion: number;
  systemPrompt: string;
  tools: string[];
  knowledge: boolean;
  tookMs: number;
};

export function appDebug(appKey: string, body: {
  question: string;
  history?: { role: string; content: string }[];
  temperature?: number;
}) {
  return request.post<any, ApiResult<AppDebugResult>>(
    `/mag/model/apps/${appKey}/debug`, body, { timeout: 150000 }
  );
}

/** 应用调试（流式）：事件 meta / delta{text} / done{tookMs} / error{message} */
export function appDebugStream(
  appKey: string,
  body: { question: string; history?: { role: string; content: string }[]; temperature?: number },
  onEvent: SseHandler,
  signal?: AbortSignal
) {
  return postSse(`/mag/model/apps/${appKey}/debug/stream`, body, onEvent, signal);
}

// ---------- MCP 外部工具目录（阶段5：只读代理 mag-agent-service） ----------

/** 外部 MCP Server 连接状态 */
export type McpServer = {
  name?: string;
  url?: string;
  enabled?: boolean;
  ok?: boolean;
  toolCount?: number;
  error?: string | null;
  /** agent-service 未启用 MCP 时的说明（与 name/url 互斥） */
  note?: string;
};

/** 外部 MCP 工具项（server 侧列举失败时 name 为空、ok=false） */
export type McpTool = {
  server?: string;
  name?: string | null;
  description?: string | null;
  /** 工具参数 JSON Schema（工作流工具节点据此生成表单） */
  inputSchema?: {
    type?: string;
    properties?: Record<string, any>;
    required?: string[];
  } | null;
  ok?: boolean;
  error?: string;
};

export function mcpServers() {
  return request.get<any, ApiResult<McpServer[]>>('/mag/model/mcp/servers');
}

export function mcpTools() {
  return request.get<any, ApiResult<McpTool[]>>('/mag/model/mcp/tools');
}

/** 测试调用一次 MCP 工具（管理页 / 工作流调试） */
export type McpCallResult = {
  server?: string;
  tool?: string;
  result?: string;
  raw?: any;
  isError?: boolean;
  elapsedMs?: number;
};

export function mcpCall(body: { server: string; tool: string; arguments?: Record<string, unknown> }) {
  return request.post<any, ApiResult<McpCallResult>>('/mag/model/mcp/call', body, { timeout: 120000 });
}

// ---------- MCP Server 登记（P2-4：平台持久化 + 动态注册） ----------

/** 管理页一行：source=db 可编辑，source=yaml 为 agent-service 静态配置（只读） */
export type McpServerRow = {
  id?: number;
  name?: string;
  url?: string;
  enabled?: boolean;
  authType?: string;
  headerName?: string | null;
  description?: string | null;
  hasSecret?: boolean;
  source?: 'db' | 'yaml';
  status?: string;
  lastSyncAt?: string;
  ok?: boolean;
  toolCount?: number;
  error?: string | null;
  note?: string;
};

export type McpServerBody = {
  name: string;
  url: string;
  enabled?: boolean;
  authType?: 'none' | 'bearer' | 'header';
  headerName?: string;
  secret?: string;
  description?: string;
};

export function mcpServerList() {
  return request.get<any, ApiResult<McpServerRow[]>>('/mag/mcp/servers');
}

export function createMcpServer(body: McpServerBody) {
  return request.post<any, ApiResult<McpServerRow>>('/mag/mcp/servers', body);
}

export function updateMcpServer(id: number, body: McpServerBody) {
  return request.put<any, ApiResult<McpServerRow>>(`/mag/mcp/servers/${id}`, body);
}

export function deleteMcpServer(id: number) {
  return request.delete<any, ApiResult<{ id: number; deleted: boolean }>>(`/mag/mcp/servers/${id}`);
}

export function setMcpServerEnabled(id: number, enabled: boolean) {
  return request.put<any, ApiResult<McpServerRow>>(`/mag/mcp/servers/${id}/enabled`, null, {
    params: { enabled }
  });
}

export function refreshMcpServer(id: number) {
  return request.post<any, ApiResult<McpServerRow>>(`/mag/mcp/servers/${id}/refresh`);
}


// ---------- Provider 管理（阶段4-E） ----------

export type ModelProvider = {
  id: number;
  name: string;
  type: string;
  baseUrl: string;
  apiKeyMasked?: string;
  defaultModel?: string;
  timeoutSeconds: number;
  enabled: boolean;
  tenantId: number;
  createdAt?: string;
  updatedAt?: string;
};

export function providerList() {
  return request.get<any, ApiResult<ModelProvider[]>>('/mag/model/providers');
}

export function providerCreate(body: {
  name: string; type?: string; baseUrl: string; apiKey?: string;
  defaultModel?: string; timeoutSeconds?: number;
}) {
  return request.post<any, ApiResult<{ name: string }>>('/mag/model/providers', body);
}

export function providerUpdate(name: string, body: Partial<{
  type: string; baseUrl: string; apiKey: string; defaultModel: string; timeoutSeconds: number;
}>) {
  return request.put<any, ApiResult<void>>(`/mag/model/providers/${name}`, body);
}

export function providerToggle(name: string, enabled: boolean) {
  return request.put<any, ApiResult<void>>(`/mag/model/providers/${name}/toggle`, { enabled });
}

/** 连通性测试结果 */
export type ProviderTestResult = {
  name: string;
  baseUrl?: string;
  defaultModel?: string;
  ok: boolean;
  latencyMs: number;
  modelCount: number;
  models: string[];
  message: string;
};

export function providerTest(name: string) {
  return request.post<any, ApiResult<ProviderTestResult>>(
    `/mag/model/providers/${name}/test`, {}, { timeout: 30000 }
  );
}

export function providerModels(name: string) {
  return request.get<any, ApiResult<string[]>>(`/mag/model/providers/${name}/models`, { timeout: 30000 });
}

// ---------- 模型供应商市场（本地 catalog → 一键安装） ----------

export type MarketplaceItem = {
  id: string;
  name: string;
  vendor?: string;
  type?: string;
  baseUrl: string;
  defaultModel?: string;
  models?: string[];
  timeoutSeconds?: number;
  capabilities?: string[];
  description?: string;
  docsUrl?: string;
  icon?: string;
  sort?: number;
  installed?: boolean;
  enabled?: boolean;
};

export function marketplaceList() {
  return request.get<any, ApiResult<MarketplaceItem[]>>('/mag/model/marketplace');
}

export function marketplaceInstall(id: string, body?: { apiKey?: string; enable?: boolean }) {
  return request.post<any, ApiResult<{ name: string; created: boolean; installed: boolean; message?: string }>>(
    `/mag/model/marketplace/${id}/install`,
    body || {}
  );
}

// ---------- Agent 工具市场（marketplace/tools → Redis 绑定） ----------

export type ToolMarketplaceItem = {
  id: string;
  name?: string;
  vendor?: string;
  type?: string;
  category?: string;
  baseUrl?: string;
  description?: string;
  docsUrl?: string;
  icon?: string;
  sort?: number;
  status?: string;
  installed?: boolean;
  enabled?: boolean;
  healthy?: boolean | null;
  tools?: Array<{ name?: string; bucket?: string; description?: string }>;
  capabilities?: string[];
  auth?: { optional?: boolean; env?: string; registerUrl?: string };
};

export function toolMarketplaceList() {
  return request.get<any, ApiResult<ToolMarketplaceItem[]>>('/mag/model/marketplace/tools');
}

export function toolMarketplaceInstall(
  id: string,
  body?: { apiKey?: string; enable?: boolean; createdBy?: string; baseUrl?: string }
) {
  return request.post<
    any,
    ApiResult<{
      id: string;
      created: boolean;
      installed: boolean;
      toolNames?: string[];
      message?: string;
      healthy?: boolean;
    }>
  >(`/mag/model/marketplace/tools/${id}/install`, body || {});
}

/** IGRF 点查（经 BFF → agent → algo） */
export function geomagPoint(body: { lon: number; lat: number; altM?: number; time?: string }) {
  return request.post<any, ApiResult<Record<string, unknown>>>('/mag/model/tools/geomag/point', body);
}

/** IGRF 网格（GeoJSON / CZML） */
export function geomagGrid(body: {
  west: number;
  south: number;
  east: number;
  north: number;
  altM?: number;
  time?: string;
  stepDeg?: number;
  format?: string;
  field?: string;
}) {
  return request.post<any, ApiResult<Record<string, unknown>>>('/mag/model/tools/geomag/grid', body, {
    timeout: 120000
  });
}

// ---------- 用量（阶段4-D） ----------

export type UsageSummary = {
  caller: string; provider: string; model: string;
  calls: number; promptTokens: number; completionTokens: number; totalTokens: number;
};

export type UsageRecord = {
  id: number; caller: string; provider: string; model: string;
  promptTokens: number; completionTokens: number; totalTokens: number; createdAt: string;
};

export type UsageOverview = {
  windowStart: number;
  globalCount: number;
  totals: { calls: number; promptTokens: number; completionTokens: number; totalTokens: number };
  summary24h: UsageSummary[];
  recent: UsageRecord[];
};

export function modelUsage() {
  return request.get<any, ApiResult<UsageOverview>>('/mag/model/usage');
}

/** 趋势点位 */
export type UsagePoint = {
  bucket: string;
  calls: number;
  promptTokens: number;
  completionTokens: number;
  totalTokens: number;
};

export type UsageTimeseries = { bucket: 'hour' | 'day'; hours: number; points: UsagePoint[] };

export function modelUsageTimeseries(bucket: 'hour' | 'day' = 'hour', hours = 24) {
  return request.get<any, ApiResult<UsageTimeseries>>(
    `/mag/model/usage/timeseries?bucket=${bucket}&hours=${hours}`
  );
}

/** 分布项（模型 / 调用方 / Provider） */
export type UsageBreakdownItem = {
  name: string;
  calls: number;
  promptTokens: number;
  completionTokens: number;
  totalTokens: number;
};

export function modelUsageBreakdown(dim: 'model' | 'caller' | 'provider' = 'model', hours = 168) {
  return request.get<any, ApiResult<{ dim: string; hours: number; items: UsageBreakdownItem[] }>>(
    `/mag/model/usage/breakdown?dim=${dim}&hours=${hours}`
  );
}
