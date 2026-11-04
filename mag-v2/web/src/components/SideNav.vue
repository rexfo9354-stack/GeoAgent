<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import {
  Box,
  Connection,
  DataAnalysis,
  DataLine,
  MagicStick,
  MapLocation,
  Odometer,
  Position,
  Setting
} from '@element-plus/icons-vue';
import type { NavItem } from '@/config/prototype-nav';

export type SideNavGroup = {
  key: string;
  title: string;
  items: NavItem[];
};

const props = defineProps<{
  groups: SideNavGroup[];
}>();

const emit = defineEmits<{
  openExternal: [path: string];
}>();

const route = useRoute();
const router = useRouter();

/** 分组图标：与 prototype-nav 的 group key 对应（业务域各一） */
const GROUP_ICON: Record<string, typeof Odometer> = {
  overview: Odometer,
  'domain-device': Connection,
  'domain-collect': DataLine,
  'domain-mission': Position,
  'domain-product': Box,
  'domain-gis': MapLocation,
  'domain-agent': MagicStick,
  platform: Setting
};

/**
 * 展开状态：默认全部展开（侧栏可滚动，见 layout 的 el-scrollbar）。
 * 当前路由所在分组恒展开；用户手动收起后保持收起，直到该分组内再次导航。
 */
const expanded = ref<Record<string, boolean>>({});

function itemIndex(item: NavItem) {
  return item.path === 'dify' ? 'ext-dify' : `/pp/${item.path}`;
}

function isActiveItem(item: NavItem) {
  if (item.path === 'dify') return false;
  return route.path === `/pp/${item.path}` || route.path.startsWith(`/pp/${item.path}/`);
}

function groupHasActive(g: SideNavGroup) {
  return g.items.some((i) => isActiveItem(i));
}

function isExpanded(key: string) {
  return !!expanded.value[key];
}

function syncExpandFromRoute() {
  const next: Record<string, boolean> = { ...expanded.value };
  for (const g of props.groups) {
    if (g.items.length <= 1) continue;
    if (groupHasActive(g)) next[g.key] = true;
    // 首次出现的分组默认展开；已有取值（用户手动折叠）保持不变
    else if (next[g.key] === undefined) next[g.key] = true;
  }
  expanded.value = next;
}

watch(
  () => [route.path, props.groups] as const,
  () => syncExpandFromRoute(),
  { immediate: true, deep: true }
);

function toggle(key: string) {
  expanded.value = { ...expanded.value, [key]: !expanded.value[key] };
}

function onLeafClick(item: NavItem) {
  if (item.path === 'dify') {
    emit('openExternal', item.path);
    return;
  }
  void router.push(`/pp/${item.path}`);
}

function onSoloClick(g: SideNavGroup) {
  const item = g.items[0];
  if (item) onLeafClick(item);
}

const rows = computed(() =>
  props.groups.map((g) => ({
    ...g,
    icon: GROUP_ICON[g.key] || DataAnalysis,
    solo: g.items.length === 1,
    open: g.items.length > 1 && isExpanded(g.key),
    activeParent: groupHasActive(g)
  }))
);
</script>

<template>
  <nav class="side-nav" aria-label="业务导航">
    <div v-for="g in rows" :key="g.key" class="nav-block" :class="{ open: g.open, active: g.activeParent }">
      <!-- 单页分组：直接叶子 -->
      <button
        v-if="g.solo"
        type="button"
        class="nav-parent solo"
        :class="{ active: g.activeParent }"
        @click="onSoloClick(g)"
      >
        <el-icon class="nav-ico"><component :is="g.icon" /></el-icon>
        <span class="nav-label">{{ g.items[0]?.title || g.title }}</span>
      </button>

      <!-- 多页分组：可展开父级 -->
      <template v-else>
        <button
          type="button"
          class="nav-parent"
          :class="{ open: g.open, active: g.activeParent }"
          :aria-expanded="g.open"
          @click="toggle(g.key)"
        >
          <el-icon class="nav-ico"><component :is="g.icon" /></el-icon>
          <span class="nav-label">{{ g.title }}</span>
          <span class="nav-chev" aria-hidden="true">{{ g.open ? '▾' : '▸' }}</span>
        </button>
        <ul v-show="g.open" class="nav-children">
          <li v-for="item in g.items" :key="item.path">
            <button
              type="button"
              class="nav-child"
              :class="{ active: isActiveItem(item) }"
              :data-index="itemIndex(item)"
              @click="onLeafClick(item)"
            >
              <span class="nav-stub" aria-hidden="true" />
              <span class="nav-child-label">{{ item.title }}</span>
            </button>
          </li>
        </ul>
      </template>
    </div>
  </nav>
</template>

<style scoped>
.side-nav {
  padding: 8px 8px 16px;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

/* 默认全展开后，「展开」不再作为选中态：不给底色，避免所有分组看起来都像激活。
   当前分组由 .nav-parent.active 表达，展开态只用箭头方向区分。 */
.nav-block.open > .nav-parent {
  color: #b9cddd;
}

.nav-parent {
  width: 100%;
  display: flex;
  align-items: center;
  gap: 10px;
  min-height: 36px;
  padding: 0 10px;
  border: 0;
  background: transparent;
  color: #9eb6cc;
  font-size: 13px;
  font-family: inherit;
  text-align: left;
  cursor: pointer;
  line-height: 1.2;
}

.nav-parent:hover {
  color: var(--hud-text, #e8f0fe);
  background: rgba(0, 212, 255, 0.06);
}

.nav-parent.active,
.nav-parent.solo.active {
  color: var(--hud-accent, #00d4ff);
  background: rgba(0, 212, 255, 0.12);
}

/* 展开态的当前分组沿用 .nav-parent.active 的强调色，不再单独覆盖为白色 */

.nav-ico {
  flex: none;
  font-size: 15px;
  color: inherit;
  opacity: 0.9;
}

.nav-label {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-weight: 600;
  letter-spacing: 0.2px;
}

.nav-chev {
  flex: none;
  width: 14px;
  text-align: center;
  font-size: 11px;
  color: var(--hud-accent, #00d4ff);
  opacity: 0.85;
}

.nav-children {
  list-style: none;
  margin: 0 0 4px;
  padding: 2px 0 4px 0;
}

.nav-child {
  width: 100%;
  display: flex;
  align-items: center;
  gap: 8px;
  min-height: 32px;
  padding: 0 10px 0 28px;
  border: 0;
  background: transparent;
  color: #7f97ad;
  font-size: 12.5px;
  font-family: inherit;
  text-align: left;
  cursor: pointer;
}

.nav-child:hover {
  color: var(--hud-text, #e8f0fe);
  background: rgba(0, 212, 255, 0.05);
}

.nav-child.active {
  color: var(--hud-accent, #00d4ff);
  background: rgba(0, 212, 255, 0.08);
  font-weight: 600;
}

.nav-stub {
  flex: none;
  width: 10px;
  height: 1px;
  background: rgba(0, 212, 255, 0.45);
}

.nav-child.active .nav-stub {
  background: var(--hud-accent, #00d4ff);
  box-shadow: 0 0 6px rgba(0, 212, 255, 0.55);
}

.nav-child-label {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
</style>
