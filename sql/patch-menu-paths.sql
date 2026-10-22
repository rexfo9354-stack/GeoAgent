-- 修正 sys_menu.path 与 prototype-manifest.json / config.ts 不一致（避免 /pp/mag-production 等 404）
SET NAMES utf8mb4;

UPDATE sys_menu SET path = 'mag-production' WHERE menu_id = 1772000000000011008;
UPDATE sys_menu SET path = 'live-monitor'   WHERE menu_id = 1772000000000011013;
UPDATE sys_menu SET path = 'mag-system'     WHERE menu_id = 1772000000000011019;
