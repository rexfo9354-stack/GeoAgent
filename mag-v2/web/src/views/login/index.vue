<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { useUserStore } from '@/store/user';
import { useAccess } from '@/composables/useAccess';
import { fetchLoginTenants, type TenantLoginOption } from '@/api/system/tenant';

const router = useRouter();
const route = useRoute();
const userStore = useUserStore();
const access = useAccess();
const loading = ref(false);
const tenants = ref<TenantLoginOption[]>([]);

const form = reactive({
  tenantId: 1 as number | undefined,
  username: 'admin',
  password: 'admin123'
});

onMounted(async () => {
  try {
    const res = await fetchLoginTenants();
    tenants.value = res.data ?? [];
    if (tenants.value.length && !tenants.value.some((t) => t.id === form.tenantId)) {
      form.tenantId = tenants.value[0].id;
    }
  } catch {
    tenants.value = [{ id: 1, tenantCode: 'default', tenantName: '默认租户' }];
  }
});

async function onSubmit() {
  loading.value = true;
  try {
    await userStore.login({ ...form });
    const requested = route.query.redirect as string | undefined;
    const target =
      requested && access.isPathAllowed(requested)
        ? requested
        : access.firstAllowedPath();
    router.replace(target ?? '/403');
  } finally {
    loading.value = false;
  }
}
</script>

<template>
  <div class="login-wrap">
    <el-card class="login-card">
      <h2>地磁导航平台</h2>
      <p class="sub">mag-web · mag-v2 后端</p>
      <el-form label-width="72px" @submit.prevent="onSubmit">
        <el-form-item v-if="tenants.length > 1" label="租户">
          <el-select v-model="form.tenantId" style="width: 100%">
            <el-option
              v-for="t in tenants"
              :key="t.id"
              :label="t.tenantName"
              :value="t.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="账号">
          <el-input v-model="form.username" autocomplete="username" />
        </el-form-item>
        <el-form-item label="密码">
          <el-input v-model="form.password" type="password" show-password autocomplete="current-password" />
        </el-form-item>
        <el-button type="primary" native-type="submit" :loading="loading" style="width: 100%">登录</el-button>
      </el-form>
    </el-card>
  </div>
</template>

<style scoped>
.login-wrap {
  min-height: 100vh;
  display: grid;
  place-items: center;
  background-color: var(--hud-bg, #060a0f);
  background-image:
    linear-gradient(var(--hud-grid, rgba(0, 212, 255, 0.035)) 1px, transparent 1px),
    linear-gradient(90deg, var(--hud-grid, rgba(0, 212, 255, 0.035)) 1px, transparent 1px);
  background-size: 32px 32px;
}
.login-card {
  width: 400px;
  border-left: 3px solid var(--hud-accent, #00d4ff);
}
.login-card :deep(h2) {
  margin: 0;
  font-family: var(--hud-mono, monospace);
  letter-spacing: 0.5px;
}
.sub {
  color: var(--hud-muted);
  margin-top: -8px;
  margin-bottom: 20px;
}
</style>
