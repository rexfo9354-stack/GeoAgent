<script setup lang="ts">
/**
 * 节点配置面板（可复用）：
 * 顶层编辑器与子流程编辑弹窗共用同一份表单，避免两处配置字段漂移。
 * 面板只改 node.data.config，变更通过 change 事件回传宿主（刷新分支/标记脏）。
 */
import { computed, ref, watch } from 'vue';
import { OPERATORS } from '../workflowMeta';
import { loadMcpCatalog, type McpCatalog } from '../mcpCatalog';
import { appList, type AgentApp } from '@/api/mag/model';
import type { WorkflowNodeType } from '@/api/mag/workflow';

type PanelNode = {
  id: string;
  data: {
    nodeType: WorkflowNodeType;
    name: string;
    icon: string;
    color: string;
    config: Record<string, any>;
    branches: { key: string; label: string }[];
    status?: string;
  };
};

const props = defineProps<{
  node: PanelNode;
  variableGroups: { title: string; items: { path: string; label: string }[] }[];
  previewOf: (path: string) => string;
  runResult: { status: string; ms?: number; output?: any; error?: string } | null;
  nodeRunning?: boolean;
  /** supervisor 节点内选中的子智能体（存在时面板切换为子智能体属性编辑） */
  subAgent?: { id: string; name: string; config: Record<string, any> } | null;
}>();

const emit = defineEmits<{
  (e: 'change'): void;
  (e: 'use-var', path: string): void;
  (e: 'run'): void;
  (e: 'remove'): void;
  (e: 'edit-subgraph'): void;
  (e: 'remove-subagent'): void;
}>();

/** 配置对象（就地修改，模板可直接 v-model）；老图无 retry 字段时补齐 */
const cfg = computed<Record<string, any>>(() => {
  const c = props.node.data.config;
  if (!c) return {};
  const t = props.node.data.nodeType;
  if (t !== 'start' && t !== 'end' && !c.retry) {
    c.retry = { enabled: false, maxRetries: 2, intervalMs: 500 };
  }
  return c;
});

const headersText = computed({
  get: () => JSON.stringify(cfg.value.headers || {}, null, 2),
  set: (v: string) => {
    try {
      const parsed = v.trim() ? JSON.parse(v) : {};
      cfg.value.headers = parsed && typeof parsed === 'object' ? parsed : {};
    } catch {
      /* 输入过程中允许暂时非法 */
    }
  }
});

const aggregatorVarsText = computed({
  get: () => ((cfg.value.variables || []) as string[]).join('\n'),
  set: (v: string) => {
    cfg.value.variables = v.split('\n').map((s) => s.trim()).filter(Boolean);
  }
});

function addStartVar() {
  const arr = (cfg.value.variables ||= []);
  arr.push({ name: `var_${arr.length + 1}`, type: 'string', required: false, default: '' });
  emit('change');
}

function addCase() {
  const arr = (cfg.value.cases ||= []);
  arr.push({
    id: `case_${arr.length + 1}`,
    name: `条件${arr.length + 1}`,
    logic: 'AND',
    conditions: [{ left: '{{question}}', operator: 'contains', right: '' }]
  });
  emit('change');
}

function addCondition(c: any) {
  (c.conditions ||= []).push({ left: '{{question}}', operator: 'contains', right: '' });
  emit('change');
}

function addClass() {
  const arr = (cfg.value.classes ||= []);
  arr.push({ id: `class_${arr.length + 1}`, name: `类别${arr.length + 1}`, description: '' });
  emit('change');
}

function addEndOutput() {
  (cfg.value.outputs ||= []).push({ name: `output_${(cfg.value.outputs?.length || 0) + 1}`, value: '{{lastLlm}}' });
  emit('change');
}

const subGraphCount = computed(() => (props.node.data.config.subGraph?.nodes?.length as number) || 0);

// ---------- MCP 工具节点 ----------

const mcpCatalog = ref<McpCatalog>({ servers: [], tools: [] });
const mcpLoading = ref(false);
const mcpError = ref('');

const appOptions = ref<AgentApp[]>([]);
const appLoading = ref(false);
const appError = ref('');

watch(
  () => props.node.data.nodeType,
  async (t) => {
    if (t === 'tool') {
      mcpLoading.value = true;
      try {
        mcpCatalog.value = await loadMcpCatalog();
        mcpError.value = '';
      } catch (e: any) {
        mcpError.value = e?.message || 'MCP 目录加载失败';
      } finally {
        mcpLoading.value = false;
      }
    }
    if (t === 'agent-app') {
      appLoading.value = true;
      try {
        const r = await appList();
        appOptions.value = (r.data || []).filter((a) => a.status !== 'DISABLED');
        appError.value = '';
      } catch (e: any) {
        appError.value = e?.message || '应用列表加载失败';
      } finally {
        appLoading.value = false;
      }
    }
  },
  { immediate: true }
);

const mcpServerOptions = computed(() => mcpCatalog.value.servers.filter((s) => s.name && s.ok !== false));
const mcpToolOptions = computed(() =>
  mcpCatalog.value.tools.filter((t) => t.ok && t.name && t.server === cfg.value.serverId)
);
const selectedTool = computed(
  () => mcpToolOptions.value.find((t) => t.name === cfg.value.toolName) || null
);
/** 按工具 inputSchema 生成参数行 */
const toolParamList = computed(() => {
  const schema = selectedTool.value?.inputSchema;
  const props0 = schema?.properties;
  if (!props0) return [];
  const required: string[] = schema?.required || [];
  return Object.entries(props0).map(([name, s]: [string, any]) => ({
    name,
    type: s?.type || 'string',
    description: s?.description || '',
    required: required.includes(name)
  }));
});

/** 可选变量（用于参数「引用变量」模式） */
const allVariables = computed(() => props.variableGroups.flatMap((g) => g.items.map((i) => i.path)));
const varToken = (path: string) => `{{${path}}}`;

function onToolServerChange() {
  cfg.value.toolName = '';
  cfg.value.params = {};
  emit('change');
}

/** 按 schema 补齐/清理参数项（保留用户已填值） */
function syncToolParams() {
  if (props.node.data.nodeType !== 'tool') return;
  const schema = selectedTool.value?.inputSchema;
  const props0 = schema?.properties;
  if (!props0) return;
  const params = (cfg.value.params ||= {});
  Object.keys(params).forEach((k) => {
    if (!(k in props0)) delete params[k];
  });
  Object.entries(props0).forEach(([name, s]: [string, any]) => {
    const cur = params[name];
    if (!cur || typeof cur !== 'object' || Array.isArray(cur)) {
      params[name] = { mode: 'fixed', value: s?.type === 'boolean' ? 'false' : '' };
    } else {
      if (cur.mode !== 'variable') cur.mode = 'fixed';
      if (cur.value == null) cur.value = '';
    }
  });
  emit('change');
}

watch(
  [() => cfg.value.serverId, () => cfg.value.toolName, () => mcpCatalog.value.tools.length],
  () => syncToolParams(),
  { immediate: true }
);

</script>

<template>
  <el-form label-position="top" size="small" class="wf-form" @input="emit('change')">
    <el-form-item v-if="!subAgent" label="节点名称">
      <el-input v-model="node.data.name" />
    </el-form-item>

    <!-- supervisor 节点内选中的子智能体：属性直接在右侧主面板编辑（不走弹窗） -->
    <template v-if="subAgent">
      <div class="wf-section">子智能体属性 · {{ subAgent.name || subAgent.id }}</div>
      <el-form-item label="子智能体名称">
        <el-input v-model="subAgent.name" placeholder="例如：设备运维专家" />
      </el-form-item>
      <el-form-item label="角色描述（Supervisor 路由依据）">
        <el-input
          v-model="subAgent.config.role"
          type="textarea"
          :rows="3"
          placeholder="例如：地磁设备运维专家，可查询设备在线状态、活动告警与任务"
        />
      </el-form-item>
      <el-form-item label="绑定工具面">
        <el-select v-model="subAgent.config.toolCategory" style="width: 100%">
          <el-option label="无（纯对话）" value="" />
          <el-option label="平台（设备/告警/任务）" value="platform" />
          <el-option label="知识库（检索）" value="knowledge" />
          <el-option label="空间天气（NOAA/Kp）" value="weather" />
        </el-select>
      </el-form-item>
      <el-form-item label="系统提示（可选，留空按角色描述生成）">
        <el-input v-model="subAgent.config.systemPrompt" type="textarea" :rows="4" />
      </el-form-item>
      <el-button size="small" type="danger" plain @click="emit('remove-subagent')">删除该子智能体</el-button>
      <div class="wf-hint" style="margin-top: 6px">
        角色描述越清晰，Supervisor 路由越准；工具面决定子智能体能调用哪些数据能力。点击画布上其他子智能体可切换编辑。
      </div>
    </template>

    <!-- start -->
    <template v-else-if="node.data.nodeType === 'start'">
      <div class="wf-section">输入变量（运行入参 schema）</div>
      <div v-for="(v, i) in cfg.variables || []" :key="i" class="wf-row">
        <el-input v-model="v.name" placeholder="变量名" style="width: 96px" />
        <el-select v-model="v.type" style="width: 92px">
          <el-option label="string" value="string" />
          <el-option label="number" value="number" />
          <el-option label="boolean" value="boolean" />
          <el-option label="array" value="array" />
        </el-select>
        <el-checkbox v-model="v.required">必填</el-checkbox>
        <el-input v-model="v.default" placeholder="默认值" style="width: 92px" />
        <el-button link type="danger" size="small" @click="cfg.variables.splice(i, 1); emit('change')">删</el-button>
      </div>
      <el-button size="small" @click="addStartVar">添加变量</el-button>
    </template>

    <!-- llm -->
    <template v-else-if="node.data.nodeType === 'llm'">
      <el-form-item label="System 提示">
        <el-input v-model="cfg.systemPrompt" type="textarea" :rows="3" />
      </el-form-item>
      <el-form-item label="用户提示（支持 {{变量}}）">
        <el-input v-model="cfg.prompt" type="textarea" :rows="5" />
      </el-form-item>
      <div class="wf-row">
        <el-form-item label="温度" style="flex: 1">
          <el-input-number v-model="cfg.temperature" :min="0" :max="2" :step="0.1" style="width: 100%" />
        </el-form-item>
        <el-form-item label="maxTokens" style="flex: 1">
          <el-input-number v-model="cfg.maxTokens" :min="0" :max="32000" :step="256" style="width: 100%" />
        </el-form-item>
      </div>
      <el-form-item label="模型（留空用网关默认）">
        <el-input v-model="cfg.model" placeholder="例如 gpt-4o-mini" />
      </el-form-item>
    </template>

    <!-- knowledge -->
    <template v-else-if="node.data.nodeType === 'knowledge'">
      <el-form-item label="检索语句（支持 {{变量}}）">
        <el-input v-model="cfg.query" type="textarea" :rows="3" />
      </el-form-item>
      <div class="wf-row">
        <el-form-item label="Top K" style="flex: 1">
          <el-input-number v-model="cfg.topK" :min="1" :max="20" style="width: 100%" />
        </el-form-item>
        <el-form-item label="输出别名" style="flex: 1">
          <el-input v-model="cfg.outputVar" />
        </el-form-item>
      </div>
    </template>

    <!-- template -->
    <template v-else-if="node.data.nodeType === 'template'">
      <el-form-item label="模板内容（支持 {{变量}}）">
        <el-input v-model="cfg.template" type="textarea" :rows="6" />
      </el-form-item>
    </template>

    <!-- http -->
    <template v-else-if="node.data.nodeType === 'http'">
      <div class="wf-row">
        <el-form-item label="方法" style="width: 110px">
          <el-select v-model="cfg.method">
            <el-option v-for="m in ['GET', 'POST', 'PUT', 'DELETE', 'PATCH']" :key="m" :label="m" :value="m" />
          </el-select>
        </el-form-item>
        <el-form-item label="超时 ms" style="flex: 1">
          <el-input-number v-model="cfg.timeoutMs" :min="1000" :max="60000" :step="1000" style="width: 100%" />
        </el-form-item>
      </div>
      <el-form-item label="URL（需域名白名单）">
        <el-input v-model="cfg.url" placeholder="https://api.example.com/path" />
      </el-form-item>
      <el-form-item label="Headers（JSON）">
        <el-input v-model="headersText" type="textarea" :rows="3" />
      </el-form-item>
      <el-form-item label="Body（支持 {{变量}}）">
        <el-input v-model="cfg.body" type="textarea" :rows="4" />
      </el-form-item>
      <div class="wf-hint">白名单由 MAG_WORKFLOW_HTTP_ALLOWED_HOSTS 配置，未配置时该节点不可用</div>
    </template>

    <!-- tool -->
    <template v-else-if="node.data.nodeType === 'tool'">
      <el-form-item label="MCP Server">
        <el-select
          v-model="cfg.serverId"
          placeholder="选择服务器"
          :loading="mcpLoading"
          style="width: 100%"
          @change="onToolServerChange"
        >
          <el-option
            v-for="s in mcpServerOptions"
            :key="s.name"
            :label="`${s.name}${s.toolCount != null ? '（' + s.toolCount + ' 个工具）' : ''}`"
            :value="s.name!"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="工具">
        <el-select
          v-model="cfg.toolName"
          placeholder="选择工具"
          :disabled="!cfg.serverId"
          filterable
          style="width: 100%"
          @change="emit('change')"
        >
          <el-option v-for="t in mcpToolOptions" :key="t.name!" :label="t.name!" :value="t.name!">
            <span>{{ t.name }}</span>
            <span class="wf-option-hint">{{ t.description }}</span>
          </el-option>
        </el-select>
      </el-form-item>
      <div v-if="mcpError" class="wf-hint">{{ mcpError }}</div>
      <div v-else-if="!mcpServerOptions.length" class="wf-hint">
        未发现可用 MCP Server（需 agent-service 开启 mag.agent.mcp.enabled）
      </div>
      <div v-else-if="cfg.serverId && !mcpToolOptions.length" class="wf-hint">该 Server 暂无可调用工具</div>

      <template v-if="toolParamList.length">
        <div class="wf-section">参数（来自工具 inputSchema）</div>
        <div v-for="p in toolParamList" :key="p.name" class="wf-param">
          <div class="wf-param-head">
            <span class="wf-param-name">{{ p.name }}</span>
            <el-tag v-if="p.required" size="small" type="danger" effect="plain">必填</el-tag>
            <span class="wf-hint">{{ p.type }}</span>
          </div>
          <div class="wf-row">
            <el-select v-model="cfg.params[p.name].mode" style="width: 100px" @change="emit('change')">
              <el-option label="固定值" value="fixed" />
              <el-option label="引用变量" value="variable" />
            </el-select>
            <el-input
              v-if="cfg.params[p.name].mode !== 'variable'"
              v-model="cfg.params[p.name].value"
              :placeholder="p.description || p.name"
              style="flex: 1"
            />
            <el-select
              v-else
              v-model="cfg.params[p.name].value"
              filterable
              allow-create
              default-first-option
              placeholder="选择变量"
              style="flex: 1"
            >
              <el-option v-for="v in allVariables" :key="v" :label="varToken(v)" :value="varToken(v)" />
            </el-select>
          </div>
        </div>
        <div class="wf-hint">固定值按 inputSchema 自动转成 integer / number / boolean / object</div>
      </template>
      <div v-else-if="selectedTool" class="wf-hint">该工具无需参数</div>

      <el-form-item label="输出别名（可选）" style="margin-top: 8px">
        <el-input v-model="cfg.outputVar" placeholder="例如 missions" />
      </el-form-item>
    </template>

    <!-- agent-app：按 appKey 调应用助手（含 FC） -->
    <template v-else-if="node.data.nodeType === 'agent-app'">
      <el-form-item label="应用 appKey">
        <el-select
          v-model="cfg.appKey"
          filterable
          allow-create
          default-first-option
          :loading="appLoading"
          placeholder="选择或输入 appKey"
          style="width: 100%"
          @change="emit('change')"
        >
          <el-option
            v-for="a in appOptions"
            :key="a.appKey"
            :label="`${a.name}（${a.appKey}）`"
            :value="a.appKey"
          />
        </el-select>
      </el-form-item>
      <div v-if="appError" class="wf-hint">{{ appError }}</div>
      <div v-else-if="!appOptions.length && !appLoading" class="wf-hint">暂无可用应用，可到「应用管理」创建</div>
      <el-form-item label="用户消息（支持 {{变量}}）">
        <el-input v-model="cfg.message" type="textarea" :rows="4" placeholder="{{question}}" />
      </el-form-item>
      <div class="wf-row">
        <el-form-item label="超时 ms" style="flex: 1">
          <el-input-number v-model="cfg.timeoutMs" :min="5000" :max="180000" :step="5000" style="width: 100%" />
        </el-form-item>
        <el-form-item label="输出别名" style="flex: 1">
          <el-input v-model="cfg.outputVar" placeholder="可选" />
        </el-form-item>
      </div>
      <div class="wf-hint">走 mag-agent-service 按应用白名单装配工具（平台 / 知识 / MCP），模型可 Function Calling</div>
    </template>

    <!-- duty-briefing：多智能体并行采集 + 汇总 -->
    <template v-else-if="node.data.nodeType === 'duty-briefing'">
      <el-form-item label="简报问题（支持 {{变量}}）">
        <el-input v-model="cfg.question" type="textarea" :rows="3" placeholder="{{question}} 或留空用默认「值班简报」" />
      </el-form-item>
      <div class="wf-row">
        <el-form-item label="采集条数 limit" style="flex: 1">
          <el-input-number v-model="cfg.limit" :min="1" :max="50" style="width: 100%" />
        </el-form-item>
        <el-form-item label="超时 ms" style="flex: 1">
          <el-input-number v-model="cfg.timeoutMs" :min="5000" :max="180000" :step="5000" style="width: 100%" />
        </el-form-item>
      </div>
      <el-form-item label="输出别名">
        <el-input v-model="cfg.outputVar" placeholder="briefing" />
      </el-form-item>
      <div class="wf-hint">4 路并行采集（设备/任务/告警/KPI）→ AI 汇总，对应 /agent/v1/duty/briefing</div>
    </template>

    <!-- supervisor：多智能体编排（子图内自定义子智能体 + Supervisor 动态路由） -->
    <template v-else-if="node.data.nodeType === 'supervisor'">
      <el-form-item label="编排问题（支持 {{变量}}）">
        <el-input v-model="cfg.question" type="textarea" :rows="3" placeholder="{{question}} 或留空用默认「请简要说明当前平台状态」" />
      </el-form-item>
      <div class="wf-row">
        <el-form-item label="超时 ms" style="flex: 1">
          <el-input-number v-model="cfg.timeoutMs" :min="5000" :max="180000" :step="5000" style="width: 100%" />
        </el-form-item>
        <el-form-item label="输出别名" style="flex: 1">
          <el-input v-model="cfg.outputVar" placeholder="supervisorAnswer" />
        </el-form-item>
      </div>
      <div class="wf-section">子智能体编排</div>
      <div class="wf-hint">
        子智能体直接在画布节点内管理：节点内点「＋ 添加子智能体」新增，点子智能体行选中后此处即显示其属性，行尾 × 删除。
        Supervisor 按各子智能体的角色描述动态路由并汇总。
      </div>
    </template>

    <!-- aggregator -->
    <template v-else-if="node.data.nodeType === 'aggregator'">
      <el-form-item label="变量列表（每行一个，如 llm_2.text）">
        <el-input v-model="aggregatorVarsText" type="textarea" :rows="4" />
      </el-form-item>
      <div class="wf-row">
        <el-form-item label="模式" style="flex: 1">
          <el-select v-model="cfg.mode">
            <el-option label="first（首个非空）" value="first" />
            <el-option label="concat（拼接）" value="concat" />
          </el-select>
        </el-form-item>
        <el-form-item label="分隔符" style="flex: 1">
          <el-input v-model="cfg.separator" />
        </el-form-item>
      </div>
    </template>

    <!-- if-else -->
    <template v-else-if="node.data.nodeType === 'if-else'">
      <div v-for="(c, ci) in cfg.cases || []" :key="ci" class="wf-case">
        <div class="wf-row">
          <el-input v-model="c.id" placeholder="caseId（出边条件）" style="width: 120px" />
          <el-input v-model="c.name" placeholder="名称" style="flex: 1" />
          <el-select v-model="c.logic" style="width: 80px">
            <el-option label="AND" value="AND" />
            <el-option label="OR" value="OR" />
          </el-select>
          <el-button link type="danger" size="small" @click="cfg.cases.splice(ci, 1); emit('change')">删</el-button>
        </div>
        <div v-for="(cond, idx) in c.conditions || []" :key="idx" class="wf-row">
          <el-input v-model="cond.left" placeholder="左值 {{变量}}" style="flex: 1" />
          <el-select v-model="cond.operator" style="width: 110px">
            <el-option v-for="o in OPERATORS" :key="o.value" :label="o.label" :value="o.value" />
          </el-select>
          <el-input v-model="cond.right" placeholder="右值" style="flex: 1" />
          <el-button link type="danger" size="small" @click="c.conditions.splice(idx, 1); emit('change')">×</el-button>
        </div>
        <el-button size="small" text @click="addCondition(c)">+ 条件</el-button>
      </div>
      <el-button size="small" @click="addCase">添加条件组</el-button>
      <div class="wf-hint">未命中任何条件组时走 else 出边</div>
    </template>

    <!-- question-classifier -->
    <template v-else-if="node.data.nodeType === 'question-classifier'">
      <el-form-item label="输入（支持 {{变量}}）">
        <el-input v-model="cfg.input" type="textarea" :rows="3" />
      </el-form-item>
      <el-form-item label="分类指令（可选）">
        <el-input v-model="cfg.instruction" type="textarea" :rows="2" />
      </el-form-item>
      <div class="wf-section">类别（出边按 id 选择）</div>
      <div v-for="(c, i) in cfg.classes || []" :key="i" class="wf-row">
        <el-input v-model="c.id" placeholder="id" style="width: 96px" />
        <el-input v-model="c.name" placeholder="名称" style="width: 96px" />
        <el-input v-model="c.description" placeholder="说明" style="flex: 1" />
        <el-button link type="danger" size="small" @click="cfg.classes.splice(i, 1); emit('change')">删</el-button>
      </div>
      <el-button size="small" @click="addClass">添加类别</el-button>
    </template>

    <!-- condition legacy -->
    <template v-else-if="node.data.nodeType === 'condition'">
      <el-form-item label="判定表达式（true / false 出边）">
        <el-input v-model="cfg.expression" placeholder="knowledge contains 磁" />
      </el-form-item>
    </template>

    <!-- iteration -->
    <template v-else-if="node.data.nodeType === 'iteration'">
      <el-form-item label="迭代输入（数组变量）">
        <el-input v-model="cfg.inputVar" placeholder="{{items}}" />
      </el-form-item>
      <div class="wf-row">
        <el-form-item label="元素变量" style="flex: 1">
          <el-input v-model="cfg.itemVar" placeholder="item" />
        </el-form-item>
        <el-form-item label="下标变量" style="flex: 1">
          <el-input v-model="cfg.indexVar" placeholder="index" />
        </el-form-item>
      </div>
      <div class="wf-row">
        <el-form-item label="并发数" style="flex: 1">
          <el-input-number v-model="cfg.maxConcurrency" :min="1" :max="8" style="width: 100%" />
        </el-form-item>
        <el-form-item label="失败策略" style="flex: 1">
          <el-select v-model="cfg.errorStrategy" placeholder="fail">
            <el-option label="fail（中断）" value="fail" />
            <el-option label="continue（占位 null）" value="continue" />
            <el-option label="remove（丢弃该元素）" value="remove" />
          </el-select>
        </el-form-item>
      </div>
      <el-form-item label="输出别名（可选）">
        <el-input v-model="cfg.outputVar" />
      </el-form-item>
      <div class="wf-section">子流程</div>
      <el-button size="small" type="primary" plain @click="emit('edit-subgraph')">
        编辑子流程（{{ subGraphCount }} 个节点）
      </el-button>
      <div class="wf-hint" v-pre style="margin-top: 6px">
        子流程内用 {{item}} / {{index}} 访问本轮数据；输出取子流程结束节点
      </div>
    </template>

    <!-- loop -->
    <template v-else-if="node.data.nodeType === 'loop'">
      <el-form-item label="循环条件（每轮开始前求值）">
        <el-input v-model="cfg.condition" placeholder="{{loopResult}} < 3" />
      </el-form-item>
      <div class="wf-row">
        <el-form-item label="条件变量名" style="flex: 1">
          <el-input v-model="cfg.conditionVar" placeholder="loopResult" />
        </el-form-item>
        <el-form-item label="最大轮次" style="flex: 1">
          <el-input-number v-model="cfg.maxIterations" :min="1" :max="100" style="width: 100%" />
        </el-form-item>
      </div>
      <el-form-item label="输出别名（可选）">
        <el-input v-model="cfg.outputVar" />
      </el-form-item>
      <div class="wf-section">子流程</div>
      <el-button size="small" type="primary" plain @click="emit('edit-subgraph')">
        编辑子流程（{{ subGraphCount }} 个节点）
      </el-button>
      <div class="wf-hint" v-pre style="margin-top: 6px">
        子流程结束节点的输出会写回条件变量，供下一轮条件求值
      </div>
    </template>

    <!-- end -->
    <template v-else-if="node.data.nodeType === 'end'">
      <div class="wf-section">输出字段（留空则取 lastLlm）</div>
      <div v-for="(o, i) in cfg.outputs || []" :key="i" class="wf-row">
        <el-input v-model="o.name" placeholder="字段名" style="width: 110px" />
        <el-input v-model="o.value" placeholder="{{变量}}" style="flex: 1" />
        <el-button link type="danger" size="small" @click="cfg.outputs.splice(i, 1); emit('change')">删</el-button>
      </div>
      <el-button size="small" @click="addEndOutput">添加输出字段</el-button>
      <el-form-item label="或指定单个输出变量" style="margin-top: 8px">
        <el-input v-model="cfg.outputVar" placeholder="例如 llm_2.text" />
      </el-form-item>
    </template>

    <!-- 容错（非 start / end） -->
    <template v-if="!['start', 'end'].includes(node.data.nodeType)">
      <div class="wf-section">容错</div>
      <div class="wf-row">
        <el-form-item label="失败策略" style="flex: 1">
          <el-select v-model="cfg.onError" placeholder="fail">
            <el-option label="fail（中断）" value="fail" />
            <el-option label="continue（跳过继续）" value="continue" />
          </el-select>
        </el-form-item>
        <el-form-item label="节点超时 ms" style="flex: 1">
          <el-input-number v-model="cfg.timeoutMs" :min="1000" :max="600000" :step="1000" style="width: 100%" />
        </el-form-item>
      </div>
      <el-checkbox v-model="cfg.retry.enabled" @change="cfg.retry.enabled && (cfg.retry.maxRetries ??= 2)">启用重试</el-checkbox>
      <div v-if="cfg.retry?.enabled" class="wf-row" style="margin-top: 6px">
        <el-form-item label="重试次数" style="flex: 1">
          <el-input-number v-model="cfg.retry.maxRetries" :min="1" :max="5" style="width: 100%" />
        </el-form-item>
        <el-form-item label="间隔 ms" style="flex: 1">
          <el-input-number v-model="cfg.retry.intervalMs" :min="0" :max="10000" :step="100" style="width: 100%" />
        </el-form-item>
      </div>
    </template>

    <div class="wf-section">
      可用变量
      <span class="wf-hint">（点击插入到配置文本域，无文本域时复制到剪贴板）</span>
    </div>
    <div v-for="grp in variableGroups" :key="grp.title" class="wf-vargroup">
      <div class="wf-vargroup-title">{{ grp.title }}</div>
      <div class="wf-vars">
        <span
          v-for="v in grp.items"
          :key="v.path"
          class="wf-var"
          :title="previewOf(v.path) || '暂无取值（运行一次后可预览）'"
          @mousedown.prevent
          @click="emit('use-var', v.path)"
        >{{ v.label }}</span>
      </div>
    </div>
    <div v-if="!variableGroups.length" class="wf-hint">暂无上游变量</div>

    <div class="wf-actions">
      <el-button size="small" :loading="nodeRunning" @click="emit('run')">运行此节点</el-button>
      <el-button size="small" type="danger" plain @click="emit('remove')">删除节点</el-button>
    </div>

    <template v-if="runResult">
      <div class="wf-section">
        节点试运行结果
        <el-tag size="small" :type="runResult.status === 'OK' ? 'success' : 'danger'" effect="light">
          {{ runResult.status }} · {{ runResult.ms ?? 0 }} ms
        </el-tag>
      </div>
      <pre class="dif-code">{{ JSON.stringify(runResult.output, null, 2) }}</pre>
      <div v-if="runResult.error" class="run-error">{{ runResult.error }}</div>
    </template>
  </el-form>
</template>

<style scoped>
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
.wf-param {
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 6px;
  padding: 6px 8px;
  margin-bottom: 6px;
}
.wf-param-head {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-bottom: 4px;
}
.wf-param-name {
  font-size: 12px;
  font-weight: 600;
}
.wf-option-hint {
  float: right;
  margin-left: 8px;
  font-size: 11px;
  color: var(--el-text-color-secondary);
  max-width: 220px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.wf-hint {
  font-size: 11px;
  color: var(--el-text-color-secondary);
  line-height: 1.4;
}
.wf-vargroup-title {
  font-size: 11px;
  color: var(--el-text-color-secondary);
  margin-bottom: 4px;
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
.wf-actions {
  display: flex;
  gap: 8px;
  margin: 10px 0 6px;
}
.run-error {
  margin-top: 8px;
  color: var(--el-color-danger);
  font-size: 12px;
}
.dif-code {
  max-height: 240px;
  overflow: auto;
  white-space: pre-wrap;
  word-break: break-word;
}
</style>
