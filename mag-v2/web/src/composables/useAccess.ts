import { NAV_ITEMS } from '@/config/prototype-nav';
import { ADMIN_NAV_ITEMS, type AdminNavItem } from '@/config/admin-nav';
import { useUserStore } from '@/store/user';
import { hasPermission } from '@/utils/authz';

/**
 * 访问控制：侧栏可见性 + 路由准入判定。
 * 数据来源：登录态 `/auth/me`（角色/权限点）+ `/system/menu/getRouters`（业务菜单授权）。
 */
export function useAccess() {
  const store = useUserStore();

  /** 业务页（/pp 分组）是否可见 */
  function canSeeBusiness(path: string): boolean {
    if (store.superAdmin) return true;
    // 菜单树拉取失败时回退为全量可见，避免后端抖动把用户锁死；后端仍会 403 兜底。
    if (!store.menusLoaded) return true;
    return store.menuPaths.includes(path);
  }

  /** 管理页是否可见（按权限点） */
  function canSeeAdmin(item: AdminNavItem): boolean {
    return hasPermission(store.me, item.perm);
  }

  /** 登录后 / 越权时的落地页：首个有权限的菜单，全无权限时返回 null */
  function firstAllowedPath(): string | null {
    const biz = NAV_ITEMS.find((item) => canSeeBusiness(item.path));
    if (biz) return `/pp/${biz.path}`;
    const admin = ADMIN_NAV_ITEMS.find((item) => canSeeAdmin(item));
    if (admin) return admin.path;
    return null;
  }

  /** 当前路径是否准入 */
  function isPathAllowed(path: string): boolean {
    if (path === '/403') return true;
    if (path.startsWith('/admin')) {
      const item = ADMIN_NAV_ITEMS.find((i) => i.path === path);
      return item ? canSeeAdmin(item) : true;
    }
    const matched = path.match(/^\/pp\/([^/]+)/);
    if (matched) return canSeeBusiness(matched[1]);
    return true;
  }

  return { canSeeBusiness, canSeeAdmin, firstAllowedPath, isPathAllowed };
}
