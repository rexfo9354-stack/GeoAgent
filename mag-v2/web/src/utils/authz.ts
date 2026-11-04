import type { RouterVo, UserMe } from '@/types/api';

/** 超级管理员角色 key（与后端 SystemConstants.SUPER_ADMIN_ROLE_KEY 对齐） */
export const SUPER_ADMIN_ROLE = 'superadmin';

/** 全量权限点通配（与后端 StpInterfaceImpl 对齐） */
export const ALL_PERMISSION = '*:*:*';

/** 是否超级管理员：超级管理员放行全部菜单与路由 */
export function isSuperAdmin(me?: UserMe | null): boolean {
  if (!me) return false;
  return (me.roles ?? []).includes(SUPER_ADMIN_ROLE) || (me.perms ?? []).includes(ALL_PERMISSION);
}

/** 是否具备某权限点（超级管理员恒 true；未声明权限点时视为不限制） */
export function hasPermission(me: UserMe | null | undefined, perm?: string): boolean {
  if (!perm) return true;
  if (isSuperAdmin(me)) return true;
  return (me?.perms ?? []).includes(perm);
}

/**
 * 按钮级权限判定（供 v-has-perm 指令与单测复用）。
 *
 * @param me    登录态用户
 * @param raw   指令值：字符串 / 字符串数组 / 空
 * @param every true=全部满足（.every 修饰符），false=任一满足（默认）
 */
export function evaluatePerm(me: UserMe | null | undefined, raw: unknown, every = false): boolean {
  if (raw === undefined || raw === null || raw === '') return true;
  const perms = (Array.isArray(raw) ? raw : [raw]).filter((p): p is string => typeof p === 'string' && !!p);
  if (!perms.length) return true;
  return every ? perms.every((p) => hasPermission(me, p)) : perms.some((p) => hasPermission(me, p));
}

/**
 * 从后端 RBAC 路由树中抽取「业务侧（/pp 分组）」已授权的菜单路径集合，
 * 用于与前端 NAV_ITEMS 求交集，实现按角色可见的侧栏。
 */
export function collectBusinessPaths(tree?: RouterVo[] | null): string[] {
  const out: string[] = [];
  const walk = (nodes: RouterVo[] | undefined | null, underPp: boolean) => {
    for (const node of nodes ?? []) {
      const isPpGroup = node.path === 'pp' || node.path === '/pp';
      const nowUnder = underPp || isPpGroup;
      if (nowUnder && !isPpGroup && node.path) {
        out.push(node.path);
      }
      walk(node.children, nowUnder);
    }
  };
  walk(tree, false);
  return out;
}
