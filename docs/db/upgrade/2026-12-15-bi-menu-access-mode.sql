-- 菜单访问方式：支持所有类型菜单配置“登录可见 / 需要授权”（MySQL 8）
-- 执行：mysql -h <host> -P <port> -u <user> -p <auth_db> < 2026-12-15-bi-menu-access-mode.sql
-- 前置：已执行 docs/db/upgrade/2026-12-15-bi-menu-external-auth.sql
-- 可重复执行：列已存在时不会重复添加，也不会覆盖后台已调整的访问方式

SET @access_mode_exists := (
  SELECT COUNT(*)
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'bi_menu'
    AND COLUMN_NAME = 'access_mode'
);
SET @add_access_mode_sql := IF(
  @access_mode_exists = 0,
  'ALTER TABLE bi_menu ADD COLUMN access_mode VARCHAR(16) NOT NULL DEFAULT ''permission'' COMMENT ''public 登录可见 / permission 需要授权'' AFTER permission_code',
  'DO 0'
);
PREPARE add_access_mode_stmt FROM @add_access_mode_sql;
EXECUTE add_access_mode_stmt;
DEALLOCATE PREPARE add_access_mode_stmt;

-- 首次新增列时，把历史上登录后即可见（未绑定有效权限码）的页面/外链回填为 public
UPDATE bi_menu
SET access_mode = 'public'
WHERE @access_mode_exists = 0
  AND node_type = 'leaf'
  AND (permission_code IS NULL OR TRIM(permission_code) = '');

-- 系统管理与核心保护菜单始终要求授权（门户首页由后端固定为 public，不在此列）
UPDATE bi_menu
SET access_mode = 'permission'
WHERE @access_mode_exists = 0
  AND node_type = 'leaf'
  AND (route_name = 'system-menu' OR route_name LIKE 'system-%' OR permission_code LIKE 'system:%');
