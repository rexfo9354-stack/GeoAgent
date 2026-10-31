import { useRouter } from 'vue-router';

/**
 * LangChain4j 编排域血缘跳转：
 * Prompt / Provider / MCP / Workflow ↔ 应用管理 ↔ 智航对话
 * 只做路由与查询参数约定。
 */
export function useAgentLineage() {
  const router = useRouter();

  function toPrompt(opts?: { code?: string | null }) {
    const query: Record<string, string> = {};
    if (opts?.code) query.code = opts.code;
    return router.push({ path: '/pp/prompt', query });
  }

  function toApp(opts?: { appKey?: string | null; debug?: boolean }) {
    const query: Record<string, string> = {};
    if (opts?.appKey) query.appKey = opts.appKey;
    if (opts?.debug) query.debug = '1';
    return router.push({ path: '/pp/agent-app', query });
  }

  function toProvider(opts?: { name?: string | null }) {
    const query: Record<string, string> = {};
    if (opts?.name) query.name = opts.name;
    return router.push({ path: '/pp/model-provider', query });
  }

  function toUsage(opts?: { caller?: string | null; model?: string | null }) {
    const query: Record<string, string> = {};
    if (opts?.caller) query.caller = opts.caller;
    if (opts?.model) query.model = opts.model;
    return router.push({ path: '/pp/model-usage', query });
  }

  function toMcp(opts?: { server?: string | null }) {
    const query: Record<string, string> = {};
    if (opts?.server) query.server = opts.server;
    return router.push({ path: '/pp/mcp', query });
  }

  function toWorkflow(opts?: { key?: string | null }) {
    const query: Record<string, string> = {};
    if (opts?.key) query.key = opts.key;
    return router.push({ path: '/pp/workflow', query });
  }

  function toChat(opts?: { appKey?: string | null }) {
    const query: Record<string, string> = {};
    if (opts?.appKey) query.appKey = opts.appKey;
    return router.push({ path: '/pp/agent-chat', query });
  }

  function toKnowledge() {
    return router.push({ path: '/pp/knowledge' });
  }

  return { toPrompt, toApp, toProvider, toUsage, toMcp, toWorkflow, toChat, toKnowledge };
}

/** 解析应用 tools JSON，抽出 MCP server/tool 名 */
export function parseAppToolRefs(toolsJson?: string | null): {
  platform: string[];
  mcpAll: boolean;
  mcpTools: string[];
  knowledge: boolean;
} {
  let list: string[] = [];
  try {
    const arr = JSON.parse(toolsJson || '[]');
    list = Array.isArray(arr) ? arr.map(String) : [];
  } catch {
    list = [];
  }
  return {
    platform: list.filter((t) => !t.startsWith('mcp') && t !== 'knowledgeSearch'),
    mcpAll: list.includes('mcp'),
    mcpTools: list.filter((t) => t.startsWith('mcp:') && t.length > 4).map((t) => t.slice(4)),
    knowledge: list.includes('knowledgeSearch')
  };
}
