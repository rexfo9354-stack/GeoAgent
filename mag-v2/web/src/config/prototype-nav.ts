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

/**
 * 分组口径：按业务领域切分，与后端 module、数据库 schema 一一对应
 * （mag_device / mag_tele / mag_mission / mag_prod / mag_spatial / mag_agent）。
 * 跨域的运行保障类页面收在「平台与治理」；智能体的配置类页面（模型供应商、
 * 工作流、Prompt 等）不进业务侧栏，走顶栏「智能体管理」。
 * 数组顺序即侧栏顺序，组内顺序即业务流顺序。
 */
export const NAV_ITEMS: NavItem[] = [
  { path: 'dashboard', title: '工作台', group: 'overview', groupTitle: '概览' },

  // 设备管理 — mag_device：接入、台账、载具、网关
  { path: 'devices', title: '终端管控', group: 'domain-device', groupTitle: '设备管理' },
  { path: 'mag-device', title: '磁力设备', group: 'domain-device', groupTitle: '设备管理' },
  { path: 'mag-collect', title: '采集设备台账', group: 'domain-device', groupTitle: '设备管理' },
  { path: 'vehicle-ledger', title: '载具专题', group: 'domain-device', groupTitle: '设备管理' },
  { path: 'gateway', title: '通信网关', group: 'domain-device', groupTitle: '设备管理' },

  // 数据采集 — mag_tele：入库、实时、回放、源与曲线
  { path: 'data', title: '数据中心', group: 'domain-collect', groupTitle: '数据采集' },
  { path: 'live-monitor', title: '实时监控', group: 'domain-collect', groupTitle: '数据采集' },
  { path: 'replay', title: '数据回放', group: 'domain-collect', groupTitle: '数据采集' },
  { path: 'curves', title: '数据曲线', group: 'domain-collect', groupTitle: '数据采集' },
  { path: 'datasource', title: '数据源', group: 'domain-collect', groupTitle: '数据采集' },
  { path: 'waypoint-photos', title: '航点照片', group: 'domain-collect', groupTitle: '数据采集' },

  // 任务管理 — mag_mission
  { path: 'tasks', title: '飞行任务', group: 'domain-mission', groupTitle: '任务管理' },
  { path: 'mission-plan', title: '航线规划', group: 'domain-mission', groupTitle: '任务管理' },

  // 数据产品 — mag_prod：生产、产品库、算法与质检
  { path: 'mag-production', title: '磁图生产', group: 'domain-product', groupTitle: '数据产品' },
  { path: 'magmap', title: '磁图产品库', group: 'domain-product', groupTitle: '数据产品' },
  { path: 'algo', title: '分析算法', group: 'domain-product', groupTitle: '数据产品' },
  { path: 'python', title: '算法调度', group: 'domain-product', groupTitle: '数据产品' },
  { path: 'analysis', title: '数据分析', group: 'domain-product', groupTitle: '数据产品' },
  { path: 'formula', title: '地磁数学公式', group: 'domain-product', groupTitle: '数据产品' },
  { path: 'geomag-lab', title: '地磁场实验室', group: 'domain-product', groupTitle: '数据产品' },

  // GIS 空间 — mag_spatial
  { path: 'gis', title: 'GIS 资源管理', group: 'domain-gis', groupTitle: 'GIS 空间' },
  { path: 'gis-map', title: '2D/3D 空间可视化', group: 'domain-gis', groupTitle: 'GIS 空间' },
  { path: 'gis-theme', title: 'GIS 专题图', group: 'domain-gis', groupTitle: 'GIS 空间' },

  // 智能分析 — mag_agent：业务侧入口，配置类页面走顶栏
  { path: 'agent-chat', title: '智航对话', group: 'domain-agent', groupTitle: '智能分析' },
  { path: 'knowledge', title: '地磁知识库', group: 'domain-agent', groupTitle: '智能分析' },
  { path: 'dify', title: 'Dify 控制台', group: 'domain-agent', groupTitle: '智能分析' },

  // 平台与治理 — 不归属单一业务域的运行保障
  { path: 'alerts', title: '告警中心', group: 'platform', groupTitle: '平台与治理' },
  { path: 'audit', title: '审计中心', group: 'platform', groupTitle: '平台与治理' },

  // 顶栏「智能体管理」
  { path: 'knowledge-eval', title: '检索评测', group: 'agent-admin', groupTitle: '智能体管理', placement: 'system' },
  { path: 'prompt', title: 'Prompt 模板', group: 'agent-admin', groupTitle: '智能体管理', placement: 'system' },
  { path: 'agent-app', title: '应用管理', group: 'agent-admin', groupTitle: '智能体管理', placement: 'system' },
  { path: 'workflow', title: '工作流', group: 'agent-admin', groupTitle: '智能体管理', placement: 'system' },
  { path: 'model-provider', title: '模型供应商', group: 'agent-admin', groupTitle: '智能体管理', placement: 'system' },
  { path: 'model-usage', title: '模型用量', group: 'agent-admin', groupTitle: '智能体管理', placement: 'system' },
  { path: 'mcp', title: 'MCP 工具', group: 'agent-admin', groupTitle: '智能体管理', placement: 'system' },
  { path: 'knowledge-debug', title: '检索调试台', group: 'agent-admin', groupTitle: '智能体管理', placement: 'system' },

  // 顶栏「内部治理」
  { path: 'gaps', title: '需求对照', group: 'governance', groupTitle: '内部治理', placement: 'system' },
  { path: 'ops', title: '运维中心', group: 'governance', groupTitle: '内部治理', placement: 'system' },
  { path: 'api', title: '接口管理', group: 'governance', groupTitle: '内部治理', placement: 'system' }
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
