<script setup lang="ts">
import { computed, nextTick, onMounted, ref } from 'vue';
import { useRoute } from 'vue-router';
import { ElMessageBox } from 'element-plus';
import {
  appCreate,
  appDebugStream,
  appDisable,
  appFreezePrompt,
  appList,
  appPrecheck,
  appRotateKey,
  appUpdate,
  mcpServers,
  mcpTools,
  promptList,
  providerList,
  toolMarketplaceList
} from '@/api/mag/model';
import type { AgentApp, McpServer, McpTool, PromptTemplate, ToolMarketplaceItem } from '@/api/mag/model';
import { toastOk, toastErr, confirmDelete } from '@/utils/admin';
import { useAgentLineage, parseAppToolRefs } from '@/composables/useAgentLineage';
import { evaluateAppReadiness } from '@/composables/useAppReadiness';

const route = useRoute();
const lineage = useAgentLineage();
const gatewayOk = ref<boolean | null>(null);

const PLATFORM_TOOL_OPTIONS = [
  { value: 'listDevices', label: 'listDevices', desc: '查询设备列表' },
  { value: 'listMissions', label: 'listMissions', desc: '查询飞行任务' },
  { value: 'getMission', label: 'getMission', desc: '任务详情' },
  { value: 'prepareDispatch', label: 'prepareDispatch', desc: '任务下发确认单' }
];
/** 地磁桶（marketplace/tools/ppigrf-reference） */
const GEOMAG_TOOL_OPTIONS = [
  { value: 'geomagReferenceField', label: 'geomagReferenceField', desc: 'IGRF 单点参考场' },
  { value: 'geomagGridExport', label: 'geomagGridExport', desc: 'IGRF 网格 GeoJSON/CZML' }
];
const KNOWLEDGE_TOOL = 'knowledgeSearch';
/** MCP 外部工具白名单前缀（与 agent-service MagAppAssemblyService 约定一致） */
const MCP_ALL = 'mcp';
const MCP_PREFIX = 'mcp:';

const rows = ref<AgentApp[]>([]);
const prompts = ref<PromptTemplate[]>([]);
const loading = ref(false);
const keyword = ref('');

/** 外部 MCP 工具目录（只读代理 agent-service；未启用时为空 + note） */
const mcpServerList = ref<McpServer[]>([]);
const mcpToolList = ref<McpTool[]>([]);
const mcpNote = ref<string>('');
/** 工具市场里可勾选的插件（HTTP / 算法 / 外部 MCP）。库与内置 MCP 不进这组 */
const toolPlugins = ref<ToolMarketplaceItem[]>([]);

const mcpAvailableTools = computed(() =>
  mcpToolList.value.filter((t) => !!t.name && t.ok !== false)
);

type MarketToolOpt = { value: string; label: string; desc: string };
type MarketToolGroup = { id: string; title: string; hint: string; tools: MarketToolOpt[] };

const marketToolGroups = computed<MarketToolGroup[]>(() => {
  const liveMcp = new Set(mcpAvailableTools.value.map((t) => t.name));
  const groups: MarketToolGroup[] = [];
  for (const item of toolPlugins.value) {
    if (item.type === 'builtin-mcp' || item.status === 'builtin') continue;
    if (item.type === 'library' || item.status === 'catalog') continue;
    if (item.type !== 'algo-http' && item.type !== 'http-api' && item.type !== 'mcp') continue;
    const tools: MarketToolOpt[] = [];
    for (const t of item.tools || []) {
      if (!t.name) continue;
      if (item.type === 'mcp' && liveMcp.has(t.name)) continue;
      tools.push({
        value: item.type === 'mcp' ? `${MCP_PREFIX}${t.name}` : t.name,
        label: t.name,
        desc: t.description || ''
      });
    }
    if (!tools.length) continue;
    let hint = '';
    if (item.type === 'mcp') {
      hint = '预勾选 mcp:工具名。对话里真正调用还要在工具市场填 HTTP 端点，且主机在白名单内';
    } else if (item.type === 'http-api' && item.auth?.optional === false && !item.installed) {
      hint = '先在工具市场安装并填写 API Key，勾选后调用才会成功';
    } else if (item.type === 'http-api' && !item.installed) {
      hint = '先在工具市场安装，勾选后对话才会去调 NOAA';
    }
    groups.push({ id: item.id, title: item.name || item.id, hint, tools });
  }
  if (!groups.some((g) => g.tools.some((t) => t.value === 'geomagReferenceField'))) {
    groups.unshift({ id: 'ppigrf-reference', title: '地磁参考场', hint: '', tools: GEOMAG_TOOL_OPTIONS });
  }
  return groups;
});

const filtered = computed(() => {
  const kw = keyword.value.trim().toLowerCase();
  if (!kw) return rows.value;
  return rows.value.filter(
    (a) => (a.name || '').toLowerCase().includes(kw) || (a.appKey || '').toLowerCase().includes(kw)
  );
});

// ---------- 视图：网格 / 编排 ----------
const view = ref<'grid' | 'work'>('grid');
const current = ref<AgentApp | null>(null);
const workTab = ref<'orchestrate' | 'api' | 'dsl'>('orchestrate');

const form = ref({
  name: '',
  description: '',
  promptCode: 'default',
  toolSelection: [] as string[],
  knowledge: false,
  knowledgeCollections: 'default',
  chatProvider: '',
  chatModel: '',
  knowledgeMode: 'hybrid',
  rerankMode: 'llm'
});

function parseTools(tools: string): string[] {
  try {
    const arr = JSON.parse(tools || '[]');
    return Array.isArray(arr) ? arr.map(String) : [];
  } catch {
    return [];
  }
}

function buildTools(sel: string[], knowledge: boolean): string {
  const list = [...sel];
  if (knowledge && !list.includes(KNOWLEDGE_TOOL)) list.push(KNOWLEDGE_TOOL);
  return JSON.stringify(list);
}

/** MCP 全部外部工具开关（写回裸 "mcp"） */
function mcpAllSelected(sel: string[]) {
  return sel.includes(MCP_ALL);
}

function toggleMcpAll(sel: string[], on: boolean) {
  const next = sel.filter((t) => t !== MCP_ALL && !t.startsWith(MCP_PREFIX));
  if (on) next.push(MCP_ALL);
  return next;
}

/** 单条 MCP 工具开关（写回 "mcp:<toolName>"；与「全部」互斥） */
function toggleMcpTool(sel: string[], toolName: string, on: boolean) {
  const value = MCP_PREFIX + toolName;
  const next = sel.filter((t) => t !== MCP_ALL && t !== value);
  if (on) next.push(value);
  return next;
}

async function load() {
  loading.value = true;
  try {
    const [a, p] = await Promise.all([appList(), promptList()]);
    rows.value = a.data || [];
    prompts.value = (p.data || []).filter((t) => t.status === 'ACTIVE');
  } catch (e) {
    toastErr(e, '加载应用列表失败');
  } finally {
    loading.value = false;
  }
  void loadMcp();
  void loadToolPlugins();
  void probeGateway();
}

async function loadToolPlugins() {
  try {
    const r = await toolMarketplaceList();
    toolPlugins.value = r.data || [];
  } catch {
    toolPlugins.value = [];
  }
}

async function probeGateway() {
  try {
    const r = await providerList();
    const list = r.data || [];
    gatewayOk.value = list.some((p) => p.enabled);
  } catch {
    gatewayOk.value = false;
  }
}

function readinessOf(app: AgentApp) {
  return evaluateAppReadiness(app, {
    prompts: prompts.value,
    mcpTools: mcpToolList.value,
    gatewayOk: gatewayOk.value
  });
}

/** 外部 MCP 目录：失败只提示，不阻断应用列表 */
async function loadMcp() {
  try {
    const [s, t] = await Promise.all([mcpServers(), mcpTools()]);
    const servers = s.data || [];
    mcpServerList.value = servers.filter((x) => !x.note);
    mcpToolList.value = t.data || [];
    mcpNote.value = servers.find((x) => x.note)?.note || '';
  } catch {
    mcpServerList.value = [];
    mcpToolList.value = [];
    mcpNote.value = 'MCP 目录不可达';
  }
}

function openWork(row: AgentApp) {
  current.value = row;
  const sel = parseTools(row.tools).filter((t) => t !== KNOWLEDGE_TOOL);
  let cols = 'default';
  try {
    const parsed = JSON.parse(row.knowledgeCollections || '["default"]');
    if (Array.isArray(parsed) && parsed.length) cols = parsed.join(',');
  } catch { /* keep default */ }
  form.value = {
    name: row.name,
    description: row.description || '',
    promptCode: row.promptCode || 'default',
    toolSelection: sel,
    knowledge: row.knowledge,
    knowledgeCollections: cols,
    chatProvider: row.chatProvider || '',
    chatModel: row.chatModel || '',
    knowledgeMode: row.knowledgeMode || 'hybrid',
    rerankMode: row.rerankMode || 'llm'
  };
  messages.value = [];
  question.value = '';
  workTab.value = 'orchestrate';
  view.value = 'work';
}

function backToGrid() {
  view.value = 'grid';
  current.value = null;
}

const saving = ref(false);
async function onSave() {
  if (!current.value) return;
  if (!form.value.name.trim()) return toastErr(null, '名称不能为空');
  saving.value = true;
  try {
    const colArr = form.value.knowledgeCollections.split(/[,，\s]+/).map((s) => s.trim()).filter(Boolean);
    await appUpdate(current.value.appKey, {
      name: form.value.name.trim(),
      description: form.value.description,
      promptCode: form.value.promptCode,
      tools: buildTools(form.value.toolSelection, form.value.knowledge),
      knowledge: form.value.knowledge,
      knowledgeCollections: JSON.stringify(colArr.length ? colArr : ['default']),
      chatProvider: form.value.chatProvider.trim(),
      chatModel: form.value.chatModel.trim(),
      knowledgeMode: form.value.knowledgeMode,
      rerankMode: form.value.rerankMode
    });
    toastOk('已保存，配置即时生效');
    await load();
    const fresh = rows.value.find((r) => r.appKey === current.value?.appKey);
    if (fresh) current.value = fresh;
  } catch (e) {
    toastErr(e, '保存失败');
  } finally {
    saving.value = false;
  }
}

// ---------- 调试面板 ----------
type Msg = { role: 'user' | 'assistant'; content: string; meta?: string; err?: boolean };
const messages = ref<Msg[]>([]);
const question = ref('');
const temperature = ref(0.3);
const debugLoading = ref(false);
const debugBody = ref<HTMLElement | null>(null);
/** Stage B：最近一次 debug 结构化摘要 */
type DebugSummary = {
  promptCode?: string;
  promptVersion?: number;
  tools?: string[];
  knowledge?: boolean;
  tookMs?: number;
  error?: string;
};
const lastDebug = ref<DebugSummary | null>(null);

async function onDebug() {
  if (!current.value) return;
  const ready = readinessOf(current.value);
  if (!ready.ready) {
    return toastErr(null, `预检未过：${ready.checks.filter((c) => !c.pass).map((c) => c.label).join('、')}`);
  }
  const q = question.value.trim();
  if (!q) return toastErr(null, '请输入调试问题');
  messages.value.push({ role: 'user', content: q });
  question.value = '';
  messages.value.push({ role: 'assistant', content: '' });
  const aiIndex = messages.value.length - 1;
  debugLoading.value = true;
  lastDebug.value = null;
  await nextTick();
  debugBody.value?.scrollTo({ top: debugBody.value.scrollHeight });

  let metaLine = '';
  const summary: DebugSummary = {};
  try {
    const history = messages.value
      .slice(0, aiIndex - 1)
      .map((m) => ({ role: m.role, content: m.content }));
    await appDebugStream(
      current.value.appKey,
      { question: q, history, temperature: temperature.value },
      (name, data) => {
        const ai = messages.value[aiIndex];
        if (!ai) return;
        if (name === 'meta') {
          summary.promptCode = data?.promptCode != null ? String(data.promptCode) : undefined;
          summary.promptVersion = data?.promptVersion != null ? Number(data.promptVersion) : undefined;
          summary.tools = Array.isArray(data?.tools) ? data.tools.map(String) : undefined;
          summary.knowledge = !!data?.knowledge;
          metaLine = `Prompt ${data?.promptCode} v${data?.promptVersion} · 工具 ${data?.tools?.length ?? 0} 个 · 知识库${data?.knowledge ? '开' : '关'}`;
        } else if (name === 'delta') {
          ai.content += String(data?.text ?? '');
          debugBody.value?.scrollTo({ top: debugBody.value.scrollHeight });
        } else if (name === 'done') {
          summary.tookMs = data?.tookMs != null ? Number(data.tookMs) : undefined;
          metaLine += metaLine ? ` · ${data?.tookMs}ms` : `${data?.tookMs}ms`;
          ai.meta = metaLine;
          lastDebug.value = { ...summary };
        } else if (name === 'error') {
          ai.content = String(data?.message ?? '调试调用失败');
          ai.err = true;
          lastDebug.value = { ...summary, error: ai.content };
        }
      }
    );
    const ai = messages.value[aiIndex];
    if (ai && !ai.content) ai.content = '（模型返回空内容）';
    if (!lastDebug.value) lastDebug.value = { ...summary };
  } catch (e) {
    const ai = messages.value[aiIndex];
    const msg = e instanceof Error ? e.message : '调试调用失败';
    lastDebug.value = { ...summary, error: msg };
    if (ai) {
      ai.content = msg;
      ai.err = true;
    }
  } finally {
    debugLoading.value = false;
    await nextTick();
    debugBody.value?.scrollTo({ top: debugBody.value.scrollHeight });
  }
}

function clearDebug() {
  messages.value = [];
  lastDebug.value = null;
}

const freezing = ref(false);
const prechecking = ref(false);
const serverChecks = ref<Array<{ key: string; label: string; pass: boolean; detail: string }> | null>(null);

async function onFreezePrompt() {
  if (!current.value) return;
  freezing.value = true;
  try {
    const r = await appFreezePrompt(current.value.appKey);
    toastOk(`已冻结 ${r.data?.promptCode} v${r.data?.promptVersion}`);
    await load();
    const fresh = rows.value.find((x) => x.appKey === current.value?.appKey);
    if (fresh) current.value = fresh;
  } catch (e) {
    toastErr(e, '冻结失败');
  } finally {
    freezing.value = false;
  }
}

async function onServerPrecheck() {
  if (!current.value) return;
  prechecking.value = true;
  try {
    const r = await appPrecheck(current.value.appKey);
    serverChecks.value = r.data?.checks || [];
    if (r.data?.ready) toastOk('服务端预检通过');
    else toastErr(null, '服务端预检未过');
  } catch (e) {
    toastErr(e, '预检失败');
  } finally {
    prechecking.value = false;
  }
}

/** Stage D：工作流 MCP 工具 vs 本应用工具白名单对齐 */
const alignRows = computed(() => {
  if (!current.value) return [] as Array<{ name: string; inApp: boolean; kind: string }>;
  const refs = parseAppToolRefs(current.value.tools);
  const rows: Array<{ name: string; inApp: boolean; kind: string }> = [];
  for (const p of PLATFORM_TOOL_OPTIONS) {
    rows.push({ name: p.value, inApp: refs.platform.includes(p.value), kind: '平台' });
  }
  for (const g of marketToolGroups.value) {
    for (const t of g.tools) {
      rows.push({
        name: t.value,
        inApp: form.value.toolSelection.includes(t.value) || refs.platform.includes(t.value),
        kind: g.title
      });
    }
  }
  rows.push({ name: KNOWLEDGE_TOOL, inApp: form.value.knowledge || refs.knowledge, kind: '知识' });
  for (const t of mcpAvailableTools.value) {
    const n = t.name as string;
    const inApp = refs.mcpAll || refs.mcpTools.includes(n);
    rows.push({ name: `mcp:${n}`, inApp, kind: `MCP·${t.server || '?'}` });
  }
  return rows;
});

// ---------- 新建 / Key 轮换 ----------
const createVisible = ref(false);
const createLoading = ref(false);
const createForm = ref({
  appKey: '', name: '', description: '', promptCode: 'default',
  toolSelection: [] as string[], knowledge: false
});

async function onCreate() {
  const f = createForm.value;
  if (!f.appKey.trim()) return toastErr(null, 'appKey 不能为空');
  if (!f.name.trim()) return toastErr(null, '名称不能为空');
  createLoading.value = true;
  try {
    const r = await appCreate({
      appKey: f.appKey.trim(),
      name: f.name.trim(),
      description: f.description.trim() || undefined,
      promptCode: f.promptCode,
      tools: buildTools(f.toolSelection, f.knowledge),
      knowledge: f.knowledge
    });
    keyInfo.value = { appKey: f.appKey.trim(), apiKey: r.data?.apiKey || '', rotated: false };
    keyVisible.value = true;
    createVisible.value = false;
    createForm.value = { appKey: '', name: '', description: '', promptCode: 'default', toolSelection: [], knowledge: false };
    await load();
  } catch (e) {
    toastErr(e, '创建失败');
  } finally {
    createLoading.value = false;
  }
}

const keyVisible = ref(false);
const keyInfo = ref({ appKey: '', apiKey: '', rotated: false });

async function onRotate(row: AgentApp) {
  const ok = await confirmDelete(`确认为应用「${row.name}」轮换 apiKey？旧 Key 立即失效。`);
  if (!ok) return;
  try {
    const r = await appRotateKey(row.appKey);
    keyInfo.value = { appKey: row.appKey, apiKey: r.data?.apiKey || '', rotated: true };
    keyVisible.value = true;
    await load();
  } catch (e) {
    toastErr(e, '轮换失败');
  }
}

async function onDisable(row: AgentApp) {
  const ok = await confirmDelete(`确认禁用应用「${row.name}」（${row.appKey}）？`);
  if (!ok) return;
  try {
    await appDisable(row.appKey);
    toastOk('已禁用');
    if (current.value?.appKey === row.appKey) backToGrid();
    await load();
  } catch (e) {
    toastErr(e, '禁用失败');
  }
}

async function copyKey(text: string) {
  try {
    await navigator.clipboard.writeText(text);
    toastOk('已复制');
  } catch {
    toastErr(null, '复制失败，请手动选择复制');
  }
}

// ---------- DSL 导入导出 ----------
function dslOf(row: AgentApp) {
  return JSON.stringify(
    {
      kind: 'mag-agent-app',
      version: 1,
      appKey: row.appKey,
      name: row.name,
      description: row.description || '',
      promptCode: row.promptCode,
      tools: parseTools(row.tools),
      knowledge: row.knowledge
    },
    null,
    2
  );
}

async function exportDsl(row: AgentApp) {
  try {
    await navigator.clipboard.writeText(dslOf(row));
    toastOk('DSL 已复制到剪贴板');
  } catch {
    toastErr(null, '复制失败');
  }
}

async function importDsl() {
  try {
    const { value } = await ElMessageBox.prompt('粘贴应用 DSL（JSON）', '导入应用', {
      inputType: 'textarea',
      inputPlaceholder: '{"kind":"mag-agent-app","appKey":"...","name":"...","tools":[]}',
      confirmButtonText: '导入',
      cancelButtonText: '取消'
    });
    const dsl = JSON.parse(value || '{}');
    if (!dsl.appKey || !dsl.name) throw new Error('DSL 缺少 appKey / name');
    const r = await appCreate({
      appKey: String(dsl.appKey),
      name: String(dsl.name),
      description: dsl.description ? String(dsl.description) : undefined,
      promptCode: dsl.promptCode ? String(dsl.promptCode) : 'default',
      tools: JSON.stringify(Array.isArray(dsl.tools) ? dsl.tools.map(String) : []),
      knowledge: Boolean(dsl.knowledge)
    });
    keyInfo.value = { appKey: String(dsl.appKey), apiKey: r.data?.apiKey || '', rotated: false };
    keyVisible.value = true;
    toastOk('DSL 导入成功');
    await load();
  } catch (e: any) {
    if (e === 'cancel' || e === 'close') return;
    toastErr(e, '导入失败');
  }
}

function toolLabel(t: string) {
  if (t === MCP_ALL) return 'MCP 全部外部工具';
  if (t.startsWith(MCP_PREFIX)) return `MCP: ${t.slice(MCP_PREFIX.length)}`;
  const known = PLATFORM_TOOL_OPTIONS.find((o) => o.value === t)
    || marketToolGroups.value.flatMap((g) => g.tools).find((o) => o.value === t);
  return known ? known.desc : t === KNOWLEDGE_TOOL ? '知识检索' : t;
}

function fmtTime(iso?: string) {
  return (iso || '').replace('T', ' ').replace(/\.\d+Z?$/, '').replace('Z', '');
}

onMounted(async () => {
  await load();
  const appKey = typeof route.query.appKey === 'string' ? route.query.appKey : '';
  if (appKey) {
    const hit = rows.value.find((r) => r.appKey === appKey);
    if (hit) openWork(hit);
  }
});
</script>

<template>
  <div class="admin-page">
    <!-- 网格视图 -->
    <template v-if="view === 'grid'">
      <el-card shadow="never">
        <div class="dif-head">
          <div class="dif-head-main">
            <div class="dif-title">应用管理</div>
            <div class="dif-desc">
              应用 = Prompt 模板 + 平台工具 + 知识库开关 + 独立 API Key；点击卡片进入编排与调试
            </div>
          </div>
          <div class="dif-head-actions">
            <el-input v-model="keyword" size="small" placeholder="搜索应用名 / AppKey" style="width: 180px" clearable />
            <el-button size="small" :loading="loading" @click="load">刷新</el-button>
            <el-button size="small" @click="importDsl">导入 DSL</el-button>
            <el-button type="primary" size="small" @click="createVisible = true">新建应用</el-button>
          </div>
        </div>

        <div v-loading="loading" class="dif-grid" style="margin-top: 14px">
          <div
            v-for="row in filtered"
            :key="row.appKey"
            class="dif-card is-clickable"
            @click="openWork(row)"
          >
            <div class="dif-card-top">
              <div class="dif-card-icon">🤖</div>
              <div style="min-width: 0; flex: 1">
                <div class="dif-card-name">{{ row.name }}</div>
                <div class="dif-card-sub">{{ row.appKey }}</div>
              </div>
              <el-tag size="small" :type="row.status === 'ACTIVE' ? 'success' : 'info'" effect="light">
                {{ row.status }}
              </el-tag>
            </div>
            <div class="dif-card-body">{{ row.description || '暂无描述' }}</div>
            <div class="dif-card-tags">
              <el-tag size="small" effect="plain">Prompt: {{ row.promptCode }}</el-tag>
              <el-tag size="small" effect="plain">{{ parseTools(row.tools).length }} 个工具</el-tag>
              <el-tag size="small" :type="row.knowledge ? 'success' : 'info'" effect="plain">
                知识库{{ row.knowledge ? '开' : '关' }}
              </el-tag>
              <el-tag
                size="small"
                :type="readinessOf(row).ready ? 'success' : 'warning'"
                effect="light"
              >{{ readinessOf(row).ready ? '预检通过' : '预检未过' }}</el-tag>
            </div>
            <div class="dif-card-foot">
              <span>{{ fmtTime(row.updatedAt) }}</span>
              <span @click.stop>
                <el-button link type="primary" size="small" @click="openWork(row)">编排</el-button>
                <el-button link type="primary" size="small" @click="lineage.toChat({ appKey: row.appKey })">对话</el-button>
                <el-button link size="small" @click="exportDsl(row)">导出</el-button>
                <el-button link type="warning" size="small" @click="onRotate(row)">轮换Key</el-button>
              </span>
            </div>
          </div>
          <div v-if="!loading && !filtered.length" class="dif-empty" style="grid-column: 1 / -1">
            暂无应用，点击「新建应用」或「导入 DSL」开始
          </div>
        </div>
      </el-card>
    </template>

    <!-- 编排视图 -->
    <template v-else>
      <el-card shadow="never">
        <div class="dif-head">
          <div class="dif-head-main">
            <div class="crumb">
              <el-link type="primary" :underline="false" @click="backToGrid">应用管理</el-link>
              <span> / </span>{{ current?.name }}
            </div>
            <div class="dif-title">{{ current?.name }}</div>
            <div class="dif-desc">{{ current?.appKey }} · {{ current?.description || '暂无描述' }}</div>
          </div>
          <div class="dif-head-actions">
            <el-tag size="small" :type="current?.status === 'ACTIVE' ? 'success' : 'info'" effect="light">
              {{ current?.status }}
            </el-tag>
            <el-tag
              v-if="current"
              size="small"
              :type="readinessOf(current).ready ? 'success' : 'warning'"
              effect="light"
            >{{ readinessOf(current).ready ? '预检通过' : '预检未过' }}</el-tag>
            <el-button size="small" :loading="freezing" @click="onFreezePrompt">冻结 Prompt</el-button>
            <el-button size="small" :loading="prechecking" @click="onServerPrecheck">服务端预检</el-button>
            <el-button size="small" @click="lineage.toChat({ appKey: current?.appKey })">智航对话</el-button>
            <el-button size="small" @click="lineage.toUsage({ caller: current?.appKey })">用量</el-button>
            <el-button size="small" @click="backToGrid">返回列表</el-button>
            <el-button
              v-if="current?.status === 'ACTIVE'"
              size="small"
              type="danger"
              plain
              @click="current && onDisable(current)"
            >
              禁用
            </el-button>
          </div>
        </div>
      </el-card>

      <el-card v-if="current" shadow="never" style="margin-bottom: 12px">
        <div class="lineage-bar">
          <span class="lb-label">血缘</span>
          <el-button
            link
            type="primary"
            size="small"
            @click="lineage.toPrompt({ code: form.promptCode !== 'default' ? form.promptCode : undefined })"
          >Prompt · {{ form.promptCode }}</el-button>
          <el-button link type="primary" size="small" @click="lineage.toProvider()">模型 Provider</el-button>
          <el-button
            v-if="form.knowledge"
            link
            type="primary"
            size="small"
            @click="lineage.toKnowledge()"
          >地磁知识库</el-button>
          <el-button
            v-for="s in [...new Set(mcpAvailableTools.filter((t) => form.toolSelection.includes('mcp:' + t.name) || mcpAllSelected(form.toolSelection)).map((t) => t.server).filter(Boolean))]"
            :key="String(s)"
            link
            type="primary"
            size="small"
            @click="lineage.toMcp({ server: String(s) })"
          >MCP · {{ s }}</el-button>
          <el-button link type="primary" size="small" @click="lineage.toWorkflow()">LLM 工作流</el-button>
        </div>
        <div v-if="current" class="ready-mini">
          <span
            v-for="c in readinessOf(current).checks"
            :key="c.key"
            :class="c.pass ? 'ok' : 'bad'"
          >{{ c.pass ? '✓' : '✗' }} {{ c.label }}</span>
          <span v-if="current.promptVersion != null" class="ok">
            冻结 Prompt v{{ current.promptVersion }}
          </span>
          <span v-else class="bad">Prompt 未冻结</span>
        </div>
        <div v-if="serverChecks?.length" class="ready-mini">
          <span class="lb-label">服务端</span>
          <span
            v-for="c in serverChecks"
            :key="'s-' + c.key"
            :class="c.pass ? 'ok' : 'bad'"
          >{{ c.pass ? '✓' : '✗' }} {{ c.label }}（{{ c.detail }}）</span>
        </div>
      </el-card>

      <div class="dif-work">
        <!-- 左：编排 -->
        <el-card shadow="never">
          <el-tabs v-model="workTab">
            <el-tab-pane label="编排" name="orchestrate">
              <el-form label-position="top">
                <el-form-item label="应用名称">
                  <el-input v-model="form.name" />
                </el-form-item>
                <el-form-item label="描述">
                  <el-input v-model="form.description" type="textarea" :rows="2" />
                </el-form-item>
                <el-form-item label="Prompt 模板">
                  <el-select v-model="form.promptCode" style="width: 100%">
                    <el-option label="default（内置默认提示）" value="default" />
                    <el-option
                      v-for="p in prompts"
                      :key="p.code"
                      :label="`${p.name}（${p.code} v${p.version}）`"
                      :value="p.code"
                    />
                  </el-select>
                </el-form-item>

                <el-form-item label="平台工具">
                  <div class="tool-grid">
                    <label
                      v-for="t in PLATFORM_TOOL_OPTIONS"
                      :key="t.value"
                      class="tool-item"
                      :class="{ on: form.toolSelection.includes(t.value) }"
                    >
                      <el-checkbox v-model="form.toolSelection" :value="t.value" />
                      <div>
                        <div class="tool-name">{{ t.label }}</div>
                        <div class="tool-desc">{{ t.desc }}</div>
                      </div>
                    </label>
                  </div>
                </el-form-item>

                <el-form-item v-for="g in marketToolGroups" :key="g.id" :label="g.title">
                  <div v-if="g.hint" class="tool-desc" style="margin-bottom: 6px">{{ g.hint }}</div>
                  <div class="tool-grid">
                    <label
                      v-for="t in g.tools"
                      :key="t.value"
                      class="tool-item"
                      :class="{ on: form.toolSelection.includes(t.value) }"
                    >
                      <el-checkbox v-model="form.toolSelection" :value="t.value" />
                      <div>
                        <div class="tool-name">{{ t.label }}</div>
                        <div class="tool-desc">{{ t.desc }}</div>
                      </div>
                    </label>
                  </div>
                </el-form-item>

                <el-form-item label="知识检索">
                  <el-switch v-model="form.knowledge" active-text="挂载 knowledgeSearch 工具（LC4j）" />
                </el-form-item>
                <el-form-item v-if="form.knowledge" label="知识集合">
                  <el-input v-model="form.knowledgeCollections" placeholder="default 或 ops,manual（逗号分隔）" />
                </el-form-item>
                <el-form-item v-if="form.knowledge" label="检索模式">
                  <el-select v-model="form.knowledgeMode" style="width: 100%">
                    <el-option label="hybrid（dense+BM25+trgm）" value="hybrid" />
                    <el-option label="bm25 全文" value="bm25" />
                    <el-option label="dense 向量" value="dense" />
                    <el-option label="sparse trigram" value="sparse" />
                  </el-select>
                </el-form-item>
                <el-form-item v-if="form.knowledge" label="重排">
                  <el-select v-model="form.rerankMode" style="width: 100%">
                    <el-option label="LLM 重排" value="llm" />
                    <el-option label="跨编码器（需 RERANK_URL）" value="cross_encoder" />
                    <el-option label="关闭" value="none" />
                  </el-select>
                </el-form-item>
                <el-form-item label="对话 Provider">
                  <el-input v-model="form.chatProvider" placeholder="空=default；可填 deepseek 等 Provider 名" />
                </el-form-item>
                <el-form-item label="对话模型">
                  <el-input v-model="form.chatModel" placeholder="空=Provider 默认模型" />
                </el-form-item>

                <el-form-item label="MCP 外部工具">
                  <div style="width: 100%">
                    <el-alert
                      v-if="mcpNote"
                      type="info"
                      :closable="false"
                      :title="mcpNote"
                      style="margin-bottom: 8px"
                    />
                    <template v-else-if="mcpAvailableTools.length">
                      <div class="dif-bar" style="margin-bottom: 8px">
                        <span class="dif-card-sub">
                          {{ mcpServerList.length }} 个外部 Server ·
                          {{ mcpAvailableTools.length }} 个工具
                        </span>
                        <span class="spacer" />
                        <el-checkbox
                          :model-value="mcpAllSelected(form.toolSelection)"
                          @change="(v: any) => (form.toolSelection = toggleMcpAll(form.toolSelection, !!v))"
                        >
                          挂载全部
                        </el-checkbox>
                      </div>
                      <div class="tool-grid">
                        <label
                          v-for="t in mcpAvailableTools"
                          :key="t.name as string"
                          class="tool-item"
                          :class="{ on: form.toolSelection.includes('mcp:' + t.name) }"
                          :style="mcpAllSelected(form.toolSelection) ? 'opacity:.55' : ''"
                        >
                          <el-checkbox
                            :model-value="form.toolSelection.includes('mcp:' + t.name)"
                            :disabled="mcpAllSelected(form.toolSelection)"
                            @change="(v: any) => (form.toolSelection = toggleMcpTool(form.toolSelection, t.name as string, !!v))"
                          />
                          <div>
                            <div class="tool-name">{{ t.name }}</div>
                            <div class="tool-desc">{{ t.server }} · {{ t.description || '（无描述）' }}</div>
                          </div>
                        </label>
                      </div>
                    </template>
                    <div v-else class="dif-card-sub">
                      未发现外部 MCP 工具（mag-agent-service 的 MAG_AGENT_MCP_ENABLED 关闭或 mag-mcp-server 未连上）
                    </div>
                  </div>
                </el-form-item>

                <el-button type="primary" :loading="saving" @click="onSave">保存配置</el-button>
                <el-button @click="openWork(current as AgentApp)">还原</el-button>
              </el-form>
            </el-tab-pane>

            <el-tab-pane label="API 接入" name="api">
              <el-descriptions :column="1" border size="small">
                <el-descriptions-item label="AppKey">{{ current?.appKey }}</el-descriptions-item>
                <el-descriptions-item label="API Key">
                  <span style="font-family: monospace">{{ current?.apiKeyMasked || (current?.apiKey ? '已生成（仅创建/轮换时完整展示）' : '—') }}</span>
                </el-descriptions-item>
                <el-descriptions-item label="调用入口">
                  <span style="font-family: monospace">POST /mag/agent/tools/chat（X-Mag-Agent-Key）</span>
                </el-descriptions-item>
              </el-descriptions>
              <el-alert type="info" :closable="false" style="margin-top: 12px">
                应用对外通过 AppKey 绑定配置生效；如需更换密钥请回到列表执行「轮换Key」。
              </el-alert>
            </el-tab-pane>

            <el-tab-pane label="DSL" name="dsl">
              <div class="dif-bar" style="margin-bottom: 8px">
                <span class="dif-card-sub">导出当前应用配置为可复制的 DSL</span>
                <span class="spacer" />
                <el-button size="small" @click="current && exportDsl(current)">复制 DSL</el-button>
              </div>
              <div class="dif-code">{{ current ? dslOf(current) : '' }}</div>
            </el-tab-pane>

            <el-tab-pane label="工具对齐" name="align">
              <div class="dif-bar" style="margin-bottom: 8px">
                <span class="dif-card-sub">对比 Agent 工具白名单与 MCP 目录（专家排障）</span>
                <span class="spacer" />
                <el-button size="small" @click="lineage.toWorkflow()">打开工作流</el-button>
                <el-button size="small" @click="lineage.toMcp()">MCP 目录</el-button>
              </div>
              <el-table :data="alignRows" size="small" max-height="420" stripe>
                <el-table-column prop="kind" label="来源" width="120" />
                <el-table-column prop="name" label="工具" min-width="160" show-overflow-tooltip />
                <el-table-column label="应用白名单" width="110">
                  <template #default="{ row }">
                    <el-tag size="small" :type="row.inApp ? 'success' : 'info'" effect="light">
                      {{ row.inApp ? '已挂载' : '未挂载' }}
                    </el-tag>
                  </template>
                </el-table-column>
              </el-table>
            </el-tab-pane>
          </el-tabs>
        </el-card>

        <!-- 右：调试聊天 -->
        <el-card shadow="never" class="dif-work-aside">
          <template #header>
            <div class="admin-card-head">
              <span>调试与预览</span>
              <el-button link size="small" @click="clearDebug">清空</el-button>
            </div>
          </template>
          <div class="dif-debug">
            <div ref="debugBody" class="dif-debug-body">
              <div v-if="!messages.length" class="dif-empty">
                输入问题试跑：将以当前 Prompt（{{ form.promptCode }}）作为 System 消息调用默认模型
              </div>
              <div
                v-for="(m, i) in messages"
                :key="i"
                class="dif-msg"
                :class="m.role === 'user' ? 'is-user' : m.err ? 'is-err' : 'is-ai'"
              >
                {{ m.content }}
                <div v-if="m.meta" class="dif-msg-meta">{{ m.meta }}</div>
              </div>
            </div>
            <div class="dif-debug-input">
              <el-input
                v-model="question"
                type="textarea"
                :rows="3"
                placeholder="例如：介绍一下地磁探测的作业流程（Ctrl/⌘ + Enter 发送）"
                @keydown.ctrl.enter.prevent="onDebug"
                @keydown.meta.enter.prevent="onDebug"
              />
              <div class="dif-bar" style="margin-top: 8px">
                <span class="dif-card-sub">温度</span>
                <el-input-number v-model="temperature" :min="0" :max="2" :step="0.1" size="small" style="width: 110px" />
                <span class="spacer" />
                <el-button type="primary" size="small" :loading="debugLoading" @click="onDebug">发送</el-button>
              </div>
              <div class="dif-debug-tip">
                提示：调试链路不执行平台工具（查设备/任务下发等由运行时 Agent 负责），仅验证提示词与模型连通。
              </div>
              <div v-if="lastDebug" class="debug-summary">
                <div class="ds-title">本次调试摘要</div>
                <div class="ds-row"><span>Prompt</span><b>{{ lastDebug.promptCode || '—' }} v{{ lastDebug.promptVersion ?? '—' }}</b></div>
                <div class="ds-row"><span>工具数</span><b>{{ lastDebug.tools?.length ?? 0 }}</b></div>
                <div class="ds-row"><span>知识库</span><b>{{ lastDebug.knowledge ? '开' : '关' }}</b></div>
                <div class="ds-row"><span>耗时</span><b>{{ lastDebug.tookMs != null ? lastDebug.tookMs + 'ms' : '—' }}</b></div>
                <div v-if="lastDebug.error" class="ds-row bad"><span>错误</span><b>{{ lastDebug.error }}</b></div>
                <div class="ds-actions">
                  <el-button
                    v-if="lastDebug.promptCode && lastDebug.promptCode !== 'default'"
                    link
                    type="primary"
                    size="small"
                    @click="lineage.toPrompt({ code: lastDebug.promptCode })"
                  >打开 Prompt</el-button>
                  <el-button link type="primary" size="small" @click="lineage.toUsage({ caller: current?.appKey })">查用量</el-button>
                </div>
              </div>
            </div>
          </div>
        </el-card>
      </div>
    </template>

    <!-- 新建应用 -->
    <el-dialog v-model="createVisible" title="新建应用" width="600px" destroy-on-close>
      <el-form label-width="90px">
        <el-form-item label="AppKey" required>
          <el-input v-model="createForm.appKey" placeholder="例如：field-ops（创建后不可改）" />
        </el-form-item>
        <el-form-item label="名称" required>
          <el-input v-model="createForm.name" placeholder="例如：外业作业助手" />
        </el-form-item>
        <el-form-item label="描述">
          <el-input v-model="createForm.description" />
        </el-form-item>
        <el-form-item label="Prompt">
          <el-select v-model="createForm.promptCode" style="width: 100%">
            <el-option label="default（内置默认提示）" value="default" />
            <el-option v-for="p in prompts" :key="p.code" :label="`${p.name}（${p.code} v${p.version}）`" :value="p.code" />
          </el-select>
        </el-form-item>
        <el-form-item label="平台工具">
          <el-checkbox-group v-model="createForm.toolSelection">
            <el-checkbox v-for="t in PLATFORM_TOOL_OPTIONS" :key="t.value" :value="t.value">
              {{ t.label }}（{{ t.desc }}）
            </el-checkbox>
          </el-checkbox-group>
        </el-form-item>
        <el-form-item label="知识检索">
          <el-switch v-model="createForm.knowledge" active-text="开启（挂 knowledgeSearch 工具）" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="createLoading" @click="onCreate">创建</el-button>
      </template>
    </el-dialog>

    <!-- API Key -->
    <el-dialog v-model="keyVisible" title="API Key（仅此一次完整展示）" width="520px" destroy-on-close>
      <el-alert :type="keyInfo.rotated ? 'warning' : 'success'" :closable="false" style="margin-bottom: 12px">
        {{ keyInfo.rotated ? '旧 Key 已失效，请立即更新调用方配置。' : '应用已创建，请妥善保存以下 Key。' }}
      </el-alert>
      <el-form label-width="80px">
        <el-form-item label="AppKey">
          <el-input :model-value="keyInfo.appKey" readonly />
        </el-form-item>
        <el-form-item label="API Key">
          <el-input :model-value="keyInfo.apiKey" readonly>
            <template #append>
              <el-button @click="copyKey(keyInfo.apiKey)">复制</el-button>
            </template>
          </el-input>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button type="primary" @click="keyVisible = false">我已保存</el-button>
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
.tool-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(220px, 1fr));
  gap: 8px;
  width: 100%;
}
.tool-item {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 8px 10px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 6px;
  cursor: pointer;
  transition: border-color 0.15s;
}
.tool-item.on {
  border-color: var(--el-color-primary);
  background: var(--el-color-primary-light-9);
}
.tool-name {
  font-size: 12px;
  font-weight: 600;
}
.tool-desc {
  font-size: 11px;
  color: var(--el-text-color-secondary);
}
.lineage-bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 4px 8px;
}
.lb-label {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  margin-right: 4px;
}
.ready-mini {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  margin-top: 8px;
  font-size: 12px;
}
.ready-mini .ok {
  color: var(--el-color-success);
}
.ready-mini .bad {
  color: var(--el-color-danger);
}
.debug-summary {
  margin-top: 12px;
  padding-top: 10px;
  border-top: 1px dashed var(--el-border-color-lighter);
  font-size: 12px;
}
.ds-title {
  color: var(--el-text-color-secondary);
  margin-bottom: 6px;
}
.ds-row {
  display: flex;
  justify-content: space-between;
  padding: 3px 0;
  color: var(--el-text-color-secondary);
}
.ds-row b {
  color: var(--el-text-color-primary);
  font-weight: 600;
}
.ds-row.bad b {
  color: var(--el-color-danger);
}
.ds-actions {
  margin-top: 6px;
}
</style>
