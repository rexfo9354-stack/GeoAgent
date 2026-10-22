-- 地磁平台菜单 → 独立 Vue 组件路径（与 plus-ui/src/views/prototype/*.vue 对应）
SET NAMES utf8mb4;

UPDATE sys_menu SET component = 'prototype/dashboard'    WHERE menu_id = 1772000000000011001;
UPDATE sys_menu SET component = 'prototype/gis'            WHERE menu_id = 1772000000000011002;
UPDATE sys_menu SET component = 'prototype/tasks'          WHERE menu_id = 1772000000000011003;
UPDATE sys_menu SET component = 'prototype/mission-plan'   WHERE menu_id = 1772000000000011004;
UPDATE sys_menu SET component = 'prototype/devices'        WHERE menu_id = 1772000000000011005;
UPDATE sys_menu SET component = 'prototype/data'           WHERE menu_id = 1772000000000011006;
UPDATE sys_menu SET component = 'prototype/curves'         WHERE menu_id = 1772000000000011007;
UPDATE sys_menu SET component = 'prototype/production', path = 'mag-production' WHERE menu_id = 1772000000000011008;
UPDATE sys_menu SET component = 'prototype/magmap'         WHERE menu_id = 1772000000000011009;
UPDATE sys_menu SET component = 'prototype/algo'           WHERE menu_id = 1772000000000011010;
UPDATE sys_menu SET component = 'prototype/python'         WHERE menu_id = 1772000000000011011;
UPDATE sys_menu SET component = 'prototype/datasource'     WHERE menu_id = 1772000000000011012;
UPDATE sys_menu SET component = 'prototype/monitor', path = 'live-monitor' WHERE menu_id = 1772000000000011013;
UPDATE sys_menu SET component = 'prototype/replay'         WHERE menu_id = 1772000000000011014;
UPDATE sys_menu SET component = 'prototype/gateway'        WHERE menu_id = 1772000000000011015;
UPDATE sys_menu SET component = 'prototype/alerts'         WHERE menu_id = 1772000000000011016;
UPDATE sys_menu SET component = 'prototype/audit'          WHERE menu_id = 1772000000000011017;
UPDATE sys_menu SET component = 'prototype/api'            WHERE menu_id = 1772000000000011018;
UPDATE sys_menu SET component = 'prototype/system', path = 'mag-system' WHERE menu_id = 1772000000000011019;
UPDATE sys_menu SET component = 'prototype/ops'            WHERE menu_id = 1772000000000011020;
UPDATE sys_menu SET component = 'prototype/gaps'           WHERE menu_id = 1772000000000011021;
