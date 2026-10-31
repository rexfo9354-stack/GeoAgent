<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { useRoute } from 'vue-router';
import {
  appList,
  promptCreate,
  promptDisable,
  promptList,
  promptRestore,
  promptRun,
  promptUpdate,
  promptVersion,
  promptVersions
} from '@/api/mag/model';
import type { AgentApp, PromptTemplate, PromptVersion } from '@/api/mag/model';
import { toastOk, toastErr, confirmDelete } from '@/utils/admin';
import { useAgentLineage } from '@/composables/useAgentLineage';

const route = useRoute();
const lineage = useAgentLineage();
const apps = ref<AgentApp[]>([]);

function appsUsing(code: string) {
  return apps.value.filter((a) => a.promptCode === code);
}

const rows = ref<PromptTemplate[]>([]);
const loading = ref(false);
const keyword = ref('');
const statusFilter = ref('');

const filtered = computed(() => {
  const kw = keyword.value.trim().toLowerCase();
  return rows.value.filter((r) => {
    const okKw = !kw || (r.name || '').toLowerCase().includes(kw) || (r.code || '').toLowerCase().includes(kw);
    const okStatus = !statusFilter.value || r.status === statusFilter.value;
    return okKw && okStatus;
  });
});

// ---------- 变量解析 ----------
const VAR_RE = /\{\{\s*([A-Za-z0-9_.-]+)\s*\}\}/g;

function extractVars(content: string): string[] {
  const out = new Set<string>();
  let m: RegExpExecArray | null;
  VAR_RE.lastIndex = 0;
  while ((m = VAR_RE.exec(content || '')) !== null) {
    out.add(m[1]);
  }
  return [...out];
}

const HL_MAP: Record<string, string> = {
  '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
};
function escapeHtml(s: string) {
  return (s || '').replace(/[&<>"']/g, (c) => HL_MAP[c]);
}
/** 变量高亮预览（先转义再插标签，避免 XSS） */
function braceVar(name: string) {
  return `{{${name}}}`;
}
function highlightVars(content: string) {
  const esc = escapeHtml(content);
  return esc.replace(/\{\{\s*([A-Za-z0-9_.-]+)\s*\}\}/g, '<span class="dif-var">{{$1}}</span>');
}

// ---------- 列表 ----------
async function load() {
  loading.value = true;
  try {
    const [r, a] = await Promise.all([promptList(), appList().catch(() => ({ data: [] as AgentApp[] }))]);
    rows.value = r.data || [];
    apps.value = a.data || [];
  } catch (e) {
    toastErr(e, '加载模板列表失败');
  } finally {
    loading.value = false;
  }
}

function fmtTime(iso?: string) {
  return (iso || '').replace('T', ' ').replace(/\.\d+Z?$/, '').replace('Z', '');
}

// ---------- 新建 ----------
const createVisible = ref(false);
const createLoading = ref(false);
const createForm = ref({ code: '', name: '', content: '', note: '' });
const createVars = computed(() => extractVars(createForm.value.content));

async function onCreate() {
  const { code, name, content, note } = createForm.value;
  if (!code.trim()) return toastErr(null, 'code 不能为空');
  if (!content.trim()) return toastErr(null, '内容不能为空');
  createLoading.value = true;
  try {
    await promptCreate({
      code: code.trim(),
      name: name.trim() || code.trim(),
      content,
      note: note.trim() || undefined
    });
    toastOk('模板已创建（v1）');
    createVisible.value = false;
    createForm.value = { code: '', name: '', content: '', note: '' };
    await load();
  } catch (e) {
    toastErr(e, '创建失败');
  } finally {
    createLoading.value = false;
  }
}

// ---------- 工作区（编辑 / 版本 / 试跑） ----------
const workVisible = ref(false);
const workTab = ref('edit');
const current = ref<PromptTemplate | null>(null);

const editContent = ref('');
const editNote = ref('');
const saving = ref(false);
const editVars = computed(() => extractVars(editContent.value));

const versions = ref<PromptVersion[]>([]);
const versionsLoading = ref(false);
const diffVersion = ref<PromptVersion | null>(null);
const diffContent = ref('');

const runQuestion = ref('');
const runVars = ref<Record<string, string>>({});
const runLoading = ref(false);
const runResult = ref<{ rendered: string; answer: string; tookMs: number } | null>(null);

function openWork(row: PromptTemplate) {
  current.value = row;
  editContent.value = row.content;
  editNote.value = '';
  runQuestion.value = '';
  runResult.value = null;
  runVars.value = {};
  for (const v of extractVars(row.content)) {
    runVars.value[v] = '';
  }
  versions.value = [];
  diffVersion.value = null;
  diffContent.value = '';
  workTab.value = 'edit';
  workVisible.value = true;
}

async function onSave() {
  if (!current.value) return;
  if (!editContent.value.trim()) return toastErr(null, '内容不能为空');
  saving.value = true;
  try {
    const r = await promptUpdate(current.value.code, {
      content: editContent.value,
      note: editNote.value.trim() || undefined
    });
    toastOk(`已保存，版本升至 v${r.data?.version ?? ''}`);
    editNote.value = '';
    await load();
    const fresh = rows.value.find((x) => x.code === current.value?.code);
    if (fresh) {
      current.value = fresh;
      if (workTab.value === 'versions') await loadVersions();
    }
  } catch (e) {
    toastErr(e, '保存失败');
  } finally {
    saving.value = false;
  }
}

async function loadVersions() {
  if (!current.value) return;
  versionsLoading.value = true;
  try {
    const r = await promptVersions(current.value.code);
    versions.value = r.data || [];
  } catch (e) {
    toastErr(e, '加载版本历史失败');
  } finally {
    versionsLoading.value = false;
  }
}

async function onViewVersion(v: PromptVersion) {
  if (!current.value) return;
  try {
    const r = await promptVersion(current.value.code, v.version);
    diffVersion.value = r.data;
    diffContent.value = r.data?.content || '';
  } catch (e) {
    toastErr(e, '加载版本内容失败');
  }
}

async function onRestore(v: PromptVersion) {
  if (!current.value) return;
  const ok = await confirmDelete(`回滚到 v${v.version}？将生成新版本号，历史版本全部保留。`);
  if (!ok) return;
  try {
    const r = await promptRestore(current.value.code, v.version);
    toastOk(`已回滚，当前版本 v${r.data?.version ?? ''}`);
    await load();
    const fresh = rows.value.find((x) => x.code === current.value?.code);
    if (fresh) {
      current.value = fresh;
      editContent.value = fresh.content;
    }
    await loadVersions();
  } catch (e) {
    toastErr(e, '回滚失败');
  }
}

async function onRun() {
  if (!current.value) return;
  if (!runQuestion.value.trim()) return toastErr(null, '请输入测试问题');
  runLoading.value = true;
  try {
    const r = await promptRun(current.value.code, {
      question: runQuestion.value.trim(),
      variables: runVars.value
    });
    runResult.value = {
      rendered: r.data?.rendered || '',
      answer: r.data?.answer || '',
      tookMs: r.data?.tookMs || 0
    };
  } catch (e) {
    toastErr(e, '试跑失败');
    runResult.value = null;
  } finally {
    runLoading.value = false;
  }
}

async function onDisable(row: PromptTemplate) {
  const ok = await confirmDelete(`确认禁用模板「${row.name}」（${row.code}）？引用它的应用将失去该 Prompt。`);
  if (!ok) return;
  try {
    await promptDisable(row.code);
    toastOk('已禁用');
    await load();
  } catch (e) {
    toastErr(e, '禁用失败');
  }
}

function onTabChange(name: string | number) {
  if (name === 'versions') loadVersions();
}

onMounted(async () => {
  await load();
  const code = typeof route.query.code === 'string' ? route.query.code : '';
  if (code) {
    const hit = rows.value.find((r) => r.code === code);
    if (hit) openWork(hit);
  }
});
</script>

<template>
  <div class="admin-page">
    <el-card shadow="never">
      <template #header>
        <div class="dif-head">
          <div class="dif-head-main">
            <div class="dif-title">Prompt 模板</div>
            <div class="dif-desc">
              提示词集中管理：支持 <span class="dif-var">&#123;&#123;变量&#125;&#125;</span> 抽取、版本留档与在线试跑，应用绑定时生效
            </div>
          </div>
          <div class="dif-head-actions">
            <el-input v-model="keyword" placeholder="搜索名称 / 编码" size="small" style="width: 180px" clearable />
            <el-select v-model="statusFilter" placeholder="全部状态" size="small" style="width: 120px" clearable>
              <el-option label="ACTIVE" value="ACTIVE" />
              <el-option label="DISABLED" value="DISABLED" />
            </el-select>
            <el-button size="small" :loading="loading" @click="load">刷新</el-button>
            <el-button type="primary" size="small" @click="createVisible = true">新建模板</el-button>
          </div>
        </div>
      </template>

      <div v-loading="loading" class="dif-grid">
        <div
          v-for="row in filtered"
          :key="row.code"
          class="dif-card is-clickable"
          @click="openWork(row)"
        >
          <div class="dif-card-top">
            <div class="dif-card-icon">📝</div>
            <div style="min-width: 0; flex: 1">
              <div class="dif-card-name">{{ row.name }}</div>
              <div class="dif-card-sub">{{ row.code }}</div>
            </div>
            <el-tag size="small" :type="row.status === 'ACTIVE' ? 'success' : 'info'" effect="light">
              {{ row.status }}
            </el-tag>
          </div>
          <div class="dif-card-tags">
            <el-tag size="small" effect="plain">v{{ row.version }}</el-tag>
            <el-tag size="small" type="info" effect="plain">引用 {{ appsUsing(row.code).length }} 应用</el-tag>
            <el-tag
              v-for="v in extractVars(row.content).slice(0, 3)"
              :key="v"
              size="small"
              type="warning"
              effect="plain"
            >
              {{ braceVar(v) }}
            </el-tag>
            <span v-if="extractVars(row.content).length > 3" class="dif-card-sub">
              +{{ extractVars(row.content).length - 3 }}
            </span>
          </div>
          <div class="dif-card-body">{{ row.content }}</div>
          <div class="dif-card-foot">
            <span>{{ fmtTime(row.updatedAt) }}</span>
            <span @click.stop>
              <el-button link type="primary" size="small" @click="openWork(row)">编辑</el-button>
              <el-button
                v-if="row.status === 'ACTIVE'"
                link
                type="danger"
                size="small"
                @click="onDisable(row)"
              >
                禁用
              </el-button>
            </span>
          </div>
        </div>
        <div v-if="!loading && !filtered.length" class="dif-empty" style="grid-column: 1 / -1">
          暂无模板，点击右上角「新建模板」开始
        </div>
      </div>
    </el-card>

    <!-- 新建 -->
    <el-dialog v-model="createVisible" title="新建 Prompt 模板" width="760px" destroy-on-close>
      <el-form label-width="70px">
        <el-form-item label="编码" required>
          <el-input v-model="createForm.code" placeholder="例如：ops-assistant（创建后不可改）" />
        </el-form-item>
        <el-form-item label="名称">
          <el-input v-model="createForm.name" placeholder="例如：运维助手系统提示" />
        </el-form-item>
        <el-form-item label="内容" required>
          <el-input
            v-model="createForm.content"
            type="textarea"
            :rows="10"
            placeholder="系统提示词，可用 {{变量名}} 占位，例如：你是{{role}}，请基于{{context}}回答问题"
            maxlength="20000"
            show-word-limit
          />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="createForm.note" placeholder="版本备注（可选）" />
        </el-form-item>
        <el-form-item label="识别变量">
          <div class="dif-card-tags">
            <el-tag v-for="v in createVars" :key="v" size="small" type="warning" effect="plain">
              {{ braceVar(v) }}
            </el-tag>
            <span v-if="!createVars.length" class="dif-card-sub">未检测到变量</span>
          </div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="createLoading" @click="onCreate">创建</el-button>
      </template>
    </el-dialog>

    <!-- 模板工作区 -->
    <el-drawer v-model="workVisible" size="900px" :title="current ? `${current.name}（${current.code}）` : ''">
      <div v-if="current" class="ref-apps">
        <span class="ref-label">引用应用</span>
        <template v-if="appsUsing(current.code).length">
          <el-button
            v-for="a in appsUsing(current.code)"
            :key="a.appKey"
            link
            type="primary"
            size="small"
            @click="lineage.toApp({ appKey: a.appKey })"
          >{{ a.name }}（{{ a.appKey }}）</el-button>
        </template>
        <span v-else class="ref-empty">暂无应用绑定此 Prompt</span>
        <el-button link type="primary" size="small" @click="lineage.toApp()">应用管理</el-button>
      </div>
      <el-tabs v-model="workTab" @tab-change="onTabChange">
        <!-- 编辑 -->
        <el-tab-pane label="提示词" name="edit">
          <div class="dif-bar" style="margin-bottom: 8px">
            <el-tag size="small" effect="plain">当前 v{{ current?.version }}</el-tag>
            <el-tag size="small" effect="plain">{{ editVars.length }} 个变量</el-tag>
            <span class="spacer" />
            <el-input v-model="editNote" size="small" placeholder="版本备注（可选）" style="width: 220px" />
            <el-button type="primary" size="small" :loading="saving" @click="onSave">保存并升版</el-button>
          </div>
          <el-input
            v-model="editContent"
            type="textarea"
            :rows="14"
            maxlength="20000"
            show-word-limit
            style="font-family: Consolas, Monaco, monospace"
          />
          <div class="section-title">变量识别</div>
          <div class="dif-card-tags">
            <el-tag v-for="v in editVars" :key="v" size="small" type="warning" effect="plain">
              {{ braceVar(v) }}
            </el-tag>
            <span v-if="!editVars.length" class="dif-card-sub">未检测到 &#123;&#123;变量&#125;&#125;</span>
          </div>
          <div class="section-title">渲染预览（变量已高亮）</div>
          <div class="dif-code" v-html="highlightVars(editContent)" />
        </el-tab-pane>

        <!-- 版本历史 -->
        <el-tab-pane label="版本历史" name="versions">
          <div class="dif-bar" style="margin-bottom: 8px">
            <span class="dif-card-sub">每次保存自动留档；回滚会生成新版本，历史不丢</span>
            <span class="spacer" />
            <el-button size="small" :loading="versionsLoading" @click="loadVersions">刷新</el-button>
          </div>
          <el-table v-loading="versionsLoading" :data="versions" stripe max-height="440">
            <el-table-column label="版本" width="80">
              <template #default="{ row }">
                <el-tag
                  size="small"
                  :type="row.version === current?.version ? 'success' : 'info'"
                  effect="plain"
                >
                  v{{ row.version }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="note" label="备注" min-width="150" show-overflow-tooltip />
            <el-table-column prop="contentLength" label="字数" width="80" />
            <el-table-column prop="createdBy" label="操作人" width="110" show-overflow-tooltip />
            <el-table-column label="时间" width="160">
              <template #default="{ row }">{{ fmtTime(row.createdAt) }}</template>
            </el-table-column>
            <el-table-column label="操作" width="150" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" size="small" @click="onViewVersion(row)">查看</el-button>
                <el-button
                  v-if="row.version !== current?.version"
                  link
                  type="warning"
                  size="small"
                  @click="onRestore(row)"
                >
                  回滚
                </el-button>
              </template>
            </el-table-column>
            <template #empty>暂无历史版本</template>
          </el-table>

          <template v-if="diffVersion">
            <div class="section-title">v{{ diffVersion.version }} 正文</div>
            <div class="dif-code">{{ diffContent }}</div>
          </template>
        </el-tab-pane>

        <!-- 试跑 -->
        <el-tab-pane label="在线试跑" name="run">
          <el-alert type="info" :closable="false" style="margin-bottom: 12px">
            以当前模板（v{{ current?.version }}）作为 System 消息调用默认模型；变量将按下方填写值替换后发送。
          </el-alert>
          <div v-if="editVars.length" class="section-title">变量值</div>
          <el-form v-if="editVars.length" label-width="130px" size="small">
            <el-form-item v-for="v in editVars" :key="v" :label="v">
              <el-input v-model="runVars[v]" placeholder="变量取值" />
            </el-form-item>
          </el-form>
          <div class="section-title">测试问题（User 消息）</div>
          <el-input v-model="runQuestion" type="textarea" :rows="3" placeholder="例如：设备开机校准需要静置多久" />
          <div style="margin-top: 10px">
            <el-button type="primary" :loading="runLoading" @click="onRun">运行</el-button>
          </div>
          <template v-if="runResult">
            <div class="section-title">实际发送的 System 提示（{{ runResult.tookMs }}ms）</div>
            <div class="dif-code">{{ runResult.rendered }}</div>
            <div class="section-title">模型回答</div>
            <div class="dif-code">{{ runResult.answer || '（空）' }}</div>
          </template>
        </el-tab-pane>
      </el-tabs>
    </el-drawer>
  </div>
</template>

<style scoped>
.ref-apps {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 4px 8px;
  margin-bottom: 12px;
  padding-bottom: 10px;
  border-bottom: 1px solid var(--el-border-color-lighter);
}
.ref-label {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.ref-empty {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.section-title {
  margin: 14px 0 6px;
  font-size: 12px;
  font-weight: 600;
  color: var(--el-text-color-secondary);
}
</style>
