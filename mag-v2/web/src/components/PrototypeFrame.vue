<script setup lang="ts">
import { computed } from 'vue';

/**
 * 原型桥接帧：以 iframe 承载仓库内自持的 `public/pp` 原型（随 mag-web 一同构建）。
 * 与 views/tasks 的承载方式一致；hash 路径与 public/pp/fe-runtime.js 的 VIEW_HASH_MAP 对齐。
 */
const VIEW_HASH_MAP: Record<string, string> = {
  gis: '/gis',
  'gis-type-catalog': '/gis/type/catalog',
  'mission-plan': '/mission/plan',
  data: '/data/list',
  curves: '/curves',
  'mag-production': '/production',
  algo: '/algo',
  python: '/python',
  replay: '/replay',
  gateway: '/gateway',
  api: '/api',
  ops: '/ops',
  gaps: '/gaps'
};

const props = withDefaults(
  defineProps<{
    /** 原型视图 id（见 prototype-nav / VIEW_HASH_MAP） */
    view: string;
    title?: string;
  }>(),
  { title: '' }
);

const hashPath = computed(() => VIEW_HASH_MAP[props.view] ?? `/${props.view}`);

/** cacheBust 在实例创建时固定，配合 iframe 重载 */
const cacheBust = Date.now();
const frameSrc = computed(
  () => `/pp/index.html?embed=1&v=${cacheBust}#${hashPath.value}`
);
</script>

<template>
  <iframe
    class="pp-frame"
    :src="frameSrc"
    :title="props.title || props.view"
  />
</template>

<style scoped>
.pp-frame {
  width: 100%;
  height: calc(100vh - 120px);
  min-height: 640px;
  border: 0;
  border-radius: 8px;
  background: #0d1117;
}
</style>
