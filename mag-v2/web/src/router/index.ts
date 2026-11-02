import { createRouter, createWebHistory } from 'vue-router';
import { NAV_ITEMS } from '@/config/prototype-nav';
import { ADMIN_NAV_ITEMS } from '@/config/admin-nav';
import { getToken } from '@/utils/auth';
import { useUserStore } from '@/store/user';
import { useAccess } from '@/composables/useAccess';
import Layout from '@/layout/index.vue';

/** 导航项 → 视图组件。业务页原生实现；桥接页以 PrototypeFrame 承载 /pp 旧原型。 */
const VIEW_COMPONENTS: Record<string, () => Promise<unknown>> = {
  dashboard: () => import('@/views/dashboard/index.vue'),
  gis: () => import('@/views/gis/index.vue'),
  'gis-map': () => import('@/views/gis-map/index.vue'),
  'gis-theme': () => import('@/views/gis-theme/index.vue'),
  tasks: () => import('@/views/tasks/index.vue'),
  'mission-plan': () => import('@/views/mission-plan/index.vue'),
  devices: () => import('@/views/devices/index.vue'),
  data: () => import('@/views/data/index.vue'),
  'waypoint-photos': () => import('@/views/waypoint-photos/index.vue'),
  curves: () => import('@/views/curves/index.vue'),
  'mag-production': () => import('@/views/mag-production/index.vue'),
  'geomag-lab': () => import('@/views/geomag-lab/index.vue'),
  magmap: () => import('@/views/magmap/index.vue'),
  algo: () => import('@/views/algo/index.vue'),
  python: () => import('@/views/python/index.vue'),
  datasource: () => import('@/views/datasource/index.vue'),
  'live-monitor': () => import('@/views/live-monitor/index.vue'),
  replay: () => import('@/views/replay/index.vue'),
  analysis: () => import('@/views/analysis/index.vue'),
  gateway: () => import('@/views/gateway/index.vue'),
  alerts: () => import('@/views/alerts/index.vue'),
  'agent-chat': () => import('@/views/agent-chat/index.vue'),
  knowledge: () => import('@/views/knowledge/index.vue'),
  'knowledge-debug': () => import('@/views/knowledge-debug/index.vue'),
  prompt: () => import('@/views/prompt/index.vue'),
  'agent-app': () => import('@/views/agent-app/index.vue'),
  workflow: () => import('@/views/workflow/index.vue'),
  'multi-agent': () => import('@/views/multi-agent/index.vue'),
  'model-provider': () => import('@/views/model-provider/index.vue'),
  'model-usage': () => import('@/views/model-usage/index.vue'),
  mcp: () => import('@/views/mcp/index.vue'),
  'knowledge-eval': () => import('@/views/knowledge-eval/index.vue'),
  'mag-device': () => import('@/views/mag-device/index.vue'),
  'vehicle-ledger': () => import('@/views/vehicle-ledger/index.vue'),
  'mag-collect': () => import('@/views/mag-collect/index.vue'),
  formula: () => import('@/views/formula/index.vue'),
  audit: () => import('@/views/audit/index.vue'),
  api: () => import('@/views/api/index.vue'),
  ops: () => import('@/views/ops/index.vue'),
  gaps: () => import('@/views/gaps/index.vue')
};

/** 管理页 → 视图组件（原生实现） */
const ADMIN_COMPONENTS: Record<string, () => Promise<unknown>> = {
  '/admin/system/tenant': () => import('@/views/admin/system/tenant/index.vue'),
  '/admin/system/user': () => import('@/views/admin/system/user/index.vue'),
  '/admin/system/role': () => import('@/views/admin/system/role/index.vue'),
  '/admin/system/menu': () => import('@/views/admin/system/menu/index.vue'),
  '/admin/system/dict': () => import('@/views/admin/system/dict/index.vue'),
  '/admin/system/config': () => import('@/views/admin/system/config/index.vue'),
  '/admin/system/dept': () => import('@/views/admin/system/dept/index.vue'),
  '/admin/system/post': () => import('@/views/admin/system/post/index.vue'),
  '/admin/system/notice': () => import('@/views/admin/system/notice/index.vue'),
  '/admin/system/oss': () => import('@/views/admin/system/oss/index.vue'),
  '/admin/workflow/task-wait': () => import('@/views/admin/workflow/task-wait/index.vue'),
  '/admin/workflow/instance': () => import('@/views/admin/workflow/instance/index.vue'),
  '/admin/monitor/online': () => import('@/views/admin/monitor/online/index.vue'),
  '/admin/monitor/operlog': () => import('@/views/admin/monitor/operlog/index.vue'),
  '/admin/monitor/logininfo': () => import('@/views/admin/monitor/logininfo/index.vue')
};

const prototypeRoutes = NAV_ITEMS.map((item) => ({
  path: item.path,
  name: item.path,
  component:
    VIEW_COMPONENTS[item.path] ?? (() => import('@/views/placeholder/index.vue')),
  meta: { title: item.title }
}));

const adminRoutes = ADMIN_NAV_ITEMS.map((item) => ({
  path: item.path,
  name: item.path,
  component: ADMIN_COMPONENTS[item.path] ?? (() => import('@/views/placeholder/index.vue')),
  meta: { title: item.title }
}));

const router = createRouter({
  history: createWebHistory(),
  routes: [
    {
      path: '/login',
      name: 'Login',
      component: () => import('@/views/login/index.vue'),
      meta: { public: true }
    },
    {
      path: '/403',
      name: 'Forbidden',
      component: () => import('@/views/error/403.vue')
    },
    {
      path: '/pp',
      component: Layout,
      redirect: '/pp/dashboard',
      children: prototypeRoutes
    },
    {
      path: '/admin',
      component: Layout,
      redirect: '/admin/system/user',
      children: adminRoutes
    },
    { path: '/', redirect: '/pp/dashboard' }
  ]
});

router.beforeEach(async (to, _from, next) => {
  if (to.meta.public) {
    next();
    return;
  }
  if (!getToken()) {
    next({ path: '/login', query: { redirect: to.fullPath } });
    return;
  }
  const userStore = useUserStore();
  if (!userStore.loaded) {
    try {
      await userStore.loadMe();
    } catch {
      next({ path: '/login', query: { redirect: to.fullPath } });
      return;
    }
  }

  // 入口 / 分组根路径：落到首个有权限的菜单
  if (to.path === '/' || to.path === '/pp' || to.path === '/pp/' || to.path === '/admin' || to.path === '/admin/') {
    const access = useAccess();
    const fallback = access.firstAllowedPath();
    next(fallback ?? '/403');
    return;
  }

  // 越权拦截（后端仍以 @SaCheckPermission 403 兜底）
  const access = useAccess();
  if (!access.isPathAllowed(to.path)) {
    const fallback = access.firstAllowedPath();
    next(fallback && fallback !== to.path ? fallback : '/403');
    return;
  }
  next();
});

export default router;
