import type { Directive, DirectiveBinding } from 'vue';
import { useUserStore } from '@/store/user';
import { evaluatePerm } from '@/utils/authz';

export { evaluatePerm } from '@/utils/authz';

/**
 * 按钮级权限指令：无权限时直接从 DOM 移除元素（而非 disabled）。
 *
 * 用法：
 *   v-has-perm="'system:user:add'"                       单个权限点
 *   v-has-perm="['system:user:add','system:user:edit']"  任一满足即可见
 *   v-has-perm.every="['a','b']"                         需全部满足
 *
 * 约定：值留空视为不限制；超级管理员恒放行（由 hasPermission 内部处理）。
 * 数据源：登录态 /auth/me 下发的 perms，路由守卫放行前已就绪。
 */
/** 供单测直接构造 binding 判定（不触碰 DOM） */
export function check(el: HTMLElement, binding: DirectiveBinding<string | string[]>): void {
  const store = useUserStore();
  if (evaluatePerm(store.me, binding.value, binding.modifiers.every)) return;
  el.parentNode?.removeChild(el);
}

export const hasPerm: Directive<HTMLElement, string | string[]> = {
  mounted: check
};

export default hasPerm;
