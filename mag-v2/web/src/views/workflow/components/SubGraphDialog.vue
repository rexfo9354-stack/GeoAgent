<script setup lang="ts">
/**
 * 子流程编辑弹窗：迭代 / 循环节点内部子图的编辑器。
 *
 * 复用 WorkflowCanvas + NodeConfigPanel，与顶层编辑器保持同一套交互与配置字段；
 * 通过独立 flowId 拥有自己的 Vue Flow store，互不干扰。
 */
import { computed, markRaw, nextTick, ref, watch } from 'vue';
import { useVueFlow } from '@vue-flow/core';
import type { Connection, Edge, EdgeMouseEvent, Node, NodeMouseEvent } from '@vue-flow/core';
import { ElMessage } from 'element-plus';

import WorkflowCanvas from './WorkflowCanvas.vue';
import WorkflowNode from './WorkflowNode.vue';
import NodeConfigPanel from './NodeConfigPanel.vue';
import { NODE_META, SUBGRAPH_NODE_TYPES, branchesOf, outputKeysOf } from '../workflowMeta';
import type { WorkflowGraph, WorkflowNodeType } from '@/api/mag/workflow';

type SubNode = {
  id: string;
  type: string;
  position: { x: number; y: number };
  data: {
    nodeType: WorkflowNodeType;
    name: string;
    icon: string;
    color: string;
    config: Record<string, any>;
    branches: { key: string; label: string }[];
    status?: string;
  };
  selected?: boolean;
};

type SubEdge = {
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

const props = defineProps<{
  visible: boolean;
  graph: WorkflowGraph | null;
  /** 父流程可见变量（子流程内可引用） */
  outerVars: { title: string; items: { path: string; label: string }[] }[];
  /** 子图模式：subflow=迭代/循环子流程（需 start/end）；supervisor=多智能体子智能体编排 */
  mode?: 'subflow' | 'supervisor';
}>();

const emit = defineEmits<{
  (e: 'update:visible', v: boolean): void;
  (e: 'save', g: WorkflowGraph): void;
}>();

const flowId = `wf-sub-${Math.random().toString(36).slice(2, 10)}`;
const { fitView } = useVueFlow(flowId);
// eslint-disable-next-line @typescript-eslint/no-explicit-any
const nodeTypes: any = { workflow: markRaw(WorkflowNode) };

/** supervisor 模式可用的「子智能体」节点类型（不含 start/end/容器/分支） */
const SUPERVISOR_AGENT_TYPES: WorkflowNodeType[] = [
  'agent-app',
  'llm',
  'knowledge',
  'tool',
  'duty-briefing'
];

/** 当前可用节点类型（subflow 用 SUBGRAPH_NODE_TYPES，supervisor 用 SUPERVISOR_AGENT_TYPES） */
const paletteTypes = computed<WorkflowNodeType[]>(() =>
  props.mode === 'supervisor' ? SUPERVISOR_AGENT_TYPES : SUBGRAPH_NODE_TYPES
);

const nodes = ref<SubNode[]>([]);
const edges = ref<SubEdge[]>([]);
const selectedId = ref('');
const selectedEdgeId = ref('');
// eslint-disable-next-line @typescript-eslint/no-explicit-any
const panelWrap = ref<any>(null);

const selectedNode = computed(() => nodes.value.find((n) => n.id === selectedId.value) || null);
const selectedEdge = computed(() => edges.value.find((e) => e.id === selectedEdgeId.value) || null);

/** 把后端子图 JSON 转成画布节点 */
function hydrate(g: WorkflowGraph | null) {
  const src = g || { nodes: [], edges: [] };
  nodes.value = (src.nodes || []).map((n, i) => {
    const meta = NODE_META[n.type] || NODE_META.template;
    const config = n.config || {};
    return {
      id: n.id,
      type: 'workflow',
      position: { x: n.x ?? 60 + (i % 3) * 240, y: n.y ?? 60 + Math.floor(i / 3) * 130 },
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
  edges.value = (src.edges || []).map((e, i) => {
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
  selectedId.value = nodes.value[0]?.id || '';
  selectedEdgeId.value = '';
}

watch(
  () => props.visible,
  async (v) => {
    if (!v) return;
    hydrate(props.graph);
    await nextTick();
    fitView({ padding: 0.2 });
    setTimeout(() => fitView({ padding: 0.2 }), 80);
  }
);

function addNode(type: WorkflowNodeType) {
  const meta = NODE_META[type];
  const used = new Set(nodes.value.map((n) => n.id));
  let i = nodes.value.length + 1;
  while (used.has(`n${i}`)) i++;
  const id = `n${i}`;
  const isSupervisor = props.mode === 'supervisor';
  nodes.value.push({
    id,
    type: 'workflow',
    position: { x: 80 + (nodes.value.length % 3) * 240, y: 80 + Math.floor(nodes.value.length / 3) * 130 },
    data: {
      nodeType: type,
      name: meta.label,
      icon: meta.icon,
      color: meta.color,
      config: isSupervisor ? { role: '', toolCategory: inferToolCategory(type) } : {},
      branches: branchesOf(type, {}),
      status: ''
    }
  });
  selectedId.value = id;
  selectedEdgeId.value = '';
}

/** supervisor 子智能体节点：按类型推断默认工具面类别 */
function inferToolCategory(type: WorkflowNodeType): string {
  if (type === 'knowledge' || type === 'duty-briefing') return 'knowledge';
  if (type === 'tool' || type === 'agent-app') return 'platform';
  return '';
}

function onNodesChange(v: Node[]) {
  nodes.value = v as unknown as SubNode[];
}

function onEdgesChange(v: Edge[]) {
  edges.value = v as unknown as SubEdge[];
}

function onConnect(conn: Connection) {
  if (!conn.source || !conn.target) return;
  const cond = !conn.sourceHandle || conn.sourceHandle === 'out' ? 'always' : conn.sourceHandle;
  const id = `${conn.source}-${conn.target}-${cond}-${Date.now()}`;
  edges.value.push({
    id,
    source: conn.source,
    target: conn.target,
    sourceHandle: cond === 'always' ? 'out' : cond,
    label: cond === 'always' ? '' : cond,
    type: 'default',
    data: { condition: cond },
    style: { stroke: '#8aa4c8' },
    labelStyle: { fontSize: '10px', fill: '#7d8ea6' }
  });
}

function onNodeClick(e: NodeMouseEvent) {
  selectedId.value = e.node.id;
  selectedEdgeId.value = '';
}

function onEdgeClick(e: EdgeMouseEvent) {
  selectedEdgeId.value = e.edge.id;
  selectedId.value = '';
}

function onPaneClick() {
  selectedId.value = '';
  selectedEdgeId.value = '';
}

/** 当前连线可选的出边条件 */
const edgeConditionOptions = computed(() => {
  const e = selectedEdge.value;
  if (!e) return [];
  const src = nodes.value.find((n) => n.id === e.source);
  const branches = src?.data.branches || [];
  return [
    { value: 'always', label: 'always（无条件）' },
    ...branches.map((b) => ({ value: b.key, label: `${b.key} · ${b.label}` }))
  ];
});

const edgeCondition = computed({
  get: () => (selectedEdge.value?.data?.condition as string) || 'always',
  set: (v: string) => {
    const e = selectedEdge.value;
    if (!e) return;
    e.data = { ...(e.data || {}), condition: v };
    e.sourceHandle = v === 'always' ? 'out' : v;
    e.label = v === 'always' ? '' : v;
  }
});

function removeEdge() {
  if (!selectedEdge.value) return;
  edges.value = edges.value.filter((e) => e.id !== selectedEdge.value?.id);
  selectedEdgeId.value = '';
}

function refreshBranches() {
  const n = selectedNode.value;
  if (!n) return;
  n.data.branches = branchesOf(n.data.nodeType, n.data.config);
}

function removeSelectedNode() {
  if (!selectedNode.value) return;
  const id = selectedNode.value.id;
  nodes.value = nodes.value.filter((n) => n.id !== id);
  edges.value = edges.value.filter((e) => e.source !== id && e.target !== id);
  selectedId.value = '';
}

// ---------- 可用变量 ----------
function collectAncestors(nodeId: string): Set<string> {
  const ancestors = new Set<string>();
  const stack = edges.value.filter((e) => e.target === nodeId).map((e) => e.source);
  while (stack.length) {
    const id = stack.pop() as string;
    if (ancestors.has(id)) continue;
    ancestors.add(id);
    edges.value.filter((e) => e.target === id).forEach((e) => stack.push(e.source));
  }
  return ancestors;
}

const variableGroups = computed(() => {
  const groups: { title: string; items: { path: string; label: string }[] }[] = [];
  const local = props.outerVars.filter((g) => g.items.length);
  local.forEach((g) => groups.push({ title: g.title, items: g.items }));

  const start = nodes.value.find((n) => n.data.nodeType === 'start');
  const inputs = (((start?.data.config.variables || []) as any[]) || [])
    .filter((v) => v && v.name)
    .map((v) => ({ path: v.name, label: v.name }));
  if (inputs.length) groups.push({ title: '子流程输入变量', items: inputs });

  const node = selectedNode.value;
  if (node) {
    const ancestors = collectAncestors(node.id);
    const items: { path: string; label: string }[] = [];
    nodes.value
      .filter((n) => ancestors.has(n.id))
      .forEach((n) => outputKeysOf(n.data.nodeType).forEach((k) => items.push({ path: `${n.id}.${k}`, label: `${n.id}.${k}` })));
    if (items.length) groups.push({ title: '子流程上游输出', items });
  }
  return groups;
});

/** 变量点击：插入到最近聚焦的输入框（弹窗内独立跟踪，不依赖宿主） */
let lastFocused: HTMLInputElement | HTMLTextAreaElement | null = null;

function onFocusIn(ev: FocusEvent) {
  const t = ev.target as HTMLElement | null;
  if (t && (t.tagName === 'INPUT' || t.tagName === 'TEXTAREA')) {
    lastFocused = t as HTMLInputElement | HTMLTextAreaElement;
  }
}

function isVisible(el: HTMLElement): boolean {
  return !!el.offsetParent && !(el as HTMLInputElement).disabled && (el as HTMLInputElement).readOnly !== true;
}

function insertVar(path: string) {
  const text = `{{${path}}}`;
  const root = panelWrap.value as HTMLElement | null;
  let el: HTMLInputElement | HTMLTextAreaElement | null =
    lastFocused && root?.contains(lastFocused) && isVisible(lastFocused) ? lastFocused : null;
  if (!el && root) {
    const els = [...root.querySelectorAll('textarea, input')] as (HTMLInputElement | HTMLTextAreaElement)[];
    el = els.find((x) => x.tagName === 'TEXTAREA' && isVisible(x)) ?? null;
  }
  if (!el) {
    ElMessage.info(`请先点选配置输入框，再插入 ${text}`);
    return;
  }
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
}

// ---------- 保存 ----------
function buildGraph(): WorkflowGraph {
  return {
    nodes: nodes.value.map((n) => ({
      id: n.id,
      type: n.data.nodeType,
      name: n.data.name,
      x: Math.round(n.position.x),
      y: Math.round(n.position.y),
      config: n.data.config
    })),
    edges: edges.value.map((e) => ({
      from: e.source,
      to: e.target,
      condition: (e.data?.condition as string) || 'always'
    }))
  };
}

function onSave() {
  if (props.mode === 'supervisor') {
    const agents = nodes.value.filter((n) => !['start', 'end'].includes(n.data.nodeType));
    if (!agents.length) {
      ElMessage.error('多智能体编排至少需要一个子智能体');
      return;
    }
    emit('save', buildGraph());
    return;
  }
  const starts = nodes.value.filter((n) => n.data.nodeType === 'start');
  const ends = nodes.value.filter((n) => n.data.nodeType === 'end');
  if (starts.length !== 1) {
    ElMessage.error('子流程必须有且仅有一个开始节点');
    return;
  }
  if (!ends.length) {
    ElMessage.error('子流程至少需要一个结束节点');
    return;
  }
  emit('save', buildGraph());
}
</script>

<template>
  <el-dialog
    :model-value="visible"
    :title="mode === 'supervisor' ? '编辑子智能体编排' : '编辑子流程'"
    width="92%"
    top="5vh"
    append-to-body
    destroy-on-close
    @update:model-value="(v: boolean) => emit('update:visible', v)"
  >
    <div class="sub-editor">
      <div class="sub-palette">
        <div class="sub-group-title">{{ mode === 'supervisor' ? '子智能体' : '节点' }}</div>
        <button v-for="t in paletteTypes" :key="t" class="sub-palette-item" @click="addNode(t)">
          <span class="sub-palette-icon" :style="{ color: NODE_META[t].color }">{{ NODE_META[t].icon }}</span>
          <span>
            <span class="sub-palette-name">{{ NODE_META[t].label }}</span>
            <span class="sub-palette-hint">{{ NODE_META[t].hint }}</span>
          </span>
        </button>
        <div v-if="mode === 'supervisor'" class="sub-hint" style="margin-top: 8px">
          每个节点即一个子智能体，连线表达编排关系；Supervisor 按子智能体角色描述动态路由。
        </div>
      </div>

      <div class="sub-canvas">
        <WorkflowCanvas
          :flow-id="flowId"
          :nodes="nodes"
          :edges="edges"
          :node-types="nodeTypes"
          :guides="{ v: [], h: [] }"
          tip="左键拖拽连接 · 点击节点/连线配置"
          @update:nodes="onNodesChange"
          @update:edges="onEdgesChange"
          @connect="onConnect"
          @node-click="onNodeClick"
          @edge-click="onEdgeClick"
          @pane-click="onPaneClick"
        />
      </div>

      <div ref="panelWrap" class="sub-side" @focusin="onFocusIn">
        <template v-if="selectedEdge">
          <div class="sub-side-title">连线 {{ selectedEdge.source }} → {{ selectedEdge.target }}</div>
          <el-form label-position="top" size="small">
            <el-form-item label="出边条件">
              <el-select v-model="edgeCondition" :disabled="!edgeConditionOptions.length">
                <el-option v-for="o in edgeConditionOptions" :key="o.value" :label="o.label" :value="o.value" />
              </el-select>
            </el-form-item>
          </el-form>
          <div class="sub-hint">无条件连线即 always；分支节点请选择对应 case / class</div>
          <el-button size="small" type="danger" plain @click="removeEdge">删除连线</el-button>
        </template>

        <template v-else-if="selectedNode">
          <div class="sub-side-title">
            <span :style="{ color: selectedNode.data.color }">{{ selectedNode.data.icon }}</span>
            {{ NODE_META[selectedNode.data.nodeType].label }} · {{ selectedNode.id }}
          </div>
          <!-- supervisor 子智能体：角色描述 + 工具面（决定 Supervisor 路由与能力） -->
          <template v-if="mode === 'supervisor' && !['start', 'end'].includes(selectedNode.data.nodeType)">
            <el-form label-position="top" size="small">
              <el-form-item label="角色描述（Supervisor 路由依据）">
                <el-input
                  v-model="selectedNode.data.config.role"
                  type="textarea"
                  :rows="3"
                  placeholder="例如：地磁设备运维专家，查询设备在线状态、告警与任务"
                />
              </el-form-item>
              <el-form-item label="绑定工具面">
                <el-select v-model="selectedNode.data.config.toolCategory" style="width: 100%">
                  <el-option label="无（纯对话）" value="" />
                  <el-option label="平台（设备/告警/任务）" value="platform" />
                  <el-option label="知识库（检索）" value="knowledge" />
                  <el-option label="空间天气（NOAA/Kp）" value="weather" />
                </el-select>
              </el-form-item>
            </el-form>
            <div class="sub-hint">角色描述越清晰，Supervisor 路由越准；工具面决定子智能体能调用哪些数据能力。</div>
          </template>
          <NodeConfigPanel
            :node="selectedNode"
            :variable-groups="variableGroups"
            :preview-of="() => ''"
            :run-result="null"
            @change="refreshBranches"
            @use-var="insertVar"
            @remove="removeSelectedNode"
          />
        </template>

        <div v-else class="sub-hint" style="margin-top: 8px">点击画布中的节点或连线进行配置</div>
      </div>
    </div>

    <template #footer>
      <el-button @click="emit('update:visible', false)">取消</el-button>
      <el-button type="primary" @click="onSave">{{ mode === 'supervisor' ? '保存子智能体' : '保存子流程' }}</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.sub-editor {
  display: grid;
  grid-template-columns: 160px minmax(0, 1fr) 330px;
  gap: 10px;
  height: 66vh;
}
.sub-palette,
.sub-side {
  overflow: auto;
  padding-right: 4px;
}
.sub-canvas {
  position: relative;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 6px;
  overflow: hidden;
  background: #f8fafc;
}
.sub-group-title {
  font-size: 11px;
  color: var(--el-text-color-secondary);
  margin: 4px 0 6px;
}
.sub-palette-item {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  text-align: left;
  width: 100%;
  padding: 6px 8px;
  margin-bottom: 6px;
  background: var(--el-fill-color-blank);
  border: 1px solid var(--el-border-color-lighter);
  border-left-width: 3px;
  border-radius: 6px;
  cursor: pointer;
}
.sub-palette-item:hover {
  border-color: var(--el-color-primary);
}
.sub-palette-icon {
  font-size: 14px;
  line-height: 18px;
}
.sub-palette-name {
  display: block;
  font-size: 12px;
  font-weight: 600;
}
.sub-palette-hint {
  display: block;
  font-size: 11px;
  color: var(--el-text-color-secondary);
  line-height: 1.3;
}
.sub-side-title {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  font-weight: 600;
  margin-bottom: 8px;
  word-break: break-all;
}
.sub-hint {
  font-size: 11px;
  color: var(--el-text-color-secondary);
  line-height: 1.4;
  margin-bottom: 8px;
}
</style>
