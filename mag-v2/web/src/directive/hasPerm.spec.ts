import { describe, expect, it } from 'vitest';
import { evaluatePerm, SUPER_ADMIN_ROLE } from '@/utils/authz';
import type { UserMe } from '@/types/api';

function me(partial: Partial<UserMe>): UserMe {
  return { userId: 1, userName: 'u', nickName: 'n', roles: [], perms: [], ...partial };
}

describe('evaluatePerm（v-has-perm 判定）', () => {
  it('空值不限制：允许渲染', () => {
    expect(evaluatePerm(me({}), undefined)).toBe(true);
    expect(evaluatePerm(me({}), null)).toBe(true);
    expect(evaluatePerm(me({}), '')).toBe(true);
    expect(evaluatePerm(me({}), [])).toBe(true);
  });

  it('超级管理员恒放行', () => {
    expect(evaluatePerm(me({ roles: [SUPER_ADMIN_ROLE] }), 'system:user:add')).toBe(true);
  });

  it('普通用户精确匹配单个权限点', () => {
    const u = me({ perms: ['system:user:list', 'system:user:add'] });
    expect(evaluatePerm(u, 'system:user:add')).toBe(true);
    expect(evaluatePerm(u, 'system:user:remove')).toBe(false);
  });

  it('数组为「任一满足」语义', () => {
    const u = me({ perms: ['system:role:edit'] });
    expect(evaluatePerm(u, ['system:role:add', 'system:role:edit'])).toBe(true);
    expect(evaluatePerm(u, ['system:role:add', 'system:role:remove'])).toBe(false);
  });

  it('.every 修饰符改为「全部满足」语义', () => {
    const u = me({ perms: ['system:role:edit'] });
    expect(evaluatePerm(u, ['system:role:edit'], true)).toBe(true);
    expect(evaluatePerm(u, ['system:role:edit', 'system:role:remove'], true)).toBe(false);
  });

  it('未登录（me 为空）且声明了权限点 → 不渲染', () => {
    expect(evaluatePerm(null, 'system:user:add')).toBe(false);
    expect(evaluatePerm(undefined, 'system:user:add')).toBe(false);
  });
});
