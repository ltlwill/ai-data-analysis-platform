-- 修复历史“关闭外链访问授权”后遗留的悬空权限码：
-- 仅当 bi_menu.permission_code 指向的 bi_permission 记录已不存在时清空菜单权限码，可重复执行。
UPDATE bi_menu m
LEFT JOIN bi_permission p ON p.code = m.permission_code
SET m.permission_code = NULL
WHERE m.link_type = 'external'
  AND m.permission_code LIKE 'menu:external:%'
  AND p.id IS NULL;
