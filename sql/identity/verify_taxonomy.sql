USE `ry-vue`;
SELECT 'role', role_key, role_name FROM sys_role WHERE role_id = 1761300000000000010;
SELECT 'nick', nick_name FROM sys_user WHERE user_name = 'tenantb';
SELECT 'bind', r.role_key FROM sys_user_role ur
  JOIN sys_user u ON u.user_id = ur.user_id
  JOIN sys_role r ON r.role_id = ur.role_id
WHERE u.user_name = 'tenantb';
