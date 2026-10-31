-- 生产组：地磁场实验室（geomag-lab）菜单补丁
-- 对应前端 NAV_ITEMS path=geomag-lab；超级管理员不依赖本菜单亦可直达
SET NAMES utf8mb4;

SET @menu_dir = 1772000000000000001;
SET @menu_id = 1772000000000011030;

INSERT INTO sys_menu (
  menu_id, menu_name, parent_id, order_num, path, component,
  is_frame, is_cache, menu_type, visible, status, perms, icon,
  create_by, create_time, update_by, update_time, remark
)
SELECT
  @menu_id, '地磁场实验室', @menu_dir, 85, 'geomag-lab', 'prototype/geomag-lab',
  'N', 'N', 'C', '0', '0', '', 'guide',
  1, NOW(), NULL, NULL, '生产'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE menu_id = @menu_id OR path = 'geomag-lab');

INSERT INTO sys_role_menu (role_id, menu_id)
SELECT 1761300000000000001, @menu_id FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_role_menu WHERE role_id = 1761300000000000001 AND menu_id = @menu_id);

INSERT INTO sys_role_menu (role_id, menu_id)
SELECT 1761300000000000003, @menu_id FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_role_menu WHERE role_id = 1761300000000000003 AND menu_id = @menu_id);
