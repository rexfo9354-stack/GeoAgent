/** mag-web 业务页导航（静态路由 + 侧栏；阶段 4 后可改 /auth/menus 动态化） */
export type NavItem = {
  path: string;
  title: string;
  group: string;
  groupTitle: string;
  /** 该分组在侧栏渲染为可折叠菜单（默认展开） */
  collapsible?: boolean;
  /** system：不进业务侧栏，按 groupTitle 收进顶栏「系统菜单」 */
  placement?: 'system';
};

export const NAV_ITEMS: NavItem[] = [
  { path: 'dashboard', title: '工作台', group: 'overview', groupTitle: '概览' },
  { path: 'gis', title: 'GIS 资源管理', group: 'business', groupTitle: '业务' },
  { path: 'gis-map', title: '2D/3D 空间可视化', group: 'business', groupTitle: '业务' },
  { path: 'gis-theme', title: 'GIS 专题图', group: 'business', groupTitle: '业务' },
  { path: 'tasks', title: '飞行任务', group: 'business', groupTitle: '业务' },
  { path: 'mission-plan', title: '航线规划', group: 'business', groupTitle: '业务' },
  { path: 'devices', title: '终端管控', group: 'business', groupTitle: '业务' },
  { path: 'vehicle-ledger', title: '载具专题', group: 'business', groupTitle: '业务' },
  { path: 'data', title: '数据中心', group: 'business', groupTitle: '业务' },
  { path: 'waypoint-photos', title: '航点照片', group: 'business', groupTitle: '业务' },
  { path: 'curves', title: '数据曲线', group: 'business', groupTitle: '业务' },
  { path: 'mag-production', title: '磁图生产', group: 'production', groupTitle: '生产' },
  { path: 'geomag-lab', title: '地磁场实验室', group: 'production', groupTitle: '生产' },
  { path: 'magmap', title: '磁图产品库', group: 'production', groupTitle: '生产' },
  { path: 'algo', title: '分析算法', group: 'production', groupTitle: '生产' },
  { path: 'python', title: '算法调度', group: 'production', groupTitle: '生产' },
  { path: 'datasource', title: '数据源', group: 'production', groupTitle: '生产' },
  { path: 'live-monitor', title: '实时监控', group: 'monitor', groupTitle: '监控' },
  { path: 'replay', title: '数据回放', group: 'monitor', groupTitle: '监控' },
  { path: 'analysis', title: '数据分析', group: 'monitor', groupTitle: '监控' },
  { path: 'gateway', title: '通信网关', group: 'monitor', groupTitle: '监控' },
  { path: 'alerts', title: '告警中心', group: 'monitor', groupTitle: '监控' },
  { path: 'agent-chat', title: '智航对话', group: 'assist', groupTitle: '智航对话' },
  { path: 'dify', title: 'Dify 控制台', group: 'agent-admin', groupTitle: '智能体管理', placement: 'system' },
  { path: 'knowledge', title: '地磁知识库', group: 'agent-admin', groupTitle: '智能体管理', placement: 'system' },
  { path: 'knowledge-eval', title: '检索评测', group: 'agent-admin', groupTitle: '智能体管理', placement: 'system' },
  { path: 'prompt', title: 'Prompt 模板', group: 'agent-admin', groupTitle: '智能体管理', placement: 'system' },
  { path: 'agent-app', title: '应用管理', group: 'agent-admin', groupTitle: '智能体管理', placement: 'system' },
  { path: 'workflow', title: '工作流', group: 'agent-admin', groupTitle: '智能体管理', placement: 'system' },
  { path: 'multi-agent', title: '多智能体编排', group: 'agent-admin', groupTitle: '智能体管理', placement: 'system' },
  { path: 'model-provider', title: '模型供应商', group: 'agent-admin', groupTitle: '智能体管理', placement: 'system' },
  { path: 'model-usage', title: '模型用量', group: 'agent-admin', groupTitle: '智能体管理', placement: 'system' },
  { path: 'mcp', title: 'MCP 工具', group: 'agent-admin', groupTitle: '智能体管理', placement: 'system' },
  { path: 'mag-device', title: '磁力设备', group: 'system', groupTitle: '系统' },
  { path: 'mag-collect', title: '采集设备台账', group: 'system', groupTitle: '系统' },
  { path: 'formula', title: '地磁数学公式', group: 'system', groupTitle: '系统' },
  { path: 'audit', title: '审计中心', group: 'system', groupTitle: '系统' },
  { path: 'gaps', title: '需求对照', group: 'governance', groupTitle: '内部治理', placement: 'system' },
  { path: 'ops', title: '运维中心', group: 'governance', groupTitle: '内部治理', placement: 'system' },
  { path: 'api', title: '接口管理', group: 'governance', groupTitle: '内部治理', placement: 'system' },
  { path: 'knowledge-debug', title: '检索调试台', group: 'governance', groupTitle: '内部治理', placement: 'system' }
];

export function navGroups() {
  const map = new Map<string, { title: string; items: NavItem[] }>();
  for (const item of NAV_ITEMS) {
    if (item.placement === 'system') continue;
    if (!map.has(item.group)) {
      map.set(item.group, { title: item.groupTitle, items: [] });
    }
    map.get(item.group)!.items.push(item);
  }
  return [...map.entries()].map(([key, v]) => ({ key, ...v }));
}

/** 顶栏「系统菜单」中的分组（智能体管理、内部治理），路由仍由 NAV_ITEMS 注册 */
export function systemMenuGroups() {
  const map = new Map<string, { title: string; items: NavItem[] }>();
  for (const item of NAV_ITEMS) {
    if (item.placement !== 'system') continue;
    if (!map.has(item.group)) map.set(item.group, { title: item.groupTitle, items: [] });
    map.get(item.group)!.items.push(item);
  }
  return [...map.entries()].map(([key, v]) => ({ key, ...v }));
}
