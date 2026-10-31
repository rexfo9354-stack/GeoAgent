import type { AgentApp, McpTool, PromptTemplate } from '@/api/mag/model';
import { parseAppToolRefs } from '@/composables/useAgentLineage';

export interface AppReadinessCheck {
  key: string;
  label: string;
  pass: boolean;
  detail: string;
}

/**
 * 应用「可启用/调试」前端预检（Stage B）。
 */
export function evaluateAppReadiness(
  app: AgentApp | null | undefined,
  opts?: {
    prompts?: PromptTemplate[];
    mcpTools?: McpTool[];
    gatewayOk?: boolean | null;
  }
): { ready: boolean; checks: AppReadinessCheck[] } {
  if (!app) {
    return {
      ready: false,
      checks: [{ key: 'exist', label: '应用存在', pass: false, detail: '未选择应用' }]
    };
  }
  const refs = parseAppToolRefs(app.tools);
  const prompts = opts?.prompts ?? [];
  const mcpTools = (opts?.mcpTools ?? []).filter((t) => t.name && t.ok !== false);
  const promptOk =
    !app.promptCode ||
    app.promptCode === 'default' ||
    prompts.some((p) => p.code === app.promptCode && p.status === 'ACTIVE');
  const mcpOk =
    !refs.mcpAll && refs.mcpTools.length === 0
      ? true
      : refs.mcpAll
        ? mcpTools.length > 0
        : refs.mcpTools.every((n) => mcpTools.some((t) => t.name === n));
  const statusOk = app.status === 'ACTIVE' || app.status === 'DRAFT' || !!app.status;
  const checks: AppReadinessCheck[] = [
    {
      key: 'prompt',
      label: 'Prompt 可用',
      pass: promptOk,
      detail: app.promptCode === 'default' ? '内置 default' : `promptCode=${app.promptCode || '—'}`
    },
    {
      key: 'mcp',
      label: 'MCP 工具可达',
      pass: mcpOk,
      detail: refs.mcpAll
        ? `全部 MCP（目录 ${mcpTools.length}）`
        : refs.mcpTools.length
          ? `指定 ${refs.mcpTools.join(', ')}`
          : '未声明 MCP'
    },
    {
      key: 'status',
      label: '应用状态',
      pass: statusOk && app.status !== 'DISABLED',
      detail: app.status || '—'
    }
  ];
  if (opts?.gatewayOk != null) {
    checks.push({
      key: 'gateway',
      label: '模型网关',
      pass: !!opts.gatewayOk,
      detail: opts.gatewayOk ? '探活通过' : '探活失败或未知'
    });
  }
  return { ready: checks.every((c) => c.pass), checks };
}
