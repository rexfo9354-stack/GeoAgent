<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue';
import { useRoute } from 'vue-router';
import { ElMessage, ElMessageBox } from 'element-plus';
import PageHead from '@/components/PageHead.vue';
import { fetchAnalysisMissions, type AnalysisMissionOption } from '@/api/mag/analysis';
import {
  deleteWaypointPhoto,
  fetchWaypointPhotoBlob,
  fetchWaypointPhotos,
  uploadWaypointPhoto,
  type WaypointPhoto
} from '@/api/mag/waypointPhoto';

const route = useRoute();

const missions = ref<AnalysisMissionOption[]>([]);
const missionsLoading = ref(false);
const missionId = ref<number | undefined>(undefined);
const waypointFilter = ref<number | undefined>(undefined);

const photos = ref<WaypointPhoto[]>([]);
const photosLoading = ref(false);
/** photoId → Object URL（el-image 带 token 请求后转本地 URL） */
const blobUrls = ref<Record<number, string>>({});

const fileList = ref<any[]>([]);
const selectedFile = ref<File | null>(null);
const uploading = ref(false);
const form = reactive({
  waypointIndex: 0,
  deviceId: undefined as number | undefined,
  lon: undefined as number | undefined,
  lat: undefined as number | undefined,
  altitude: undefined as number | undefined,
  capturedAt: '',
  remark: ''
});

const selectedMission = computed(() => missions.value.find((m) => m.id === missionId.value) ?? null);

const groups = computed(() => {
  const order: number[] = [];
  const buckets: Record<number, WaypointPhoto[]> = {};
  for (const photo of photos.value) {
    if (!buckets[photo.waypointIndex]) {
      buckets[photo.waypointIndex] = [];
      order.push(photo.waypointIndex);
    }
    buckets[photo.waypointIndex].push(photo);
  }
  return order.sort((a, b) => a - b).map((index) => ({ index, items: buckets[index] }));
});

const coveredWaypoints = computed(() => new Set(photos.value.map((p) => p.waypointIndex)).size);
const latestCaptured = computed(() => {
  const list = photos.value
    .map((p) => p.capturedAt || p.createdAt || '')
    .filter(Boolean)
    .sort();
  return list.length ? list[list.length - 1].replace('T', ' ') : '—';
});

const stats = computed(() => [
  { label: '照片总数', value: photos.value.length },
  { label: '覆盖航点', value: coveredWaypoints.value },
  { label: '当前任务', value: selectedMission.value?.code || '—' },
  { label: '最近拍摄', value: latestCaptured.value }
]);

const optionLabel = (m: AnalysisMissionOption) =>
  `${m.code}${m.name ? ` · ${m.name}` : ''}（${m.navPointCount} 点）`;

const urlOf = (photo: WaypointPhoto) => blobUrls.value[photo.id] || '';

const previewList = (items: WaypointPhoto[]) =>
  items.map((p) => blobUrls.value[p.id]).filter((url): url is string => !!url);

const fmtSize = (bytes: number) => {
  if (bytes == null) return '—';
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / 1024 / 1024).toFixed(2)} MB`;
};

function revokeAll() {
  Object.values(blobUrls.value).forEach((url) => URL.revokeObjectURL(url));
  blobUrls.value = {};
}

async function loadBlobs() {
  const list = photos.value.slice(0, 120);
  for (let i = 0; i < list.length; i += 6) {
    await Promise.allSettled(
      list.slice(i, i + 6).map(async (photo) => {
        try {
          const blob = await fetchWaypointPhotoBlob(photo.id);
          blobUrls.value = { ...blobUrls.value, [photo.id]: URL.createObjectURL(blob) };
        } catch {
          /* 单张失败不影响其它照片 */
        }
      })
    );
  }
  if (photos.value.length > list.length) {
    ElMessage.info(`仅加载前 ${list.length} 张预览，其余请缩小航点范围查看`);
  }
}

async function loadMissions() {
  missionsLoading.value = true;
  try {
    const res = await fetchAnalysisMissions({ limit: 200 });
    missions.value = res.data?.missions ?? [];
    const fromQuery = Number(route.query.missionId);
    if (fromQuery && missions.value.some((m) => m.id === fromQuery)) {
      missionId.value = fromQuery;
    } else if (!missionId.value) {
      missionId.value = (
        missions.value.find((m) => m.navPointCount > 0) ?? missions.value[0]
      )?.id;
    }
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '加载任务列表失败');
  } finally {
    missionsLoading.value = false;
  }
}

async function loadPhotos() {
  revokeAll();
  if (!missionId.value) {
    photos.value = [];
    return;
  }
  photosLoading.value = true;
  try {
    const res = await fetchWaypointPhotos({
      missionId: missionId.value,
      waypointIndex: waypointFilter.value ?? undefined
    });
    photos.value = res.data ?? [];
    await loadBlobs();
  } catch (e) {
    photos.value = [];
    ElMessage.error(e instanceof Error ? e.message : '加载航点照片失败');
  } finally {
    photosLoading.value = false;
  }
}

function onFileChange(file: any) {
  selectedFile.value = (file?.raw as File) ?? null;
}

function onExceed() {
  ElMessage.warning('一次仅上传一张照片');
}

function resetForm() {
  fileList.value = [];
  selectedFile.value = null;
  form.remark = '';
  form.capturedAt = '';
  form.lon = undefined;
  form.lat = undefined;
  form.altitude = undefined;
}

async function submitUpload() {
  if (!missionId.value) {
    ElMessage.warning('请先选择飞行任务');
    return;
  }
  if (!selectedFile.value) {
    ElMessage.warning('请选择要上传的照片');
    return;
  }
  if (form.lon != null && (form.lon < -180 || form.lon > 180)) {
    ElMessage.warning('经度范围 -180 ~ 180');
    return;
  }
  if (form.lat != null && (form.lat < -90 || form.lat > 90)) {
    ElMessage.warning('纬度范围 -90 ~ 90');
    return;
  }
  uploading.value = true;
  try {
    await uploadWaypointPhoto(selectedFile.value, {
      missionId: missionId.value,
      waypointIndex: form.waypointIndex,
      deviceId: form.deviceId,
      lon: form.lon,
      lat: form.lat,
      altitude: form.altitude,
      capturedAt: form.capturedAt || null,
      remark: form.remark || null
    });
    ElMessage.success('照片已上传');
    resetForm();
    await loadPhotos();
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '上传失败');
  } finally {
    uploading.value = false;
  }
}

async function removePhoto(photo: WaypointPhoto) {
  try {
    await ElMessageBox.confirm(`确认删除「${photo.fileName}」？磁盘文件将一并删除。`, '删除照片', {
      type: 'warning'
    });
  } catch {
    return;
  }
  try {
    await deleteWaypointPhoto(photo.id);
    ElMessage.success('已删除');
    await loadPhotos();
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '删除失败');
  }
}

watch(missionId, () => {
  waypointFilter.value = undefined;
  loadPhotos();
});

watch(waypointFilter, () => loadPhotos());

onMounted(async () => {
  await loadMissions();
  await loadPhotos();
});

onBeforeUnmount(revokeAll);
</script>

<template>
  <div class="admin-page">
    <PageHead :stats="stats">
      <template #actions>
        <el-button :loading="missionsLoading" @click="loadMissions">刷新任务</el-button>
        <el-button type="primary" :loading="photosLoading" @click="loadPhotos">刷新照片</el-button>
      </template>
    </PageHead>

    <el-card shadow="never">
      <el-form inline @submit.prevent>
        <el-form-item label="飞行任务">
          <el-select
            v-model="missionId"
            filterable
            placeholder="选择任务"
            style="width: 340px"
            :loading="missionsLoading"
          >
            <el-option v-for="m in missions" :key="m.id" :label="optionLabel(m)" :value="m.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="航点序号">
          <el-input-number
            v-model="waypointFilter"
            :min="0"
            :step="1"
            controls-position="right"
            placeholder="全部"
            style="width: 120px"
          />
        </el-form-item>
        <el-form-item v-if="selectedMission">
          <el-tag size="small" effect="plain">{{ selectedMission.missionType }}</el-tag>
          <el-tag v-if="selectedMission.status" size="small" effect="plain" style="margin-left: 6px">
            {{ selectedMission.status }}
          </el-tag>
        </el-form-item>
      </el-form>
    </el-card>

    <el-card shadow="never" style="margin-top: 12px">
      <template #header>
        <div class="admin-card-head">
          <span>上传照片</span>
          <span class="summary">支持 JPEG / PNG / WEBP / GIF，单张 ≤ 15MB</span>
        </div>
      </template>
      <el-form label-width="86px">
        <el-row :gutter="12">
          <el-col :span="8">
            <el-form-item label="航点序号">
              <el-input-number v-model="form.waypointIndex" :min="0" :step="1" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="拍摄时间">
              <el-date-picker
                v-model="form.capturedAt"
                type="datetime"
                value-format="YYYY-MM-DD HH:mm:ss"
                placeholder="选填"
                style="width: 100%"
              />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="设备 ID">
              <el-input-number v-model="form.deviceId" :min="0" controls-position="right" placeholder="选填" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="经度">
              <el-input-number v-model="form.lon" :precision="6" :step="0.0001" controls-position="right" placeholder="选填" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="纬度">
              <el-input-number v-model="form.lat" :precision="6" :step="0.0001" controls-position="right" placeholder="选填" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="高度 (m)">
              <el-input-number v-model="form.altitude" :precision="2" :step="1" controls-position="right" placeholder="选填" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="照片">
              <el-upload
                v-model:file-list="fileList"
                :auto-upload="false"
                :limit="1"
                accept="image/jpeg,image/png,image/webp,image/gif"
                :on-change="onFileChange"
                :on-exceed="onExceed"
              >
                <el-button>选择图片</el-button>
              </el-upload>
            </el-form-item>
          </el-col>
          <el-col :span="16">
            <el-form-item label="备注">
              <el-input v-model="form.remark" maxlength="255" show-word-limit placeholder="现场情况、异常说明等（选填）" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item>
          <el-button type="primary" :loading="uploading" @click="submitUpload">上传</el-button>
          <el-button @click="resetForm">清空</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <el-card shadow="never" style="margin-top: 12px" v-loading="photosLoading">
      <template #header>
        <div class="admin-card-head">
          <span>照片图集</span>
          <span class="summary">{{ photos.length }} 张 · {{ groups.length }} 个航点</span>
        </div>
      </template>
      <template v-if="groups.length">
        <section v-for="group in groups" :key="group.index" class="wp-group">
          <div class="wp-group-head">
            <span class="wp-badge">航点 #{{ group.index }}</span>
            <span class="summary">{{ group.items.length }} 张</span>
          </div>
          <div class="wp-grid">
            <div v-for="photo in group.items" :key="photo.id" class="wp-item">
              <el-image
                v-if="urlOf(photo)"
                :src="urlOf(photo)"
                :preview-src-list="previewList(group.items)"
                fit="cover"
                preview-teleported
                class="wp-img"
              />
              <div v-else class="wp-img wp-img-empty">预览加载中</div>
              <div class="wp-meta">
                <div class="wp-name" :title="photo.fileName">{{ photo.fileName }}</div>
                <div class="wp-sub">
                  {{ fmtSize(photo.fileSize) }}
                  <template v-if="photo.capturedAt"> · {{ photo.capturedAt.replace('T', ' ') }}</template>
                </div>
                <div class="wp-sub" v-if="photo.lon != null && photo.lat != null">
                  {{ photo.lon }}, {{ photo.lat }}
                  <template v-if="photo.altitude != null"> · {{ photo.altitude }} m</template>
                </div>
                <div class="wp-sub" v-if="photo.remark">{{ photo.remark }}</div>
                <div class="wp-actions">
                  <span class="wp-sub">{{ photo.createdBy || '—' }} · {{ (photo.createdAt || '').replace('T', ' ') }}</span>
                  <el-button link type="danger" size="small" @click="removePhoto(photo)">删除</el-button>
                </div>
              </div>
            </div>
          </div>
        </section>
      </template>
      <el-empty v-else description="该任务暂无航点照片，可在上方上传" :image-size="80" />
    </el-card>
  </div>
</template>

<style scoped>
.summary {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.wp-group {
  margin-bottom: 18px;
}
.wp-group-head {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 10px;
}
.wp-badge {
  font-size: 12px;
  padding: 2px 8px;
  border-radius: 10px;
  color: var(--hud-accent);
  border: 1px solid var(--hud-border);
  background: var(--hud-panel);
  font-family: var(--hud-mono);
}
.wp-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(190px, 1fr));
  gap: 12px;
}
.wp-item {
  display: flex;
  flex-direction: column;
  border: 1px solid var(--hud-border);
  border-radius: 8px;
  overflow: hidden;
  background: var(--hud-panel);
}
.wp-img {
  width: 100%;
  height: 130px;
  display: block;
}
.wp-img-empty {
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
  color: var(--hud-muted);
}
.wp-meta {
  padding: 8px 10px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.wp-name {
  font-size: 12px;
  color: var(--hud-text);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.wp-sub {
  font-size: 11px;
  color: var(--hud-muted);
  word-break: break-all;
}
.wp-actions {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-top: 2px;
}
</style>
