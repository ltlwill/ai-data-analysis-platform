-- 外链菜单独立授权补充数据（MySQL 8）
-- 执行：mysql -h <host> -P <port> -u <user> -p <auth_db> < 2026-12-15-bi-menu-external-auth.sql
-- 前置：已执行 docs/db/upgrade/2026-12-15-bi-menu-external.sql
-- 可重复执行：业务与权限均按唯一键幂等写入，已绑定权限码的外链菜单不会被覆盖

INSERT INTO bi_business (code, name, icon, sort, status) VALUES
  ('external', '外链看板', 'apps', 80, 0)
ON DUPLICATE KEY UPDATE name = VALUES(name), icon = VALUES(icon), sort = VALUES(sort), status = VALUES(status);

-- 历史外链菜单若未配置权限码，升级后自动纳入独立授权（仅超管可见，需在权限分配页逐人授权）
INSERT INTO bi_permission (biz_code, code, name, category, sort, status)
SELECT 'external', CONCAT('menu:external:', m.id), m.title, 'menu', m.sort, m.status
FROM bi_menu m
WHERE m.link_type = 'external'
  AND (m.permission_code IS NULL OR m.permission_code = '')
ON DUPLICATE KEY UPDATE name = VALUES(name), sort = VALUES(sort), status = VALUES(status);

UPDATE bi_menu m
JOIN bi_permission p ON p.code = CONCAT('menu:external:', m.id)
SET m.permission_code = p.code
WHERE m.link_type = 'external'
  AND (m.permission_code IS NULL OR m.permission_code = '');
