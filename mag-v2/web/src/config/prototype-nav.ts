/** mag-web 业务页导航（静态路由 + 侧栏；阶段 4 后可改 /auth/menus 动态化） */
export type NavItem = {
  path: string;
  title: string;
  group: string;
  groupTitle: string;
};

export const NAV_ITEMS: NavItem[] = [
  { path: 'dashboard', title: '工作台', group: 'overview', groupTitle: '概览' },
  { path: 'gis', title: 'GIS 资源管理', group: 'business', groupTitle: '业务' },
  { path: 'gis-map', title: '2D/3D 空间可视化', group: 'business', groupTitle: '业务' },
  { path: 'tasks', title: '飞行任务', group: 'business', groupTitle: '业务' },
  { path: 'mission-plan', title: '航线规划', group: 'business', groupTitle: '业务' },
  { path: 'devices', title: '终端管控', group: 'business', groupTitle: '业务' },
  { path: 'data', title: '数据中心', group: 'business', groupTitle: '业务' },
  { path: 'curves', title: '数据曲线', group: 'business', groupTitle: '业务' },
  { path: 'mag-production', title: '磁图生产', group: 'production', groupTitle: '生产' },
  { path: 'magmap', title: '磁图产品库', group: 'production', groupTitle: '生产' },
  { path: 'algo', title: '分析算法', group: 'production', groupTitle: '生产' },
  { path: 'python', title: '算法调度', group: 'production', groupTitle: '生产' },
  { path: 'datasource', title: '数据源', group: 'production', groupTitle: '生产' },
  { path: 'live-monitor', title: '实时监控', group: 'monitor', groupTitle: '监控' },
  { path: 'replay', title: '数据回放', group: 'monitor', groupTitle: '监控' },
  { path: 'gateway', title: '通信网关', group: 'monitor', groupTitle: '监控' },
  { path: 'alerts', title: '告警中心', group: 'monitor', groupTitle: '监控' },
  { path: 'audit', title: '审计中心', group: 'system', groupTitle: '系统' },
  { path: 'api', title: '接口管理', group: 'system', groupTitle: '系统' },
  { path: 'ops', title: '运维中心', group: 'system', groupTitle: '系统' },
  { path: 'gaps', title: '需求对照', group: 'system', groupTitle: '系统' }
];

export function navGroups() {
  const map = new Map<string, { title: string; items: NavItem[] }>();
  for (const item of NAV_ITEMS) {
    if (!map.has(item.group)) {
      map.set(item.group, { title: item.groupTitle, items: [] });
    }
    map.get(item.group)!.items.push(item);
  }
  return [...map.entries()].map(([key, v]) => ({ key, ...v }));
}
