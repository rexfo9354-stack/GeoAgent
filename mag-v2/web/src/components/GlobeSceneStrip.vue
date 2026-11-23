<script setup lang="ts">
import { computed, ref } from 'vue';
import type { SceneFacts } from '@/utils/globeBindings';

const props = defineProps<{ facts: SceneFacts }>();
const open = ref(false);

const summary = computed(() => {
  const bits = [props.facts.product, props.facts.coverage, props.facts.kp].filter(
    (text) => text && text !== '—' && text !== '-'
  );
  return bits.slice(0, 2).join(' · ') || '暂无场景摘要';
});
</script>

<template>
  <aside class="scene-strip" :class="{ open }">
    <button type="button" class="strip-toggle" @click="open = !open">
      <span class="k">场景</span>
      <span class="v">{{ open ? '场景信息' : summary }}</span>
      <span class="caret">{{ open ? '收起' : '详情' }}</span>
    </button>
    <p v-if="open && facts.kpStorm" class="storm">{{ facts.kp }}</p>
    <dl v-show="open">
      <div><dt>磁图</dt><dd>{{ facts.product }}</dd></div>
      <div><dt>不确定度</dt><dd>{{ facts.uncertainty }}</dd></div>
      <div><dt>漂移</dt><dd>{{ facts.drift }}</dd></div>
      <div><dt>坐标</dt><dd>{{ facts.frames }}</dd></div>
      <div><dt>标定</dt><dd>{{ facts.calib }}</dd></div>
      <div><dt>场</dt><dd>{{ facts.field }}</dd></div>
      <div><dt>空间天气</dt><dd>{{ facts.kp }}</dd></div>
      <div><dt>覆盖</dt><dd>{{ facts.coverage }}</dd></div>
      <div><dt>定位</dt><dd>{{ facts.fix }}</dd></div>
      <div><dt>范围</dt><dd>{{ facts.scope }}</dd></div>
      <div><dt>孪生</dt><dd>{{ facts.twin }}</dd></div>
    </dl>
  </aside>
</template>

<style scoped>
.scene-strip {
  width: min(320px, 46%);
  max-height: 38vh;
  overflow: auto;
  background: rgba(13, 17, 23, 0.88);
  border: 1px solid rgba(255, 255, 255, 0.14);
  color: #e6edf3;
  font-size: 12px;
  line-height: 1.4;
}
.scene-strip.open {
  width: min(420px, 70%);
}
.strip-toggle {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
  padding: 6px 10px;
  border: 0;
  background: transparent;
  color: inherit;
  text-align: left;
  cursor: pointer;
}
.strip-toggle .k {
  flex: none;
  color: #8b949e;
}
.strip-toggle .v {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.strip-toggle .caret {
  flex: none;
  color: #58a6ff;
}
dl {
  margin: 0;
  padding: 0 10px 8px;
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 2px 12px;
}
.storm {
  margin: 0 10px 6px;
  color: #d29922;
}
dl div {
  display: grid;
  grid-template-columns: 64px 1fr;
  gap: 8px;
  margin: 0;
}
dt {
  color: #8b949e;
}
dd {
  margin: 0;
}
</style>
