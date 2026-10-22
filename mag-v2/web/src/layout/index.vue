<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { navGroups } from '@/config/prototype-nav';
import { adminNavGroups } from '@/config/admin-nav';
import { useUserStore } from '@/store/user';
import { useAccess } from '@/composables/useAccess';
import { fetchLoginTenants, switchTenant, type TenantLoginOption } from '@/api/system/tenant';
import { toastErr, toastOk } from '@/utils/admin';

const route = useRoute();
const router = useRouter();
const userStore = useUserStore();
const access = useAccess();
const tenantOptions = ref<TenantLoginOption[]>([]);
const switching = ref(false);

onMounted(async () => {
  if (!userStore.superAdmin) return;
  try {
    const res = await fetchLoginTenants();
    tenantOptions.value = res.data ?? [];
  } catch {
    tenantOptions.value = [];
  }
});

async function onTenantChange(tenantId: number) {
  if (switching.value || tenantId === userStore.me?.tenantId) return;
  switching.value = true;
  try {
    await switchTenant(tenantId);
    await userStore.loadMe();
    toastOk('已切换租户');
    window.location.reload();
  } catch (e) {
    toastErr(e);
  } finally {
    switching.value = false;
  }
}

/** 侧栏按 RBAC 过滤：业务页按后端菜单授权，管理页按权限点 */
const groups = computed(() =>
  navGroups()
    .map((g) => ({ ...g, items: g.items.filter((item) => access.canSeeBusiness(item.path)) }))
    .filter((g) => g.items.length > 0)
);
const adminGroups = computed(() =>
  adminNavGroups()
    .map((g) => ({ ...g, items: g.items.filter((item) => access.canSeeAdmin(item)) }))
    .filter((g) => g.items.length > 0)
);
const active = computed(() => route.path);

async function onLogout() {
  await userStore.logout();
  router.push('/login');
}
</script>

<template>
  <el-container class="layout">
    <el-aside width="220px" class="aside">
      <div class="brand">
        <h1>地磁导航平台</h1>
        <p>Magnetic Navigation Console</p>
      </div>
      <el-scrollbar>
        <template v-for="g in groups" :key="g.key">
          <div class="group-title">{{ g.title }}</div>
          <el-menu :default-active="active" router>
            <el-menu-item v-for="item in g.items" :key="item.path" :index="`/pp/${item.path}`">
              {{ item.title }}
            </el-menu-item>
          </el-menu>
        </template>

        <template v-if="adminGroups.length">
          <div class="divider" />
          <template v-for="g in adminGroups" :key="g.key">
            <div class="group-title">{{ g.title }}</div>
            <el-menu :default-active="active" router>
              <el-menu-item v-for="item in g.items" :key="item.path" :index="item.path">
                {{ item.title }}
              </el-menu-item>
            </el-menu>
          </template>
        </template>
      </el-scrollbar>
    </el-aside>
    <el-container>
      <el-header class="header" height="48px">
        <span class="header-title">{{ route.meta.title || 'mag-web' }}</span>
        <div class="user">
          <span v-if="userStore.me?.tenantName" class="tenant-tag">{{ userStore.me.tenantName }}</span>
          <el-select
            v-if="userStore.superAdmin && tenantOptions.length > 1"
            :model-value="userStore.me?.tenantId"
            size="small"
            class="tenant-select"
            :disabled="switching"
            @change="onTenantChange"
          >
            <el-option v-for="t in tenantOptions" :key="t.id" :label="t.tenantName" :value="t.id" />
          </el-select>
          <span class="user-name">{{ userStore.me?.nickName || userStore.me?.userName || '用户' }}</span>
          <el-button link type="primary" @click="onLogout">退出</el-button>
        </div>
      </el-header>
      <el-main class="main">
        <router-view />
      </el-main>
    </el-container>
  </el-container>
</template>

<style scoped>
.layout {
  height: 100vh;
}
.aside {
  background: var(--hud-panel, #0c1018);
  border-right: 1px solid var(--hud-border, #1e3a5f);
  color: var(--hud-text, var(--hud-accent-dim));
  display: flex;
  flex-direction: column;
}
.brand {
  padding: 14px 16px;
  border-bottom: 1px solid var(--hud-border, #1e3a5f);
  border-left: 3px solid var(--hud-accent, #00d4ff);
  background: linear-gradient(90deg, var(--hud-accent-dim, rgba(0, 212, 255, 0.12)), transparent);
}
.brand h1 {
  margin: 0;
  font-size: 13px;
  font-weight: 700;
  letter-spacing: 0.5px;
  text-transform: uppercase;
  font-family: var(--hud-mono, monospace);
  color: var(--hud-text, var(--hud-accent-dim));
}
.brand p {
  margin: 2px 0 0;
  font-size: 10px;
  letter-spacing: 0.3px;
  color: var(--hud-muted, #6b8299);
  font-family: var(--hud-mono, monospace);
}
.group-title {
  padding: 12px 16px 4px;
  font-size: 10px;
  text-transform: uppercase;
  letter-spacing: 0.8px;
  color: var(--hud-muted, #6b8299);
}
.divider {
  height: 1px;
  margin: 12px 16px;
  background: var(--hud-border, #1e3a5f);
}
.aside :deep(.el-menu) {
  border-right: none;
  background: transparent;
  --el-menu-bg-color: transparent;
  --el-menu-text-color: var(--hud-muted, #6b8299);
  --el-menu-active-color: var(--hud-accent, #00d4ff);
  --el-menu-hover-bg-color: var(--hud-panel2, #111820);
  --el-menu-item-height: 38px;
}
.aside :deep(.el-menu-item) {
  color: var(--hud-muted, #6b8299);
  font-size: 13px;
  border-left: 3px solid transparent;
}
.aside :deep(.el-menu-item:hover) {
  color: var(--hud-text, var(--hud-accent-dim));
  background: var(--hud-panel2, #111820);
}
.aside :deep(.el-menu-item.is-active) {
  color: var(--hud-accent, #00d4ff);
  background: var(--hud-panel2, #111820);
  border-left-color: var(--hud-accent, #00d4ff);
}
.header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  background: var(--hud-panel, #0c1018);
  border-bottom: 1px solid var(--hud-border, #1e3a5f);
  box-shadow: 0 1px 0 rgba(0, 212, 255, 0.08);
  padding: 0 16px;
  position: relative;
}
.header::after {
  content: '';
  position: absolute;
  bottom: 0;
  left: 0;
  right: 0;
  height: 1px;
  background: linear-gradient(90deg, var(--hud-accent, #00d4ff), transparent 60%);
}
.header-title {
  font-size: 14px;
  font-weight: 600;
  letter-spacing: 0.4px;
  color: var(--hud-text, var(--hud-accent-dim));
}
.user {
  display: flex;
  gap: 12px;
  align-items: center;
  font-size: 12px;
  color: var(--hud-muted, #6b8299);
}
.tenant-tag {
  padding: 1px 8px;
  border: 1px solid var(--hud-border, #1e3a5f);
  color: var(--hud-accent, #00d4ff);
  font-size: 11px;
}
.tenant-select {
  width: 140px;
}
.user-name {
  color: var(--hud-text, var(--hud-accent-dim));
}
.main {
  background: var(--hud-bg, #060a0f);
  padding: 16px 20px;
  overflow: auto;
}
</style>
