import { defineStore } from 'pinia';
import { fetchMe, login as loginApi, logout as logoutApi } from '@/api/auth';
import { getRouters } from '@/api/system/menu';
import { collectBusinessPaths, isSuperAdmin } from '@/utils/authz';
import type { LoginBody, UserMe } from '@/types/api';
import { clearToken, setToken } from '@/utils/auth';

export const useUserStore = defineStore('user', {
  state: () => ({
    me: null as UserMe | null,
    loaded: false,
    /** 后端 RBAC 授权的业务菜单路径（/pp 分组），用于侧栏按角色收敛 */
    menuPaths: [] as string[],
    /** 菜单树是否成功拉取；失败时侧栏回退为全量，避免后端抖动把用户锁死 */
    menusLoaded: false
  }),
  getters: {
    /** 超级管理员：放行全部菜单与路由 */
    superAdmin: (state) => isSuperAdmin(state.me)
  },
  actions: {
    async login(body: LoginBody) {
      const res = await loginApi(body);
      setToken(res.data.access_token);
      await this.loadMe();
    },
    async loadMe() {
      const res = await fetchMe();
      this.me = res.data;
      this.loaded = true;
      await this.loadMenus();
    },
    /** 拉取当前角色的 RBAC 菜单（业务侧授权路径）；失败不阻断登录 */
    async loadMenus() {
      try {
        const res = await getRouters();
        this.menuPaths = collectBusinessPaths(res.data);
        this.menusLoaded = true;
      } catch {
        this.menuPaths = [];
        this.menusLoaded = false;
      }
    },
    async logout() {
      try {
        await logoutApi();
      } finally {
        clearToken();
        this.me = null;
        this.loaded = false;
        this.menuPaths = [];
        this.menusLoaded = false;
      }
    }
  }
});
