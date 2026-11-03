<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { useRoute } from 'vue-router';
import {
  marketplaceInstall, marketplaceList,
  providerCreate, providerList, providerModels, providerTest, providerToggle, providerUpdate,
  toolMarketplaceInstall, toolMarketplaceList
} from '@/api/mag/model';
import { useAgentLineage } from '@/composables/useAgentLineage';

const route = useRoute();
const lineage = useAgentLineage();
const focusName = ref<string | null>(null);
import type { MarketplaceItem, ModelProvider, ProviderTestResult, ToolMarketplaceItem } from '@/api/mag/model';
import { toastOk, toastErr } from '@/utils/admin';

const rows = ref<ModelProvider[]>([]);
const loading = ref(false);

const market = ref<MarketplaceItem[]>([]);
const marketLoading = ref(false);
const installVisible = ref(false);
const installLoading = ref(false);
const installTarget = ref<MarketplaceItem | null>(null);
const installApiKey = ref('');

const toolMarket = ref<ToolMarketplaceItem[]>([]);
const toolMarketLoading = ref(false);
const toolInstallLoading = ref<Record<string, boolean>>({});
const toolInstallVisible = ref(false);
const toolInstallTarget = ref<ToolMarketplaceItem | null>(null);
const toolInstallApiKey = ref('');
const toolInstallBaseUrl = ref('');

/** 每个 Provider 的连通性测试结果 / 进行中状态（避免污染列表数据） */
const tests = ref<Record<string, ProviderTestResult | undefined>>({});
const testing = ref<Record<string, boolean>>({});

const stats = computed(() => {
  const list = rows.value;
  const enabled = list.filter((r) => r.enabled).length;
  const dft = list.find((r) => r.name === 'default');
  const emb = list.find((r) => r.name === 'embedding');
  return {
    total: list.length,
    enabled,
    disabled: list.length - enabled,
    chatModel: dft?.defaultModel || '未配置（用 yml 兜底）',
    embModel: emb?.defaultModel || '未配置（用 yml 兜底）',
    chatReady: !!dft && dft.enabled,
    embReady: !!emb && emb.enabled
  };
});

function iconOf(row: ModelProvider) {
  if (row.name === 'default') return '💬';
  if (row.name === 'embedding') return '🧬';
  return row.type === 'openai' ? '🧠' : '🔌';
}

function sysTag(row: ModelProvider) {
  if (row.name === 'default') return '对话默认';
  if (row.name === 'embedding') return '向量默认';
  return '';
}

async function load() {
  loading.value = true;
  try {
    const r = await providerList();
    rows.value = r.data || [];
  } catch (e) {
    toastErr(e, '加载 Provider 列表失败');
  } finally {
    loading.value = false;
  }
}

async function loadMarket() {
  marketLoading.value = true;
  try {
    const r = await marketplaceList();
    market.value = r.data || [];
  } catch (e) {
    toastErr(e, '加载模型市场失败');
  } finally {
    marketLoading.value = false;
  }
}

async function loadToolMarket() {
  toolMarketLoading.value = true;
  try {
    const r = await toolMarketplaceList();
    toolMarket.value = r.data || [];
  } catch (e) {
    toastErr(e, '加载工具市场失败（需 agent-service 代理）');
    toolMarket.value = [];
  } finally {
    toolMarketLoading.value = false;
  }
}

function refreshAll() {
  return Promise.all([load(), loadMarket(), loadToolMarket()]);
}

/** 底部标签页：provider=模型供应商列表，tool=Agent 工具库 */
const marketTab = ref<'provider' | 'tool'>('provider');

function onMarketTabChange(name: string | number) {
  // 首次切到工具库且为空时补拉一次（refreshAll 失败时会保持空）
  if (name === 'tool' && !toolMarket.value.length && !toolMarketLoading.value) void loadToolMarket();
}

function toolNeedsKey(item: ToolMarketplaceItem) {
  return item.type === 'http-api' && item.auth?.optional === false;
}

function toolNeedsUrl(item: ToolMarketplaceItem) {
  return item.type === 'mcp';
}

function toolIsBuiltin(item: ToolMarketplaceItem) {
  return item.type === 'builtin-mcp' || item.status === 'builtin';
}

function toolIsCatalog(item: ToolMarketplaceItem) {
  return item.type === 'library' || item.status === 'catalog';
}

function toolTag(item: ToolMarketplaceItem): { type: 'success' | 'warning' | 'info' | 'danger'; text: string } {
  if (toolIsBuiltin(item)) return { type: 'success', text: '内置' };
  if (toolIsCatalog(item)) return { type: 'info', text: '待封装' };
  if (item.healthy === false) return { type: 'danger', text: '上游不可达' };
  if (item.installed) {
    return item.enabled === false
      ? { type: 'warning', text: '已登记' }
      : { type: 'success', text: '已安装' };
  }
  return { type: 'info', text: '未安装' };
}

function toolAction(item: ToolMarketplaceItem) {
  if (toolIsBuiltin(item)) return '';
  if (toolIsCatalog(item)) return '登记目录';
  return item.installed ? '重新安装 / 更新' : '一键安装';
}

function openToolInstall(item: ToolMarketplaceItem) {
  if (toolIsBuiltin(item)) return;
  if (toolNeedsKey(item) || toolNeedsUrl(item)) {
    toolInstallTarget.value = item;
    toolInstallApiKey.value = '';
    toolInstallBaseUrl.value = '';
    toolInstallVisible.value = true;
    return;
  }
  void submitToolInstall(item, { enable: !toolIsCatalog(item) });
}

async function submitToolInstall(
  item: ToolMarketplaceItem,
  body: { enable?: boolean; apiKey?: string; baseUrl?: string }
) {
  toolInstallLoading.value = { ...toolInstallLoading.value, [item.id]: true };
  try {
    const r = await toolMarketplaceInstall(item.id, body);
    toastOk(r.data?.message || `已处理 ${item.id}`);
    const names = (r.data?.toolNames || []).join(', ');
    if (names && body.enable !== false && !toolIsCatalog(item)) {
      const shown = item.type === 'mcp'
        ? names.split(', ').map((n) => `mcp:${n}`).join('、')
        : names;
      toastOk(`请在应用管理勾选：${shown}`);
    }
    toolInstallVisible.value = false;
    await loadToolMarket();
  } catch (e) {
    toastErr(e, '工具安装失败');
  } finally {
    toolInstallLoading.value = { ...toolInstallLoading.value, [item.id]: false };
  }
}

async function onConfirmToolInstall() {
  const item = toolInstallTarget.value;
  if (!item) return;
  if (toolNeedsKey(item) && !toolInstallApiKey.value.trim()) {
    toastErr(null, '请填写 NOAA 注册得到的 key');
    return;
  }
  await submitToolInstall(item, {
    enable: true,
    apiKey: toolInstallApiKey.value.trim() || undefined,
    baseUrl: toolInstallBaseUrl.value.trim() || undefined
  });
}

function openInstall(item: MarketplaceItem) {
  installTarget.value = item;
  installApiKey.value = item.id === 'ollama' ? 'ollama' : '';
  installVisible.value = true;
}

async function onInstall() {
  const item = installTarget.value;
  if (!item) return;
  installLoading.value = true;
  try {
    const r = await marketplaceInstall(item.id, {
      apiKey: installApiKey.value.trim() || undefined,
      enable: true
    });
    toastOk(r.data?.message || `已安装 ${item.id}`);
    installVisible.value = false;
    await Promise.all([load(), loadMarket()]);
  } catch (e) {
    toastErr(e, '安装失败');
  } finally {
    installLoading.value = false;
  }
}

// ---------- 连通性测试 ----------

async function onTest(row: ModelProvider) {
  testing.value = { ...testing.value, [row.name]: true };
  try {
    const r = await providerTest(row.name);
    tests.value = { ...tests.value, [row.name]: r.data };
    if (r.data?.ok) {
      toastOk(`连通正常 · ${r.data.latencyMs}ms · ${r.data.modelCount} 个模型`);
    } else {
      toastErr(null, `连通失败：${r.data?.message || '未知原因'}`);
    }
  } catch (e) {
    tests.value = {
      ...tests.value,
      [row.name]: {
        name: row.name, ok: false, latencyMs: 0, modelCount: 0, models: [],
        message: (e as any)?.message || '请求失败'
      }
    };
    toastErr(e, '连通性测试失败');
  } finally {
    testing.value = { ...testing.value, [row.name]: false };
  }
}

// ---------- 模型列表 ----------

const modelsVisible = ref(false);
const modelsLoading = ref(false);
const modelsFor = ref<ModelProvider | null>(null);
const modelList = ref<string[]>([]);
const modelFilter = ref('');

const filteredModels = computed(() => {
  const kw = modelFilter.value.trim().toLowerCase();
  return kw ? modelList.value.filter((m) => m.toLowerCase().includes(kw)) : modelList.value;
});

async function onModels(row: ModelProvider) {
  modelsFor.value = row;
  modelsVisible.value = true;
  modelFilter.value = '';
  modelsLoading.value = true;
  modelList.value = [];
  try {
    const r = await providerModels(row.name);
    modelList.value = r.data || [];
    if (!modelList.value.length) toastErr(null, '该 Provider 未返回任何模型');
  } catch (e) {
    toastErr(e, '拉取模型列表失败');
  } finally {
    modelsLoading.value = false;
  }
}

/** 把某个模型设为该 Provider 的默认模型 */
async function setDefaultModel(m: string) {
  const row = modelsFor.value;
  if (!row) return;
  try {
    await providerUpdate(row.name, { defaultModel: m });
    toastOk(`已将 ${row.name} 的默认模型设为 ${m}`);
    await load();
  } catch (e) {
    toastErr(e, '设置默认模型失败');
  }
}

// ---------- 新增 / 编辑 ----------

const createVisible = ref(false);
const createLoading = ref(false);
const createForm = ref({ name: '', type: 'openai', baseUrl: '', apiKey: '', defaultModel: '', timeoutSeconds: 60 });
const createModelOptions = ref<string[]>([]);

const editVisible = ref(false);
const editLoading = ref(false);
const editForm = ref({ name: '', type: 'openai', baseUrl: '', apiKey: '', defaultModel: '', timeoutSeconds: 60 });
const editModelOptions = ref<string[]>([]);

function openCreate() {
  createForm.value = { name: '', type: 'openai', baseUrl: '', apiKey: '', defaultModel: '', timeoutSeconds: 60 };
  createModelOptions.value = [];
  createVisible.value = true;
}

async function onCreate() {
  const f = createForm.value;
  if (!f.name.trim()) {
    toastErr(null, 'name 不能为空');
    return;
  }
  if (!f.baseUrl.trim()) {
    toastErr(null, 'baseUrl 不能为空');
    return;
  }
  createLoading.value = true;
  try {
    await providerCreate({
      name: f.name.trim(),
      type: f.type,
      baseUrl: f.baseUrl.trim(),
      apiKey: f.apiKey.trim() || undefined,
      defaultModel: f.defaultModel.trim() || undefined,
      timeoutSeconds: f.timeoutSeconds
    });
    toastOk('Provider 已创建并启用');
    createVisible.value = false;
    await load();
  } catch (e) {
    toastErr(e, '创建失败');
  } finally {
    createLoading.value = false;
  }
}

async function onEditOpen(row: ModelProvider) {
  editForm.value = {
    name: row.name,
    type: row.type || 'openai',
    baseUrl: row.baseUrl,
    apiKey: '',
    defaultModel: row.defaultModel || '',
    timeoutSeconds: row.timeoutSeconds || 60
  };
  editModelOptions.value = row.defaultModel ? [row.defaultModel] : [];
  editVisible.value = true;
  // 顺带拉一次模型列表，方便直接下拉选择
  try {
    const r = await providerModels(row.name);
    editModelOptions.value = Array.from(new Set([...(r.data || []), ...editModelOptions.value]));
  } catch {
    /* 拉不到就退回手填 */
  }
}

async function onEdit() {
  const f = editForm.value;
  editLoading.value = true;
  try {
    await providerUpdate(f.name, {
      type: f.type,
      baseUrl: f.baseUrl,
      apiKey: f.apiKey.trim() || undefined,
      defaultModel: f.defaultModel,
      timeoutSeconds: f.timeoutSeconds
    });
    toastOk('已保存，下次调用即生效');
    editVisible.value = false;
    await load();
  } catch (e) {
    toastErr(e, '保存失败');
  } finally {
    editLoading.value = false;
  }
}

async function onToggle(row: ModelProvider) {
  try {
    await providerToggle(row.name, !row.enabled);
    toastOk(row.enabled ? '已禁用' : '已启用');
    await load();
  } catch (e) {
    toastErr(e, '操作失败');
  }
}

onMounted(async () => {
  await refreshAll();
  const name = typeof route.query.name === 'string' ? route.query.name : '';
  if (name) focusName.value = name;
});
</script>

<template>
  <div class="admin-page">
    <el-card shadow="never">
      <div class="dif-head">
        <div class="dif-head-main">
          <div class="dif-title">模型 Provider</div>
          <div class="dif-desc">
            解析顺序：DB 优先（启用中），yml 配置兜底。name=default 为对话默认，name=embedding 为向量化默认。
          </div>
        </div>
        <div class="dif-head-actions">
          <el-button size="small" @click="lineage.toUsage()">模型用量</el-button>
          <el-button size="small" @click="lineage.toApp()">应用管理</el-button>
          <el-button size="small" :loading="loading || marketLoading || toolMarketLoading" @click="refreshAll">刷新</el-button>
          <el-button type="primary" size="small" @click="openCreate">新增 Provider</el-button>
        </div>
      </div>
    </el-card>

    <el-card shadow="never">
      <div class="dif-stats">
        <div class="dif-stat">
          <div class="dif-stat-label">Provider 总数</div>
          <div class="dif-stat-value">{{ stats.total }}</div>
          <div class="dif-stat-ext">启用 {{ stats.enabled }} · 禁用 {{ stats.disabled }}</div>
        </div>
        <div class="dif-stat">
          <div class="dif-stat-label">对话默认（default）</div>
          <div class="dif-stat-value" style="font-size: 15px">{{ stats.chatModel }}</div>
          <div class="dif-stat-ext">
            <el-tag size="small" :type="stats.chatReady ? 'success' : 'warning'" effect="light">
              {{ stats.chatReady ? '启用中' : '未启用 / 缺失' }}
            </el-tag>
          </div>
        </div>
        <div class="dif-stat">
          <div class="dif-stat-label">向量默认（embedding）</div>
          <div class="dif-stat-value" style="font-size: 15px">{{ stats.embModel }}</div>
          <div class="dif-stat-ext">
            <el-tag size="small" :type="stats.embReady ? 'success' : 'warning'" effect="light">
              {{ stats.embReady ? '启用中' : '未启用 / 缺失' }}
            </el-tag>
          </div>
        </div>
      </div>
    </el-card>

    <el-card shadow="never" v-loading="loading">
      <div v-if="!rows.length" class="dif-empty">暂无 Provider，点击右上角「新增 Provider」接入模型服务</div>
      <div v-else class="dif-grid">
        <div v-for="row in rows" :key="row.name" class="dif-card" :class="{ focus: focusName === row.name }">
          <div class="dif-card-top">
            <div class="dif-card-icon">{{ iconOf(row) }}</div>
            <div style="min-width: 0; flex: 1">
              <div class="dif-card-name">{{ row.name }}</div>
              <div class="dif-card-sub">{{ row.type || 'openai' }} · 超时 {{ row.timeoutSeconds }}s</div>
            </div>
            <el-tag size="small" :type="row.enabled ? 'success' : 'info'" effect="light">
              {{ row.enabled ? '启用' : '禁用' }}
            </el-tag>
          </div>

          <div class="dif-card-tags">
            <el-tag v-if="sysTag(row)" size="small" type="warning" effect="plain">{{ sysTag(row) }}</el-tag>
            <el-tag v-if="row.defaultModel" size="small" effect="plain">{{ row.defaultModel }}</el-tag>
            <el-tag v-else size="small" type="info" effect="plain">未设默认模型</el-tag>
          </div>

          <div class="dif-card-body" style="font-family: Consolas, Monaco, monospace">
            {{ row.baseUrl }}<br />
            Key：{{ row.apiKeyMasked || '—' }}
          </div>

          <div v-if="tests[row.name]" class="dif-card-tags" style="font-size: 12px">
            <el-tag size="small" :type="tests[row.name]?.ok ? 'success' : 'danger'" effect="light">
              {{ tests[row.name]?.ok ? '连通正常' : '连通失败' }}
            </el-tag>
            <span v-if="tests[row.name]?.ok">
              {{ tests[row.name]?.latencyMs }}ms · {{ tests[row.name]?.modelCount }} 个模型
            </span>
            <span v-else>{{ tests[row.name]?.message }}</span>
          </div>

          <div class="dif-card-foot">
            <div class="dif-bar">
              <el-button link type="primary" size="small" :loading="testing[row.name]" @click="onTest(row)">
                测试连接
              </el-button>
              <el-button link size="small" @click="onModels(row)">模型列表</el-button>
            </div>
            <div class="dif-bar">
              <el-button link size="small" @click="onEditOpen(row)">编辑</el-button>
              <el-button link size="small" :type="row.enabled ? 'danger' : 'success'" @click="onToggle(row)">
                {{ row.enabled ? '禁用' : '启用' }}
              </el-button>
            </div>
          </div>
        </div>
      </div>
    </el-card>

    <!-- 市场 / 工具库：统一收在页面底部，用标签页切换 -->
    <el-card shadow="never">
      <el-tabs v-model="marketTab" @tab-change="onMarketTabChange">
        <el-tab-pane name="provider">
          <template #label>
            <span class="market-tab">
              模型供应商
              <span class="market-tab-num">{{ market.length }}</span>
            </span>
          </template>
          <div class="dif-head" style="margin-bottom: 12px">
            <div class="dif-head-main">
              <div class="dif-title" style="font-size: 15px">模型供应商列表</div>
              <div class="dif-desc">一键写入 model_provider；密钥不进仓库，安装时可选填写。</div>
            </div>
            <div class="dif-head-actions">
              <el-button size="small" :loading="marketLoading" @click="loadMarket">刷新</el-button>
            </div>
          </div>
          <div v-loading="marketLoading" style="min-height: 90px">
            <div v-if="!market.length" class="dif-empty">市场目录为空（检查 marketplace 挂载或 jar 内置 catalog）</div>
            <div v-else class="dif-grid">
              <div v-for="item in market" :key="item.id" class="dif-card">
                <div class="dif-card-top">
                  <div class="dif-card-icon">{{ item.icon || '📦' }}</div>
                  <div style="min-width: 0; flex: 1">
                    <div class="dif-card-name">{{ item.name || item.id }}</div>
                    <div class="dif-card-sub">{{ item.vendor || item.type || 'openai' }} · {{ item.id }}</div>
                  </div>
                  <el-tag size="small" :type="item.installed ? 'success' : 'info'" effect="light">
                    {{ item.installed ? (item.enabled ? '已安装' : '已安装·禁用') : '未安装' }}
                  </el-tag>
                </div>
                <div class="dif-card-body">{{ item.description || item.baseUrl }}</div>
                <div class="dif-card-tags">
                  <el-tag v-if="item.defaultModel" size="small" effect="plain">{{ item.defaultModel }}</el-tag>
                  <el-tag v-for="c in (item.capabilities || []).slice(0, 3)" :key="c" size="small" effect="plain">{{ c }}</el-tag>
                </div>
                <div class="dif-card-foot">
                  <div class="dif-bar">
                    <el-link v-if="item.docsUrl" :href="item.docsUrl" target="_blank" type="info" :underline="false" style="font-size: 12px">文档</el-link>
                  </div>
                  <div class="dif-bar">
                    <el-button type="primary" link size="small" @click="openInstall(item)">
                      {{ item.installed ? '重新安装 / 更新' : '一键安装' }}
                    </el-button>
                  </div>
                </div>
              </div>
            </div>
          </div>
        </el-tab-pane>

        <el-tab-pane name="tool">
          <template #label>
            <span class="market-tab">
              Agent 工具库
              <span class="market-tab-num">{{ toolMarket.length }}</span>
            </span>
          </template>
          <div class="dif-head" style="margin-bottom: 12px">
            <div class="dif-head-main">
              <div class="dif-title" style="font-size: 15px">Agent 工具库</div>
              <div class="dif-desc">
                可调用的 HTTP 工具安装后到「应用管理」勾选。MCP 需 HTTP 端点。待封装的库只登记，不会挂上工具。
              </div>
            </div>
            <div class="dif-head-actions">
              <el-button size="small" :loading="toolMarketLoading" @click="loadToolMarket">刷新</el-button>
            </div>
          </div>
          <div v-loading="toolMarketLoading" style="min-height: 90px">
            <div v-if="!toolMarket.length" class="dif-empty">工具市场为空（检查 marketplace/tools 挂载与 agent-service）</div>
            <div v-else class="dif-grid">
              <div v-for="item in toolMarket" :key="item.id" class="dif-card">
                <div class="dif-card-top">
                  <div class="dif-card-icon">{{ item.icon || '🧲' }}</div>
                  <div style="min-width: 0; flex: 1">
                    <div class="dif-card-name">{{ item.name || item.id }}</div>
                    <div class="dif-card-sub">{{ item.vendor || item.type }} · {{ item.id }}</div>
                  </div>
                  <el-tag size="small" :type="toolTag(item).type" effect="light">{{ toolTag(item).text }}</el-tag>
                </div>
                <div class="dif-card-body">{{ item.description || item.baseUrl }}</div>
                <div class="dif-card-tags">
                  <el-tag v-for="t in (item.tools || []).slice(0, 4)" :key="t.name" size="small" effect="plain">{{ t.name }}</el-tag>
                </div>
                <div class="dif-card-foot">
                  <div class="dif-bar">
                    <el-link v-if="item.docsUrl" :href="item.docsUrl" target="_blank" type="info" :underline="false" style="font-size: 12px">文档</el-link>
                  </div>
                  <div class="dif-bar">
                    <span v-if="!toolAction(item)" class="dif-desc" style="margin: 0">无需安装</span>
                    <el-button
                      v-else
                      type="primary"
                      link
                      size="small"
                      :loading="!!toolInstallLoading[item.id]"
                      @click="openToolInstall(item)"
                    >
                      {{ toolAction(item) }}
                    </el-button>
                  </div>
                </div>
              </div>
            </div>
          </div>
        </el-tab-pane>
      </el-tabs>
    </el-card>

    <el-dialog
      v-model="installVisible"
      :title="`安装 ${installTarget?.name || installTarget?.id || ''}`"
      width="520px"
      destroy-on-close
    >
      <el-form label-width="90px">
        <el-form-item label="Provider">
          <span style="font-family: Consolas, Monaco, monospace">{{ installTarget?.id }}</span>
        </el-form-item>
        <el-form-item label="Base URL">
          <span style="font-family: Consolas, Monaco, monospace; font-size: 12px; word-break: break-all">
            {{ installTarget?.baseUrl }}
          </span>
        </el-form-item>
        <el-form-item label="默认模型">
          <span>{{ installTarget?.defaultModel || '—' }}</span>
        </el-form-item>
        <el-form-item label="API Key">
          <el-input
            v-model="installApiKey"
            show-password
            placeholder="可选；已安装时留空保留原密钥；Ollama 可用 ollama"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="installVisible = false">取消</el-button>
        <el-button type="primary" :loading="installLoading" @click="onInstall">安装</el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="toolInstallVisible"
      :title="toolInstallTarget?.name || '安装工具'"
      width="520px"
      destroy-on-close
    >
      <el-form label-width="96px">
        <el-form-item v-if="toolInstallTarget && toolNeedsUrl(toolInstallTarget)" label="HTTP 端点">
          <el-input
            v-model="toolInstallBaseUrl"
            placeholder="https://主机/mcp ；留空则只记录，不登记连接"
          />
          <div class="dif-desc" style="margin: 6px 0 0">
            Almanac 官方是 stdio。这里只接受 HTTP MCP，且主机要在 MAG_AGENT_MCP_ALLOWED_HOSTS 里。
          </div>
        </el-form-item>
        <el-form-item v-if="toolInstallTarget && toolNeedsKey(toolInstallTarget)" label="API Key" required>
          <el-input
            v-model="toolInstallApiKey"
            show-password
            placeholder="NOAA 注册信里的 key，不会写入仓库"
          />
          <div v-if="toolInstallTarget.auth?.registerUrl" class="dif-desc" style="margin: 6px 0 0">
            <el-link :href="toolInstallTarget.auth.registerUrl" target="_blank" type="info" :underline="false">
              去 NOAA 注册
            </el-link>
          </div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="toolInstallVisible = false">取消</el-button>
        <el-button
          type="primary"
          :loading="!!(toolInstallTarget && toolInstallLoading[toolInstallTarget.id])"
          @click="onConfirmToolInstall"
        >
          安装
        </el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="createVisible" title="新增 Provider" width="560px" destroy-on-close>
      <el-form label-width="90px">
        <el-form-item label="名称" required>
          <el-input v-model="createForm.name" placeholder="例如：vllm-prod（创建后不可改）" />
        </el-form-item>
        <el-form-item label="类型">
          <el-select v-model="createForm.type" style="width: 100%">
            <el-option label="openai（OpenAI 兼容口）" value="openai" />
          </el-select>
        </el-form-item>
        <el-form-item label="Base URL" required>
          <el-input v-model="createForm.baseUrl" placeholder="例如：http://host.docker.internal:11434/v1" />
        </el-form-item>
        <el-form-item label="API Key">
          <el-input v-model="createForm.apiKey" placeholder="无鉴权可留空；Ollama 约定为 ollama" show-password />
        </el-form-item>
        <el-form-item label="默认模型">
          <el-select
            v-model="createForm.defaultModel"
            style="width: 100%"
            filterable
            allow-create
            default-first-option
            placeholder="例如：qwen2.5:7b（可直接输入）"
          >
            <el-option v-for="m in createModelOptions" :key="m" :label="m" :value="m" />
          </el-select>
        </el-form-item>
        <el-form-item label="超时(s)">
          <el-input-number v-model="createForm.timeoutSeconds" :min="5" :max="600" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="createLoading" @click="onCreate">创建</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="editVisible" :title="`编辑 Provider ${editForm.name}`" width="560px" destroy-on-close>
      <el-form label-width="90px">
        <el-form-item label="类型">
          <el-select v-model="editForm.type" style="width: 100%">
            <el-option label="openai（OpenAI 兼容口）" value="openai" />
          </el-select>
        </el-form-item>
        <el-form-item label="Base URL">
          <el-input v-model="editForm.baseUrl" />
        </el-form-item>
        <el-form-item label="API Key">
          <el-input v-model="editForm.apiKey" placeholder="留空 = 保留原值不改动" show-password />
        </el-form-item>
        <el-form-item label="默认模型">
          <el-select
            v-model="editForm.defaultModel"
            style="width: 100%"
            filterable
            allow-create
            default-first-option
            placeholder="可从该 Provider 的模型列表中选择"
          >
            <el-option v-for="m in editModelOptions" :key="m" :label="m" :value="m" />
          </el-select>
        </el-form-item>
        <el-form-item label="超时(s)">
          <el-input-number v-model="editForm.timeoutSeconds" :min="5" :max="600" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editVisible = false">取消</el-button>
        <el-button type="primary" :loading="editLoading" @click="onEdit">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="modelsVisible"
      :title="`${modelsFor?.name || ''} 可用模型（${modelList.length}）`"
      width="620px"
      destroy-on-close
    >
      <div class="dif-bar" style="margin-bottom: 10px">
        <el-input v-model="modelFilter" size="small" placeholder="筛选模型名" style="width: 240px" clearable />
        <span class="spacer"></span>
        <span class="dif-desc" style="margin: 0">点击「设为默认」即可写入该 Provider 的默认模型</span>
      </div>
      <div v-loading="modelsLoading" style="max-height: 420px; overflow: auto">
        <div v-if="!modelsLoading && !filteredModels.length" class="dif-empty">没有匹配的模型</div>
        <div
          v-for="m in filteredModels"
          :key="m"
          class="dif-bar"
          style="padding: 6px 2px; border-bottom: 1px solid var(--el-border-color-lighter)"
        >
          <span style="font-family: Consolas, Monaco, monospace; font-size: 13px">{{ m }}</span>
          <span class="spacer"></span>
          <el-tag v-if="modelsFor?.defaultModel === m" size="small" type="success" effect="light">当前默认</el-tag>
          <el-button v-else link type="primary" size="small" @click="setDefaultModel(m)">设为默认</el-button>
        </div>
      </div>
      <template #footer>
        <el-button @click="modelsVisible = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.dif-card.focus {
  outline: 1px solid var(--el-color-primary);
}

.market-tab {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}
.market-tab-num {
  min-width: 18px;
  height: 16px;
  padding: 0 5px;
  border-radius: 8px;
  background: var(--el-fill-color);
  color: var(--el-text-color-secondary);
  font-size: 11px;
  line-height: 16px;
  text-align: center;
}
</style>
