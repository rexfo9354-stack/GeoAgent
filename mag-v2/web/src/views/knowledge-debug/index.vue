<script setup lang="ts">
import { computed, ref } from 'vue';
import { useRouter } from 'vue-router';
import { knowledgeSearchDebug } from '@/api/mag/knowledge';
import type { KnowledgeDebugHit, KnowledgeDebugResult } from '@/api/mag/knowledge';
import { toastOk, toastErr } from '@/utils/admin';

const router = useRouter();

const query = ref('');
const topK = ref(5);
const candidateK = ref<number | undefined>(undefined);
const loading = ref(false);
const result = ref<KnowledgeDebugResult | null>(null);

type Lane = 'dense' | 'sparse' | 'hybrid';
const lane = ref<Lane>('hybrid');
const docFilter = ref<number | 'all'>('all');
const onlyBoth = ref(false);
const keyword = ref('');
const expanded = ref<Set<string>>(new Set());

const LANES: { key: Lane; title: string; hint: string }[] = [
  { key: 'dense', title: '稠密召回', hint: 'pgvector 余弦相似度' },
  { key: 'sparse', title: '稀疏召回', hint: 'pg_trgm word_similarity' },
  { key: 'hybrid', title: 'RRF 融合', hint: '1/(k+rank) 两路求和' }
];

async function onSearch() {
  const q = query.value.trim();
  if (!q) {
    toastErr(null, '请输入检索问题');
    return;
  }
  loading.value = true;
  try {
    const r = await knowledgeSearchDebug(q, topK.value, candidateK.value);
    result.value = r.data;
    lane.value = 'hybrid';
    docFilter.value = 'all';
    onlyBoth.value = false;
    keyword.value = '';
    expanded.value = new Set();
  } catch (e) {
    toastErr(e, '检索调试失败');
    result.value = null;
  } finally {
    loading.value = false;
  }
}

function fmt(v?: number) {
  return v === undefined || v === null ? '-' : v.toFixed(4);
}

function matchTag(row: KnowledgeDebugHit) {
  if (row.matchedBy === 'BOTH') return 'success';
  if (row.matchedBy === 'SPARSE') return 'warning';
  return 'info';
}

const rawList = computed<KnowledgeDebugHit[]>(() => {
  if (!result.value) return [];
  return result.value[lane.value] || [];
});

const docOptions = computed(() => {
  if (!result.value) return [];
  const map = new Map<number, string>();
  for (const k of ['dense', 'sparse', 'hybrid'] as Lane[]) {
    for (const h of result.value[k] || []) {
      if (!map.has(h.documentId)) map.set(h.documentId, h.title);
    }
  }
  return [...map.entries()].map(([id, title]) => ({ id, title }));
});

const list = computed(() => {
  let arr = rawList.value;
  if (docFilter.value !== 'all') arr = arr.filter((h) => h.documentId === docFilter.value);
  if (lane.value === 'hybrid' && onlyBoth.value) arr = arr.filter((h) => h.matchedBy === 'BOTH');
  const kw = keyword.value.trim();
  if (kw) arr = arr.filter((h) => (h.content || '').includes(kw) || (h.title || '').includes(kw));
  return arr;
});

const laneStats = computed(() => {
  const out: Record<Lane, number> = { dense: 0, sparse: 0, hybrid: 0 };
  if (!result.value) return out;
  out.dense = (result.value.dense || []).length;
  out.sparse = (result.value.sparse || []).length;
  out.hybrid = (result.value.hybrid || []).length;
  return out;
});

const bothCount = computed(
  () => (result.value?.hybrid || []).filter((h) => h.matchedBy === 'BOTH').length
);

function rowKey(h: KnowledgeDebugHit) {
  return `${h.documentId}-${h.seqNo}`;
}
function toggleExpand(h: KnowledgeDebugHit) {
  const k = rowKey(h);
  const s = new Set(expanded.value);
  if (s.has(k)) s.delete(k);
  else s.add(k);
  expanded.value = s;
}
function expandAll() {
  expanded.value = new Set(list.value.map(rowKey));
}
function collapseAll() {
  expanded.value = new Set();
}

async function copy(h: KnowledgeDebugHit) {
  try {
    await navigator.clipboard.writeText(h.content || '');
    toastOk('分块正文已复制');
  } catch {
    toastErr(null, '复制失败');
  }
}

/** 跳到知识库页并直接打开该文档的分块（定位到命中块） */
function openChunk(row: KnowledgeDebugHit) {
  router.push({
    path: '/pp/knowledge',
    query: { q: query.value.trim(), doc: String(row.documentId), seq: String(row.seqNo) }
  });
}
</script>

<template>
  <div class="admin-page">
    <el-card shadow="never">
      <div class="dif-head">
        <div class="dif-head-main">
          <div class="dif-title">检索调试台</div>
          <div class="dif-desc">
            稠密 / 稀疏 / RRF 融合三路对照，用于判断混合检索是否真的更好；命中块可一键回到知识库核对原文
          </div>
        </div>
        <div class="dif-head-actions">
          <el-button size="small" @click="router.push('/pp/knowledge')">打开知识库</el-button>
        </div>
      </div>
    </el-card>

    <div class="dbg-layout">
      <!-- 参数侧栏 -->
      <el-card shadow="never" class="dbg-side">
        <template #header>
          <div class="admin-card-head"><span>调试参数</span></div>
        </template>
        <el-form label-position="top" size="small" @submit.prevent>
          <el-form-item label="检索问题">
            <el-input
              v-model="query"
              type="textarea"
              :rows="3"
              placeholder="例如：设备开机校准需要静置多久"
              @keydown.enter.exact.prevent="onSearch"
            />
          </el-form-item>
          <el-form-item label="TopK（最终返回）">
            <el-input-number v-model="topK" :min="1" :max="20" style="width: 100%" />
          </el-form-item>
          <el-form-item label="候选数 candidateK">
            <el-input-number v-model="candidateK" :min="1" :max="80" style="width: 100%" placeholder="默认 topK×4" />
          </el-form-item>
          <el-button type="primary" :loading="loading" style="width: 100%" @click="onSearch">开始检索</el-button>
        </el-form>

        <template v-if="result">
          <div class="side-title">运行配置</div>
          <el-descriptions :column="1" border size="small">
            <el-descriptions-item label="耗时">{{ result.tookMs }} ms</el-descriptions-item>
            <el-descriptions-item label="稠密耗时">{{ result.timings.denseMs }} ms</el-descriptions-item>
            <el-descriptions-item label="稀疏耗时">{{ result.timings.sparseMs }} ms</el-descriptions-item>
            <el-descriptions-item label="融合耗时">{{ result.timings.fuseMs }} ms</el-descriptions-item>
            <el-descriptions-item label="candidateK">{{ result.config.candidateK }}</el-descriptions-item>
            <el-descriptions-item label="sparseMinScore">{{ result.config.sparseMinScore }}</el-descriptions-item>
            <el-descriptions-item label="rrfK">{{ result.config.rrfK }}</el-descriptions-item>
            <el-descriptions-item label="Embedding">{{ result.config.embeddingModel }}</el-descriptions-item>
          </el-descriptions>
          <div class="side-title">两路命中分布</div>
          <div class="dist">
            <div><el-tag size="small" type="success" effect="dark">BOTH</el-tag><span>{{ bothCount }}</span></div>
            <div><el-tag size="small" type="info" effect="dark">DENSE</el-tag><span>{{ result.hybrid.filter((h) => h.matchedBy === 'DENSE').length }}</span></div>
            <div><el-tag size="small" type="warning" effect="dark">SPARSE</el-tag><span>{{ result.hybrid.filter((h) => h.matchedBy === 'SPARSE').length }}</span></div>
          </div>
        </template>
        <div v-else class="dif-empty">设置参数后开始检索</div>
      </el-card>

      <!-- 结果区 -->
      <el-card shadow="never" class="dbg-main">
        <template v-if="result">
          <div class="dbg-toolbar">
            <el-radio-group v-model="lane" size="small">
              <el-radio-button v-for="l in LANES" :key="l.key" :value="l.key">
                {{ l.title }} ({{ laneStats[l.key] }})
              </el-radio-button>
            </el-radio-group>
            <span class="lane-hint">{{ LANES.find((x) => x.key === lane)?.hint }}</span>
          </div>
          <div class="dbg-toolbar" style="margin-top: 8px">
            <el-select v-model="docFilter" size="small" style="width: 220px">
              <el-option label="全部文档" value="all" />
              <el-option v-for="d in docOptions" :key="d.id" :label="`${d.title}（doc#${d.id}）`" :value="d.id" />
            </el-select>
            <el-input v-model="keyword" size="small" placeholder="在结果中搜索" style="width: 200px" clearable />
            <el-checkbox v-if="lane === 'hybrid'" v-model="onlyBoth" size="small">只看两路都命中</el-checkbox>
            <span class="spacer" />
            <el-button size="small" @click="expandAll">全部展开</el-button>
            <el-button size="small" @click="collapseAll">全部收起</el-button>
            <el-tag size="small" effect="plain">{{ list.length }} 条</el-tag>
          </div>

          <div class="dbg-list">
            <div v-for="(row, i) in list" :key="rowKey(row)" class="hit-item">
              <div class="hit-head">
                <span class="rank">#{{ i + 1 }}</span>
                <el-tag v-if="lane === 'hybrid'" size="small" :type="matchTag(row)" effect="dark">
                  {{ row.matchedBy }}
                </el-tag>
                <el-tag size="small" :type="row.score >= 0.7 ? 'success' : row.score >= 0.55 ? 'warning' : 'info'" effect="dark">
                  {{ fmt(row.score) }}
                </el-tag>
                <span class="hit-title">{{ row.title }}</span>
                <span class="hit-sub">
                  doc#{{ row.documentId }} · chunk#{{ row.seqNo }}
                  <template v-if="lane === 'hybrid'">
                    · 稠密 #{{ row.denseRank ?? '-' }}({{ fmt(row.denseScore) }})
                    · 稀疏 #{{ row.sparseRank ?? '-' }}({{ fmt(row.sparseScore) }})
                  </template>
                </span>
                <span class="spacer" />
                <el-button link type="primary" size="small" @click="toggleExpand(row)">
                  {{ expanded.has(rowKey(row)) ? '收起' : '展开' }}
                </el-button>
                <el-button link size="small" @click="copy(row)">复制</el-button>
                <el-button link type="primary" size="small" @click="openChunk(row)">知识库核对</el-button>
              </div>
              <div class="hit-content" :class="{ clamp: !expanded.has(rowKey(row)) }">{{ row.content }}</div>
            </div>
            <div v-if="!list.length" class="dif-empty">当前筛选无命中</div>
          </div>
        </template>
        <div v-else class="dif-empty" style="padding: 80px 0">
          输入问题并点击「开始检索」，即可对照三路召回结果
        </div>
      </el-card>
    </div>
  </div>
</template>

<style scoped>
.dbg-layout {
  display: grid;
  grid-template-columns: 300px minmax(0, 1fr);
  gap: 12px;
  align-items: start;
}
@media (max-width: 1100px) {
  .dbg-layout {
    grid-template-columns: minmax(0, 1fr);
  }
}
.dbg-side {
  position: sticky;
  top: 12px;
}
.side-title {
  margin: 16px 0 8px;
  font-size: 12px;
  font-weight: 600;
  color: var(--el-text-color-secondary);
}
.dist {
  display: flex;
  flex-direction: column;
  gap: 6px;
  font-size: 12px;
}
.dist > div {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.dbg-toolbar {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}
.dbg-toolbar .spacer {
  flex: 1;
}
.lane-hint {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.dbg-list {
  margin-top: 10px;
  max-height: calc(100vh - 300px);
  overflow: auto;
}
.hit-item {
  padding: 10px 0;
  border-bottom: 1px solid var(--el-border-color-lighter);
}
.hit-item:last-child {
  border-bottom: none;
}
.hit-head {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 6px;
  flex-wrap: wrap;
}
.hit-head .spacer {
  flex: 1;
}
.rank {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.hit-title {
  font-weight: 600;
}
.hit-sub {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.hit-content {
  font-size: 13px;
  color: var(--el-text-color-regular);
  white-space: pre-wrap;
  line-height: 1.65;
  word-break: break-word;
}
.hit-content.clamp {
  display: -webkit-box;
  -webkit-line-clamp: 3;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
</style>
