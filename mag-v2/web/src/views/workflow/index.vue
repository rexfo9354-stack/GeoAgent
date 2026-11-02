<script setup lang="ts">
import { computed, markRaw, nextTick, onMounted, onUnmounted, provide, ref, watch } from 'vue';
import { useRoute } from 'vue-router';
import { useVueFlow } from '@vue-flow/core';
import type { Connection, Edge, EdgeMouseEvent, Node, NodeMouseEvent } from '@vue-flow/core';

import {
  workflowCancel,
  workflowCreate,
  workflowDisable,
  workflowGet,
  workflowList,
  workflowPublish,
  workflowRecentRuns,
  workflowRunDetail,
  workflowRunNode,
  workflowRunStream,
  workflowUpdate,
  workflowValidate
} from '@/api/mag/workflow';
import { useAgentLineage } from '@/composables/useAgentLineage';

const route = useRoute();
const lineage = useAgentLineage();
import type {
  LlmWorkflow,
  WorkflowEdge,
  WorkflowGraph,
  WorkflowIssue,
  WorkflowNodeType,
  WorkflowRunResult,
  WorkflowRunRow,
  WorkflowTraceItem,
  WorkflowValidation
} from '@/api/mag/workflow';
import WorkflowNode from './components/WorkflowNode.vue';
import WorkflowCanvas from './components/WorkflowCanvas.vue';
import NodeConfigPanel from './components/NodeConfigPanel.vue';
import SubGraphDialog from './components/SubGraphDialog.vue';
import { NODE_META, branchesOf, outputKeysOf } from './workflowMeta';
import { confirmDelete, toastErr, toastOk } from '@/utils/admin';

type WfNodeData = {
  nodeType: WorkflowNodeType;
  name: string;
  icon: string;
  color: string;
  config: Record<string, any>;
  branches: { key: string; label: string }[];
  status?: string;
};

/** 画布节点：data 必填（VueFlow 的 Node.data 是可选的，这里收紧便于模板访问） */
type WfNode = {
  id: string;
  type: string;
  position: { x: number; y: number };
  data: WfNodeData;
  selected?: boolean;
};

/** 画布连线：结构自持，避免 VueFlow Edge 泛型在 find/computed 中触发深度实例化 */
type WfEdge = {
  id: string;
  source: string;
  target: string;
  sourceHandle?: string;
  label?: string;
  type?: string;
  data?: { condition?: string };
  style?: Record<string, any>;
  labelStyle?: Record<string, any>;
};

// eslint-disable-next-line @typescript-eslint/no-explicit-any
const nodeTypes: any = { workflow: markRaw(WorkflowNode) };
/** 画布实例 id：宿主与 WorkflowCanvas 内的 <VueFlow :id> 共用同一个 store */
const flowId = `wf-editor-${Math.random().toString(36).slice(2, 10)}`;
const { fitView, findNode, viewport, getNodes, getSelectedNodes, addSelectedNodes, removeSelectedNodes } =
  useVueFlow(flowId);

const workflows = ref<LlmWorkflow[]>([]);
const loading = ref(false);
const current = ref<LlmWorkflow | null>(null);
const saving = ref(false);

const flowNodes = ref<WfNode[]>([]);
const flowEdges = ref<WfEdge[]>([]);
const selectedId = ref('');
const selectedEdgeId = ref('');
const panelTab = ref<'config' | 'run'>('config');

const validation = ref<WorkflowValidation | null>(null);
const validating = ref(false);

const runs = ref<WorkflowRunRow[]>([]);
const runInput = ref('{}');
const running = ref(false);
const runResult = ref<WorkflowRunResult | null>(null);
const liveTrace = ref<Record<string, WorkflowTraceItem>>({});
const currentRunId = ref('');
const abortCtrl = ref<AbortController | null>(null);
const traceDetail = ref<WorkflowTraceItem | null>(null);
const detailVisible = ref(false);

const createVisible = ref(false);
const createForm = ref({ workflowKey: '', name: '', description: '' });

/** 画布组件实例（右键菜单定位基准取它的根元素） */
// eslint-disable-next-line @typescript-eslint/no-explicit-any
const canvasEl = ref<any>(null);

function canvasRect(): DOMRect | undefined {
  const el = canvasEl.value?.$el;
  return el instanceof HTMLElement ? el.getBoundingClientRect() : undefined;
}

const selectedNode = computed(() => flowNodes.value.find((n) => n.id === selectedId.value) || null);
const selectedEdge = computed(() => flowEdges.value.find((e) => e.id === selectedEdgeId.value) || null);

// ---------- supervisor 子智能体：节点内直选，属性在右侧主面板编辑（不走弹窗） ----------
const selectedSubAgentId = ref('');
const selectedSubAgent = computed(() => {
  const n = selectedNode.value;
  if (!n || n.data.nodeType !== 'supervisor') return null;
  const nodes = (n.data.config?.subGraph?.nodes || []) as { id: string; name: string; config: Record<string, any> }[];
  return nodes.find((s) => s.id === selectedSubAgentId.value) || null;
});
watch(selectedNode, (n) => {
  if (!n || n.data.nodeType !== 'supervisor') selectedSubAgentId.value = '';
});

function ensureSupervisorSubGraph(n: WfNode): { nodes: Record<string, any>[]; edges: Record<string, any>[] } {
  if (!n.data.config.subGraph || typeof n.data.config.subGraph !== 'object') {
    n.data.config.subGraph = { nodes: [], edges: [] };
  }
  return n.data.config.subGraph;
}

/** 节点内子智能体动作（WorkflowNode 通过 inject 调用）：select 选中 / add 新增 / remove 删除 */
function onSubAgentAction(nodeId: string, action: 'select' | 'add' | 'remove', agentId?: string) {
  const n = flowNodes.value.find((x) => x.id === nodeId);
  if (!n || n.data.nodeType !== 'supervisor') return;
  const sg = ensureSupervisorSubGraph(n);
  if (action === 'select') {
    selectedId.value = nodeId;
    selectedSubAgentId.value = agentId || '';
    if (getSelectedNodes.value.length) removeSelectedNodes(getSelectedNodes.value);
    addSelectedNodes([n as never]);
    return;
  }
  if (action === 'add') {
    selectedId.value = nodeId;
    const used = new Set(sg.nodes.map((s) => String(s.name)));
    let i = sg.nodes.length + 1;
    while (used.has(`子智能体${i}`)) i++;
    const id = `sub_${Date.now().toString(36)}_${Math.floor(Math.random() * 1000)}`;
    sg.nodes.push({ id, type: 'llm', name: `子智能体${i}`, x: 0, y: 0, config: { role: '', toolCategory: '' } });
    selectedSubAgentId.value = id;
    if (getSelectedNodes.value.length) removeSelectedNodes(getSelectedNodes.value);
    addSelectedNodes([n as never]);
    markConfigChange();
    return;
  }
  if (action === 'remove' && agentId) {
    sg.nodes = sg.nodes.filter((s) => s.id !== agentId);
    if (selectedSubAgentId.value === agentId) selectedSubAgentId.value = '';
    markConfigChange();
  }
}
provide('wfSubAgentAction', onSubAgentAction);
provide('wfSelectedSubAgent', selectedSubAgentId);

const groupedNodes = computed(() => {
  const groups: Record<string, { type: WorkflowNodeType; meta: (typeof NODE_META)[WorkflowNodeType] }[]> = {};
  (Object.keys(NODE_META) as WorkflowNodeType[]).forEach((type) => {
    const meta = NODE_META[type];
    (groups[meta.group] ||= []).push({ type, meta });
  });
  return groups;
});

/** 画布多选：以 VueFlow store 的选中集合为准 */
const selectedIds = computed(() => getSelectedNodes.value.map((n) => n.id));
const multiSelected = computed(() => selectedIds.value.length > 1);

// ---------- 列表 ----------
async function loadList() {
  loading.value = true;
  try {
    const r = await workflowList();
    workflows.value = r.data || [];
  } catch (e) {
    toastErr(e, '加载工作流失败');
  } finally {
    loading.value = false;
  }
}

async function loadRuns() {
  try {
    const r = await workflowRecentRuns(15);
    runs.value = r.data || [];
  } catch {
    /* 审计表未就绪时不影响编排 */
  }
}

function parseGraph(graph: string | WorkflowGraph | undefined): WorkflowGraph {
  if (!graph) return { nodes: [], edges: [] };
  if (typeof graph === 'string') {
    try {
      const g = JSON.parse(graph);
      return { nodes: g.nodes || [], edges: g.edges || [] };
    } catch {
      return { nodes: [], edges: [] };
    }
  }
  return { nodes: graph.nodes || [], edges: graph.edges || [] };
}

// ---------- 图 ↔ 画布 ----------
function toFlowNodes(graph: WorkflowGraph): WfNode[] {
  return graph.nodes.map((n, i) => {
    const meta = NODE_META[n.type] || NODE_META.llm;
    const config = n.config || {};
    return {
      id: n.id,
      type: 'workflow',
      position: {
        x: n.x ?? 80 + (i % 4) * 260,
        y: n.y ?? 80 + Math.floor(i / 4) * 150
      },
      data: {
        nodeType: n.type,
        name: n.name || meta.label,
        icon: meta.icon,
        color: meta.color,
        config,
        branches: branchesOf(n.type, config),
        status: ''
      }
    };
  });
}

function toFlowEdges(graph: WorkflowGraph): WfEdge[] {
  return graph.edges.map((e, i) => {
    const cond = e.condition || 'always';
    return {
      id: e.id || `${e.from}-${e.to}-${cond}-${i}`,
      source: e.from,
      target: e.to,
      sourceHandle: cond === 'always' ? 'out' : cond,
      label: cond === 'always' ? '' : cond,
      type: 'default',
      data: { condition: cond },
      style: { stroke: '#8aa4c8' },
      labelStyle: { fontSize: '10px', fill: '#7d8ea6' }
    };
  });
}

function buildGraph(): WorkflowGraph {
  return {
    nodes: flowNodes.value.map((n) => ({
      id: n.id,
      type: n.data.nodeType,
      name: n.data.name,
      x: Math.round(n.position.x),
      y: Math.round(n.position.y),
      config: n.data.config
    })),
    edges: flowEdges.value.map((e) => ({
      from: e.source,
      to: e.target,
      condition: (e.data?.condition as string) || 'always'
    }))
  };
}

async function openWork(row: LlmWorkflow) {
  try {
    const r = await workflowGet(row.workflowKey);
    current.value = r.data || row;
    const g = parseGraph(current.value?.graph);
    flowNodes.value = toFlowNodes(g);
    flowEdges.value = toFlowEdges(g);
    selectedId.value = flowNodes.value[0]?.id || '';
    selectedEdgeId.value = '';
    validation.value = null;
    runResult.value = null;
    liveTrace.value = {};
    runInput.value = defaultRunInput();
    panelTab.value = 'config';
    resetRunForm();
    historyPast.value = [];
    historyFuture.value = [];
    liveOutputs.value = {};
    nodeRunResult.value = null;
    await nextTick();
    fitView({ padding: 0.2 });
    await loadRuns();
    await maybeRestoreDraft(current.value.workflowKey);
    baselineSnapshot = snapshot();
  } catch (e) {
    toastErr(e, '加载工作流失败');
  }
}

function backToList() {
  current.value = null;
  flowNodes.value = [];
  flowEdges.value = [];
  runResult.value = null;
  liveTrace.value = {};
  validation.value = null;
  historyPast.value = [];
  historyFuture.value = [];
  liveOutputs.value = {};
  nodeRunResult.value = null;
  guides.value = { v: [], h: [] };
  closeContextMenu();
}

function defaultRunInput(): string {
  const start = flowNodes.value.find((n) => n.data.nodeType === 'start');
  const vars = (start?.data.config.variables || []) as any[];
  if (vars.length) {
    const obj: Record<string, any> = {};
    vars.forEach((v) => {
      if (v.name) obj[v.name] = v.default ?? '';
    });
    return JSON.stringify(obj, null, 2);
  }
  return JSON.stringify({ question: '地磁探测的作业流程是什么？' }, null, 2);
}

// ---------- 节点默认配置 ----------
function defaultConfig(type: WorkflowNodeType): Record<string, any> {
  switch (type) {
    case 'start':
      return { variables: [{ name: 'question', type: 'string', required: true, default: '' }] };
    case 'llm':
      return {
        systemPrompt: '你是地磁探测平台的助手。',
        prompt: '{{question}}',
        temperature: 0.2,
        maxTokens: 0
      };
    case 'knowledge':
      return { query: '{{question}}', topK: 5, outputVar: 'knowledge' };
    case 'template':
      return { template: '{{question}}' };
    case 'http':
      return { method: 'GET', url: '', headers: {}, body: '', timeoutMs: 15000 };
    case 'tool':
      return { serverId: '', toolName: '', params: {}, outputVar: '', timeoutMs: 30000 };
    case 'agent-app':
      return { appKey: '', message: '{{question}}', outputVar: '', timeoutMs: 120000 };
    case 'duty-briefing':
      return { question: '{{question}}', limit: 10, outputVar: 'briefing', timeoutMs: 120000 };
    case 'supervisor':
      return {
        question: '{{question}}',
        outputVar: 'supervisorAnswer',
        timeoutMs: 120000,
        subGraph: {
          nodes: [
            { id: 'device-ops', type: 'llm', name: '设备运维', x: 0, y: 0,
              config: { role: '地磁设备运维专家：查询设备在线状态、活动告警、任务列表与详情', toolCategory: 'platform' } },
            { id: 'knowledge', type: 'llm', name: '知识检索', x: 0, y: 0,
              config: { role: '知识检索专家：检索地磁探测原理、设备使用说明、平台操作指南等领域知识', toolCategory: 'knowledge' } },
            { id: 'space-weather', type: 'llm', name: '空间天气', x: 0, y: 0,
              config: { role: '空间天气专家：查询 Kp 指数、预报与磁暴等级，判断作业窗口', toolCategory: 'weather' } }
          ],
          edges: []
        }
      };
    case 'aggregator':
      return { variables: [], mode: 'first', separator: '\n' };
    case 'if-else':
      return {
        cases: [
          {
            id: 'case_1',
            name: '条件1',
            logic: 'AND',
            conditions: [{ left: '{{question}}', operator: 'contains', right: '' }]
          }
        ]
      };
    case 'question-classifier':
      return {
        input: '{{question}}',
        instruction: '',
        classes: [{ id: 'class_1', name: '类别1', description: '' }]
      };
    case 'condition':
      return { expression: 'knowledge contains 磁' };
    case 'iteration':
      return {
        inputVar: '{{items}}',
        itemVar: 'item',
        indexVar: 'index',
        maxConcurrency: 2,
        errorStrategy: 'fail',
        outputVar: '',
        subGraph: { nodes: [], edges: [] }
      };
    case 'loop':
      return {
        condition: '{{runner}} < 3',
        conditionVar: 'runner',
        maxIterations: 10,
        outputVar: '',
        subGraph: { nodes: [], edges: [] }
      };
    case 'end':
      return { outputs: [], outputVar: '' };
    default:
      return {};
  }
}

function addNode(type: WorkflowNodeType) {
  const prevId = selectedId.value;
  const id = newIdGenerator()(type);
  const meta = NODE_META[type];
  const config = defaultConfig(type);
  const index = flowNodes.value.length;
  const node: WfNode = {
    id,
    type: 'workflow',
    position: { x: 120 + (index % 3) * 280, y: 90 + Math.floor(index / 3) * 150 },
    data: {
      nodeType: type,
      name: meta.label,
      icon: meta.icon,
      color: meta.color,
      config,
      branches: branchesOf(type, config),
      status: ''
    }
  };
  flowNodes.value.push(node);
  selectedId.value = id;
  selectedEdgeId.value = '';
  panelTab.value = 'config';

  const prev = flowNodes.value.find((n) => n.id === prevId);
  if (prev && prev.data.nodeType !== 'end' && type !== 'start') {
    const branch = prev.data.branches[0]?.key;
    const cond = branch || 'always';
    flowEdges.value.push({
      id: `${prev.id}-${id}-${cond}`,
      source: prev.id,
      target: id,
      sourceHandle: cond === 'always' ? 'out' : cond,
      label: cond === 'always' ? '' : cond,
      type: 'default',
      data: { condition: cond },
      style: { stroke: '#8aa4c8' },
      labelStyle: { fontSize: '10px', fill: '#7d8ea6' }
    });
  }
  commit();
}

function removeNode(id: string) {
  flowNodes.value = flowNodes.value.filter((n) => n.id !== id);
  flowEdges.value = flowEdges.value.filter((e) => e.source !== id && e.target !== id);
  if (selectedId.value === id) selectedId.value = flowNodes.value[0]?.id || '';
  commit();
}

function confirmRemoveNode(id: string) {
  void confirmDelete(`确认删除节点 ${id}？`).then((ok) => ok && removeNode(id));
}

function onConnect(conn: Connection) {
  if (!conn.source || !conn.target || conn.source === conn.target) return;
  const cond = conn.sourceHandle && conn.sourceHandle !== 'out' ? conn.sourceHandle : 'always';
  if (flowEdges.value.some((e) => e.source === conn.source && e.target === conn.target && (e.data?.condition || 'always') === cond)) {
    return;
  }
  flowEdges.value.push({
    id: `${conn.source}-${conn.target}-${cond}-${Date.now()}`,
    source: conn.source,
    target: conn.target,
    sourceHandle: conn.sourceHandle || 'out',
    label: cond === 'always' ? '' : cond,
    type: 'default',
    data: { condition: cond },
    style: { stroke: '#8aa4c8' },
    labelStyle: { fontSize: '10px', fill: '#7d8ea6' }
  });
  commit();
}

function onNodeClick(payload: { node: Node }) {
  selectedId.value = payload.node.id;
  selectedEdgeId.value = '';
  panelTab.value = 'config';
  // 点击节点本体（非子智能体行）→ 退出子智能体编辑，回到节点自身配置
  if ((payload.node as WfNode).data?.nodeType === 'supervisor') selectedSubAgentId.value = '';
}

function onEdgeClick(payload: { edge: Edge }) {
  selectedEdgeId.value = payload.edge.id;
  selectedId.value = '';
  panelTab.value = 'config';
}

function onPaneClick() {
  selectedId.value = '';
  selectedEdgeId.value = '';
}

function refreshBranches(node: WfNode | null = selectedNode.value) {
  if (!node) return;
  node.data.branches = branchesOf(node.data.nodeType, node.data.config);
}

function edgeConditionOptions(): { value: string; label: string }[] {
  const edge = selectedEdge.value;
  if (!edge) return [];
  const source = flowNodes.value.find((n) => n.id === edge.source);
  const branches = source?.data.branches || [];
  return [{ value: 'always', label: 'always（无条件）' }, ...branches.map((b) => ({ value: b.key, label: `${b.key} · ${b.label}` }))];
}

function updateEdgeCondition(value: string) {
  const edge = selectedEdge.value;
  if (!edge) return;
  edge.data = { ...(edge.data || {}), condition: value };
  edge.sourceHandle = value === 'always' ? 'out' : value;
  edge.label = value === 'always' ? '' : value;
}

function removeEdge(id?: string) {
  if (!id) return;
  flowEdges.value = flowEdges.value.filter((e) => e.id !== id);
  selectedEdgeId.value = '';
  commit();
}

function onNodesChange(v: Node[]) {
  flowNodes.value = v as unknown as WfNode[];
}

function onEdgesChange(v: Edge[]) {
  flowEdges.value = v as unknown as WfEdge[];
}

// ---------- 可用变量 ----------
function collectAncestors(nodeId: string): Set<string> {
  const ancestors = new Set<string>();
  const stack = flowEdges.value.filter((e) => e.target === nodeId).map((e) => e.source);
  while (stack.length) {
    const id = stack.pop() as string;
    if (ancestors.has(id)) continue;
    ancestors.add(id);
    flowEdges.value.filter((e) => e.target === id).forEach((e) => stack.push(e.source));
  }
  return ancestors;
}

/** 最近一次运行的节点输出，用于变量取值预览 */
const lastOutputs = computed<Record<string, any>>(() => {
  const map: Record<string, any> = {};
  const trace = runResult.value?.trace || Object.values(liveTrace.value);
  trace.forEach((t) => {
    if (t.output != null && typeof t.output === 'object') map[t.nodeId] = t.output;
  });
  return map;
});

function previewOf(path: string): string {
  if (path === 'lastLlm') {
    const llm = [...flowNodes.value].reverse().find((n) => n.data.nodeType === 'llm');
    const v = llm ? lastOutputs.value[llm.id]?.text : '';
    return v == null ? '' : String(v);
  }
  const dot = path.indexOf('.');
  if (dot < 0) {
    const vars = (flowNodes.value.find((n) => n.data.nodeType === 'start')?.data.config.variables || []) as any[];
    const v = vars.find((x) => x.name === path);
    return v?.default == null ? '' : String(v.default);
  }
  const outs = lastOutputs.value[path.slice(0, dot)];
  if (!outs) return '';
  const v = outs[path.slice(dot + 1)];
  if (v == null) return '';
  const s = typeof v === 'string' ? v : JSON.stringify(v);
  return s.length > 160 ? `${s.slice(0, 160)}…` : s;
}

const variableGroups = computed(() => {
  const node = selectedNode.value;
  const groups: { title: string; items: { path: string; label: string }[] }[] = [];
  if (!node) return groups;
  const start = flowNodes.value.find((n) => n.data.nodeType === 'start');
  const inputs = (((start?.data.config.variables || []) as any[]) || [])
    .filter((v) => v && v.name)
    .map((v) => ({ path: v.name, label: v.name }));
  if (inputs.length) groups.push({ title: '输入变量', items: inputs });
  const ancestors = collectAncestors(node.id);
  const nodeItems: { path: string; label: string }[] = [];
  flowNodes.value
    .filter((n) => ancestors.has(n.id))
    .forEach((n) => outputKeysOf(n.data.nodeType).forEach((k) => nodeItems.push({ path: `${n.id}.${k}`, label: `${n.id}.${k}` })));
  if (nodeItems.length) groups.push({ title: '上游节点输出', items: nodeItems });
  if (!ancestors.size) groups.push({ title: '全局', items: [{ path: 'lastLlm', label: 'lastLlm' }] });
  return groups;
});

/** 子流程弹窗的可见变量：父流程输入 / 上游输出 / 容器局部变量 */
const outerVarGroups = computed(() => {
  const node = selectedNode.value;
  if (!node) return [];
  const groups: { title: string; items: { path: string; label: string }[] }[] = [];
  const start = flowNodes.value.find((n) => n.data.nodeType === 'start');
  const inputs = (((start?.data.config.variables || []) as any[]) || [])
    .filter((v) => v && v.name)
    .map((v) => ({ path: v.name, label: v.name }));
  if (inputs.length) groups.push({ title: '输入变量', items: inputs });

  const ancestors = collectAncestors(node.id);
  const upstream: { path: string; label: string }[] = [];
  flowNodes.value
    .filter((n) => ancestors.has(n.id))
    .forEach((n) => outputKeysOf(n.data.nodeType).forEach((k) => upstream.push({ path: `${n.id}.${k}`, label: `${n.id}.${k}` })));
  if (upstream.length) groups.push({ title: '上游节点输出', items: upstream });

  const cfg = node.data.config || {};
  if (node.data.nodeType === 'iteration') {
    const items: { path: string; label: string }[] = [];
    if (cfg.itemVar) items.push({ path: cfg.itemVar, label: `${cfg.itemVar}（当前元素）` });
    if (cfg.indexVar) items.push({ path: cfg.indexVar, label: `${cfg.indexVar}（当前下标）` });
    if (items.length) groups.push({ title: '迭代作用域', items });
  } else if (node.data.nodeType === 'loop') {
    groups.push({
      title: '循环作用域',
      items: [
        ...(cfg.conditionVar ? [{ path: cfg.conditionVar, label: `${cfg.conditionVar}（上一轮条件值）` }] : []),
        { path: 'iterationIndex', label: 'iterationIndex（当前轮次）' }
      ]
    });
  }
  return groups;
});

/** 最近聚焦的配置输入框：变量点击插入的目标 */
let lastFocusedInput: HTMLInputElement | HTMLTextAreaElement | null = null;

function onDocFocusIn(ev: FocusEvent) {
  const t = ev.target as HTMLElement | null;
  if (t && (t.tagName === 'INPUT' || t.tagName === 'TEXTAREA') && t.closest('.wf-side')) {
    lastFocusedInput = t as HTMLInputElement | HTMLTextAreaElement;
  }
}

async function copyVar(path: string) {
  const text = `{{${path}}}`;
  try {
    await navigator.clipboard.writeText(text);
    toastOk(`已复制 ${text}`);
    return;
  } catch {
    /* 非安全上下文 / 无用户手势时 navigator.clipboard 不可用，退化为 execCommand */
  }
  const ta = document.createElement('textarea');
  ta.value = text;
  ta.style.position = 'fixed';
  ta.style.opacity = '0';
  document.body.appendChild(ta);
  ta.select();
  let ok = false;
  try {
    ok = document.execCommand('copy');
  } finally {
    document.body.removeChild(ta);
  }
  if (ok) toastOk(`已复制 ${text}`);
  else toastErr(null, `请手动复制 ${text}`);
}

function isVisible(el: HTMLElement): boolean {
  return !!el.offsetParent && !(el as HTMLInputElement).disabled && (el as HTMLInputElement).readOnly !== true;
}

/** 变量插入目标：最近聚焦的配置输入框 → 配置面板内可见的文本域（模板/提示词/请求体） */
function insertTarget(): HTMLInputElement | HTMLTextAreaElement | null {
  if (lastFocusedInput && document.body.contains(lastFocusedInput) && isVisible(lastFocusedInput)) {
    return lastFocusedInput;
  }
  const side = document.querySelector('.wf-side');
  if (!side) return null;
  const els = [...side.querySelectorAll('textarea, input')] as (HTMLInputElement | HTMLTextAreaElement)[];
  return els.find((el) => el.tagName === 'TEXTAREA' && isVisible(el)) ?? null;
}

/** 点击变量：优先插入到配置输入框，面板内无可写文本域时退化为复制 */
function useVar(path: string) {
  const text = `{{${path}}}`;
  const el = insertTarget();
  if (el) {
    const start = el.selectionStart ?? el.value.length;
    const end = el.selectionEnd ?? start;
    el.value = el.value.slice(0, start) + text + el.value.slice(end);
    el.dispatchEvent(new Event('input', { bubbles: true }));
    el.focus();
    try {
      el.selectionStart = el.selectionEnd = start + text.length;
    } catch {
      /* number 输入不支持选区 */
    }
    markConfigChange();
    toastOk(`已插入 ${text}`);
    return;
  }
  void copyVar(path);
}

// ---------- 保存 / 校验 / 运行 ----------
async function onSave() {
  if (!current.value) return;
  saving.value = true;
  try {
    await workflowUpdate(current.value.workflowKey, {
      name: current.value.name,
      description: current.value.description,
      graph: buildGraph()
    });
    toastOk('工作流已保存');
    clearDraft();
    validation.value = await (await workflowValidate(current.value.workflowKey)).data;
  } catch (e) {
    toastErr(e, '保存失败');
  } finally {
    saving.value = false;
  }
}

async function onValidate() {
  if (!current.value) return;
  validating.value = true;
  try {
    const r = await workflowValidate(current.value.workflowKey, buildGraph());
    validation.value = r.data || null;
    if (r.data?.ok) {
      toastOk(r.data.warnings?.length ? `校验通过（${r.data.warnings.length} 条提示）` : '校验通过');
    } else {
      toastErr(null, `校验未通过：${r.data?.errors?.length || 0} 项错误`);
    }
  } catch (e) {
    toastErr(e, '校验失败');
  } finally {
    validating.value = false;
  }
}

function resetNodeStatus() {
  flowNodes.value.forEach((n) => {
    n.data.status = '';
  });
}

function setNodeStatus(nodeId: string, status: string) {
  const node = flowNodes.value.find((n) => n.id === nodeId);
  if (node) node.data.status = status;
}

async function onRun() {
  if (!current.value) return;
  let vars: Record<string, any> = {};
  try {
    vars = runInput.value.trim() ? JSON.parse(runInput.value) : {};
  } catch {
    return toastErr(null, '输入变量不是合法 JSON');
  }
  if (!validation.value) {
    await onValidate();
  }
  if (validation.value && !validation.value.ok) {
    return toastErr(null, '请先修复校验错误再运行');
  }

  running.value = true;
  runResult.value = null;
  liveTrace.value = {};
  liveOutputs.value = {};
  currentRunId.value = '';
  resetNodeStatus();
  panelTab.value = 'run';
  abortCtrl.value = new AbortController();

  try {
    await workflowRunStream(
      current.value.workflowKey,
      vars,
      (name, data) => {
        if (name === 'run_started') {
          currentRunId.value = data?.runId || '';
        } else if (name === 'node_started') {
          setNodeStatus(data.nodeId, 'RUNNING');
        } else if (name === 'node_finished') {
          setNodeStatus(data.nodeId, data.status);
          liveTrace.value = { ...liveTrace.value, [data.nodeId]: data as WorkflowTraceItem };
          const raw = (data.output ?? null) as any;
          const text = raw && typeof raw === 'object' ? (raw.text ?? raw.output ?? raw.result) : raw;
          if (text != null) {
            const s = typeof text === 'string' ? text : JSON.stringify(text);
            liveOutputs.value = { ...liveOutputs.value, [data.nodeId]: s.length > 4000 ? `${s.slice(0, 4000)}…` : s };
          }
        } else if (name === 'run_finished') {
          runResult.value = data as WorkflowRunResult;
          (data.trace || []).forEach((t: WorkflowTraceItem) => setNodeStatus(t.nodeId, t.status));
          if (data.status === 'SUCCEEDED') {
            toastOk(`执行完成（${data.durationMs ?? 0} ms）`);
          } else if (data.status === 'CANCELLED') {
            toastErr(null, '执行已取消');
          } else {
            toastErr(null, data.error || '执行失败');
          }
        } else if (name === 'error') {
          toastErr(null, data?.message || '执行失败');
        }
      },
      abortCtrl.value.signal
    );
  } catch (e: any) {
    if (!abortCtrl.value?.signal.aborted) {
      toastErr(e, '执行失败');
    }
  } finally {
    running.value = false;
    abortCtrl.value = null;
    await loadRuns();
  }
}

async function onCancel() {
  if (!currentRunId.value) return;
  try {
    await workflowCancel(currentRunId.value);
    abortCtrl.value?.abort();
    toastOk('已请求取消');
  } catch (e) {
    toastErr(e, '取消失败');
  }
}

function traceRows(): WorkflowTraceItem[] {
  if (runResult.value?.trace?.length) {
    return runResult.value.trace;
  }
  return Object.values(liveTrace.value);
}

function openTrace(row: WorkflowTraceItem) {
  traceDetail.value = row;
  detailVisible.value = true;
}

function outputText(r: WorkflowRunResult | null) {
  if (r?.output == null) return '';
  return typeof r.output === 'string' ? r.output : JSON.stringify(r.output, null, 2);
}

function errText(r: WorkflowRunResult | null) {
  return r?.error || r?.errorMsg || '';
}

function pretty(value: any) {
  if (value == null) return '（空）';
  return typeof value === 'string' ? value : JSON.stringify(value, null, 2);
}

function focusIssue(issue: WorkflowIssue) {
  if (issue.nodeId) {
    selectedId.value = issue.nodeId;
    selectedEdgeId.value = '';
    panelTab.value = 'config';
  }
}

async function onRunDetail(row: WorkflowRunRow) {
  try {
    const r = await workflowRunDetail(row.runId);
    runResult.value = r.data || null;
    liveTrace.value = {};
    panelTab.value = 'run';
  } catch (e) {
    toastErr(e, '加载执行明细失败');
  }
}

async function onCreate() {
  const f = createForm.value;
  if (!f.workflowKey.trim()) return toastErr(null, 'workflowKey 不能为空');
  if (!f.name.trim()) return toastErr(null, '名称不能为空');
  const startConfig = defaultConfig('start');
  const llmConfig = defaultConfig('llm');
  const graph: WorkflowGraph = {
    nodes: [
      { id: 'start_1', type: 'start', name: '开始', x: 80, y: 120, config: startConfig },
      { id: 'llm_2', type: 'llm', name: 'LLM', x: 360, y: 120, config: llmConfig },
      { id: 'end_3', type: 'end', name: '结束', x: 640, y: 120, config: { outputs: [{ name: 'answer', value: '{{lastLlm}}' }] } }
    ],
    edges: [
      { from: 'start_1', to: 'llm_2', condition: 'always' },
      { from: 'llm_2', to: 'end_3', condition: 'always' }
    ]
  };
  try {
    await workflowCreate({
      workflowKey: f.workflowKey.trim(),
      name: f.name.trim(),
      description: f.description.trim() || undefined,
      graph
    });
    toastOk('已创建');
    createVisible.value = false;
    createForm.value = { workflowKey: '', name: '', description: '' };
    await loadList();
    const created = workflows.value.find((w) => w.workflowKey === f.workflowKey.trim());
    if (created) await openWork(created);
  } catch (e) {
    toastErr(e, '创建失败');
  }
}

async function onDisable() {
  if (!current.value) return;
  const ok = await confirmDelete(`确认下线工作流「${current.value.name}」？`);
  if (!ok) return;
  try {
    await workflowDisable(current.value.workflowKey);
    toastOk('已下线');
    await loadList();
  } catch (e) {
    toastErr(e, '下线失败');
  }
}

const publishing = ref(false);
async function onPublish() {
  if (!current.value) return;
  const next = !current.value.published;
  publishing.value = true;
  try {
    if (next) {
      // Stage C：发布门禁 — 先本地校验再提交（后端也会再拦一次）
      const vr = await workflowValidate(current.value.workflowKey, buildGraph());
      validation.value = vr.data;
      if (vr.data && vr.data.ok === false) {
        toastErr(null, '发布门禁未过：请先修复图校验错误');
        publishing.value = false;
        return;
      }
    }
    const r = await workflowPublish(current.value.workflowKey, next);
    if (r.data) current.value = { ...current.value, ...r.data };
    toastOk(next ? '已发布为 MCP 工具' : '已取消发布');
    await loadList();
  } catch (e) {
    toastErr(e, next ? '发布失败' : '取消发布失败');
  } finally {
    publishing.value = false;
  }
}

// ==================== P0 交互层 ====================

// ---------- 历史（撤销 / 重做） ----------
type Snapshot = { nodes: WfNode[]; edges: WfEdge[] };
const historyPast = ref<Snapshot[]>([]);
const historyFuture = ref<Snapshot[]>([]);
const MAX_HISTORY = 80;
let baselineSnapshot: Snapshot = { nodes: [], edges: [] };
let historySuspended = false;

function clone<T>(v: T): T {
  return JSON.parse(JSON.stringify(v)) as T;
}

/** 快照前先把节点还原为纯数据结构，剥离 VueFlow 注入的运行时字段 */
function cleanNode(n: WfNode): WfNode {
  return {
    id: n.id,
    type: n.type || 'workflow',
    position: { x: n.position.x, y: n.position.y },
    data: {
      nodeType: n.data.nodeType,
      name: n.data.name,
      icon: n.data.icon,
      color: n.data.color,
      config: clone(n.data.config || {}),
      branches: clone(n.data.branches || []),
      status: ''
    }
  };
}

function cleanEdge(e: WfEdge): WfEdge {
  return {
    id: e.id,
    source: e.source,
    target: e.target,
    sourceHandle: e.sourceHandle,
    label: e.label,
    type: e.type,
    data: clone(e.data || {}),
    style: clone(e.style || {}),
    labelStyle: clone(e.labelStyle || {})
  };
}

/** 快照剥离运行时状态与选中态，避免污染历史对比 */
function snapshot(): Snapshot {
  return {
    nodes: flowNodes.value.map(cleanNode),
    edges: flowEdges.value.map(cleanEdge)
  };
}

/** 结构变更后调用：把「变更前」快照压栈，形成可撤销点 */
function commit() {
  if (historySuspended) return;
  const cur = snapshot();
  if (JSON.stringify(cur) === JSON.stringify(baselineSnapshot)) return;
  historyPast.value.push(baselineSnapshot);
  if (historyPast.value.length > MAX_HISTORY) historyPast.value.shift();
  historyFuture.value = [];
  baselineSnapshot = cur;
  scheduleDraftSave();
}

let configCommitTimer: ReturnType<typeof setTimeout> | null = null;
/** 配置表单连续输入：合并为一次撤销点 */
function markConfigChange() {
  if (configCommitTimer) clearTimeout(configCommitTimer);
  configCommitTimer = setTimeout(() => commit(), 500);
}

/** 面板变更：结构字段（分支/子流程）立即刷新出边，其余合并为一次撤销点 */
function onPanelChange() {
  refreshBranches();
  markConfigChange();
}

// ---------- 子流程编辑（迭代 / 循环） ----------
const subGraphVisible = ref(false);
const subGraphDraft = ref<WorkflowGraph | null>(null);

function openSubGraph() {
  const n = selectedNode.value;
  if (!n) return;
  const cur = (n.data.config.subGraph || { nodes: [], edges: [] }) as WorkflowGraph;
  const draft = clone(cur);
  if (!draft.nodes.length) {
    if (n.data.nodeType === 'supervisor') {
      // 多智能体编排：预置三个默认子智能体（设备运维 / 知识检索 / 空间天气），可自由增删改
      draft.nodes = [
        { id: 'device-ops', type: 'agent-app', name: '设备运维', x: 60, y: 60,
          config: { role: '地磁设备运维专家：查询设备在线状态、活动告警、任务列表与详情', toolCategory: 'platform' } },
        { id: 'knowledge', type: 'llm', name: '知识检索', x: 60, y: 200,
          config: { role: '知识检索专家：检索地磁探测原理、设备使用说明、平台操作指南等领域知识', toolCategory: 'knowledge' } },
        { id: 'space-weather', type: 'llm', name: '空间天气', x: 60, y: 340,
          config: { role: '空间天气专家：查询 Kp 指数、预报与磁暴等级，判断作业窗口', toolCategory: 'weather' } }
      ];
      draft.edges = [];
    } else {
      // 新子图预置 start/end：调色板不含这两个节点，且后端要求子图单 start + 至少一个 end
      draft.nodes = [
        { id: 'start_1', type: 'start', name: '开始', x: 60, y: 120, config: { variables: [] } },
        { id: 'end_1', type: 'end', name: '结束', x: 520, y: 120, config: { outputs: [] } }
      ];
      draft.edges = [{ from: 'start_1', to: 'end_1', condition: 'always' }];
    }
  }
  subGraphDraft.value = draft;
  subGraphVisible.value = true;
}

function onSubGraphSave(g: WorkflowGraph) {
  const n = selectedNode.value;
  if (!n) return;
  n.data.config.subGraph = g;
  subGraphVisible.value = false;
  commit();
}

function restoreSnapshot(s: Snapshot) {
  historySuspended = true;
  flowNodes.value = clone(s.nodes);
  flowEdges.value = clone(s.edges);
  if (!flowNodes.value.some((n) => n.id === selectedId.value)) selectedId.value = '';
  if (!flowEdges.value.some((e) => e.id === selectedEdgeId.value)) selectedEdgeId.value = '';
  nextTick(() => {
    historySuspended = false;
  });
}

const canUndo = computed(() => historyPast.value.length > 0);
const canRedo = computed(() => historyFuture.value.length > 0);

function undo() {
  closeContextMenu();
  if (!historyPast.value.length) return;
  historyFuture.value.push(snapshot());
  restoreSnapshot(historyPast.value.pop() as Snapshot);
  baselineSnapshot = snapshot();
  scheduleDraftSave();
}

function redo() {
  closeContextMenu();
  if (!historyFuture.value.length) return;
  historyPast.value.push(snapshot());
  restoreSnapshot(historyFuture.value.pop() as Snapshot);
  baselineSnapshot = snapshot();
  scheduleDraftSave();
}

// ---------- 复制 / 粘贴 / 多选 ----------
let clipboard: { nodes: WfNode[]; edges: WfEdge[] } | null = null;

/** 画布内唯一 id 生成器：同批次创建多个节点也不会撞 id */
function newIdGenerator() {
  const used = new Set(flowNodes.value.map((n) => n.id));
  return (type: string) => {
    let seq = used.size + 1;
    let id = `${type}_${seq}`;
    while (used.has(id)) {
      seq += 1;
      id = `${type}_${seq}`;
    }
    used.add(id);
    return id;
  };
}

function currentSelectionIds(): string[] {
  if (selectedIds.value.length) return selectedIds.value;
  return selectedId.value ? [selectedId.value] : [];
}

function selectAll() {
  const all = getNodes.value;
  if (all.length) addSelectedNodes(all);
  selectedId.value = all[0]?.id || '';
  selectedEdgeId.value = '';
}

function clearSelection() {
  const sel = getSelectedNodes.value;
  if (sel.length) removeSelectedNodes(sel);
  selectedId.value = '';
  selectedEdgeId.value = '';
}

function copySelection(silent = false): boolean {
  const ids = currentSelectionIds();
  if (!ids.length) {
    if (!silent) toastErr(null, '请先选中节点');
    return false;
  }
  const set = new Set(ids);
  clipboard = {
    nodes: flowNodes.value.filter((n) => set.has(n.id)).map(cleanNode),
    edges: flowEdges.value.filter((e) => set.has(e.source) && set.has(e.target)).map(cleanEdge)
  };
  if (!silent) toastOk(`已复制 ${clipboard.nodes.length} 个节点`);
  return true;
}

function pasteClipboard() {
  if (!clipboard?.nodes.length) {
    toastErr(null, '剪贴板为空');
    return;
  }
  const nextId = newIdGenerator();
  const idMap = new Map<string, string>();
  const created: WfNode[] = clipboard.nodes.map((n) => {
    const nid = nextId(n.data.nodeType);
    idMap.set(n.id, nid);
    return {
      ...clone(n),
      id: nid,
      position: { x: n.position.x + 48, y: n.position.y + 48 },
      data: { ...clone(n.data), status: '' }
    };
  });
  const createdEdges: WfEdge[] = clipboard.edges.map((e, i) => {
    const source = idMap.get(e.source) as string;
    const target = idMap.get(e.target) as string;
    const condition = e.data?.condition || 'always';
    return { ...clone(e), id: `${source}-${target}-${condition}-p${Date.now()}${i}`, source, target };
  });
  clearSelection();
  flowNodes.value.push(...created);
  flowEdges.value.push(...createdEdges);
  selectedId.value = created[0]?.id || '';
  selectedEdgeId.value = '';
  nextTick(() => {
    const picked = created.map((c) => findNode(c.id)).filter(Boolean);
    if (picked.length) addSelectedNodes(picked as never[]);
  });
  // 连续粘贴时逐次偏移，避免完全重叠
  clipboard.nodes = clipboard.nodes.map((n) => ({ ...n, position: { x: n.position.x + 48, y: n.position.y + 48 } }));
  commit();
  toastOk(`已粘贴 ${created.length} 个节点`);
}

function duplicateSelection() {
  if (copySelection(true)) pasteClipboard();
}

function deleteSelection() {
  const ids = currentSelectionIds();
  if (!ids.length) return;
  if (ids.length === 1) {
    void confirmDelete(`确认删除节点 ${ids[0]}？`).then((ok) => ok && removeNode(ids[0]));
    return;
  }
  const set = new Set(ids);
  void confirmDelete(`确认删除选中的 ${set.size} 个节点及其连线？`).then((ok) => {
    if (!ok) return;
    flowNodes.value = flowNodes.value.filter((n) => !set.has(n.id));
    flowEdges.value = flowEdges.value.filter((e) => !set.has(e.source) && !set.has(e.target));
    selectedId.value = flowNodes.value[0]?.id || '';
    commit();
  });
}

// ---------- 右键菜单 ----------
type MenuKind = 'node' | 'edge' | 'pane';
const menu = ref<{ visible: boolean; x: number; y: number; kind: MenuKind; targetId: string }>({
  visible: false,
  x: 0,
  y: 0,
  kind: 'pane',
  targetId: ''
});

/** 兼容鼠标 / 触摸事件取屏幕坐标 */
function eventPoint(e: MouseEvent | TouchEvent): { x: number; y: number } {
  if (e instanceof MouseEvent) {
    return { x: e.clientX, y: e.clientY };
  }
  const t = e.touches[0] || e.changedTouches[0];
  return t ? { x: t.clientX, y: t.clientY } : { x: 0, y: 0 };
}

function openContextMenu(e: MouseEvent | TouchEvent, kind: MenuKind, targetId = '') {
  e.preventDefault();
  const { x: clientX, y: clientY } = eventPoint(e);
  const rect = canvasRect();
  const rawX = rect ? clientX - rect.left : clientX;
  const rawY = rect ? clientY - rect.top : clientY;
  const maxX = rect ? rect.width - 180 : rawX;
  const maxY = rect ? rect.height - 210 : rawY;
  menu.value = {
    visible: true,
    x: Math.max(8, Math.min(rawX, maxX)),
    y: Math.max(8, Math.min(rawY, maxY)),
    kind,
    targetId
  };
}

function closeContextMenu() {
  if (menu.value.visible) menu.value.visible = false;
}

function onNodeContextMenu(p: NodeMouseEvent) {
  selectedId.value = p.node.id;
  selectedEdgeId.value = '';
  if (!(p.node as WfNode).selected) clearSelection();
  selectedId.value = p.node.id;
  (p.node as WfNode).selected = true;
  openContextMenu(p.event, 'node', p.node.id);
}

function onEdgeContextMenu(p: EdgeMouseEvent) {
  selectedEdgeId.value = p.edge.id;
  selectedId.value = '';
  clearSelection();
  openContextMenu(p.event, 'edge', p.edge.id);
}

function onPaneContextMenu(e: MouseEvent) {
  openContextMenu(e, 'pane');
}

function menuAction(action: string) {
  const target = menu.value.targetId;
  closeContextMenu();
  switch (action) {
    case 'run-node':
      void runThisNode(target);
      break;
    case 'copy':
      copySelection();
      break;
    case 'duplicate':
      duplicateSelection();
      break;
    case 'delete':
      removeNode(target);
      break;
    case 'delete-edge':
      removeEdge(target);
      break;
    case 'paste':
      pasteClipboard();
      break;
    case 'select-all':
      selectAll();
      break;
    case 'undo':
      undo();
      break;
    case 'redo':
      redo();
      break;
    case 'fit-view':
      fitView({ padding: 0.2 });
      break;
    default:
      break;
  }
}

// ---------- 对齐辅助线 ----------
const guides = ref<{ v: number[]; h: number[] }>({ v: [], h: [] });
const FALLBACK_W = 200;
const FALLBACK_H = 56;

function nodeRect(id: string): { x: number; y: number; w: number; h: number } | null {
  const n = flowNodes.value.find((x) => x.id === id);
  if (!n) return null;
  const d = findNode(id)?.dimensions;
  return { x: n.position.x, y: n.position.y, w: d?.width || FALLBACK_W, h: d?.height || FALLBACK_H };
}

function onNodeDrag(p: { node: WfNode }) {
  if (running.value) return;
  const cur = nodeRect(p.node.id);
  if (!cur) return;
  const th = 8 / (viewport.value.zoom || 1);
  const vGuides = new Set<number>();
  const hGuides = new Set<number>();
  let dx: number | null = null;
  let dy: number | null = null;
  const cx = cur.x + cur.w / 2;
  const cy = cur.y + cur.h / 2;
  flowNodes.value.forEach((o) => {
    if (o.id === p.node.id) return;
    const r = nodeRect(o.id);
    if (!r) return;
    const ocx = r.x + r.w / 2;
    const ocy = r.y + r.h / 2;
    if (Math.abs(ocx - cx) < th) {
      vGuides.add(ocx);
      if (dx === null) dx = ocx - cx;
    } else if (Math.abs(r.x - cur.x) < th) {
      vGuides.add(r.x);
      if (dx === null) dx = r.x - cur.x;
    } else if (Math.abs(r.x + r.w - (cur.x + cur.w)) < th) {
      vGuides.add(r.x + r.w);
      if (dx === null) dx = r.x + r.w - (cur.x + cur.w);
    }
    if (Math.abs(ocy - cy) < th) {
      hGuides.add(ocy);
      if (dy === null) dy = ocy - cy;
    } else if (Math.abs(r.y - cur.y) < th) {
      hGuides.add(r.y);
      if (dy === null) dy = r.y - cur.y;
    }
  });
  if (dx !== null) p.node.position.x += dx;
  if (dy !== null) p.node.position.y += dy;
  guides.value = { v: [...vGuides], h: [...hGuides] };
}

function onNodeDragStop() {
  guides.value = { v: [], h: [] };
  commit();
}

// ---------- 调试：入参表单 / 流式输出 / 单节点运行 ----------
const inputMode = ref<'form' | 'json'>('form');
const runForm = ref<Record<string, any>>({});
const liveOutputs = ref<Record<string, string>>({});
const nodeRunning = ref('');
const nodeRunResult = ref<WorkflowTraceItem | null>(null);
const draftSavedAt = ref<Date | null>(null);

function startVarSchema(): { name: string; type: string; required?: boolean; default?: any }[] {
  const start = flowNodes.value.find((n) => n.data.nodeType === 'start');
  return (((start?.data.config.variables || []) as any[]) || []).filter((v) => v && v.name);
}

function resetRunForm() {
  const obj: Record<string, any> = {};
  startVarSchema().forEach((v) => {
    if (v.default !== undefined && v.default !== null && v.default !== '') {
      obj[v.name] = v.default;
    } else {
      obj[v.name] = v.type === 'number' ? 0 : v.type === 'boolean' ? false : '';
    }
  });
  runForm.value = obj;
  runInput.value = JSON.stringify(obj, null, 2);
}

function syncRunInputFromForm() {
  runInput.value = JSON.stringify(runForm.value, null, 2);
}

function syncFormFromRunInput() {
  try {
    const parsed = JSON.parse(runInput.value || '{}');
    if (parsed && typeof parsed === 'object' && !Array.isArray(parsed)) runForm.value = parsed;
  } catch {
    /* 输入过程中允许暂时非法 */
  }
}

function switchInputMode(mode: 'form' | 'json') {
  if (mode === inputMode.value) return;
  if (mode === 'json') syncRunInputFromForm();
  else syncFormFromRunInput();
  inputMode.value = mode;
}

/** 表单 / JSON 输入模式切换（el-radio-group 双向绑定） */
const inputModeProxy = computed<string>({
  get: () => inputMode.value,
  set: (m) => switchInputMode(m === 'json' ? 'json' : 'form')
});

function parseRunInput(): Record<string, any> | null {
  try {
    return runInput.value.trim() ? JSON.parse(runInput.value) : {};
  } catch {
    toastErr(null, '输入变量不是合法 JSON');
    return null;
  }
}

/** 节点 token 用量（LLM 节点输出里的 usage） */
function tokenOf(row: WorkflowTraceItem): string {
  const u = (row.output as any)?.usage;
  if (!u) return '-';
  const t = u.total_tokens ?? u.totalTokens ?? (u.prompt_tokens ?? u.promptTokens ?? 0) + (u.completion_tokens ?? u.completionTokens ?? 0);
  return t ? String(t) : '-';
}

async function runThisNode(nodeId: string) {
  if (!current.value || !nodeId) return;
  const vars = parseRunInput();
  if (vars === null) return;
  const upstream: Record<string, Record<string, any>> = {};
  const trace = runResult.value?.trace || Object.values(liveTrace.value);
  trace.forEach((t) => {
    if (t.output && typeof t.output === 'object') upstream[t.nodeId] = t.output as Record<string, any>;
  });
  nodeRunning.value = nodeId;
  nodeRunResult.value = null;
  panelTab.value = 'config';
  setNodeStatus(nodeId, 'RUNNING');
  try {
    const r = await workflowRunNode(current.value.workflowKey, nodeId, vars, upstream);
    const d = r.data;
    const first = (d?.trace || [])[0] || null;
    nodeRunResult.value = first;
    if (d?.status === 'OK') {
      setNodeStatus(nodeId, 'OK');
      const preview = d.output && typeof d.output === 'object' ? JSON.stringify(d.output) : String(d.output ?? '');
      liveOutputs.value = { ...liveOutputs.value, [nodeId]: preview.length > 4000 ? `${preview.slice(0, 4000)}…` : preview };
      toastOk(`节点 ${nodeId} 执行成功（${d.ms ?? 0} ms）`);
    } else {
      setNodeStatus(nodeId, 'FAILED');
      toastErr(null, d?.error || '节点执行失败');
    }
  } catch (e) {
    setNodeStatus(nodeId, 'FAILED');
    toastErr(e, '节点执行失败');
  } finally {
    nodeRunning.value = '';
  }
}

// ---------- 草稿自动保存 ----------
const DRAFT_PREFIX = 'mag.wf.draft.';
let draftTimer: ReturnType<typeof setTimeout> | null = null;

function draftKeyOf(key?: string): string {
  const k = key || current.value?.workflowKey;
  return k ? `${DRAFT_PREFIX}${k}` : '';
}

function scheduleDraftSave() {
  if (!current.value || historySuspended) return;
  if (draftTimer) clearTimeout(draftTimer);
  draftTimer = setTimeout(() => {
    const key = draftKeyOf();
    if (!key) return;
    try {
      localStorage.setItem(key, JSON.stringify({ ts: Date.now(), graph: buildGraph() }));
      draftSavedAt.value = new Date();
    } catch {
      /* 本地存储不可用或超限时静默跳过 */
    }
  }, 800);
}

function clearDraft() {
  const key = draftKeyOf();
  if (!key) return;
  try {
    localStorage.removeItem(key);
  } catch {
    /* ignore */
  }
}

async function maybeRestoreDraft(workflowKey: string) {
  let raw: string | null = null;
  try {
    raw = localStorage.getItem(`${DRAFT_PREFIX}${workflowKey}`);
  } catch {
    return;
  }
  if (!raw) return;
  let draft: { ts: number; graph: WorkflowGraph } | null = null;
  try {
    draft = JSON.parse(raw);
  } catch {
    clearDraft();
    return;
  }
  if (!draft?.graph?.nodes?.length) return;
  const ok = await confirmDelete(
    `检测到本地草稿（${new Date(draft.ts).toLocaleString()}，${draft.graph.nodes.length} 节点）。恢复草稿？取消将丢弃草稿并载入已保存版本。`
  );
  if (!ok) {
    clearDraft();
    return;
  }
  flowNodes.value = toFlowNodes(draft.graph);
  flowEdges.value = toFlowEdges(draft.graph);
  selectedId.value = flowNodes.value[0]?.id || '';
  selectedEdgeId.value = '';
  await nextTick();
  fitView({ padding: 0.2 });
  toastOk('已恢复本地草稿');
}

// ---------- 快捷键 ----------
function isEditableTarget(el: EventTarget | null): boolean {
  const t = el as HTMLElement | null;
  if (!t) return false;
  return t.tagName === 'INPUT' || t.tagName === 'TEXTAREA' || t.isContentEditable === true;
}

const ARROWS: Record<string, [number, number]> = {
  ArrowUp: [0, -1],
  ArrowDown: [0, 1],
  ArrowLeft: [-1, 0],
  ArrowRight: [1, 0]
};

function onKeydown(ev: KeyboardEvent) {
  if (!current.value) return;
  const editable = isEditableTarget(ev.target);
  const mod = ev.ctrlKey || ev.metaKey;
  const key = ev.key.toLowerCase();

  if (mod && key === 's') {
    ev.preventDefault();
    void onSave();
    return;
  }
  if (mod && key === 'z' && !ev.shiftKey) {
    if (editable) return;
    ev.preventDefault();
    undo();
    return;
  }
  if (mod && (key === 'y' || (key === 'z' && ev.shiftKey))) {
    if (editable) return;
    ev.preventDefault();
    redo();
    return;
  }
  if (mod && key === 'c') {
    if (editable) return;
    ev.preventDefault();
    copySelection();
    return;
  }
  if (mod && key === 'v') {
    if (editable) return;
    ev.preventDefault();
    pasteClipboard();
    return;
  }
  if (mod && key === 'd') {
    if (editable) return;
    ev.preventDefault();
    duplicateSelection();
    return;
  }
  if (mod && key === 'a') {
    if (editable) return;
    ev.preventDefault();
    selectAll();
    return;
  }
  if (ev.key === 'Escape') {
    closeContextMenu();
    return;
  }
  if ((ev.key === 'Delete' || ev.key === 'Backspace') && !editable) {
    ev.preventDefault();
    if (selectedEdgeId.value) removeEdge(selectedEdgeId.value);
    else deleteSelection();
    return;
  }
  if (ARROWS[ev.key] && !editable) {
    const ids = currentSelectionIds();
    if (!ids.length) return;
    ev.preventDefault();
    const step = ev.shiftKey ? 10 : 1;
    const [dx, dy] = ARROWS[ev.key];
    const set = new Set(ids);
    flowNodes.value.forEach((n) => {
      if (set.has(n.id)) {
        n.position.x += dx * step;
        n.position.y += dy * step;
      }
    });
    commit();
  }
}

function onDocPointerDown(ev: PointerEvent) {
  if (!menu.value.visible) return;
  const el = ev.target as HTMLElement | null;
  if (el?.closest?.('.wf-ctxmenu')) return;
  closeContextMenu();
}

function onBeforeUnload(ev: BeforeUnloadEvent) {
  if (!current.value || !canUndo.value) return;
  ev.preventDefault();
  ev.returnValue = '';
}

onMounted(async () => {
  await loadList();
  const key = typeof route.query.key === 'string' ? route.query.key : '';
  if (key) {
    const hit = workflows.value.find((w) => w.workflowKey === key);
    if (hit) void openWork(hit);
  }
  window.addEventListener('keydown', onKeydown);
  document.addEventListener('pointerdown', onDocPointerDown, true);
  document.addEventListener('focusin', onDocFocusIn);
  window.addEventListener('beforeunload', onBeforeUnload);
});

onUnmounted(() => {
  window.removeEventListener('keydown', onKeydown);
  document.removeEventListener('pointerdown', onDocPointerDown, true);
  document.removeEventListener('focusin', onDocFocusIn);
  window.removeEventListener('beforeunload', onBeforeUnload);
});
</script>

<template>
  <div class="admin-page">
    <!-- 列表 -->
    <template v-if="!current">
      <el-card shadow="never">
        <div class="dif-head">
          <div class="dif-head-main">
            <div class="dif-title">LLM 工作流</div>
            <div class="dif-desc">
              生产级 DAG 编排：并行分支 / 变量命名空间 / 节点重试超时 / 实时运行轨迹；模型统一走模型网关
            </div>
          </div>
          <div class="dif-head-actions">
            <el-button size="small" @click="lineage.toApp()">应用管理</el-button>
            <el-button size="small" @click="lineage.toMcp()">MCP 工具</el-button>
            <el-button size="small" :loading="loading" @click="loadList">刷新</el-button>
            <el-button type="primary" size="small" @click="createVisible = true">新建工作流</el-button>
          </div>
        </div>

        <div v-loading="loading" class="dif-grid" style="margin-top: 14px">
          <div v-for="w in workflows" :key="w.workflowKey" class="dif-card is-clickable" @click="openWork(w)">
            <div class="dif-card-top">
              <div class="dif-card-icon">🧩</div>
              <div style="min-width: 0; flex: 1">
                <div class="dif-card-name">{{ w.name }}</div>
                <div class="dif-card-sub">{{ w.workflowKey }}</div>
              </div>
              <el-tag size="small" :type="w.status === 'ACTIVE' ? 'success' : 'info'" effect="light">
                {{ w.status }}
              </el-tag>
              <el-tag v-if="w.published" size="small" type="warning" effect="light">MCP</el-tag>
            </div>
            <div class="dif-card-body">{{ w.description || '暂无描述' }}</div>
            <div class="dif-card-tags">
              <el-tag size="small" effect="plain">{{ parseGraph(w.graph).nodes.length }} 个节点</el-tag>
              <el-tag size="small" effect="plain">{{ parseGraph(w.graph).edges.length }} 条连线</el-tag>
            </div>
            <div class="dif-card-foot">
              <span>{{ (w.updatedAt || w.createdAt || '').replace('T', ' ').slice(0, 19) }}</span>
              <span>编排 →</span>
            </div>
          </div>
          <div v-if="!loading && !workflows.length" class="dif-empty" style="grid-column: 1 / -1">
            暂无工作流，点击「新建工作流」开始编排
          </div>
        </div>
      </el-card>
    </template>

    <!-- 编辑器 -->
    <template v-else>
      <el-card shadow="never">
        <div class="dif-head">
          <div class="dif-head-main">
            <div class="crumb">
              <el-link type="primary" :underline="false" @click="backToList">LLM 工作流</el-link>
              <span> / </span>{{ current.name }}
            </div>
            <div class="dif-title">{{ current.name }}</div>
            <div class="dif-desc">
              {{ current.workflowKey }} · {{ flowNodes.length }} 节点 / {{ flowEdges.length }} 连线
              <el-tag v-if="validation" size="small" :type="validation.ok ? 'success' : 'danger'" effect="light" style="margin-left: 8px">
                {{ validation.ok ? '校验通过' : `${validation.errors.length} 项错误` }}
              </el-tag>
              <el-tag v-if="multiSelected" size="small" type="warning" effect="light" style="margin-left: 8px">
                已选 {{ selectedIds.length }} 个节点
              </el-tag>
              <span v-if="draftSavedAt" class="wf-draft">草稿已自动保存 {{ draftSavedAt.toLocaleTimeString() }}</span>
            </div>
          </div>
          <div class="dif-head-actions">
            <el-button size="small" @click="backToList">返回列表</el-button>
            <el-button-group>
              <el-button size="small" :disabled="!canUndo" title="撤销 (Ctrl+Z)" @click="undo">撤销</el-button>
              <el-button size="small" :disabled="!canRedo" title="重做 (Ctrl+Y)" @click="redo">重做</el-button>
            </el-button-group>
            <el-button size="small" :loading="validating" @click="onValidate">校验</el-button>
            <el-button size="small" :loading="publishing" @click="onPublish">
              {{ current.published ? '取消发布' : '发布为 MCP' }}
            </el-button>
            <el-button size="small" type="danger" plain @click="onDisable">下线</el-button>
            <el-button size="small" :loading="saving" title="保存 (Ctrl+S)" @click="onSave">保存</el-button>
            <el-button type="primary" size="small" :loading="running" @click="onRun">运行</el-button>
          </div>
        </div>
      </el-card>

      <div class="wf-editor">
        <!-- 节点面板 -->
        <el-card shadow="never" class="wf-palette">
          <template #header>
            <div class="admin-card-head"><span>节点</span><span class="wf-hint">点击添加到画布</span></div>
          </template>
          <div v-for="(items, group) in groupedNodes" :key="group" class="wf-group">
            <div class="wf-group-title">{{ group }}</div>
            <button
              v-for="item in items"
              :key="item.type"
              class="palette-item"
              :style="{ borderLeftColor: item.meta.color }"
              @click="addNode(item.type)"
            >
              <span class="palette-icon" :style="{ color: item.meta.color }">{{ item.meta.icon }}</span>
              <span>
                <span class="palette-name">{{ item.meta.label }}</span>
                <span class="palette-hint">{{ item.meta.hint }}</span>
              </span>
            </button>
          </div>

          <template v-if="validation && (validation.errors.length || validation.warnings.length)">
            <div class="admin-card-head" style="margin-top: 12px"><span>校验结果</span></div>
            <div
              v-for="(issue, i) in [...validation.errors, ...validation.warnings]"
              :key="`${issue.nodeId}-${i}`"
              class="wf-issue"
              :class="issue.level"
              @click="focusIssue(issue)"
            >
              <span class="wf-issue-tag">{{ issue.level === 'error' ? '错误' : '提示' }}</span>
              <span>{{ issue.nodeId ? `${issue.nodeId}: ` : '' }}{{ issue.message }}</span>
            </div>
          </template>
        </el-card>

        <!-- 画布 -->
        <el-card shadow="never" class="wf-canvas-card">
          <WorkflowCanvas
            ref="canvasEl"
            :flow-id="flowId"
            :nodes="flowNodes"
            :edges="flowEdges"
            :node-types="nodeTypes"
            :readonly="running"
            :guides="guides"
            tip="左键拖拽框选 · 中键平移 · 拖节点自动吸附对齐 · 右键菜单 · Ctrl+Z/Y 撤销重做 · Ctrl+C/V 复制粘贴 · Delete 删除"
            @update:nodes="onNodesChange"
            @update:edges="onEdgesChange"
            @connect="onConnect"
            @node-click="onNodeClick"
            @edge-click="onEdgeClick"
            @pane-click="onPaneClick"
            @node-context-menu="onNodeContextMenu"
            @edge-context-menu="onEdgeContextMenu"
            @pane-context-menu="onPaneContextMenu"
            @node-drag="onNodeDrag"
            @node-drag-stop="onNodeDragStop"
          >
            <template #overlay>
              <!-- 右键菜单 -->
              <div v-if="menu.visible" class="wf-ctxmenu" :style="{ left: `${menu.x}px`, top: `${menu.y}px` }">
                <template v-if="menu.kind === 'node'">
                  <div class="wf-ctxitem" @click="menuAction('run-node')">运行此节点</div>
                  <div class="wf-ctxsep" />
                  <div class="wf-ctxitem" @click="menuAction('copy')">复制</div>
                  <div class="wf-ctxitem" @click="menuAction('duplicate')">创建副本</div>
                  <div class="wf-ctxsep" />
                  <div class="wf-ctxitem danger" @click="menuAction('delete')">删除节点</div>
                </template>
                <template v-else-if="menu.kind === 'edge'">
                  <div class="wf-ctxitem danger" @click="menuAction('delete-edge')">删除连线</div>
                </template>
                <template v-else>
                  <div class="wf-ctxitem" :class="{ disabled: !canUndo }" @click="menuAction('undo')">撤销</div>
                  <div class="wf-ctxitem" :class="{ disabled: !canRedo }" @click="menuAction('redo')">重做</div>
                  <div class="wf-ctxsep" />
                  <div class="wf-ctxitem" @click="menuAction('paste')">粘贴</div>
                  <div class="wf-ctxitem" @click="menuAction('select-all')">全选</div>
                  <div class="wf-ctxsep" />
                  <div class="wf-ctxitem" @click="menuAction('fit-view')">适应视图</div>
                </template>
              </div>
            </template>
          </WorkflowCanvas>
        </el-card>

        <!-- 右侧面板 -->
        <el-card shadow="never" class="wf-side">
          <el-tabs v-model="panelTab">
            <el-tab-pane label="节点配置" name="config">
              <!-- 连线配置 -->
              <template v-if="selectedEdge">
                <div class="wf-side-title">连线 {{ selectedEdge.source }} → {{ selectedEdge.target }}</div>
                <el-form label-position="top" size="small">
                  <el-form-item label="条件">
                    <el-select :model-value="selectedEdge.data?.condition || 'always'" style="width: 100%" @update:model-value="updateEdgeCondition">
                      <el-option v-for="o in edgeConditionOptions()" :key="o.value" :label="o.label" :value="o.value" />
                    </el-select>
                  </el-form-item>
                  <el-button size="small" type="danger" plain @click="removeEdge(selectedEdge.id)">删除连线</el-button>
                </el-form>
              </template>

              <template v-else-if="selectedNode">
                <div class="wf-side-title">
                  <span :style="{ color: selectedNode.data.color }">{{ selectedNode.data.icon }}</span>
                  {{ NODE_META[selectedNode.data.nodeType].label }} · {{ selectedNode.id }}
                  <el-tag size="small" effect="plain">{{ selectedNode.data.status || '待运行' }}</el-tag>
                </div>

                <NodeConfigPanel
                  :node="selectedNode"
                  :variable-groups="variableGroups"
                  :preview-of="previewOf"
                  :run-result="nodeRunResult"
                  :node-running="nodeRunning === selectedNode.id"
                  :sub-agent="selectedSubAgent"
                  @change="onPanelChange"
                  @use-var="useVar"
                  @run="runThisNode(selectedNode.id)"
                  @remove="confirmRemoveNode(selectedNode.id)"
                  @edit-subgraph="openSubGraph"
                  @remove-subagent="onSubAgentAction(selectedNode.id, 'remove', selectedSubAgentId)"
                />

              </template>

              <div v-else class="wf-hint" style="margin-top: 12px">点击画布中的节点或连线进行配置</div>
            </el-tab-pane>

            <el-tab-pane name="run">
              <template #label>
                <span>运行调试 <el-badge v-if="running" is-dot /></span>
              </template>
              <div class="wf-modebar">
                <el-radio-group v-model="inputModeProxy" size="small">
                  <el-radio-button value="form">表单</el-radio-button>
                  <el-radio-button value="json">JSON</el-radio-button>
                </el-radio-group>
                <span class="wf-hint">{{ startVarSchema().length }} 个输入变量</span>
              </div>

              <el-form v-if="inputMode === 'form'" label-position="top" size="small">
                <template v-if="startVarSchema().length">
                  <el-form-item v-for="v in startVarSchema()" :key="v.name" :label="v.name + (v.required ? ' *' : '')">
                    <el-switch
                      v-if="v.type === 'boolean'"
                      v-model="runForm[v.name]"
                      @change="syncRunInputFromForm"
                    />
                    <el-input-number
                      v-else-if="v.type === 'number'"
                      v-model="runForm[v.name]"
                      style="width: 100%"
                      @change="syncRunInputFromForm"
                    />
                    <el-input v-else v-model="runForm[v.name]" @input="syncRunInputFromForm" />
                  </el-form-item>
                </template>
                <div v-else class="wf-hint">开始节点未声明输入变量，可切换到 JSON 模式直接填写</div>
              </el-form>

              <el-form v-else label-position="top" size="small">
                <el-form-item label="输入变量（JSON）">
                  <el-input v-model="runInput" type="textarea" :rows="4" />
                </el-form-item>
              </el-form>

              <div style="display: flex; gap: 8px">
                <el-button type="primary" size="small" :loading="running" @click="onRun">运行</el-button>
                <el-button v-if="running" size="small" @click="onCancel">取消</el-button>
              </div>

              <template v-if="runResult || Object.keys(liveTrace).length">
                <div class="dif-stats" style="margin-top: 12px">
                  <div class="dif-stat">
                    <div class="dif-stat-label">状态</div>
                    <div class="dif-stat-value">{{ runResult?.status || 'RUNNING' }}</div>
                  </div>
                  <div class="dif-stat">
                    <div class="dif-stat-label">耗时</div>
                    <div class="dif-stat-value">{{ runResult?.durationMs ?? 0 }} ms</div>
                  </div>
                  <div class="dif-stat">
                    <div class="dif-stat-label">节点</div>
                    <div class="dif-stat-value">{{ traceRows().length }}</div>
                  </div>
                </div>
                <div class="admin-card-head" style="margin: 12px 0 6px"><span>节点轨迹</span></div>
                <el-table :data="traceRows()" size="small" empty-text="无" @row-click="openTrace">
                  <el-table-column prop="nodeId" label="节点" width="110" />
                  <el-table-column prop="type" label="类型" width="100" />
                  <el-table-column label="状态" width="86">
                    <template #default="{ row }">
                      <el-tag size="small" :type="row.status === 'OK' ? 'success' : row.status === 'FAILED' ? 'danger' : 'info'" effect="light">
                        {{ row.status }}
                      </el-tag>
                    </template>
                  </el-table-column>
                  <el-table-column prop="ms" label="ms" width="64" />
                  <el-table-column label="token" width="66">
                    <template #default="{ row }">{{ tokenOf(row) }}</template>
                  </el-table-column>
                  <el-table-column prop="branch" label="分支" width="76" />
                  <el-table-column label="操作" width="64">
                    <template #default="{ row }">
                      <el-button link size="small" :loading="nodeRunning === row.nodeId" @click.stop="runThisNode(row.nodeId)">
                        重跑
                      </el-button>
                    </template>
                  </el-table-column>
                  <el-table-column prop="error" label="错误" min-width="110" show-overflow-tooltip />
                </el-table>
                <div class="admin-card-head" style="margin: 12px 0 6px"><span>最终输出</span></div>
                <div class="dif-code">{{ outputText(runResult) || '（空）' }}</div>
                <div v-if="errText(runResult)" class="run-error">{{ errText(runResult) }}</div>
              </template>

              <template v-if="Object.keys(liveOutputs).length">
                <div class="admin-card-head" style="margin: 12px 0 6px"><span>流式输出</span></div>
                <div v-for="(text, nodeId) in liveOutputs" :key="nodeId" class="wf-stream">
                  <div class="wf-stream-head">
                    {{ nodeId }}
                    <el-tag v-if="liveTrace[nodeId]" size="small" effect="plain">{{ liveTrace[nodeId].status }}</el-tag>
                  </div>
                  <pre class="dif-code">{{ text }}</pre>
                </div>
              </template>

              <div class="admin-card-head" style="margin: 14px 0 6px"><span>最近执行</span></div>
              <el-table :data="runs" size="small" empty-text="暂无" @row-click="onRunDetail">
                <el-table-column prop="createdAt" label="时间" width="170" />
                <el-table-column prop="status" label="状态" width="100" />
                <el-table-column prop="durationMs" label="ms" width="90" />
                <el-table-column prop="runId" label="runId" min-width="160" show-overflow-tooltip />
              </el-table>
            </el-tab-pane>
          </el-tabs>
        </el-card>
      </div>
    </template>

    <SubGraphDialog
      v-model:visible="subGraphVisible"
      :graph="subGraphDraft"
      :outer-vars="outerVarGroups"
      :mode="selectedNode?.data.nodeType === 'supervisor' ? 'supervisor' : 'subflow'"
      @save="onSubGraphSave"
    />

    <el-dialog v-model="detailVisible" title="节点执行明细" width="720px">
      <template v-if="traceDetail">
        <div class="wf-side-title">{{ traceDetail.nodeId }} · {{ traceDetail.type }} · {{ traceDetail.status }}</div>
        <div class="wf-detail-grid">
          <div>
            <div class="wf-detail-label">输入</div>
            <pre class="dif-code">{{ pretty(traceDetail.input) }}</pre>
          </div>
          <div>
            <div class="wf-detail-label">输出</div>
            <pre class="dif-code">{{ pretty(traceDetail.output) }}</pre>
          </div>
        </div>
        <div v-if="traceDetail.error" class="run-error">{{ traceDetail.error }}</div>
      </template>
    </el-dialog>

    <el-dialog v-model="createVisible" title="新建工作流" width="560px" destroy-on-close>
      <el-form label-width="110px">
        <el-form-item label="workflowKey" required>
          <el-input v-model="createForm.workflowKey" placeholder="例如：daily-briefing（创建后不可改）" />
        </el-form-item>
        <el-form-item label="名称" required>
          <el-input v-model="createForm.name" placeholder="例如：值班简报生成" />
        </el-form-item>
        <el-form-item label="描述">
          <el-input v-model="createForm.description" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" @click="onCreate">创建</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.crumb {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  margin-bottom: 2px;
}
.wf-editor {
  display: grid;
  grid-template-columns: 210px minmax(0, 1fr) 360px;
  gap: 12px;
  margin-top: 12px;
  align-items: stretch;
}
@media (max-width: 1400px) {
  .wf-editor {
    grid-template-columns: 190px minmax(0, 1fr) 320px;
  }
}
@media (max-width: 1080px) {
  .wf-editor {
    grid-template-columns: 1fr;
  }
}
.wf-palette,
.wf-side {
  max-height: calc(100vh - 220px);
  overflow: auto;
}
.wf-canvas-card {
  padding: 0;
}
.wf-canvas-card :deep(.el-card__body) {
  padding: 0;
  height: calc(100vh - 260px);
  min-height: 520px;
  position: relative;
  background: var(--hud-bg, #060a0f);
}
.wf-canvas-card :deep(.vue-flow) {
  height: 100%;
  background: var(--hud-bg, #060a0f);
}
.wf-group-title {
  font-size: 11px;
  color: var(--el-text-color-secondary);
  margin: 8px 0 4px;
}
.wf-group {
  margin-bottom: 4px;
}
.palette-item {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  text-align: left;
  width: 100%;
  padding: 7px 9px;
  margin-bottom: 6px;
  background: var(--el-fill-color-blank);
  border: 1px solid var(--el-border-color-lighter);
  border-left-width: 3px;
  border-radius: 6px;
  cursor: pointer;
  transition: border-color 0.15s;
}
.palette-item:hover {
  border-color: var(--el-color-primary);
}
.palette-icon {
  font-size: 14px;
  line-height: 18px;
}
.palette-name {
  display: block;
  font-size: 12px;
  font-weight: 600;
}
.palette-hint {
  display: block;
  font-size: 11px;
  color: var(--el-text-color-secondary);
  line-height: 1.4;
}
.wf-hint {
  font-size: 11px;
  color: var(--el-text-color-secondary);
  line-height: 1.4;
}
.wf-side-title {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  font-weight: 600;
  margin-bottom: 8px;
  word-break: break-all;
}
.wf-form :deep(.el-form-item) {
  margin-bottom: 10px;
}
.wf-row {
  display: flex;
  align-items: flex-start;
  gap: 6px;
  margin-bottom: 6px;
}
.wf-section {
  font-size: 12px;
  font-weight: 600;
  margin: 8px 0 6px;
  padding-top: 6px;
  border-top: 1px dashed var(--el-border-color-lighter);
}
.wf-case {
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 6px;
  padding: 8px;
  margin-bottom: 8px;
}
.wf-vars {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
  max-height: 96px;
  overflow: auto;
}
.wf-var {
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  height: 22px;
  padding: 0 7px;
  font-size: 11px;
  line-height: 1;
  color: var(--el-color-primary);
  background: var(--el-color-primary-light-9);
  border: 1px solid var(--el-color-primary-light-7);
  border-radius: 4px;
  white-space: nowrap;
  user-select: none;
}
.wf-var:hover {
  background: var(--el-color-primary-light-8);
  border-color: var(--el-color-primary-light-5);
}
.wf-issue {
  display: flex;
  gap: 6px;
  font-size: 11px;
  padding: 4px 6px;
  border-radius: 4px;
  cursor: pointer;
  margin-bottom: 4px;
  line-height: 1.4;
}
.wf-issue.error {
  background: var(--el-color-danger-light-9);
  color: var(--el-color-danger);
}
.wf-issue.warning {
  background: var(--el-color-warning-light-9);
  color: var(--el-color-warning-dark-2);
}
.wf-issue-tag {
  flex: none;
  font-weight: 600;
}
.run-error {
  margin-top: 8px;
  color: var(--el-color-danger);
  font-size: 12px;
}
.wf-detail-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
}
.wf-detail-label {
  font-size: 12px;
  font-weight: 600;
  margin: 6px 0 4px;
}
.wf-detail-grid pre {
  max-height: 320px;
  overflow: auto;
  white-space: pre-wrap;
  word-break: break-word;
}
.dif-code {
  max-height: 240px;
  overflow: auto;
  white-space: pre-wrap;
  word-break: break-word;
}
.wf-ctxmenu {
  position: absolute;
  z-index: 30;
  min-width: 160px;
  padding: 4px;
  background: var(--el-bg-color-overlay);
  border: 1px solid var(--el-border-color-light);
  border-radius: 6px;
  box-shadow: 0 6px 20px rgba(0, 0, 0, 0.14);
  font-size: 12px;
}
.wf-ctxitem {
  padding: 6px 10px;
  border-radius: 4px;
  cursor: pointer;
  color: var(--el-text-color-primary);
  white-space: nowrap;
}
.wf-ctxitem:hover {
  background: var(--el-fill-color-light);
}
.wf-ctxitem.danger {
  color: var(--el-color-danger);
}
.wf-ctxitem.disabled {
  color: var(--el-text-color-disabled);
  pointer-events: none;
}
.wf-ctxsep {
  height: 1px;
  margin: 4px 2px;
  background: var(--el-border-color-lighter);
}
.wf-draft {
  margin-left: 8px;
  font-size: 11px;
  color: var(--el-text-color-secondary);
}
.wf-vargroup {
  margin-bottom: 6px;
}
.wf-vargroup-title {
  font-size: 11px;
  color: var(--el-text-color-secondary);
  margin-bottom: 3px;
}
.wf-actions {
  display: flex;
  gap: 8px;
  margin-top: 12px;
}
.wf-modebar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 8px;
}
.wf-stream {
  margin-bottom: 8px;
}
.wf-stream-head {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  font-weight: 600;
  margin-bottom: 3px;
}
.wf-stream pre {
  max-height: 160px;
}
</style>
