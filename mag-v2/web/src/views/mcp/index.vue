<script setup lang="ts">
/**
 * MCP 工具管理页：展示 agent-service 已登记的 MCP Server 连接状态与工具目录，
 * 支持按工具 inputSchema 生成表单做「测试调用」；
 * P2-4 起支持新增/编辑/删除/启停/刷新（持久化在 mag_mcp_server，运行时下发 agent-service）。
 */
import { computed, onMounted, reactive, ref } from 'vue';
import { useRoute } from 'vue-router';
import { appList } from '@/api/mag/model';
import type { AgentApp } from '@/api/mag/model';
import { useAgentLineage, parseAppToolRefs } from '@/composables/useAgentLineage';
import {
  createMcpServer,
  deleteMcpServer,
  mcpCall,
  mcpServerList,
  mcpTools,
  refreshMcpServer,
  setMcpServerEnabled,
  updateMcpServer
} from '@/api/mag/model';
import type { McpCallResult, McpServerBody, McpServerRow, McpTool } from '@/api/mag/model';
import { confirmDelete, toastErr, toastOk } from '@/utils/admin';

const route = useRoute();
const lineage = useAgentLineage();
const apps = ref<AgentApp[]>([]);
const focusServer = ref<string | null>(null);

const servers = ref<McpServerRow[]>([]);
const tools = ref<McpTool[]>([]);
const loading = ref(false);
const notice = ref('');

const serverCards = computed(() => servers.value.filter((s) => s.name || s.note));
const dbServers = computed(() => serverCards.value.filter((s) => s.source === 'db'));
const healthy = computed(() => serverCards.value.filter((s) => s.name && s.ok).length);
const toolTotal = computed(() => tools.value.filter((t) => t.ok && t.name).length);

function toolsOf(name?: string) {
  if (!name) return [];
  return tools.value.filter((t) => t.server === name && t.ok && t.name);
}

function iconOf(s: McpServerRow) {
  if (s.name?.includes('workflow')) return '🧩';
  if (s.source === 'yaml') return '📄';
  return '🔌';
}

function statusLabel(s: McpServerRow) {
  if (s.enabled === false) return '未启用';
  if (s.ok) return '已连接';
  if (s.name) return '异常';
  return '未知';
}

function statusType(s: McpServerRow): 'success' | 'info' | 'danger' | 'warning' {
  if (s.enabled === false) return 'info';
  if (s.ok) return 'success';
  if (s.name) return 'danger';
  return 'warning';
}

/** 工具列表弹层（避免卡片内表格化列表） */
const toolsVisible = ref(false);
const toolsFor = ref<McpServerRow | null>(null);
const toolFilter = ref('');
const toolsOfFocus = computed(() => {
  const list = toolsOf(toolsFor.value?.name);
  const kw = toolFilter.value.trim().toLowerCase();
  return kw ? list.filter((t) => (t.name || '').toLowerCase().includes(kw) || (t.description || '').toLowerCase().includes(kw)) : list;
});

function openTools(s: McpServerRow) {
  toolsFor.value = s;
  toolFilter.value = '';
  toolsVisible.value = true;
}

function appsUsingServer(serverName?: string) {
  if (!serverName) return [];
  const toolNames = new Set(toolsOf(serverName).map((t) => t.name as string));
  return apps.value.filter((a) => {
    const refs = parseAppToolRefs(a.tools);
    if (refs.mcpAll) return true;
    return refs.mcpTools.some((n) => toolNames.has(n));
  });
}

async function load() {
  loading.value = true;
  notice.value = '';
  try {
    const [s, t, a] = await Promise.all([
      mcpServerList(),
      mcpTools(),
      appList().catch(() => ({ data: [] as AgentApp[] }))
    ]);
    servers.value = s.data || [];
    tools.value = t.data || [];
    apps.value = a.data || [];
    const note = servers.value.find((x) => x.note)?.note;
    if (note) notice.value = note;
  } catch (e) {
    toastErr(e, '加载 MCP 目录失败');
  } finally {
    loading.value = false;
  }
}

// ---------- 新增 / 编辑 ----------

const formVisible = ref(false);
const formSaving = ref(false);
const editingId = ref<number | null>(null);
const form = reactive<McpServerBody & { secretInput: string }>({
  name: '',
  url: '',
  enabled: true,
  authType: 'none',
  headerName: '',
  secret: '',
  description: '',
  secretInput: ''
});

function resetForm() {
  form.name = '';
  form.url = '';
  form.enabled = true;
  form.authType = 'none';
  form.headerName = '';
  form.secret = '';
  form.description = '';
  form.secretInput = '';
}

function openCreate() {
  editingId.value = null;
  resetForm();
  formVisible.value = true;
}

function openEdit(row: McpServerRow) {
  if (!row.id) return;
  editingId.value = row.id;
  resetForm();
  form.name = row.name || '';
  form.url = row.url || '';
  form.enabled = row.enabled !== false;
  form.authType = (row.authType as McpServerBody['authType']) || 'none';
  form.headerName = row.headerName || '';
  form.description = row.description || '';
  formVisible.value = true;
}

async function onSave() {
  if (!form.name.trim() || !form.url.trim()) {
    toastErr(null, 'name 与 url 不能为空');
    return;
  }
  formSaving.value = true;
  try {
    const body: McpServerBody = {
      name: form.name.trim(),
      url: form.url.trim(),
      enabled: form.enabled,
      authType: form.authType,
      headerName: form.headerName || '',
      description: form.description || ''
    };
    if (form.secretInput) body.secret = form.secretInput;
    if (editingId.value) {
      await updateMcpServer(editingId.value, body);
      toastOk('已保存');
    } else {
      await createMcpServer(body);
      toastOk('已新增并尝试连接');
    }
    formVisible.value = false;
    await load();
  } catch (e) {
    toastErr(e, '保存失败');
  } finally {
    formSaving.value = false;
  }
}

async function onToggle(row: McpServerRow) {
  if (!row.id) return;
  try {
    await setMcpServerEnabled(row.id, row.enabled === false);
    toastOk(row.enabled ? '已停用' : '已启用');
    await load();
  } catch (e) {
    toastErr(e, '启停失败');
  }
}

async function onRefresh(row: McpServerRow) {
  if (!row.id) return;
  loading.value = true;
  try {
    const r = await refreshMcpServer(row.id);
    if (r.data?.ok) toastOk(`重连成功 · ${r.data.toolCount ?? 0} 个工具`);
    else toastErr(null, r.data?.error || '重连失败');
    await load();
  } catch (e) {
    toastErr(e, '重连失败');
  } finally {
    loading.value = false;
  }
}

async function onDelete(row: McpServerRow) {
  if (!row.id) return;
  const ok = await confirmDelete(`确认删除 MCP Server「${row.name}」？`);
  if (!ok) return;
  try {
    await deleteMcpServer(row.id);
    toastOk('已删除');
    await load();
  } catch (e) {
    toastErr(e, '删除失败');
  }
}

// ---------- 测试调用 ----------

const testVisible = ref(false);
const testTarget = ref<McpTool | null>(null);
const testForm = ref<Record<string, any>>({});
const testResult = ref<McpCallResult | null>(null);
const testRunning = ref(false);

const testParams = computed(() => {
  const schema = testTarget.value?.inputSchema;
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

function openTest(t: McpTool) {
  testTarget.value = t;
  testResult.value = null;
  const form0: Record<string, any> = {};
  for (const p of testParams.value) {
    form0[p.name] = p.type === 'boolean' ? false : '';
  }
  testForm.value = form0;
  testVisible.value = true;
}

function buildArgs(): Record<string, unknown> {
  const args: Record<string, unknown> = {};
  for (const p of testParams.value) {
    const v = testForm.value[p.name];
    if (v === '' || v == null) continue;
    if (p.type === 'integer' || p.type === 'number') {
      args[p.name] = Number(v);
    } else if (p.type === 'boolean') {
      args[p.name] = !!v;
    } else if (p.type === 'object' || p.type === 'array') {
      try {
        args[p.name] = JSON.parse(String(v));
      } catch {
        throw new Error(`${p.name} 不是合法 JSON`);
      }
    } else {
      args[p.name] = v;
    }
  }
  return args;
}

async function onTestRun() {
  const t = testTarget.value;
  if (!t?.name || !t.server) return;
  testRunning.value = true;
  try {
    const r = await mcpCall({ server: t.server, tool: t.name, arguments: buildArgs() });
    testResult.value = r.data;
    if (r.data?.isError) {
      toastErr(null, '工具返回错误，请查看结果');
    } else {
      toastOk(`调用成功 · ${r.data?.elapsedMs ?? 0} ms`);
    }
  } catch (e) {
    toastErr(e, '调用失败');
  } finally {
    testRunning.value = false;
  }
}

function pretty(v: any) {
  if (v == null) return '';
  return typeof v === 'string' ? v : JSON.stringify(v, null, 2);
}

onMounted(async () => {
  await load();
  const server = typeof route.query.server === 'string' ? route.query.server : '';
  if (server) focusServer.value = server;
});
</script>

<template>
  <div class="admin-page">
    <el-card shadow="never">
      <div class="dif-head">
        <div class="dif-head-main">
          <div class="dif-title">MCP 工具</div>
          <div class="dif-desc">
            外部 MCP Server 由 mag-agent-service 连接并做工具发现；工作流「MCP 工具」节点与应用编排共用这份目录。
          </div>
        </div>
        <div class="dif-head-actions">
          <el-button size="small" @click="lineage.toApp()">应用管理</el-button>
          <el-button size="small" :loading="loading" @click="load">刷新</el-button>
          <el-button size="small" type="primary" @click="openCreate">新增 Server</el-button>
        </div>
      </div>
    </el-card>

    <el-card shadow="never">
      <div class="dif-stats">
        <div class="dif-stat">
          <div class="dif-stat-label">已登记 Server</div>
          <div class="dif-stat-value">{{ serverCards.filter((s) => s.name).length }}</div>
          <div class="dif-stat-ext">平台登记 {{ dbServers.length }}</div>
        </div>
        <div class="dif-stat">
          <div class="dif-stat-label">连接正常</div>
          <div class="dif-stat-value">{{ healthy }}</div>
          <div class="dif-stat-ext">异常 / 未启用 {{ Math.max(0, serverCards.filter((s) => s.name).length - healthy) }}</div>
        </div>
        <div class="dif-stat">
          <div class="dif-stat-label">可用工具</div>
          <div class="dif-stat-value">{{ toolTotal }}</div>
          <div class="dif-stat-ext">跨全部已连接 Server</div>
        </div>
      </div>
    </el-card>

    <el-card shadow="never" v-loading="loading">
      <el-alert v-if="notice" :title="notice" type="warning" :closable="false" show-icon style="margin-bottom: 12px" />
      <div v-if="!loading && !serverCards.length" class="dif-empty">未发现 MCP Server，点击右上角「新增 Server」登记</div>
      <div v-else class="dif-grid">
        <div
          v-for="s in serverCards"
          :key="s.id || s.name || 'note'"
          class="dif-card"
          :class="{ focus: focusServer && s.name === focusServer }"
        >
          <div class="dif-card-top">
            <div class="dif-card-icon">{{ iconOf(s) }}</div>
            <div style="min-width: 0; flex: 1">
              <div class="dif-card-name">{{ s.name || '未启用' }}</div>
              <div class="dif-card-sub">
                {{ s.source === 'yaml' ? '静态配置' : '平台登记' }}
                · 工具 {{ toolsOf(s.name).length }}
              </div>
            </div>
            <el-tag size="small" :type="statusType(s)" effect="light">{{ statusLabel(s) }}</el-tag>
          </div>

          <div class="dif-card-tags">
            <el-tag v-if="s.source === 'yaml'" size="small" type="info" effect="plain">yaml</el-tag>
            <el-tag v-if="s.authType && s.authType !== 'none'" size="small" effect="plain">{{ s.authType }}</el-tag>
            <el-tag
              v-for="a in appsUsingServer(s.name).slice(0, 2)"
              :key="a.appKey"
              size="small"
              type="warning"
              effect="plain"
            >{{ a.appKey }}</el-tag>
          </div>

          <div class="dif-card-body" style="font-family: Consolas, Monaco, monospace">
            {{ s.url || '—' }}
            <template v-if="s.description"><br />{{ s.description }}</template>
            <template v-if="s.error"><br /><span class="mcp-error-inline">{{ s.error }}</span></template>
          </div>

          <div class="dif-card-foot">
            <div class="dif-bar">
              <el-button link type="primary" size="small" :disabled="!s.name" @click="openTools(s)">
                工具列表
              </el-button>
              <el-button
                v-if="toolsOf(s.name)[0]"
                link
                size="small"
                @click="openTest(toolsOf(s.name)[0])"
              >快速测试</el-button>
            </div>
            <div class="dif-bar">
              <template v-if="s.source === 'db'">
                <el-button link size="small" @click="onRefresh(s)">重连</el-button>
                <el-button link size="small" @click="openEdit(s)">编辑</el-button>
                <el-button link size="small" :type="s.enabled === false ? 'success' : 'danger'" @click="onToggle(s)">
                  {{ s.enabled === false ? '启用' : '停用' }}
                </el-button>
              </template>
              <el-tag v-else size="small" type="info" effect="plain">只读</el-tag>
            </div>
          </div>
        </div>
      </div>
    </el-card>

    <!-- 工具列表（卡片式，非表格） -->
    <el-dialog
      v-model="toolsVisible"
      :title="`${toolsFor?.name || ''} 可用工具（${toolsOf(toolsFor?.name).length}）`"
      width="680px"
      destroy-on-close
    >
      <div class="dif-bar" style="margin-bottom: 10px">
        <el-input v-model="toolFilter" size="small" placeholder="筛选工具名 / 描述" style="width: 260px" clearable />
        <span class="spacer"></span>
        <span class="dif-desc" style="margin: 0">点击「测试」按 inputSchema 调一次</span>
      </div>
      <div v-if="!toolsOfFocus.length" class="dif-empty">没有匹配的工具</div>
      <div v-else class="dif-grid" style="max-height: 460px; overflow: auto">
        <div v-for="t in toolsOfFocus" :key="t.name!" class="dif-card">
          <div class="dif-card-top">
            <div class="dif-card-icon">⚙️</div>
            <div style="min-width: 0; flex: 1">
              <div class="dif-card-name">{{ t.name }}</div>
              <div class="dif-card-sub">{{ t.server }}</div>
            </div>
            <el-tag size="small" :type="t.ok ? 'success' : 'info'" effect="light">{{ t.ok ? '可用' : '不可用' }}</el-tag>
          </div>
          <div class="dif-card-body">{{ t.description || '暂无描述' }}</div>
          <div class="dif-card-foot">
            <div class="dif-bar" />
            <div class="dif-bar">
              <el-button link type="primary" size="small" @click="openTest(t)">测试</el-button>
            </div>
          </div>
        </div>
      </div>
      <template #footer>
        <el-button @click="toolsVisible = false">关闭</el-button>
      </template>
    </el-dialog>

    <!-- 新增 / 编辑 -->
    <el-dialog v-model="formVisible" :title="editingId ? '编辑 MCP Server' : '新增 MCP Server'" width="560px">
      <el-form label-position="top" size="small">
        <el-form-item label="名称 *">
          <el-input v-model="form.name" placeholder="如 mag-mcp-server（字母/数字/._-）" :disabled="!!editingId" />
        </el-form-item>
        <el-form-item label="MCP 端点 *">
          <el-input v-model="form.url" placeholder="http://mag-mcp-server:8090/mcp" />
        </el-form-item>
        <el-form-item label="启用">
          <el-switch v-model="form.enabled" />
        </el-form-item>
        <el-form-item label="鉴权方式">
          <el-select v-model="form.authType" style="width: 100%">
            <el-option label="无" value="none" />
            <el-option label="Bearer Token" value="bearer" />
            <el-option label="自定义 Header" value="header" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="form.authType !== 'none'" label="Header 名">
          <el-input v-model="form.headerName" placeholder="默认 Authorization" />
        </el-form-item>
        <el-form-item v-if="form.authType !== 'none'" label="Secret">
          <el-input
            v-model="form.secretInput"
            type="password"
            show-password
            :placeholder="editingId ? '留空表示不修改' : 'Bearer Token / Header 值'"
          />
        </el-form-item>
        <el-form-item label="描述">
          <el-input v-model="form.description" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="formVisible = false">取消</el-button>
        <el-button type="primary" :loading="formSaving" @click="onSave">保存</el-button>
      </template>
    </el-dialog>

    <!-- 测试调用 -->
    <el-dialog v-model="testVisible" title="测试调用" width="640px">
      <template v-if="testTarget">
        <div class="mcp-test-head">
          <span class="mcp-tool-name">{{ testTarget.server }} / {{ testTarget.name }}</span>
          <span class="mcp-hint">{{ testTarget.description }}</span>
        </div>
        <el-form label-position="top" size="small">
          <el-form-item v-for="p in testParams" :key="p.name" :label="p.name + (p.required ? ' *' : '')">
            <el-switch v-if="p.type === 'boolean'" v-model="testForm[p.name]" />
            <el-input-number
              v-else-if="p.type === 'integer' || p.type === 'number'"
              v-model="testForm[p.name]"
              style="width: 100%"
            />
            <el-input
              v-else
              v-model="testForm[p.name]"
              :type="p.type === 'object' || p.type === 'array' ? 'textarea' : 'text'"
              :rows="3"
              :placeholder="p.description || p.type"
            />
          </el-form-item>
          <div v-if="!testParams.length" class="mcp-hint">该工具无需参数</div>
        </el-form>

        <template v-if="testResult">
          <el-divider content-position="left">
            调用结果
            <el-tag size="small" :type="testResult.isError ? 'danger' : 'success'" effect="plain">
              {{ testResult.isError ? 'ERROR' : 'OK' }} · {{ testResult.elapsedMs ?? 0 }} ms
            </el-tag>
          </el-divider>
          <pre class="dif-code">{{ pretty(testResult.raw ?? testResult.result) }}</pre>
        </template>
      </template>
      <template #footer>
        <el-button @click="testVisible = false">关闭</el-button>
        <el-button type="primary" :loading="testRunning" @click="onTestRun">调用</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.dif-card.focus {
  outline: 1px solid var(--el-color-primary);
}
.mcp-error-inline {
  color: var(--el-color-danger);
}
.mcp-hint {
  font-size: 11px;
  color: var(--el-text-color-secondary);
}
.mcp-test-head {
  display: flex;
  flex-direction: column;
  gap: 2px;
  margin-bottom: 10px;
}
.mcp-tool-name {
  font-size: 13px;
  font-weight: 600;
}
</style>
