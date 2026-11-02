import type { WorkflowNodeType } from '@/api/mag/workflow';

/** 节点类型元信息（调色板、画布节点、配置面板共用同一份） */
export type NodeMeta = { label: string; icon: string; color: string; hint: string; group: string };

export const NODE_META: Record<WorkflowNodeType, NodeMeta> = {
  start: { label: '开始', icon: '▶', color: '#409eff', hint: '定义输入变量', group: '入口' },
  end: { label: '结束', icon: '■', color: '#f56c6c', hint: '定义输出字段', group: '出口' },
  llm: { label: 'LLM', icon: '✦', color: '#7c5cff', hint: '调用模型网关', group: '基础' },
  knowledge: { label: '知识检索', icon: '❏', color: '#13c2c2', hint: '地磁知识库召回', group: '基础' },
  template: { label: '模板转换', icon: '⌗', color: '#2f9e44', hint: '变量拼接文本', group: '基础' },
  'if-else': { label: '条件分支', icon: '◈', color: '#faad14', hint: '多条件 AND/OR', group: '逻辑' },
  'question-classifier': { label: '问题分类', icon: '⑂', color: '#eb2f96', hint: 'LLM 意图分类', group: '逻辑' },
  aggregator: { label: '变量聚合', icon: '⧉', color: '#08979c', hint: '多分支汇聚', group: '逻辑' },
  iteration: { label: '迭代', icon: '⇉', color: '#0b7285', hint: '数组逐元素执行子流程', group: '逻辑' },
  loop: { label: '循环', icon: '↻', color: '#6741d9', hint: '条件为真反复执行子流程', group: '逻辑' },
  http: { label: 'HTTP 请求', icon: '⇄', color: '#d46b08', hint: '白名单域名调用', group: '工具' },
  tool: { label: 'MCP 工具', icon: '⚒', color: '#2b6cb0', hint: '调用 MCP Server 工具', group: '工具' },
  'agent-app': { label: '应用调用', icon: '◎', color: '#c2255c', hint: '按 appKey 调多智能体应用（含 FC）', group: '智能体' },
  'duty-briefing': { label: '值班简报', icon: '▣', color: '#e8590c', hint: '并行采集 + AI 汇总（agentic）', group: '智能体' },
  supervisor: { label: '多智能体编排', icon: '☰', color: '#00d4ff', hint: '子图内自定义子智能体 + Supervisor 动态路由', group: '智能体' },
  condition: { label: '条件（旧）', icon: '◇', color: '#bfbfbf', hint: '单表达式，兼容旧图', group: '工具' }
};

export const OPERATORS = [
  { value: 'is', label: '等于' },
  { value: 'is_not', label: '不等于' },
  { value: 'contains', label: '包含' },
  { value: 'not_contains', label: '不包含' },
  { value: 'starts_with', label: '开头是' },
  { value: 'ends_with', label: '结尾是' },
  { value: 'empty', label: '为空' },
  { value: 'not_empty', label: '不为空' },
  { value: '>', label: '大于' },
  { value: '<', label: '小于' },
  { value: '>=', label: '大于等于' },
  { value: '<=', label: '小于等于' },
  { value: 'in', label: '属于（逗号分隔）' },
  { value: 'not_in', label: '不属于（逗号分隔）' }
];

/** 出边分支（与后端 WorkflowGraphValidator / 执行器的 condition 对齐） */
export function branchesOf(type: WorkflowNodeType, config: Record<string, any>): { key: string; label: string }[] {
  if (type === 'if-else') {
    const cases = (config.cases || []).map((c: any) => ({ key: c.id, label: c.name || c.id }));
    return [...cases, { key: 'else', label: '否则' }];
  }
  if (type === 'question-classifier') {
    return (config.classes || []).map((c: any) => ({ key: c.id, label: c.name || c.id }));
  }
  if (type === 'condition') {
    return [
      { key: 'true', label: 'true' },
      { key: 'false', label: 'false' }
    ];
  }
  return [];
}

/** 节点输出字段（与后端 WorkflowVariables 命名空间对齐） */
export function outputKeysOf(type: WorkflowNodeType): string[] {
  switch (type) {
    case 'llm':
      return ['text', 'model'];
    case 'knowledge':
      return ['result', 'citations', 'status'];
    case 'template':
    case 'aggregator':
      return ['output'];
    case 'http':
      return ['status', 'body', 'json'];
    case 'tool':
      return ['output', 'raw'];
    case 'agent-app':
      return ['answer', 'text', 'appKey', 'elapsedMs'];
    case 'duty-briefing':
      return ['briefing', 'text', 'answer', 'mode', 'elapsedMs'];
    case 'supervisor':
      return ['answer', 'text', 'mode', 'routedAgents', 'elapsedMs', 'degraded', 'runId'];
    case 'question-classifier':
      return ['class_id', 'class_name'];
    case 'iteration':
      return ['output', 'length'];
    case 'loop':
      return ['output', 'iterations'];
    case 'condition':
      return ['result'];
    case 'end':
      return ['__final'];
    default:
      return [];
  }
}

/** 可作为子流程节点的类型（容器不再嵌套，避免多层子图） */
export const SUBGRAPH_NODE_TYPES: WorkflowNodeType[] = [
  'template',
  'llm',
  'knowledge',
  'http',
  'tool',
  'agent-app',
  'duty-briefing',
  'supervisor',
  'if-else',
  'question-classifier',
  'aggregator',
  'condition'
];
