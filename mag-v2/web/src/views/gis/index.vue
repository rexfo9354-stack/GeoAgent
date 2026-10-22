<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { fetchGisTree, fetchGisTypes, fetchSpatialList } from '@/api/mag/gis';

interface GisNode {
  id: string | number;
  type?: string;
  name: string;
  projectId?: string | number | null;
  children?: GisNode[];
}

interface TypeItem {
  objType: string;
  label?: string;
  geom?: string;
  demo?: boolean;
  color?: string | null;
  instanceCount?: number;
}

interface TypeCategory {
  id: string;
  name: string;
  icon?: string;
  types: TypeItem[];
}

interface CatalogData {
  categories?: number;
  total?: number;
  demo?: number;
  restrictObjTypes?: string[];
  catalog?: TypeCategory[];
}

interface SpatialRow {
  id: number;
  objType?: string;
  projectId?: number;
  name?: string;
  code?: string;
  description?: string;
  status?: string;
  version?: number;
  validFrom?: string;
  validTo?: string | null;
  createdBy?: string;
  updatedBy?: string;
  updatedAt?: string;
}

const treeLoading = ref(false);
const typesLoading = ref(false);
const spatialLoading = ref(false);

const treeData = ref<GisNode[]>([]);
const catalog = ref<CatalogData>({});
const rows = ref<SpatialRow[]>([]);
const total = ref(0);

const query = ref<Record<string, any>>({ pageNum: 1, pageSize: 10 });
const filterObjType = ref('');
const filterName = ref('');

/** TM-01：地图场景 user_pattern（本地偏好，供 2D/3D 与列表筛选联动） */
const USER_PATTERN_KEY = 'mag.gis.userPattern';
const userPattern = ref('default');
const userPatternOptions = [
  { value: 'default', label: '默认场景' },
  { value: 'survey', label: '磁测作业' },
  { value: 'navigation', label: '导航验证' },
  { value: 'production', label: '磁图生产' }
];

function applyUserPattern() {
  localStorage.setItem(USER_PATTERN_KEY, userPattern.value);
}

const treeProps = { children: 'children', label: 'name' };

/** objType → { label, color, categoryName } */
const typeIndex = computed(() => {
  const map: Record<string, { label: string; color?: string | null; categoryName: string }> = {};
  for (const c of catalog.value.catalog ?? []) {
    for (const t of c.types ?? []) {
      map[t.objType] = { label: t.label ?? t.objType, color: t.color, categoryName: c.name };
    }
  }
  return map;
});

const flatTypes = computed(() => {
  const list: { objType: string; label: string; categoryName: string }[] = [];
  for (const c of catalog.value.catalog ?? []) {
    for (const t of c.types ?? []) {
      list.push({ objType: t.objType, label: t.label ?? t.objType, categoryName: c.name });
    }
  }
  return list;
});

const typeStats = computed(() => ({
  categories: catalog.value.categories ?? 0,
  total: catalog.value.total ?? 0,
  demo: catalog.value.demo ?? 0,
  restrict: (catalog.value.restrictObjTypes ?? []).length
}));

async function loadTree() {
  treeLoading.value = true;
  try {
    const res = await fetchGisTree();
    treeData.value = (res.data as unknown as GisNode[]) ?? [];
  } finally {
    treeLoading.value = false;
  }
}

async function loadTypes() {
  typesLoading.value = true;
  try {
    const res = await fetchGisTypes();
    catalog.value = (res.data as unknown as CatalogData) ?? {};
  } finally {
    typesLoading.value = false;
  }
}

async function loadSpatial() {
  spatialLoading.value = true;
  try {
    const params: Record<string, any> = { pageNum: query.value.pageNum, pageSize: query.value.pageSize };
    if (filterObjType.value) params.objType = filterObjType.value;
    if (filterName.value) params.name = filterName.value;
    const res = await fetchSpatialList(params);
    rows.value = ((res.data as any)?.rows as SpatialRow[]) ?? [];
    total.value = (res.data as any)?.total ?? 0;
  } finally {
    spatialLoading.value = false;
  }
}

function onSearch() {
  query.value.pageNum = 1;
  loadSpatial();
}

function onReset() {
  filterObjType.value = '';
  filterName.value = '';
  onSearch();
}

function labelOf(objType?: string) {
  if (!objType) return '—';
  return typeIndex.value[objType]?.label ?? objType;
}

function colorOf(objType?: string) {
  if (!objType) return undefined;
  return typeIndex.value[objType]?.color || undefined;
}

function onTreeNode(node: GisNode) {
  // 目录树点击：按区域名匹配空间对象
  filterObjType.value = '';
  filterName.value = node.type === 'exp_area' ? '' : node.name;
  onSearch();
}

const statusTag = (s?: string) => {
  if (s === 'active') return 'success';
  if (s === 'hidden') return 'info';
  if (s === 'deleted') return 'danger';
  return 'info';
};
const statusText = (s?: string) => {
  const m: Record<string, string> = { active: '有效', hidden: '隐藏', deleted: '已删除', draft: '草稿' };
  return s ? m[s] ?? s : '—';
};

onMounted(() => {
  const saved = localStorage.getItem(USER_PATTERN_KEY);
  if (saved) userPattern.value = saved;
  loadTree();
  loadTypes();
  loadSpatial();
});
</script>

<template>
  <div class="gis-page">
    <el-row :gutter="16">
      <!-- 左：区域目录树 -->
      <el-col :xs="24" :md="7">
        <el-card shadow="never" class="tall" v-loading="treeLoading">
          <template #header><div class="card-head">GIS 目录树</div></template>
          <el-tree
            :data="treeData"
            :props="treeProps"
            node-key="id"
            default-expand-all
            highlight-current
            @node-click="onTreeNode"
          >
            <template #default="{ data }">
              <span class="tnode">
                <span class="tname">{{ data.name }}</span>
                <span v-if="data.type" class="ttype">{{ data.type }}</span>
              </span>
            </template>
          </el-tree>
        </el-card>
      </el-col>

      <!-- 右：类型目录 -->
      <el-col :xs="24" :md="17">
        <el-card shadow="never" class="tall" v-loading="typesLoading">
          <template #header>
            <div class="card-head row-head">
              <span>对象类型目录</span>
              <span class="stats">
                类别 <b>{{ typeStats.categories }}</b> · 类型 <b>{{ typeStats.total }}</b> ·
                可演示 <b>{{ typeStats.demo }}</b> · 管制类 <b>{{ typeStats.restrict }}</b>
              </span>
              <span class="pattern-wrap">
                <span class="pattern-label">场景</span>
                <el-select
                  v-model="userPattern"
                  size="small"
                  style="width: 140px"
                  @change="applyUserPattern"
                >
                  <el-option
                    v-for="o in userPatternOptions"
                    :key="o.value"
                    :label="o.label"
                    :value="o.value"
                  />
                </el-select>
              </span>
            </div>
          </template>
          <div class="cat-grid">
            <div v-for="c in catalog.catalog || []" :key="c.id" class="cat">
              <div class="cat-head">
                <span class="cat-icon">{{ c.icon || '·' }}</span>
                <span class="cat-name">{{ c.name }}</span>
                <el-tag size="small" type="info" effect="plain">{{ c.types?.length || 0 }}</el-tag>
              </div>
              <div class="cat-types">
                <span
                  v-for="t in c.types"
                  :key="t.objType"
                  class="tchip"
                  :title="t.objType"
                  @click="filterObjType = t.objType; query.pageNum = 1; loadSpatial()"
                >
                  <i class="dot" :style="{ background: t.color || '#c0c4cc' }" />
                  {{ t.label || t.objType }}
                  <b v-if="t.instanceCount">{{ t.instanceCount }}</b>
                </span>
              </div>
            </div>
          </div>
        </el-card>
      </el-col>
    </el-row>

    <!-- 空间对象 -->
    <el-card shadow="never" class="mt">
      <template #header>
        <div class="card-head">
          <span>空间对象</span>
        </div>
      </template>

      <el-form class="admin-search" inline @submit.prevent>
        <el-form-item label="对象类型">
          <el-select v-model="filterObjType" clearable filterable placeholder="全部类型" style="width: 220px">
            <el-option
              v-for="t in flatTypes"
              :key="t.objType"
              :label="`${t.categoryName} / ${t.label}`"
              :value="t.objType"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="名称">
          <el-input v-model="filterName" clearable placeholder="按名称筛选" style="width: 200px" @keyup.enter="onSearch" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="onSearch">搜索</el-button>
          <el-button @click="onReset">重置</el-button>
        </el-form-item>
      </el-form>

      <el-table v-loading="spatialLoading" :data="rows" stripe class="mt8">
        <el-table-column prop="id" label="ID" width="80" />
        <el-table-column label="对象类型" min-width="170">
          <template #default="{ row }">
            <span class="typecell">
              <i class="dot" :style="{ background: colorOf(row.objType) || '#c0c4cc' }" />
              {{ labelOf(row.objType) }}
            </span>
          </template>
        </el-table-column>
        <el-table-column prop="name" label="名称" min-width="160" />
        <el-table-column prop="code" label="编码" width="110" />
        <el-table-column prop="description" label="描述" min-width="180" show-overflow-tooltip />
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag size="small" :type="statusTag(row.status)">{{ statusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="version" label="版本" width="70" />
        <el-table-column prop="updatedBy" label="更新人" width="100" />
        <el-table-column prop="updatedAt" label="更新时间" width="170" />
        <template #empty>暂无空间对象</template>
      </el-table>

      <div class="admin-pager">
        <el-pagination
          v-model:current-page="query.pageNum"
          v-model:page-size="query.pageSize"
          :total="total"
          :page-sizes="[10, 20, 50]"
          layout="total, sizes, prev, pager, next"
          @current-change="loadSpatial"
          @size-change="onSearch"
        />
      </div>
    </el-card>
  </div>
</template>

<style scoped>
.gis-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-weight: 600;
}
.stats {
  font-size: 12px;
  font-weight: 400;
  color: var(--el-text-color-secondary);
}
.stats b {
  color: var(--hud-accent);
}
.tall {
  height: 420px;
  overflow: auto;
}
.tnode {
  display: flex;
  align-items: center;
  gap: 8px;
}
.tname {
  font-size: 13px;
}
.ttype {
  font-size: 11px;
  color: var(--hud-muted);
}
.row-head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
}
.pattern-wrap {
  margin-left: auto;
  display: inline-flex;
  align-items: center;
  gap: 8px;
}
.pattern-label {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.cat-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(280px, 1fr));
  gap: 12px;
}
.cat {
  border: 1px solid var(--hud-border);
  border-radius: 8px;
  padding: 12px;
}
.cat-head {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 10px;
}
.cat-icon {
  font-size: 16px;
}
.cat-name {
  font-size: 13px;
  font-weight: 600;
  color: var(--hud-text);
  flex: 1;
}
.cat-types {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}
.tchip {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 3px 8px;
  font-size: 12px;
  color: var(--el-text-color-regular);
  background: var(--hud-panel2);
  border-radius: 12px;
  cursor: pointer;
}
.tchip:hover {
  background: var(--hud-accent-dim);
  color: var(--hud-accent);
}
.tchip b {
  color: var(--hud-accent);
}
.dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  display: inline-block;
}
.typecell {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}
.mt {
  margin-top: 0;
}
.mt8 {
  margin-top: 12px;
}
</style>
