-- 清理已废弃的 ruoyi-extend 控制台菜单（Admin监控 / SnailJob / SnailAI）
-- 依据：三服务在旧栈 application-*.yml 中均 enabled:false，新旧栈均无定时任务业务代码，
--       mag-v2 零引用。详见 mag-v2/docs/FRONTEND_STRATEGY.md §8。
-- 回滚：sql/cleanup/ruoyi_extend_menus_rollback.sql
-- 说明：执行前已核对 sys_role_menu 无关联行（本次仍保守地一并清理）。

DELETE FROM `sys_role_menu`
 WHERE `menu_id` IN (1761400000000000117, 1761400000000000120, 1761400000000000121);

DELETE FROM `sys_menu`
 WHERE `menu_id` IN (1761400000000000117, 1761400000000000120, 1761400000000000121);
