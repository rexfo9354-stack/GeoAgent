import { mcpServers, mcpTools, type McpServer, type McpTool } from '@/api/mag/model';

export type McpCatalog = { servers: McpServer[]; tools: McpTool[] };

let cached: McpCatalog | null = null;
let pending: Promise<McpCatalog> | null = null;

/**
 * MCP 目录（服务器 + 工具）一次性拉取并缓存。
 * 工具节点配置面板与管理页共用，避免重复请求；force=true 用于「刷新工具」。
 */
export function loadMcpCatalog(force = false): Promise<McpCatalog> {
  if (!force) {
    if (cached) return Promise.resolve(cached);
    if (pending) return pending;
  }
  const p = Promise.all([mcpServers(), mcpTools()])
    .then(([s, t]) => {
      cached = { servers: s.data || [], tools: t.data || [] };
      return cached;
    })
    .finally(() => {
      if (pending === p) pending = null;
    });
  pending = p;
  return p;
}

export function invalidateMcpCatalog() {
  cached = null;
}
