import { describe, expect, it } from 'vitest';
import { ALL_PERMISSION, SUPER_ADMIN_ROLE, collectBusinessPaths, hasPermission, isSuperAdmin } from './authz';
import type { RouterVo, UserMe } from '@/types/api';

function me(partial: Partial<UserMe>): UserMe {
  return { userId: 1, userName: 'u', nickName: 'n', roles: [], perms: [], ...partial };
}

describe('isSuperAdmin', () => {
  it('null/空角色 → false', () => {
    expect(isSuperAdmin(null)).toBe(false);
    expect(isSuperAdmin(undefined)).toBe(false);
    expect(isSuperAdmin(me({ roles: ['common'] }))).toBe(false);
  });

  it('roles 含 superadmin → true（与后端 SUPER_ADMIN_ROLE_KEY 对齐）', () => {
    expect(isSuperAdmin(me({ roles: [SUPER_ADMIN_ROLE] }))).toBe(true);
  });

  it('perms 含全量通配 *:*:* → true（与后端 StpInterfaceImpl 对齐）', () => {
    expect(isSuperAdmin(me({ perms: [ALL_PERMISSION] }))).toBe(true);
  });
});

describe('hasPermission', () => {
  it('未声明权限点视为不限制', () => {
    expect(hasPermission(me({}), undefined)).toBe(true);
    expect(hasPermission(me({}), '')).toBe(true);
  });

  it('超级管理员恒通过', () => {
    expect(hasPermission(me({ roles: [SUPER_ADMIN_ROLE] }), 'mag:device:list')).toBe(true);
  });

  it('普通用户按 perms 精确匹配', () => {
    const u = me({ perms: ['mag:alarm:list'] });
    expect(hasPermission(u, 'mag:alarm:list')).toBe(true);
    expect(hasPermission(u, 'mag:alarm:remove')).toBe(false);
  });
});

describe('collectBusinessPaths', () => {
  const tree: RouterVo[] = [
    {
      path: '/index',
      children: [],
    },
    {
      path: 'pp',
      children: [
        { path: 'monitor' },
        { path: 'tasks' },
        {
          path: 'magmap',
          children: [{ path: 'editor' }],
        },
      ],
    },
    { path: '/system/user' },
  ];

  it('仅收集 /pp 分组之下的业务路径，分组本身与系统侧不该出现', () => {
    const paths = collectBusinessPaths(tree);
    expect(paths).toEqual(['monitor', 'tasks', 'magmap', 'editor']);
  });

  it('空树/null 安全', () => {
    expect(collectBusinessPaths(null)).toEqual([]);
    expect(collectBusinessPaths([])).toEqual([]);
  });
});
