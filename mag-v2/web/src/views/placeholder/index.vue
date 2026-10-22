<script setup lang="ts">
import { computed } from 'vue';
import { useRoute } from 'vue-router';

const route = useRoute();
const title = computed(() => route.meta.title as string);
</script>

<template>
  <el-card>
    <template #header>{{ title }}</template>
    <p>本页尚未在 mag-web 内实现（原 plus-ui 页面已随旧前端退役归档）。</p>
    <p>后端需先完成对应域 API（见《接口清单》迁移状态）。</p>
  </el-card>
</template>
