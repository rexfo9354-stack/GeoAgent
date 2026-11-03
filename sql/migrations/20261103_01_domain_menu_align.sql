-- =============================================================================
-- 20261103_01_domain_menu_align.sql
-- 目的：把 sys_menu 里「地磁平台(pp)」下 22 条平铺菜单，对齐到前端 prototype-nav.ts
--       的六域分组（+ 平台与治理 / 智能体管理 / 内部治理共 9 个目录），并补齐
--       18 条只在代码里存在、库里没有的菜单，最后做角色授权回填。
--
-- 背景：
--   * 前端侧栏（SideNav.vue）读 config/prototype-nav.ts，共 40 条 NAV_ITEMS：
--     侧栏 8 组 29 条 + 顶栏 11 条（智能体管理 8 + 内部治理 3）。
--   * 侧栏可见性由 useAccess.canSeeBusiness() 判定：非超管取 /system/menu/getRouters
--     的菜单路径集合（collectBusinessPaths）与 NAV_ITEMS 求交集。
--     → 库里没有的 path，非超管角色就看不到该页面（当前有 18 条属于这种情况）。
--   * 后端 selectMenuTreeByUserId 只取「已授权」的 M/C 行，再按 parent_id 建树；
--     父目录没授权的子菜单会在建树时被丢掉。所以「按域授权」必须先有域目录，
--     且父目录必须随子菜单一起授权（本脚本第 4 段自动回填）。
--
-- 幂等：全部语句带 NOT EXISTS / 目标条件，可重复执行；不含任何 DELETE。
-- 影响：仅 sys_menu / sys_role_menu 两张表；不改业务数据、不动容器。
--
-- 与前端唯一的命名差异：/pp/workflow 在库里叫「工作流编排」（前端叫「工作流」），
-- 因为 RuoYi 自带的工作流模块顶层目录已占用「工作流」这个名字，避免管理端菜单树混淆。
-- 菜单名只影响管理端展示与授权勾选，不影响 /pp 页面本身。
--
-- 预览（不落库，推荐先跑）：
--   见文件末尾「第 0 段」，只读查询，输出将新增/改动的行数与树形结构。
-- 应用：
--   docker exec -i ruoyi-mysql sh -c 'mysql --default-character-set=utf8mb4 \
--     -uroot -p"$MYSQL_ROOT_PASSWORD" "$MYSQL_DATABASE"' < 本文件
-- 回滚：
--   见文件末尾「回滚」注释块（恢复 22 条平铺 + 关系 + 删除 27 条新增）。
-- =============================================================================

-- -----------------------------------------------------------------------------
-- 0. 只读预览：不写库。每条 SELECT 都可单独执行。
-- -----------------------------------------------------------------------------
-- 0.1 现状：地磁平台下共几条、其中目录几条、菜单几条
SELECT COUNT(*)                                             AS pp_children_total,
       SUM(menu_type = 'M')                                 AS dirs,
       SUM(menu_type = 'C')                                 AS menus
FROM sys_menu
WHERE parent_id = 1772000000000000001;

-- 0.2 将新增的 9 个域目录（0 行 = 已建好）
SELECT d.dir_id, d.dir_name, d.dir_path, d.ord
FROM (
    SELECT 1773000000000000001 AS dir_id, '设备管理' AS dir_name, 'grp-device' AS dir_path, 1 AS ord UNION ALL
    SELECT 1773000000000000002, '数据采集', 'grp-collect',  2 UNION ALL
    SELECT 1773000000000000003, '任务管理', 'grp-mission',  3 UNION ALL
    SELECT 1773000000000000004, '数据产品', 'grp-product',  4 UNION ALL
    SELECT 1773000000000000005, 'GIS 空间', 'grp-gis',      5 UNION ALL
    SELECT 1773000000000000006, '智能分析', 'grp-agent',    6 UNION ALL
    SELECT 1773000000000000007, '平台与治理', 'grp-platform', 7 UNION ALL
    SELECT 1773000000000000008, '智能体管理', 'grp-agent-admin', 8 UNION ALL
    SELECT 1773000000000000009, '内部治理', 'grp-governance', 9
) d
WHERE NOT EXISTS (SELECT 1 FROM sys_menu m WHERE m.menu_id = d.dir_id);

-- 0.3 将新增的 18 条业务菜单（路径取自 NAV_ITEMS，库中 current_path 为 NULL 即缺失）
SELECT t.path AS missing_path, t.title, t.dir_path, t.ord
FROM (
    SELECT 'mag-device' AS path, '磁力设备' AS title, 'grp-device' AS dir_path, 2 AS ord, 1773000000000011001 AS new_id UNION ALL
    SELECT 'mag-collect', '采集设备台账', 'grp-device', 3, 1773000000000011002 UNION ALL
    SELECT 'vehicle-ledger', '载具专题', 'grp-device', 4, 1773000000000011003 UNION ALL
    SELECT 'waypoint-photos', '航点照片', 'grp-collect', 6, 1773000000000011004 UNION ALL
    SELECT 'analysis', '数据分析', 'grp-product', 5, 1773000000000011005 UNION ALL
    SELECT 'formula', '地磁数学公式', 'grp-product', 6, 1773000000000011006 UNION ALL
    SELECT 'gis-theme', 'GIS 专题图', 'grp-gis', 3, 1773000000000011007 UNION ALL
    SELECT 'agent-chat', '智航对话', 'grp-agent', 1, 1773000000000011008 UNION ALL
    SELECT 'knowledge', '地磁知识库', 'grp-agent', 2, 1773000000000011009 UNION ALL
    SELECT 'dify', 'Dify 控制台', 'grp-agent', 3, 1773000000000011010 UNION ALL
    SELECT 'knowledge-eval', '检索评测', 'grp-agent-admin', 1, 1773000000000011011 UNION ALL
    SELECT 'prompt', 'Prompt 模板', 'grp-agent-admin', 2, 1773000000000011012 UNION ALL
    SELECT 'agent-app', '应用管理', 'grp-agent-admin', 3, 1773000000000011013 UNION ALL
    SELECT 'workflow', '工作流编排', 'grp-agent-admin', 4, 1773000000000011014 UNION ALL
    SELECT 'model-provider', '模型供应商', 'grp-agent-admin', 5, 1773000000000011015 UNION ALL
    SELECT 'model-usage', '模型用量', 'grp-agent-admin', 6, 1773000000000011016 UNION ALL
    SELECT 'mcp', 'MCP 工具', 'grp-agent-admin', 7, 1773000000000011017 UNION ALL
    SELECT 'knowledge-debug', '检索调试台', 'grp-agent-admin', 8, 1773000000000011018
) t
WHERE NOT EXISTS (
    SELECT 1 FROM sys_menu m
    WHERE m.parent_id = 1772000000000000001 AND m.menu_type = 'C' AND m.path = t.path
);

-- 0.4 名称乱码的两条（应为 0 行）
SELECT menu_id, path, menu_name
FROM sys_menu
WHERE parent_id = 1772000000000000001
  AND (menu_name LIKE '%?%' OR menu_name REGEXP '[\\x80-\\xFF]' = 0 AND menu_name LIKE '%鍦%');

-- -----------------------------------------------------------------------------
-- 1. 建 9 个分组目录（6 个业务域 + 3 个非域分组）
--    路径用 grp-* 前缀，避免被 collectBusinessPaths 当成真实路由（/pp/grp-* 无路由）。
-- -----------------------------------------------------------------------------
SET @pp := (SELECT menu_id FROM sys_menu WHERE path = 'pp' AND menu_type = 'M' AND parent_id = 0 LIMIT 1);

INSERT INTO sys_menu
    (menu_id, menu_name, parent_id, order_num, path, component, query_param,
     is_frame, is_cache, menu_type, visible, status, perms, icon, active_menu, ext,
     create_dept, create_by, create_time, update_by, update_time, remark)
SELECT d.dir_id, d.dir_name, @pp, d.ord, d.dir_path, '', NULL,
       '1', '0', 'M', '0', '0', '', d.icon, '', '',
       NULL, 1, NOW(), NULL, NULL, '六域分组目录（与 prototype-nav.ts group 对齐）'
FROM (
    SELECT 1773000000000000001 AS dir_id, '设备管理' AS dir_name, 'grp-device' AS dir_path, 1 AS ord, 'tool' AS icon UNION ALL
    SELECT 1773000000000000002, '数据采集', 'grp-collect',  2, 'monitor' UNION ALL
    SELECT 1773000000000000003, '任务管理', 'grp-mission',  3, 'guide' UNION ALL
    SELECT 1773000000000000004, '数据产品', 'grp-product',  4, 'chart' UNION ALL
    SELECT 1773000000000000005, 'GIS 空间', 'grp-gis',      5, 'tree' UNION ALL
    SELECT 1773000000000000006, '智能分析', 'grp-agent',    6, 'star' UNION ALL
    SELECT 1773000000000000007, '平台与治理', 'grp-platform', 7, 'build' UNION ALL
    SELECT 1773000000000000008, '智能体管理', 'grp-agent-admin', 8, 'system' UNION ALL
    SELECT 1773000000000000009, '内部治理', 'grp-governance', 9, 'documentation'
) d
WHERE @pp IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM sys_menu m WHERE m.menu_id = d.dir_id);

-- -----------------------------------------------------------------------------
-- 2. 40 条业务菜单的全量映射（path → 所属目录 + 组内序号 + 名称）
--    22 条已存在（new_id 为 NULL，只做归位/改名），18 条缺失（带 new_id，第 3 段插入）。
--    组内序号与 prototype-nav.ts 的数组顺序一致；工作台不归域，留在 pp 下。
-- -----------------------------------------------------------------------------
DROP TEMPORARY TABLE IF EXISTS tmp_nav_map;
CREATE TEMPORARY TABLE tmp_nav_map (
    path     VARCHAR(200) NOT NULL PRIMARY KEY,
    title    VARCHAR(50)  NOT NULL,
    dir_path VARCHAR(50)  NULL,          -- NULL = 不归域（工作台）
    ord      INT          NOT NULL,
    new_id   BIGINT       NULL
) ENGINE = MEMORY;

INSERT INTO tmp_nav_map (path, title, dir_path, ord, new_id) VALUES
    ('dashboard',       '工作台',         NULL,              1,  NULL),
    ('devices',         '终端管控',       'grp-device',      1,  NULL),
    ('mag-device',      '磁力设备',       'grp-device',      2,  1773000000000011001),
    ('mag-collect',     '采集设备台账',   'grp-device',      3,  1773000000000011002),
    ('vehicle-ledger',  '载具专题',       'grp-device',      4,  1773000000000011003),
    ('gateway',         '通信网关',       'grp-device',      5,  NULL),
    ('data',            '数据中心',       'grp-collect',     1,  NULL),
    ('live-monitor',    '实时监控',       'grp-collect',     2,  NULL),
    ('replay',          '数据回放',       'grp-collect',     3,  NULL),
    ('curves',          '数据曲线',       'grp-collect',     4,  NULL),
    ('datasource',      '数据源',         'grp-collect',     5,  NULL),
    ('waypoint-photos', '航点照片',       'grp-collect',     6,  1773000000000011004),
    ('tasks',           '飞行任务',       'grp-mission',     1,  NULL),
    ('mission-plan',    '航线规划',       'grp-mission',     2,  NULL),
    ('mag-production',  '磁图生产',       'grp-product',     1,  NULL),
    ('magmap',          '磁图产品库',     'grp-product',     2,  NULL),
    ('algo',            '分析算法',       'grp-product',     3,  NULL),
    ('python',          '算法调度',       'grp-product',     4,  NULL),
    ('analysis',        '数据分析',       'grp-product',     5,  1773000000000011005),
    ('formula',         '地磁数学公式',   'grp-product',     6,  1773000000000011006),
    ('geomag-lab',      '地磁场实验室',   'grp-product',     7,  NULL),
    ('gis',             'GIS 资源管理',   'grp-gis',         1,  NULL),
    ('gis-map',         '2D/3D 空间可视化', 'grp-gis',       2,  NULL),
    ('gis-theme',       'GIS 专题图',     'grp-gis',         3,  1773000000000011007),
    ('agent-chat',      '智航对话',       'grp-agent',       1,  1773000000000011008),
    ('knowledge',       '地磁知识库',     'grp-agent',       2,  1773000000000011009),
    ('dify',            'Dify 控制台',    'grp-agent',       3,  1773000000000011010),
    ('alerts',          '告警中心',       'grp-platform',    1,  NULL),
    ('audit',           '审计中心',       'grp-platform',    2,  NULL),
    ('knowledge-eval',  '检索评测',       'grp-agent-admin', 1,  1773000000000011011),
    ('prompt',          'Prompt 模板',    'grp-agent-admin', 2,  1773000000000011012),
    ('agent-app',       '应用管理',       'grp-agent-admin', 3,  1773000000000011013),
    -- 名称与前端「工作流」差一个字，避免与 RuoYi 自带「工作流」模块目录重名（/pp/workflow 是编排页）
    ('workflow',        '工作流编排',     'grp-agent-admin', 4,  1773000000000011014),
    ('model-provider',  '模型供应商',     'grp-agent-admin', 5,  1773000000000011015),
    ('model-usage',     '模型用量',       'grp-agent-admin', 6,  1773000000000011016),
    ('mcp',             'MCP 工具',       'grp-agent-admin', 7,  1773000000000011017),
    ('knowledge-debug', '检索调试台',     'grp-agent-admin', 8,  1773000000000011018),
    ('gaps',            '需求对照',       'grp-governance',  1,  NULL),
    ('ops',             '运维中心',       'grp-governance',  2,  NULL),
    ('api',             '接口管理',       'grp-governance',  3,  NULL);

-- 2.1 已存在的 22 条：改父目录 + 组内序号 + 名称（顺带修正两条乱码名称）
UPDATE sys_menu m
JOIN tmp_nav_map t ON t.path = m.path AND t.new_id IS NULL
JOIN sys_menu d     ON d.path = t.dir_path AND d.parent_id = @pp AND d.menu_type = 'M'
SET m.parent_id = d.menu_id,
    m.order_num = t.ord,
    m.menu_name = t.title,
    m.remark    = '域化对齐 20261103',
    m.update_by = 1,
    m.update_time = NOW()
WHERE m.parent_id = @pp
  AND m.menu_type = 'C';

-- 2.2 工作台（不归域，留在 pp 下，序号 1）
UPDATE sys_menu m
JOIN tmp_nav_map t ON t.path = m.path AND t.dir_path IS NULL
SET m.order_num = t.ord,
    m.menu_name = t.title,
    m.update_by = 1,
    m.update_time = NOW()
WHERE m.parent_id = @pp
  AND m.menu_type = 'C';

-- -----------------------------------------------------------------------------
-- 3. 补 18 条缺失菜单（component 沿用既有约定 prototype/<path>）
-- -----------------------------------------------------------------------------
INSERT INTO sys_menu
    (menu_id, menu_name, parent_id, order_num, path, component, query_param,
     is_frame, is_cache, menu_type, visible, status, perms, icon, active_menu, ext,
     create_dept, create_by, create_time, update_by, update_time, remark)
SELECT t.new_id, t.title, d.menu_id, t.ord, t.path, CONCAT('prototype/', t.path), NULL,
       '1', '0', 'C', '0', '0', '', '#', '', '',
       NULL, 1, NOW(), NULL, NULL,
       CONCAT('域化对齐 20261103 补齐', IF(t.path = 'workflow', '；前端标题「工作流」，此处改名避免与 RuoYi 工作流模块目录重名', ''))
FROM tmp_nav_map t
JOIN sys_menu d ON d.path = t.dir_path AND d.parent_id = @pp AND d.menu_type = 'M'
WHERE t.new_id IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM sys_menu x WHERE x.menu_id = t.new_id);

-- -----------------------------------------------------------------------------
-- 4. 角色授权
-- -----------------------------------------------------------------------------
-- 4.1 父目录回填：凡已持有某目录下任一菜单的角色，补上该目录本身。
--     不做这步，非超管角色的子菜单会在建树时被丢弃（parent 不在结果集 → 整枝消失）。
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT DISTINCT rm.role_id, c.parent_id
FROM sys_role_menu rm
JOIN sys_menu c ON c.menu_id = rm.menu_id AND c.parent_id <> @pp AND c.menu_type = 'C'
JOIN sys_menu d ON d.menu_id = c.parent_id AND d.parent_id = @pp AND d.menu_type = 'M'
WHERE NOT EXISTS (
    SELECT 1 FROM sys_role_menu x
    WHERE x.role_id = rm.role_id AND x.menu_id = c.parent_id
);

-- 4.2 超管全量补齐：pp 本身 + 9 个域目录 + pp 子树下全部菜单（含第 3 段新增的 18 条）
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT r.role_id, m.menu_id
FROM sys_role r
JOIN sys_menu m
  ON m.menu_id = @pp
  OR m.parent_id = @pp
  OR m.parent_id IN (SELECT menu_id FROM sys_menu WHERE parent_id = @pp AND menu_type = 'M')
WHERE r.role_key = 'superadmin'
  AND NOT EXISTS (
      SELECT 1 FROM sys_role_menu x WHERE x.role_id = r.role_id AND x.menu_id = m.menu_id
  );

DROP TEMPORARY TABLE IF EXISTS tmp_nav_map;

-- -----------------------------------------------------------------------------
-- 5. 结果自检（只读）
-- -----------------------------------------------------------------------------
-- 5.1 九个目录各自挂了几条菜单（应为 5 / 6 / 2 / 7 / 3 / 3 / 2 / 8 / 3）
SELECT d.order_num, d.menu_name AS dir_name, d.path AS dir_path, COUNT(c.menu_id) AS items
FROM sys_menu d
LEFT JOIN sys_menu c ON c.parent_id = d.menu_id AND c.menu_type = 'C'
WHERE d.parent_id = @pp AND d.menu_type = 'M'
GROUP BY d.menu_id, d.order_num, d.menu_name, d.path
ORDER BY d.order_num;

-- 5.2 pp 下直挂的菜单应只剩「工作台」1 条
SELECT menu_id, menu_name, path FROM sys_menu
WHERE parent_id = @pp AND menu_type = 'C' ORDER BY order_num;

-- 5.3 断链检查：父节点不存在的行（应为 0）
SELECT c.menu_id, c.menu_name, c.parent_id
FROM sys_menu c
LEFT JOIN sys_menu p ON p.menu_id = c.parent_id
WHERE c.parent_id <> 0 AND p.menu_id IS NULL;

-- 5.4 角色「树可达」的业务菜单数（父目录未授权的子菜单会在建树时丢失，故必须联父）
--     期望：superadmin 40；其余角色 = 迁移前自己那 18/19 条，不变。
SELECT r.role_key, COUNT(DISTINCT m.path) AS reachable_paths
FROM sys_role r
JOIN sys_role_menu rm ON rm.role_id = r.role_id
JOIN sys_menu m       ON m.menu_id = rm.menu_id AND m.menu_type = 'C' AND m.status = '0'
JOIN sys_menu p       ON p.menu_id = m.parent_id AND (p.menu_id = @pp OR p.path LIKE 'grp-%')
JOIN sys_role_menu rp ON rp.role_id = r.role_id AND rp.menu_id = p.menu_id
GROUP BY r.role_key
ORDER BY r.role_key;

-- 5.5 缺失菜单复查：40 条业务路径里仍不在库中的（应为 0 行）
SELECT t.path AS still_missing
FROM (
    SELECT 'dashboard' AS path UNION ALL SELECT 'devices' UNION ALL SELECT 'mag-device' UNION ALL
    SELECT 'mag-collect' UNION ALL SELECT 'vehicle-ledger' UNION ALL SELECT 'gateway' UNION ALL
    SELECT 'data' UNION ALL SELECT 'live-monitor' UNION ALL SELECT 'replay' UNION ALL
    SELECT 'curves' UNION ALL SELECT 'datasource' UNION ALL SELECT 'waypoint-photos' UNION ALL
    SELECT 'tasks' UNION ALL SELECT 'mission-plan' UNION ALL SELECT 'mag-production' UNION ALL
    SELECT 'magmap' UNION ALL SELECT 'algo' UNION ALL SELECT 'python' UNION ALL
    SELECT 'analysis' UNION ALL SELECT 'formula' UNION ALL SELECT 'geomag-lab' UNION ALL
    SELECT 'gis' UNION ALL SELECT 'gis-map' UNION ALL SELECT 'gis-theme' UNION ALL
    SELECT 'agent-chat' UNION ALL SELECT 'knowledge' UNION ALL SELECT 'dify' UNION ALL
    SELECT 'alerts' UNION ALL SELECT 'audit' UNION ALL SELECT 'knowledge-eval' UNION ALL
    SELECT 'prompt' UNION ALL SELECT 'agent-app' UNION ALL SELECT 'workflow' UNION ALL
    SELECT 'model-provider' UNION ALL SELECT 'model-usage' UNION ALL SELECT 'mcp' UNION ALL
    SELECT 'knowledge-debug' UNION ALL SELECT 'gaps' UNION ALL SELECT 'ops' UNION ALL
    SELECT 'api'
) t
WHERE NOT EXISTS (
    SELECT 1 FROM sys_menu m
    WHERE m.path = t.path
      AND (m.parent_id = @pp OR m.parent_id IN (SELECT menu_id FROM sys_menu WHERE parent_id = @pp AND menu_type = 'M'))
);

-- =============================================================================
-- 回滚（默认注释，需要时整段执行）
-- =============================================================================
-- START TRANSACTION;
--   -- 1) 删除 18 条新增菜单 + 9 个目录 + 它们的授权
--   DELETE FROM sys_role_menu WHERE menu_id BETWEEN 1773000000000011001 AND 1773000000000011018
--      OR menu_id BETWEEN 1773000000000000001 AND 1773000000000000009;
--   DELETE FROM sys_menu WHERE menu_id BETWEEN 1773000000000011001 AND 1773000000000011018
--      OR menu_id BETWEEN 1773000000000000001 AND 1773000000000000009;
--   -- 2) 22 条菜单回到 pp 平铺（原始 order_num 见下）
--   UPDATE sys_menu SET parent_id = 1772000000000000001 WHERE parent_id IN
--      (1773000000000000001,1773000000000000002,1773000000000000003,1773000000000000004,
--       1773000000000000005,1773000000000000006,1773000000000000007,1773000000000000008,
--       1773000000000000009);
--   UPDATE sys_menu m JOIN (
--       SELECT 'dashboard' p,1 o UNION ALL SELECT 'gis',2 UNION ALL SELECT 'tasks',3 UNION ALL
--       SELECT 'mission-plan',4 UNION ALL SELECT 'devices',5 UNION ALL SELECT 'data',6 UNION ALL
--       SELECT 'curves',7 UNION ALL SELECT 'mag-production',8 UNION ALL SELECT 'magmap',9 UNION ALL
--       SELECT 'algo',10 UNION ALL SELECT 'python',11 UNION ALL SELECT 'datasource',12 UNION ALL
--       SELECT 'live-monitor',13 UNION ALL SELECT 'replay',14 UNION ALL SELECT 'gateway',15 UNION ALL
--       SELECT 'alerts',16 UNION ALL SELECT 'audit',17 UNION ALL SELECT 'api',18 UNION ALL
--       SELECT 'gis-map',19 UNION ALL SELECT 'ops',20 UNION ALL SELECT 'gaps',21 UNION ALL
--       SELECT 'geomag-lab',85
--   ) t ON t.p = m.path
--   SET m.order_num = t.o
--   WHERE m.parent_id = 1772000000000000001 AND m.menu_type = 'C';
-- COMMIT;
-- 注：菜单名称的两条乱码修复（2D/3D 空间可视化、地磁场实验室）不回滚——修正即期望状态。
-- =============================================================================
