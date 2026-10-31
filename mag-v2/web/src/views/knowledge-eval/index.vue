<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import {
  evalCaseCreate,
  evalCaseDelete,
  evalCases,
  evalRun,
  evalRunDetail,
  evalRuns,
  knowledgeList
} from '@/api/mag/knowledge';
import type { EvalCase, EvalRun, EvalRunItem, KnowledgeDocument } from '@/api/mag/knowledge';
import { toastOk, toastErr, confirmDelete } from '@/utils/admin';

const cases = ref<EvalCase[]>([]);
const runs = ref<EvalRun[]>([]);
const docs = ref<KnowledgeDocument[]>([]);
const loadingCases = ref(false);
const loadingRuns = ref(false);
const running = ref(false);

const caseKeyword = ref('');

const filteredCases = computed(() => {
  const kw = caseKeyword.value.trim().toLowerCase();
  if (!kw) return cases.value;
  return cases.value.filter(
    (c) => (c.question || '').toLowerCase().includes(kw) || (c.expectedTitle || '').toLowerCase().includes(kw)
  );
});

const stat = computed(() => {
  const total = cases.value.length;
  const latest = runs.value.length ? runs.value[0] : null;
  const best = runs.value.reduce((m, r) => Math.max(m, Number(r.hitRate) || 0), 0);
  const avg =
    runs.value.length
      ? runs.value.reduce((s, r) => s + (Number(r.hitRate) || 0), 0) / runs.value.length
      : 0;
  return { total, latest, best, avg, runs: runs.value.length };
});

/** 趋势：按时间正序取最近 20 次 */
const trend = computed(() =>
  [...runs.value]
    .slice(0, 20)
    .reverse()
    .map((r) => ({ id: r.id, rate: Number(r.hitRate) || 0, hits: r.top1Hits, total: r.total }))
);

const maxRate = computed(() => Math.max(...trend.value.map((t) => t.rate), 0.01));

// ---------- 用例 ----------
const caseVisible = ref(false);
const caseLoading = ref(false);
const caseForm = ref({ question: '', expectedTitle: '' });

const importVisible = ref(false);
const importText = ref('');
const importLoading = ref(false);

async function loadCases() {
  loadingCases.value = true;
  try {
    const r = await evalCases();
    cases.value = r.data || [];
  } catch (e) {
    toastErr(e, '加载评测用例失败');
  } finally {
    loadingCases.value = false;
  }
}

async function loadRuns() {
  loadingRuns.value = true;
  try {
    const r = await evalRuns();
    runs.value = r.data || [];
  } catch (e) {
    toastErr(e, '加载评测历史失败');
  } finally {
    loadingRuns.value = false;
  }
}

async function ensureDocs() {
  if (docs.value.length) return;
  try {
    const r = await knowledgeList();
    docs.value = (r.data || []).filter((d) => d.status === 'READY');
  } catch {
    docs.value = [];
  }
}

async function onCaseOpen() {
  await ensureDocs();
  caseVisible.value = true;
}

async function onCaseCreate() {
  const { question, expectedTitle } = caseForm.value;
  if (!question.trim()) return toastErr(null, '问题不能为空');
  if (!expectedTitle.trim()) return toastErr(null, '期望文档不能为空');
  caseLoading.value = true;
  try {
    await evalCaseCreate(question.trim(), expectedTitle.trim());
    toastOk('用例已添加');
    caseVisible.value = false;
    caseForm.value = { question: '', expectedTitle: '' };
    await loadCases();
  } catch (e) {
    toastErr(e, '添加失败');
  } finally {
    caseLoading.value = false;
  }
}

async function onCaseDelete(row: EvalCase) {
  const ok = await confirmDelete(`确认删除用例「${row.question}」？`);
  if (!ok) return;
  try {
    await evalCaseDelete(row.id);
    toastOk('已删除');
    await loadCases();
  } catch (e) {
    toastErr(e, '删除失败');
  }
}

function onImportOpen() {
  importText.value = '';
  importVisible.value = true;
}

/** 批量导入：每行 `问题 | 期望文档标题`，或 JSON 数组 [{question, expectedTitle}] */
async function onImport() {
  const raw = importText.value.trim();
  if (!raw) return toastErr(null, '请粘贴用例');
  let items: { question: string; expectedTitle: string }[] = [];
  if (raw.startsWith('[')) {
    try {
      const arr = JSON.parse(raw);
      items = (Array.isArray(arr) ? arr : []).map((x: any) => ({
        question: String(x.question || '').trim(),
        expectedTitle: String(x.expectedTitle || x.expected || '').trim()
      }));
    } catch {
      return toastErr(null, 'JSON 解析失败');
    }
  } else {
    items = raw
      .split(/\r?\n/)
      .map((line) => line.split('|'))
      .filter((p) => p.length >= 2)
      .map((p) => ({ question: p[0].trim(), expectedTitle: p[1].trim() }));
  }
  items = items.filter((x) => x.question && x.expectedTitle);
  if (!items.length) return toastErr(null, '没有可导入的有效行');
  importLoading.value = true;
  let ok = 0;
  for (const it of items) {
    try {
      await evalCaseCreate(it.question, it.expectedTitle);
      ok++;
    } catch {
      // 单条失败继续
    }
  }
  importLoading.value = false;
  toastOk(`导入完成：${ok}/${items.length} 条`);
  importVisible.value = false;
  await loadCases();
}

// ---------- 运行 / 详情 ----------
const detailVisible = ref(false);
const detailItems = ref<EvalRunItem[]>([]);
const detailMeta = ref<EvalRun | null>(null);
const onlyMiss = ref(false);

const shownDetail = computed(() =>
  onlyMiss.value ? detailItems.value.filter((i) => !i.hit) : detailItems.value
);

async function onRun() {
  running.value = true;
  try {
    const r = await evalRun();
    const d = r.data;
    toastOk(`评测完成：${d.top1Hits}/${d.total} 命中（${(Number(d.hitRate) * 100).toFixed(1)}%）`);
    detailMeta.value = { id: d.runId, tenantId: 0, total: d.total, top1Hits: d.top1Hits, hitRate: Number(d.hitRate) };
    detailItems.value = d.detail || [];
    onlyMiss.value = false;
    detailVisible.value = true;
    await loadRuns();
  } catch (e) {
    toastErr(e, '评测运行失败');
  } finally {
    running.value = false;
  }
}

async function onRunDetail(row: EvalRun) {
  try {
    const r = await evalRunDetail(row.id);
    const d = r.data;
    detailMeta.value = d;
    try {
      detailItems.value = JSON.parse(d?.detail || '[]');
    } catch {
      detailItems.value = [];
    }
    onlyMiss.value = false;
    detailVisible.value = true;
  } catch (e) {
    toastErr(e, '加载详情失败');
  }
}

function pct(v: number) {
  return (Number(v) * 100).toFixed(1) + '%';
}

function rateColor(v: number) {
  if (v >= 0.8) return 'success';
  if (v >= 0.5) return 'warning';
  return 'danger';
}

function fmtTime(iso?: string) {
  return (iso || '').replace('T', ' ').replace(/\.\d+Z?$/, '').replace('Z', '');
}

onMounted(() => {
  loadCases();
  loadRuns();
});
</script>

<template>
  <div class="admin-page">
    <el-card shadow="never">
      <div class="dif-head">
        <div class="dif-head-main">
          <div class="dif-title">检索评测</div>
          <div class="dif-desc">以「期望 top1 文档标题精确匹配」为口径，持续观察知识库召回质量</div>
        </div>
        <div class="dif-head-actions">
          <el-button size="small" @click="onImportOpen">批量导入</el-button>
          <el-button size="small" @click="onCaseOpen">新增用例</el-button>
          <el-button type="primary" size="small" :loading="running" :disabled="!cases.length" @click="onRun">
            运行评测
          </el-button>
        </div>
      </div>
      <div class="dif-stats" style="margin-top: 14px">
        <div class="dif-stat">
          <div class="dif-stat-label">用例总数</div>
          <div class="dif-stat-value">{{ stat.total }}</div>
          <div class="dif-stat-ext">覆盖 {{ new Set(cases.map((c) => c.expectedTitle)).size }} 个目标文档</div>
        </div>
        <div class="dif-stat">
          <div class="dif-stat-label">最近命中率</div>
          <div class="dif-stat-value">{{ stat.latest ? pct(Number(stat.latest.hitRate)) : '—' }}</div>
          <div class="dif-stat-ext">
            {{ stat.latest ? `${stat.latest.top1Hits}/${stat.latest.total} · ${fmtTime(stat.latest.createdAt)}` : '尚未运行' }}
          </div>
        </div>
        <div class="dif-stat">
          <div class="dif-stat-label">平均命中率</div>
          <div class="dif-stat-value">{{ stat.runs ? pct(stat.avg) : '—' }}</div>
          <div class="dif-stat-ext">{{ stat.runs }} 次运行</div>
        </div>
        <div class="dif-stat">
          <div class="dif-stat-label">历史最佳</div>
          <div class="dif-stat-value">{{ stat.runs ? pct(stat.best) : '—' }}</div>
          <div class="dif-stat-ext">top1 命中率</div>
        </div>
      </div>
    </el-card>

    <div class="eval-layout">
      <el-card shadow="never">
        <template #header>
          <div class="admin-card-head">
            <span>评测用例</span>
            <el-input v-model="caseKeyword" size="small" placeholder="搜索问题 / 文档" style="width: 180px" clearable />
          </div>
        </template>
        <el-table v-loading="loadingCases" :data="filteredCases" stripe max-height="520" size="small">
          <el-table-column prop="id" label="ID" width="60" />
          <el-table-column prop="question" label="问题" min-width="220" show-overflow-tooltip />
          <el-table-column prop="expectedTitle" label="期望 top1 文档" min-width="180" show-overflow-tooltip />
          <el-table-column label="操作" width="70" fixed="right">
            <template #default="{ row }">
              <el-button link type="danger" size="small" @click="onCaseDelete(row)">删除</el-button>
            </template>
          </el-table-column>
          <template #empty>暂无用例，先新增再运行评测</template>
        </el-table>
      </el-card>

      <el-card shadow="never">
        <template #header>
          <div class="admin-card-head">
            <span>命中率趋势</span>
            <el-button size="small" :loading="loadingRuns" @click="loadRuns">刷新</el-button>
          </div>
        </template>
        <div v-if="trend.length" class="chart-wrap">
          <div class="dif-chart">
            <div v-for="t in trend" :key="t.id" class="dif-bar-item" :title="`#${t.id} ${t.hits}/${t.total} · ${pct(t.rate)}`">
              <div
                class="dif-bar-fill"
                :style="{ height: `${Math.max(4, (t.rate / maxRate) * 100)}%`, background: t.rate >= 0.8 ? 'var(--el-color-success)' : t.rate >= 0.5 ? 'var(--el-color-warning)' : 'var(--el-color-danger)' }"
              />
            </div>
          </div>
          <div class="dif-chart-axis">
            <span>较早</span>
            <span>最近</span>
          </div>
        </div>
        <div v-else class="dif-empty">暂无评测记录</div>

        <el-table v-loading="loadingRuns" :data="runs" stripe max-height="320" size="small" style="margin-top: 10px">
          <el-table-column prop="id" label="ID" width="60" />
          <el-table-column label="命中率" width="95">
            <template #default="{ row }">
              <el-tag size="small" :type="rateColor(Number(row.hitRate))" effect="dark">{{ pct(row.hitRate) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="命中/总数" width="100">
            <template #default="{ row }">{{ row.top1Hits }}/{{ row.total }}</template>
          </el-table-column>
          <el-table-column label="运行时间" min-width="150">
            <template #default="{ row }">{{ fmtTime(row.createdAt) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="80" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" size="small" @click="onRunDetail(row)">详情</el-button>
            </template>
          </el-table-column>
          <template #empty>暂无评测记录</template>
        </el-table>
      </el-card>
    </div>

    <!-- 新增用例 -->
    <el-dialog v-model="caseVisible" title="新增评测用例" width="560px" destroy-on-close>
      <el-form label-width="100px">
        <el-form-item label="问题" required>
          <el-input v-model="caseForm.question" type="textarea" :rows="3" placeholder="例如：设备开机校准需要静置多久" />
        </el-form-item>
        <el-form-item label="期望 top1" required>
          <el-select v-model="caseForm.expectedTitle" filterable style="width: 100%" placeholder="选择期望命中的文档标题">
            <el-option v-for="d in docs" :key="d.id" :label="d.title" :value="d.title" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="caseVisible = false">取消</el-button>
        <el-button type="primary" :loading="caseLoading" @click="onCaseCreate">添加</el-button>
      </template>
    </el-dialog>

    <!-- 批量导入 -->
    <el-dialog v-model="importVisible" title="批量导入用例" width="620px" destroy-on-close>
      <el-alert type="info" :closable="false" style="margin-bottom: 12px">
        每行一条「问题 | 期望文档标题」，也支持粘贴 JSON 数组 [{question, expectedTitle}]
      </el-alert>
      <el-input
        v-model="importText"
        type="textarea"
        :rows="10"
        placeholder="设备开机校准需要静置多久 | 地磁探测作业规范"
      />
      <template #footer>
        <el-button @click="importVisible = false">取消</el-button>
        <el-button type="primary" :loading="importLoading" @click="onImport">导入</el-button>
      </template>
    </el-dialog>

    <!-- 详情 -->
    <el-drawer
      v-model="detailVisible"
      size="680px"
      :title="detailMeta ? `评测详情 #${detailMeta.id ?? '本次'} — ${detailMeta.top1Hits}/${detailMeta.total}（${pct(detailMeta.hitRate)}）` : '评测详情'"
    >
      <div class="dif-bar" style="margin-bottom: 10px">
        <el-checkbox v-model="onlyMiss" size="small">只看未命中</el-checkbox>
        <span class="spacer" />
        <el-tag size="small" type="success" effect="plain">命中 {{ detailItems.filter((i) => i.hit).length }}</el-tag>
        <el-tag size="small" type="danger" effect="plain">未命中 {{ detailItems.filter((i) => !i.hit).length }}</el-tag>
      </div>
      <div v-for="(item, i) in shownDetail" :key="i" class="eval-item">
        <div class="eval-head">
          <el-tag size="small" :type="item.hit ? 'success' : 'danger'" effect="dark">{{ item.hit ? '命中' : '未命中' }}</el-tag>
          <span class="eval-q">{{ item.question }}</span>
        </div>
        <div class="eval-row">期望：{{ item.expected }}</div>
        <div class="eval-row">
          实际 top1：{{ item.actual || '（无召回）' }}
          <span v-if="item.score" class="eval-score">score={{ Number(item.score).toFixed(4) }}</span>
        </div>
        <div v-if="item.error" class="eval-row eval-err">错误：{{ item.error }}</div>
      </div>
      <div v-if="!shownDetail.length" class="dif-empty">无明细</div>
    </el-drawer>
  </div>
</template>

<style scoped>
.eval-layout {
  display: grid;
  grid-template-columns: minmax(0, 1.2fr) minmax(0, 1fr);
  gap: 12px;
  align-items: start;
}
@media (max-width: 1200px) {
  .eval-layout {
    grid-template-columns: minmax(0, 1fr);
  }
}
.chart-wrap {
  padding: 4px 0;
}
.eval-item {
  padding: 10px 0;
  border-bottom: 1px solid var(--el-border-color-lighter);
}
.eval-head {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 6px;
}
.eval-q {
  font-weight: 600;
}
.eval-row {
  font-size: 13px;
  color: var(--el-text-color-regular);
  line-height: 1.7;
}
.eval-score {
  color: var(--el-text-color-secondary);
  margin-left: 8px;
}
.eval-err {
  color: var(--el-color-danger);
}
</style>
