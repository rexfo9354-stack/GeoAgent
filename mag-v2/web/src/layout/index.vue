<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { navGroups, systemMenuGroups } from '@/config/prototype-nav';
import { adminNavGroups } from '@/config/admin-nav';
import { useUserStore } from '@/store/user';
import { useAccess } from '@/composables/useAccess';
import { fetchLoginTenants, switchTenant, type TenantLoginOption } from '@/api/system/tenant';
import { difyLogout, difySso } from '@/api/mag/dify';
import { toastErr, toastOk } from '@/utils/admin';
import DutyChat from '@/components/DutyChat.vue';
import SideNav from '@/components/SideNav.vue';

const route = useRoute();
const router = useRouter();
const userStore = useUserStore();
const access = useAccess();
const tenantOptions = ref<TenantLoginOption[]>([]);
const switching = ref(false);
const sysMenuOpen = ref(false);
const sysMenuRef = ref<{ hide: () => void } | null>(null);

/** 一组菜单拆成左右两列，一行两个：左列前半，右列后半 */
function columnOf<T>(items: T[], col: 0 | 1): T[] {
  const mid = Math.ceil(items.length / 2);
  return col === 0 ? items.slice(0, mid) : items.slice(mid);
}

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
    try {
      await difyLogout();
    } catch {
      /* 无 Dify 会话时忽略 */
    }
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

/** 六类账户快速切换（docs/ACCOUNT_DESIGN.md）：人工账户可点切，机器账户仅展示 */
interface DemoAccount {
  key: string;
  label: string;
  desc: string;
  username?: string;
  password?: string;
  tenantId?: number;
  machine?: boolean;
}
const demoAccounts: DemoAccount[] = [
  { key: 'superadmin', label: '超级管理员', desc: 'superadmin · 全部数据 · 可跨租户', username: 'admin', password: 'admin123', tenantId: 1 },
  { key: 'tenant_admin', label: '租户管理员', desc: 'tenant_admin · 锁定本租户', username: 'tenantb', password: '666666', tenantId: 2 },
  { key: 'dept', label: '部门级用户', desc: 'test1 档 · 本部门及以下', username: 'test', password: '666666', tenantId: 1 },
  { key: 'self', label: '本人级用户', desc: 'test2 档 · 仅本人', username: 'test1', password: '666666', tenantId: 1 },
  { key: 'api', label: 'API 客户端', desc: '机器账户 · OpenAPI 签名通道', machine: true },
  { key: 'device', label: '设备账户', desc: '机器账户 · 证书 + MQTT 接入', machine: true }
];
const switchingAccount = ref<string | null>(null);

async function onAccountPick(acc: DemoAccount) {
  if (acc.machine || switching.value || switchingAccount.value) return;
  if (acc.username === userStore.me?.userName) return;
  switchingAccount.value = acc.key;
  try {
    try {
      await difyLogout();
    } catch {
      /* 无 Dify 会话时忽略 */
    }
    await userStore.login({ username: acc.username!, password: acc.password!, tenantId: acc.tenantId });
    toastOk(`已切换为${acc.label}（${acc.username}）`);
    window.location.reload();
  } catch (e) {
    toastErr(e);
  } finally {
    switchingAccount.value = null;
  }
}

async function openDifyConsole() {
  try {
    const res = await difySso();
    const url = res.data?.redirect || 'http://127.0.0.1:3080/apps';
    window.location.href = url;
  } catch (e) {
    toastErr(e);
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
const systemGroups = computed(() =>
  systemMenuGroups()
    .map((g) => ({ ...g, items: g.items.filter((item) => access.canSeeBusiness(item.path)) }))
    .filter((g) => g.items.length > 0)
);
/** 系统管理固定在系统菜单最上方，其余管理分组仍跟在业务分组后面 */
const adminLead = computed(() => adminGroups.value.filter((g) => g.key === 'sys'));
const adminRest = computed(() => adminGroups.value.filter((g) => g.key !== 'sys'));
const showSysMenu = computed(() => adminGroups.value.length > 0 || systemGroups.value.length > 0);
const active = computed(() => route.path);

watch(active, () => {
  sysMenuOpen.value = false;
  sysMenuRef.value?.hide();
});

function onSideExternal(path: string) {
  if (path === 'dify') void openDifyConsole();
}

async function onLogout() {
  await userStore.logout();
  router.push('/login');
}
</script>

<template>
  <el-container class="layout">
    <el-aside width="232px" class="aside">
      <div class="aside-frame" aria-hidden="true" />
      <div class="brand">
        <h1>地磁导航平台</h1>
        <p>Magnetic Navigation Console</p>
      </div>
      <el-scrollbar class="aside-scroll">
        <SideNav :groups="groups" @open-external="onSideExternal" />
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
          <el-popover
            v-if="showSysMenu"
            ref="sysMenuRef"
            trigger="click"
            placement="bottom-start"
            :width="320"
            :show-arrow="false"
            popper-class="sys-menu-pop"
            @after-enter="sysMenuOpen = true"
            @after-leave="sysMenuOpen = false"
          >
            <template #reference>
              <button type="button" class="sys-menu-btn" :class="{ open: sysMenuOpen }">系统菜单</button>
            </template>
            <div class="sys-panel">
              <section v-for="g in adminLead" :key="g.key" class="sys-group">
                <div class="sys-group-title">{{ g.title }}</div>
                <div class="sys-cols">
                  <div class="sys-col">
                    <router-link
                      v-for="item in columnOf(g.items, 0)"
                      :key="item.path"
                      :to="item.path"
                      class="sys-item"
                      :class="{ active: active === item.path }"
                    >
                      {{ item.title }}
                    </router-link>
                  </div>
                  <div v-if="columnOf(g.items, 1).length" class="sys-col">
                    <router-link
                      v-for="item in columnOf(g.items, 1)"
                      :key="item.path"
                      :to="item.path"
                      class="sys-item"
                      :class="{ active: active === item.path }"
                    >
                      {{ item.title }}
                    </router-link>
                  </div>
                </div>
              </section>
              <section v-for="g in systemGroups" :key="g.key" class="sys-group">
                <div class="sys-group-title">{{ g.title }}</div>
                <div class="sys-cols">
                  <div class="sys-col">
                    <template v-for="item in columnOf(g.items, 0)" :key="item.path">
                      <a v-if="item.path === 'dify'" href="#" class="sys-item" @click.prevent="openDifyConsole">{{ item.title }}</a>
                      <router-link
                        v-else
                        :to="`/pp/${item.path}`"
                        class="sys-item"
                        :class="{ active: active === `/pp/${item.path}` }"
                      >
                        {{ item.title }}
                      </router-link>
                    </template>
                  </div>
                  <div v-if="columnOf(g.items, 1).length" class="sys-col">
                    <template v-for="item in columnOf(g.items, 1)" :key="item.path">
                      <a v-if="item.path === 'dify'" href="#" class="sys-item" @click.prevent="openDifyConsole">{{ item.title }}</a>
                      <router-link
                        v-else
                        :to="`/pp/${item.path}`"
                        class="sys-item"
                        :class="{ active: active === `/pp/${item.path}` }"
                      >
                        {{ item.title }}
                      </router-link>
                    </template>
                  </div>
                </div>
              </section>
              <section v-for="g in adminRest" :key="g.key" class="sys-group">
                <div class="sys-group-title">{{ g.title }}</div>
                <div class="sys-cols">
                  <div class="sys-col">
                    <router-link
                      v-for="item in columnOf(g.items, 0)"
                      :key="item.path"
                      :to="item.path"
                      class="sys-item"
                      :class="{ active: active === item.path }"
                    >
                      {{ item.title }}
                    </router-link>
                  </div>
                  <div v-if="columnOf(g.items, 1).length" class="sys-col">
                    <router-link
                      v-for="item in columnOf(g.items, 1)"
                      :key="item.path"
                      :to="item.path"
                      class="sys-item"
                      :class="{ active: active === item.path }"
                    >
                      {{ item.title }}
                    </router-link>
                  </div>
                </div>
              </section>
            </div>
          </el-popover>
          <el-dropdown
            trigger="click"
            class="account-switch"
            :disabled="switching"
            @command="onAccountPick"
          >
            <button type="button" class="account-switch-btn">
              切换账户<span v-if="switchingAccount">…</span>
            </button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item
                  v-for="acc in demoAccounts"
                  :key="acc.key"
                  :command="acc"
                  :disabled="!!acc.machine || acc.username === userStore.me?.userName || switchingAccount !== null"
                  :title="acc.machine ? '机器账户无页面会话：API 客户端走 OpenAPI 签名，设备账户走证书+MQTT' : undefined"
                >
                  <div class="acc-item">
                    <span class="acc-label">
                      {{ acc.label }}
                      <el-tag v-if="acc.username === userStore.me?.userName" size="small" type="success">当前</el-tag>
                      <el-tag v-else-if="acc.machine" size="small" type="info">机器</el-tag>
                    </span>
                    <span class="acc-desc">{{ acc.desc }}</span>
                  </div>
                </el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
          <span class="user-name">{{ userStore.me?.nickName || userStore.me?.userName || '用户' }}</span>
          <el-button link type="primary" @click="onLogout">退出</el-button>
        </div>
      </el-header>
      <el-main class="main">
        <router-view />
      </el-main>
    </el-container>
    <!-- gis-map 使用页面级「智航对话」，避免双 FAB -->
    <DutyChat v-if="!active.includes('/pp/gis-map')" />
  </el-container>
</template>

<style scoped>
.layout {
  height: 100vh;
}
.aside {
  position: relative;
  background:
    linear-gradient(rgba(0, 212, 255, 0.035) 1px, transparent 1px),
    linear-gradient(90deg, rgba(0, 212, 255, 0.035) 1px, transparent 1px),
    var(--hud-panel, #0c1018);
  background-size: 18px 18px, 18px 18px, auto;
  border-right: 1px solid rgba(0, 212, 255, 0.35);
  color: var(--hud-text, var(--hud-accent-dim));
  display: flex;
  flex-direction: column;
  box-shadow: inset -1px 0 0 rgba(0, 212, 255, 0.12);
}
.aside-frame {
  pointer-events: none;
  position: absolute;
  inset: 6px 6px 6px 6px;
  border: 1px solid rgba(0, 212, 255, 0.28);
  z-index: 1;
}
.aside-frame::before,
.aside-frame::after {
  content: '';
  position: absolute;
  width: 14px;
  height: 14px;
  border-color: var(--hud-accent, #00d4ff);
  border-style: solid;
}
.aside-frame::before {
  top: -1px;
  right: -1px;
  border-width: 2px 2px 0 0;
}
.aside-frame::after {
  bottom: -1px;
  left: -1px;
  border-width: 0 0 2px 2px;
}
.brand {
  position: relative;
  z-index: 2;
  margin: 10px 10px 0;
  padding: 12px 12px 10px;
  border: 1px solid rgba(0, 212, 255, 0.22);
  border-left: 3px solid var(--hud-accent, #00d4ff);
  background: linear-gradient(90deg, rgba(0, 212, 255, 0.14), transparent 70%);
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
.aside-scroll {
  position: relative;
  z-index: 2;
  flex: 1;
  min-height: 0;
  margin: 4px 4px 8px;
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

.account-switch-btn {
  border: 1px solid var(--el-border-color);
  background: transparent;
  color: var(--el-text-color-regular);
  border-radius: 4px;
  font-size: 12px;
  padding: 4px 10px;
  cursor: pointer;
}
.account-switch-btn:hover {
  color: var(--el-color-primary);
  border-color: var(--el-color-primary);
}
.acc-item {
  display: flex;
  flex-direction: column;
  line-height: 1.4;
  padding: 2px 0;
  min-width: 220px;
}
.acc-label {
  font-weight: 600;
  display: flex;
  align-items: center;
  gap: 6px;
}
.acc-desc {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.user-name {
  color: var(--hud-text, var(--hud-accent-dim));
}
.sys-menu-btn {
  height: 24px;
  padding: 0 10px;
  border: 1px solid var(--hud-border, #1e3a5f);
  background: transparent;
  color: var(--hud-text, #e8f0fe);
  font-size: 12px;
  font-family: inherit;
  line-height: 22px;
  cursor: pointer;
}
.sys-menu-btn:hover,
.sys-menu-btn.open {
  color: var(--hud-accent, #00d4ff);
  background: var(--hud-panel2, #111820);
}
.sys-panel {
  max-height: min(70vh, 640px);
  overflow: auto;
}
.sys-group + .sys-group {
  margin-top: 16px;
}
.sys-group-title {
  margin-bottom: 8px;
  color: var(--hud-text, #e8f0fe);
  font-size: 14px;
  font-weight: 600;
  line-height: 1.4;
}
.sys-cols {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
}
.sys-col {
  display: flex;
  flex-direction: column;
  background: #0a1018;
  border: 1px solid rgba(30, 58, 95, 0.85);
}
.sys-item {
  display: block;
  padding: 8px 12px;
  color: #8aa4bb;
  font-size: 13px;
  line-height: 1.4;
  text-decoration: none;
}
.sys-item:hover {
  color: var(--hud-text, #e8f0fe);
  background: rgba(0, 212, 255, 0.06);
}
.sys-item.active {
  color: var(--hud-accent, #00d4ff);
  background: #101820;
}
.main {
  background: var(--hud-bg, #060a0f);
  padding: 16px 20px;
  overflow: auto;
}
</style>

<style>
.sys-menu-pop.el-popover.el-popper {
  padding: 14px 14px 16px;
  background: var(--hud-panel, #0c1018);
  border: 1px solid var(--hud-border, #1e3a5f);
  border-radius: 0;
  box-shadow: 0 8px 24px rgba(0, 0, 0, 0.35);
}
</style>
