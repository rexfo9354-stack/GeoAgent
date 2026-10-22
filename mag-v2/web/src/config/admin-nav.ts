/** mag-web 管理页导航（业务/管理侧栏；可见性由 RBAC 权限点决定） */

export type AdminNavItem = {
  /** 完整路由路径（以 /admin 开头） */
  path: string;
  title: string;
  group: string;
  groupTitle: string;
  /** 访问所需权限点（对齐后端 @SaCheckPermission；超级管理员放行全部） */
  perm: string;
};

export const ADMIN_NAV_ITEMS: AdminNavItem[] = [
  { path: '/admin/system/tenant', title: '租户管理', group: 'sys', groupTitle: '系统管理', perm: 'system:tenant:list' },
  { path: '/admin/system/user', title: '用户管理', group: 'sys', groupTitle: '系统管理', perm: 'system:user:list' },
  { path: '/admin/system/role', title: '角色管理', group: 'sys', groupTitle: '系统管理', perm: 'system:role:list' },
  { path: '/admin/system/menu', title: '菜单管理', group: 'sys', groupTitle: '系统管理', perm: 'system:menu:list' },
  { path: '/admin/system/dict', title: '字典管理', group: 'sys', groupTitle: '系统管理', perm: 'system:dict:list' },
  { path: '/admin/system/config', title: '参数设置', group: 'sys', groupTitle: '系统管理', perm: 'system:config:list' },
  { path: '/admin/system/dept', title: '部门管理', group: 'sys', groupTitle: '系统管理', perm: 'system:dept:list' },
  { path: '/admin/system/post', title: '岗位管理', group: 'sys', groupTitle: '系统管理', perm: 'system:post:list' },
  { path: '/admin/system/notice', title: '通知公告', group: 'sys', groupTitle: '系统管理', perm: 'system:notice:list' },
  { path: '/admin/system/oss', title: '文件管理', group: 'sys', groupTitle: '系统管理', perm: 'system:oss:list' },
  { path: '/admin/workflow/task-wait', title: '待办任务', group: 'wf', groupTitle: '工作流程', perm: 'workflow:task:list' },
  { path: '/admin/workflow/instance', title: '流程实例', group: 'wf', groupTitle: '工作流程', perm: 'workflow:instance:list' },
  { path: '/admin/monitor/online', title: '在线用户', group: 'mon', groupTitle: '系统监控', perm: 'monitor:online:list' },
  { path: '/admin/monitor/operlog', title: '操作日志', group: 'mon', groupTitle: '系统监控', perm: 'monitor:operlog:list' },
  { path: '/admin/monitor/logininfo', title: '登录日志', group: 'mon', groupTitle: '系统监控', perm: 'monitor:logininfo:list' }
];

export function adminNavGroups() {
  const map = new Map<string, { title: string; items: AdminNavItem[] }>();
  for (const item of ADMIN_NAV_ITEMS) {
    if (!map.has(item.group)) map.set(item.group, { title: item.groupTitle, items: [] });
    map.get(item.group)!.items.push(item);
  }
  return [...map.entries()].map(([key, v]) => ({ key, ...v }));
}
