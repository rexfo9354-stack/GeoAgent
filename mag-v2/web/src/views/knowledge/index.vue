<script setup lang="ts">
import { computed, nextTick, onMounted, ref, watch } from 'vue';
import { useRoute } from 'vue-router';
import type { UploadFile } from 'element-plus';
import {
  knowledgeChunks,
  knowledgeDelete,
  knowledgeIngest,
  knowledgeList,
  knowledgeReembed,
  knowledgeSearch,
  knowledgeTask,
  knowledgeUpload
} from '@/api/mag/knowledge';
import type {
  KnowledgeChunk,
  KnowledgeDocument,
  KnowledgeHit,
  KnowledgeIngestResult,
  KnowledgeSearchMode,
  KnowledgeTask
} from '@/api/mag/knowledge';
import { toastOk, toastErr, confirmDelete } from '@/utils/admin';

const docs = ref<KnowledgeDocument[]>([]);
const loadingList = ref(false);
const docKeyword = ref('');
const docStatus = ref('');
const selectedIds = ref<number[]>([]);
const activeId = ref<number | null>(null);
const activeDoc = computed(() => docs.value.find((d) => d.id === activeId.value) || null);

const filteredDocs = computed(() => {
  const kw = docKeyword.value.trim().toLowerCase();
  return docs.value.filter((d) => {
    const okKw = !kw || (d.title || '').toLowerCase().includes(kw) || (d.source || '').toLowerCase().includes(kw);
    const okStatus = !docStatus.value || d.status === docStatus.value;
    return okKw && okStatus;
  });
});

const stats = computed(() => {
  const totalChunks = docs.value.reduce((s, d) => s + (d.chunkCount || 0), 0);
  const ready = docs.value.filter((d) => d.status === 'READY').length;
  const models = [...new Set(docs.value.map((d) => d.embeddingModel).filter(Boolean))];
  return { docs: docs.value.length, totalChunks, ready, models };
});

const activeTab = ref<'recall' | 'chunks' | 'settings'>('recall');

// ---------- 检索（召回测试） ----------
const searchQuery = ref('');
const searchTopK = ref(5);
const searchLoading = ref(false);
const searchHits = ref<KnowledgeHit[]>([]);
const searchMeta = ref<{ tookMs?: number; model?: string; mode?: string } | null>(null);
const onlyActiveDoc = ref(false);

const shownHits = computed(() =>
  onlyActiveDoc.value && activeId.value
    ? searchHits.value.filter((h) => h.documentId === activeId.value)
    : searchHits.value
);

const MODES: { value: KnowledgeSearchMode; label: string; hint: string }[] = [
  { value: 'dense', label: '稠密（向量）', hint: 'pgvector 余弦，语义相近即可召回' },
  { value: 'bm25', label: 'BM25 全文', hint: 'CJK 插空 + tsvector + ts_rank_cd' },
  { value: 'sparse', label: '稀疏（trigram）', hint: 'pg_trgm word_similarity，专有名词' },
  { value: 'hybrid', label: '混合（RRF）', hint: 'dense+bm25+trgm 三路融合（默认）' }
];
const searchMode = ref<KnowledgeSearchMode>('hybrid');

async function onSearch() {
  const q = searchQuery.value.trim();
  if (!q) {
    toastErr(null, '请输入检索问题');
    return;
  }
  searchLoading.value = true;
  searchHits.value = [];
  searchMeta.value = null;
  try {
    const r = await knowledgeSearch(q, searchTopK.value, searchMode.value);
    searchHits.value = r.data?.hits || [];
    searchMeta.value = {
      tookMs: r.data?.tookMs,
      model: r.data?.embeddingModel,
      mode: (r.data as any)?.mode || searchMode.value
    };
  } catch (e) {
    toastErr(e, '检索失败');
  } finally {
    searchLoading.value = false;
  }
}

function scoreTag(score: number) {
  if (score >= 0.7) return 'success';
  if (score >= 0.55) return 'warning';
  return 'info';
}

const HL_MAP: Record<string, string> = { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' };
function escapeHtml(s: string) {
  return (s || '').replace(/[&<>"']/g, (c) => HL_MAP[c]);
}
function highlight(text: string, kw: string) {
  const esc = escapeHtml(text);
  const k = (kw || '').trim();
  if (!k) return esc;
  const needle = escapeHtml(k);
  const out: string[] = [];
  let rest = esc;
  let idx = rest.indexOf(needle);
  while (idx >= 0) {
    out.push(rest.slice(0, idx));
    out.push(`<mark class="hl">${needle}</mark>`);
    rest = rest.slice(idx + needle.length);
    idx = rest.indexOf(needle);
  }
  out.push(rest);
  return out.join('');
}

// ---------- 文档列表 ----------
async function loadList() {
  loadingList.value = true;
  try {
    const r = await knowledgeList();
    docs.value = r.data || [];
    if (activeId.value && !docs.value.some((d) => d.id === activeId.value)) {
      activeId.value = null;
    }
    if (!activeId.value && docs.value.length) {
      activeId.value = docs.value[0].id;
    }
  } catch (e) {
    toastErr(e, '加载文档列表失败');
  } finally {
    loadingList.value = false;
  }
}

function selectDoc(id: number) {
  activeId.value = id;
  chunkRows.value = [];
  if (activeTab.value === 'settings') return;
  void loadChunks(id);
}

function toggleSelect(id: number) {
  const i = selectedIds.value.indexOf(id);
  if (i >= 0) selectedIds.value.splice(i, 1);
  else selectedIds.value.push(id);
}

// ---------- 分块 ----------
const chunkRows = ref<KnowledgeChunk[]>([]);
const chunkLoading = ref(false);
const chunkKeyword = ref('');
const chunkActiveSeq = ref<number | null>(null);

const visibleChunks = computed(() => {
  const kw = chunkKeyword.value.trim();
  if (!kw) return chunkRows.value;
  return chunkRows.value.filter((c) => (c.content || '').includes(kw));
});

async function loadChunks(id: number, seq?: number) {
  chunkLoading.value = true;
  chunkRows.value = [];
  chunkActiveSeq.value = seq ?? null;
  try {
    const r = await knowledgeChunks(id);
    chunkRows.value = r.data?.chunks || [];
    await nextTick();
    if (seq !== undefined && seq !== null) {
      document.getElementById(`kc-chunk-${seq}`)?.scrollIntoView({ block: 'center', behavior: 'smooth' });
    }
  } catch (e) {
    toastErr(e, '加载分块失败');
  } finally {
    chunkLoading.value = false;
  }
}

function openHitChunk(hit: KnowledgeHit) {
  activeId.value = hit.documentId;
  activeTab.value = 'chunks';
  chunkKeyword.value = '';
  void loadChunks(hit.documentId, hit.seqNo);
}

watch(activeTab, (tab) => {
  if (tab === 'chunks' && activeId.value && !chunkRows.value.length) {
    void loadChunks(activeId.value);
  }
});

watch(activeId, (id) => {
  if (activeTab.value !== 'chunks') return;
  if (id) void loadChunks(id);
  else chunkRows.value = [];
});

// ---------- 文本入库 ----------
const ingestVisible = ref(false);
const ingestLoading = ref(false);
const ingestForm = ref({ title: '', source: '', content: '' });

async function onIngest() {
  const { title, source, content } = ingestForm.value;
  if (!title.trim()) return toastErr(null, '标题不能为空');
  if (!content.trim()) return toastErr(null, '内容不能为空');
  ingestLoading.value = true;
  try {
    const r = await knowledgeIngest(title.trim(), content, source.trim() || undefined);
    const d = r.data as KnowledgeIngestResult;
    toastOk(`入库成功：${d.chunkCount} 个分块，耗时 ${d.durationMs}ms`);
    ingestVisible.value = false;
    ingestForm.value = { title: '', source: '', content: '' };
    await loadList();
  } catch (e) {
    toastErr(e, '入库失败');
  } finally {
    ingestLoading.value = false;
  }
}

// ---------- 文件上传 ----------
const uploadVisible = ref(false);
const uploadFile = ref<File | null>(null);
const uploadTitle = ref('');
const uploadSource = ref('');
const uploading = ref(false);
const uploadTask = ref<KnowledgeTask | null>(null);
const uploadProgress = ref(0);

function onFileChange(f: UploadFile) {
  uploadFile.value = (f.raw as File) || null;
  if (!uploadTitle.value.trim() && f.name) uploadTitle.value = f.name.replace(/\.[^.]+$/, '');
}
function onFileRemove() {
  uploadFile.value = null;
}
function resetUpload() {
  uploadFile.value = null;
  uploadTitle.value = '';
  uploadSource.value = '';
  uploadTask.value = null;
  uploadProgress.value = 0;
  uploading.value = false;
}
function statusText(s?: string) {
  if (s === 'PENDING') return '排队中';
  if (s === 'RUNNING') return '解析与向量化中';
  if (s === 'SUCCEEDED') return '已完成';
  if (s === 'FAILED') return '失败';
  return s || '-';
}

async function pollTask(taskId: number) {
  for (let i = 0; i < 120; i++) {
    try {
      const r = await knowledgeTask(taskId);
      const t = r.data;
      uploadTask.value = t;
      uploadProgress.value = t.status === 'SUCCEEDED' ? 100 : Math.min(90, 10 + i * 6);
      if (t.status === 'SUCCEEDED' || t.status === 'FAILED') return t;
    } catch {
      // 轮询失败不终止
    }
    await new Promise((res) => setTimeout(res, 1500));
  }
  return null;
}

async function onUpload() {
  if (!uploadFile.value) return toastErr(null, '请先选择文件');
  uploading.value = true;
  uploadTask.value = null;
  uploadProgress.value = 5;
  try {
    const r = await knowledgeUpload(
      uploadFile.value,
      uploadTitle.value.trim() || undefined,
      uploadSource.value.trim() || undefined
    );
    const taskId = r.data?.taskId;
    if (!taskId) throw new Error('未返回 taskId');
    const t = await pollTask(taskId);
    if (t?.status === 'SUCCEEDED') {
      toastOk(`入库完成：${t.chunkCount} 个分块，耗时 ${t.durationMs ?? '-'}ms`);
      uploadVisible.value = false;
      resetUpload();
      await loadList();
    } else if (t?.status === 'FAILED') {
      toastErr(null, `入库失败：${t.errorMsg || '未知原因'}`);
    } else {
      toastErr(null, '入库任务超时，请稍后在文档列表确认状态');
    }
  } catch (e) {
    toastErr(e, '上传失败');
  } finally {
    uploading.value = false;
  }
}

// ---------- 行操作 ----------
const reembeddingId = ref<number | null>(null);

async function onReembed(row: KnowledgeDocument) {
  const ok = await confirmDelete(`按当前 Embedding 模型重新计算「${row.title}」的全部向量？分块内容不变。`);
  if (!ok) return;
  reembeddingId.value = row.id;
  try {
    const r = await knowledgeReembed(row.id);
    toastOk(`已重建 ${r.data?.chunkCount ?? 0} 个向量，耗时 ${r.data?.durationMs ?? '-'}ms`);
    await loadList();
    if (activeTab.value === 'chunks' && activeId.value === row.id) await loadChunks(row.id);
  } catch (e) {
    toastErr(e, '重新向量化失败');
  } finally {
    reembeddingId.value = null;
  }
}

async function onDelete(row: KnowledgeDocument) {
  const ok = await confirmDelete(`确认删除文档「${row.title}」？将同时删除其全部分块向量。`);
  if (!ok) return;
  try {
    await knowledgeDelete(row.id);
    toastOk('已删除');
    if (activeId.value === row.id) activeId.value = null;
    await loadList();
  } catch (e) {
    toastErr(e, '删除失败');
  }
}

async function onBatchDelete() {
  if (!selectedIds.value.length) return;
  const ok = await confirmDelete(`确认删除选中的 ${selectedIds.value.length} 个文档及其全部分块？`);
  if (!ok) return;
  let done = 0;
  for (const id of [...selectedIds.value]) {
    try {
      await knowledgeDelete(id);
      done++;
    } catch {
      // 单个失败继续
    }
  }
  selectedIds.value = [];
  toastOk(`已删除 ${done} 个文档`);
  await loadList();
}

async function onBatchReembed() {
  if (!selectedIds.value.length) return;
  const ok = await confirmDelete(`按当前 Embedding 模型重建选中 ${selectedIds.value.length} 个文档的向量？`);
  if (!ok) return;
  let done = 0;
  for (const id of [...selectedIds.value]) {
    try {
      await knowledgeReembed(id);
      done++;
    } catch {
      // 单个失败继续
    }
  }
  toastOk(`已完成 ${done} 个文档的向量重建`);
  await loadList();
}

const route = useRoute();

onMounted(async () => {
  const q = typeof route.query.q === 'string' ? route.query.q : '';
  const docId = Number(route.query.doc);
  const seq = route.query.seq !== undefined ? Number(route.query.seq) : undefined;
  await loadList();
  if (Number.isFinite(docId) && docId > 0) {
    activeId.value = docId;
    activeTab.value = 'chunks';
    await loadChunks(docId, seq);
  } else if (docs.value.length) {
    activeId.value = docs.value[0].id;
  }
  if (q) {
    searchQuery.value = q;
    activeTab.value = 'recall';
    await onSearch();
  }
});
</script>

<template>
  <div class="admin-page">
    <el-card shadow="never">
      <div class="dif-head">
        <div class="dif-head-main">
          <div class="crumb">知识库 <span>/</span> 地磁知识库</div>
          <div class="dif-title">地磁知识库</div>
          <div class="dif-desc">
            文档 {{ stats.docs }} 个 · 分块 {{ stats.totalChunks }} · 可用 {{ stats.ready }}
            <template v-if="stats.models.length"> · Embedding {{ stats.models.join(' / ') }}</template>
          </div>
        </div>
        <div class="dif-head-actions">
          <el-button size="small" :loading="loadingList" @click="loadList">刷新</el-button>
          <el-button size="small" @click="ingestVisible = true">粘贴文本</el-button>
          <el-button type="primary" size="small" @click="uploadVisible = true; resetUpload()">上传文件</el-button>
        </div>
      </div>
      <div class="dif-stats" style="margin-top: 14px">
        <div class="dif-stat">
          <div class="dif-stat-label">文档总数</div>
          <div class="dif-stat-value">{{ stats.docs }}</div>
          <div class="dif-stat-ext">{{ stats.ready }} 个状态可用</div>
        </div>
        <div class="dif-stat">
          <div class="dif-stat-label">分块总数</div>
          <div class="dif-stat-value">{{ stats.totalChunks }}</div>
          <div class="dif-stat-ext">按段落自动切分</div>
        </div>
        <div class="dif-stat">
          <div class="dif-stat-label">最近一次召回</div>
          <div class="dif-stat-value">{{ searchMeta ? searchHits.length : '—' }}</div>
          <div class="dif-stat-ext">
            {{ searchMeta ? `${searchMeta.tookMs ?? '-'}ms · ${searchMeta.mode}` : '尚未执行检索' }}
          </div>
        </div>
      </div>
    </el-card>

    <el-card shadow="never">
      <div class="kb-layout">
        <!-- 左：文档列表 -->
        <aside class="kb-rail">
          <div class="kb-rail-head">
            <el-input v-model="docKeyword" size="small" placeholder="搜索标题 / 来源" clearable />
          </div>
          <div class="kb-rail-head">
            <el-select v-model="docStatus" size="small" placeholder="全部状态" clearable style="width: 100%">
              <el-option label="READY" value="READY" />
              <el-option label="PROCESSING" value="PROCESSING" />
              <el-option label="FAILED" value="FAILED" />
              <el-option label="DELETED" value="DELETED" />
            </el-select>
          </div>
          <div v-if="selectedIds.length" class="kb-batch">
            <span>已选 {{ selectedIds.length }} 项</span>
            <el-button link type="warning" size="small" @click="onBatchReembed">重建向量</el-button>
            <el-button link type="danger" size="small" @click="onBatchDelete">删除</el-button>
            <el-button link size="small" @click="selectedIds = []">清空</el-button>
          </div>
          <div v-loading="loadingList" class="kb-list">
            <div
              v-for="d in filteredDocs"
              :key="d.id"
              class="kb-item"
              :class="{ active: d.id === activeId }"
              @click="selectDoc(d.id)"
            >
              <el-checkbox
                :model-value="selectedIds.includes(d.id)"
                size="small"
                @click.stop
                @change="toggleSelect(d.id)"
              />
              <div class="kb-item-main">
                <div class="kb-item-title" :title="d.title">{{ d.title }}</div>
                <div class="kb-item-sub">
                  <el-tag size="small" :type="d.status === 'READY' ? 'success' : d.status === 'FAILED' ? 'danger' : 'info'" effect="plain">
                    {{ d.status }}
                  </el-tag>
                  <span>{{ d.chunkCount }} 块</span>
                  <span v-if="d.source" :title="d.source">· {{ d.source }}</span>
                </div>
              </div>
            </div>
            <div v-if="!loadingList && !filteredDocs.length" class="dif-empty">暂无文档</div>
          </div>
        </aside>

        <!-- 右：标签页工作区 -->
        <section class="kb-main">
          <el-tabs v-model="activeTab">
            <el-tab-pane label="召回测试" name="recall">
              <el-form inline @submit.prevent>
                <el-form-item>
                  <el-input
                    v-model="searchQuery"
                    placeholder="输入问题，例如：设备开机校准需要静置多久"
                    style="width: 340px"
                    clearable
                    @keyup.enter="onSearch"
                  />
                </el-form-item>
                <el-form-item label="策略">
                  <el-select v-model="searchMode" style="width: 160px">
                    <el-option v-for="m in MODES" :key="m.value" :label="m.label" :value="m.value">
                      <span>{{ m.label }}</span>
                      <span class="opt-hint">{{ m.hint }}</span>
                    </el-option>
                  </el-select>
                </el-form-item>
                <el-form-item label="TopK">
                  <el-select v-model="searchTopK" style="width: 90px">
                    <el-option v-for="k in [3, 5, 10, 20]" :key="k" :label="String(k)" :value="k" />
                  </el-select>
                </el-form-item>
                <el-form-item>
                  <el-button type="primary" :loading="searchLoading" @click="onSearch">检索</el-button>
                </el-form-item>
              </el-form>

              <div v-if="searchMeta" class="meta">
                <el-tag size="small" effect="plain">命中 {{ searchHits.length }} 条</el-tag>
                <el-tag size="small" effect="plain">耗时 {{ searchMeta.tookMs ?? '-' }}ms</el-tag>
                <el-tag size="small" effect="plain">策略 {{ searchMeta.mode }}</el-tag>
                <el-tag v-if="searchMeta.model" size="small" effect="plain">{{ searchMeta.model }}</el-tag>
                <el-checkbox v-model="onlyActiveDoc" size="small">只看当前文档</el-checkbox>
              </div>

              <div v-if="shownHits.length" class="search-result">
                <div v-for="(hit, i) in shownHits" :key="`${hit.documentId}-${hit.seqNo}`" class="hit-item">
                  <div class="hit-head">
                    <span class="rank">#{{ i + 1 }}</span>
                    <el-tag size="small" :type="scoreTag(hit.score)" effect="dark">{{ hit.score.toFixed(4) }}</el-tag>
                    <span class="hit-title">{{ hit.title }}</span>
                    <span v-if="hit.source" class="hit-source">({{ hit.source }})</span>
                    <span class="hit-sub">
                      doc#{{ hit.documentId }} · chunk#{{ hit.seqNo }}<template v-if="hit.page"> · 第 {{ hit.page }} 页</template>
                    </span>
                    <el-button link type="primary" size="small" @click="openHitChunk(hit)">查看分块</el-button>
                  </div>
                  <div class="hit-content" v-html="highlight(hit.content, searchQuery)" />
                </div>
              </div>
              <el-empty
                v-else-if="searchQuery && !searchLoading && searchMeta"
                description="暂无命中，可尝试切换检索策略"
                :image-size="60"
              />
              <div v-else-if="!searchLoading" class="dif-empty">
                输入问题并检索，可直接跳到命中分块核对原文
              </div>
            </el-tab-pane>

            <el-tab-pane label="分块预览" name="chunks">
              <div v-if="!activeDoc" class="dif-empty">请从左侧选择文档</div>
              <template v-else>
                <div class="chunk-toolbar">
                  <el-tag size="small" effect="plain">{{ activeDoc.title }}</el-tag>
                  <el-tag size="small" effect="plain">{{ chunkRows.length }} 块</el-tag>
                  <el-input
                    v-model="chunkKeyword"
                    size="small"
                    placeholder="在分块内搜索关键字（过滤 + 高亮）"
                    style="width: 300px"
                    clearable
                  />
                  <span class="chunk-count">显示 {{ visibleChunks.length }} / {{ chunkRows.length }}</span>
                  <span class="spacer" />
                  <el-button v-if="chunkActiveSeq !== null" link type="primary" size="small" @click="chunkActiveSeq = null">
                    取消定位
                  </el-button>
                  <el-button size="small" @click="loadChunks(activeDoc.id)">刷新分块</el-button>
                </div>
                <div v-loading="chunkLoading" class="chunk-list">
                  <div
                    v-for="c in visibleChunks"
                    :id="`kc-chunk-${c.seq_no}`"
                    :key="c.seq_no"
                    class="chunk-item"
                    :class="{ active: chunkActiveSeq === c.seq_no }"
                  >
                    <div class="chunk-head">
                      <el-tag size="small" effect="plain">#{{ c.seq_no }}</el-tag>
                      <span class="chunk-meta">{{ c.char_count }} 字</span>
                      <span v-if="c.page" class="chunk-meta">第 {{ c.page }} 页</span>
                      <el-tag v-if="chunkActiveSeq === c.seq_no" size="small" type="success" effect="light">命中分块</el-tag>
                    </div>
                    <div class="chunk-content" v-html="highlight(c.content, chunkKeyword)" />
                  </div>
                  <div v-if="!chunkLoading && !visibleChunks.length" class="dif-empty">无匹配分块</div>
                </div>
              </template>
            </el-tab-pane>

            <el-tab-pane label="文档设置" name="settings">
              <div v-if="!activeDoc" class="dif-empty">请从左侧选择文档</div>
              <template v-else>
                <el-descriptions :column="2" border size="small">
                  <el-descriptions-item label="文档 ID">{{ activeDoc.id }}</el-descriptions-item>
                  <el-descriptions-item label="状态">
                    <el-tag size="small" :type="activeDoc.status === 'READY' ? 'success' : 'info'" effect="light">
                      {{ activeDoc.status }}
                    </el-tag>
                  </el-descriptions-item>
                  <el-descriptions-item label="标题">{{ activeDoc.title }}</el-descriptions-item>
                  <el-descriptions-item label="来源">{{ activeDoc.source || '—' }}</el-descriptions-item>
                  <el-descriptions-item label="类型">{{ activeDoc.docType }}</el-descriptions-item>
                  <el-descriptions-item label="分块数">{{ activeDoc.chunkCount }}</el-descriptions-item>
                  <el-descriptions-item label="Embedding 模型">{{ activeDoc.embeddingModel }}</el-descriptions-item>
                  <el-descriptions-item label="向量维度">{{ activeDoc.embeddingDim }}</el-descriptions-item>
                  <el-descriptions-item label="入库时间">{{ (activeDoc.createdAt || '').replace('T', ' ') }}</el-descriptions-item>
                  <el-descriptions-item label="创建人">{{ activeDoc.createdBy || '—' }}</el-descriptions-item>
                </el-descriptions>
                <div class="dif-bar" style="margin-top: 14px">
                  <el-button
                    type="warning"
                    size="small"
                    :loading="reembeddingId === activeDoc.id"
                    :disabled="activeDoc.status !== 'READY' || !activeDoc.chunkCount"
                    @click="onReembed(activeDoc)"
                  >
                    按当前模型重建向量
                  </el-button>
                  <el-button type="danger" size="small" @click="onDelete(activeDoc)">删除文档</el-button>
                </div>
                <el-alert type="info" :closable="false" style="margin-top: 14px">
                  切换 Embedding Provider 或模型后，需对文档重建向量；分块内容不变，仅重算向量。
                </el-alert>
              </template>
            </el-tab-pane>
          </el-tabs>
        </section>
      </div>
    </el-card>

    <!-- 文本入库 -->
    <el-dialog v-model="ingestVisible" title="粘贴文本入库" width="660px" destroy-on-close>
      <el-form label-width="70px">
        <el-form-item label="标题" required>
          <el-input v-model="ingestForm.title" placeholder="例如：地磁探测作业规范" />
        </el-form-item>
        <el-form-item label="来源">
          <el-input v-model="ingestForm.source" placeholder="例如：运维手册 / 阶段2-验收" />
        </el-form-item>
        <el-form-item label="内容" required>
          <el-input
            v-model="ingestForm.content"
            type="textarea"
            :rows="12"
            placeholder="粘贴文本内容（txt/md），系统将自动分块并向量化入库"
            maxlength="200000"
            show-word-limit
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="ingestVisible = false">取消</el-button>
        <el-button type="primary" :loading="ingestLoading" @click="onIngest">确认入库</el-button>
      </template>
    </el-dialog>

    <!-- 文件上传 -->
    <el-dialog v-model="uploadVisible" title="上传文件入库" width="660px" destroy-on-close>
      <el-upload
        drag
        :auto-upload="false"
        :limit="1"
        accept=".pdf,.docx,.doc,.txt,.md"
        :on-change="onFileChange"
        :on-remove="onFileRemove"
        :disabled="uploading"
      >
        <div class="upload-tip">拖拽文件到此处，或点击选择</div>
        <template #tip>
          <div class="upload-hint">支持 PDF / DOCX / TXT / MD，单个文件 ≤ 50MB；解析后异步分块向量化</div>
        </template>
      </el-upload>
      <el-form label-width="70px" class="upload-form">
        <el-form-item label="标题">
          <el-input v-model="uploadTitle" placeholder="留空则取文件名" :disabled="uploading" />
        </el-form-item>
        <el-form-item label="来源">
          <el-input v-model="uploadSource" placeholder="例如：作业手册" :disabled="uploading" />
        </el-form-item>
      </el-form>

      <div v-if="uploadTask" class="task-box">
        <div class="task-head">
          <el-tag size="small" :type="uploadTask.status === 'SUCCEEDED' ? 'success' : uploadTask.status === 'FAILED' ? 'danger' : 'warning'">
            {{ statusText(uploadTask.status) }}
          </el-tag>
          <span class="task-meta">任务 #{{ uploadTask.id }}</span>
          <span v-if="uploadTask.chunkCount" class="task-meta">分块 {{ uploadTask.chunkCount }}</span>
          <span v-if="uploadTask.durationMs" class="task-meta">耗时 {{ uploadTask.durationMs }}ms</span>
        </div>
        <el-progress :percentage="uploadProgress" :status="uploadTask.status === 'FAILED' ? 'exception' : undefined" />
        <div v-if="uploadTask.errorMsg" class="task-err">{{ uploadTask.errorMsg }}</div>
      </div>

      <template #footer>
        <el-button :disabled="uploading" @click="uploadVisible = false">取消</el-button>
        <el-button type="primary" :loading="uploading" :disabled="!uploadFile" @click="onUpload">开始上传</el-button>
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
.crumb span {
  margin: 0 4px;
}
.kb-layout {
  display: grid;
  grid-template-columns: 300px minmax(0, 1fr);
  gap: 16px;
  min-height: 520px;
}
.kb-rail {
  border-right: 1px solid var(--el-border-color-lighter);
  padding-right: 12px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.kb-rail-head {
  display: flex;
  align-items: center;
  gap: 8px;
}
.kb-batch {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 6px 8px;
  border-radius: 4px;
  background: var(--el-fill-color-light);
  font-size: 12px;
  flex-wrap: wrap;
}
.kb-list {
  flex: 1;
  overflow: auto;
  max-height: 620px;
}
.kb-item {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  padding: 9px 8px;
  border-radius: 6px;
  cursor: pointer;
  border-left: 2px solid transparent;
}
.kb-item:hover {
  background: var(--el-fill-color-light);
}
.kb-item.active {
  background: var(--el-color-primary-light-9);
  border-left-color: var(--el-color-primary);
}
.kb-item-main {
  min-width: 0;
  flex: 1;
}
.kb-item-title {
  font-size: 13px;
  font-weight: 600;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.kb-item-sub {
  margin-top: 4px;
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 11px;
  color: var(--el-text-color-secondary);
  overflow: hidden;
  white-space: nowrap;
}
.kb-main {
  min-width: 0;
}
.opt-hint {
  float: right;
  margin-left: 12px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.meta {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-top: 8px;
}
.search-result {
  margin-top: 12px;
  max-height: 620px;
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
.rank {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.hit-title {
  font-weight: 600;
}
.hit-source {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.hit-sub {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.hit-content {
  font-size: 13px;
  color: var(--el-text-color-regular);
  white-space: pre-wrap;
  line-height: 1.6;
}
:deep(mark.hl) {
  background: var(--el-color-warning-light-5);
  color: inherit;
  padding: 0 1px;
  border-radius: 2px;
}
.chunk-toolbar {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
  flex-wrap: wrap;
}
.chunk-toolbar .spacer {
  flex: 1;
}
.chunk-count {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.chunk-list {
  max-height: 560px;
  overflow: auto;
}
.chunk-item {
  padding: 10px;
  border-bottom: 1px solid var(--el-border-color-lighter);
  border-left: 3px solid transparent;
}
.chunk-item:last-child {
  border-bottom: none;
}
.chunk-item.active {
  border-left-color: var(--el-color-success);
  background: var(--el-color-success-light-9);
}
.chunk-head {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 4px;
}
.chunk-meta {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.chunk-content {
  font-size: 13px;
  white-space: pre-wrap;
  line-height: 1.6;
  color: var(--el-text-color-regular);
}
.upload-tip {
  padding: 26px 0;
  color: var(--el-text-color-regular);
}
.upload-hint {
  margin-top: 6px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.upload-form {
  margin-top: 14px;
}
.task-box {
  margin-top: 6px;
  padding: 10px;
  background: var(--el-fill-color-lighter);
  border-radius: 4px;
}
.task-head {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 8px;
}
.task-meta {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.task-err {
  margin-top: 6px;
  font-size: 12px;
  color: var(--el-color-danger);
  word-break: break-all;
}
</style>
