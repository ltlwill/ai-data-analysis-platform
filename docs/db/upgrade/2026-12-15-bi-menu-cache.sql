-- 菜单管理增加页面缓存开关（MySQL 8）
-- 执行：mysql -h <host> -P <port> -u <user> -p <auth_db> < 2026-12-15-bi-menu-cache.sql
-- 前置：已执行 docs/db/upgrade/2026-12-15-bi-menu.sql
-- 可重复执行：列已存在时不会重复添加，也不会覆盖后台已调整的缓存开关

SET @cache_col_exists := (
  SELECT COUNT(*)
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'bi_menu'
    AND COLUMN_NAME = 'cache_enabled'
);

SET @add_col_sql := IF(
  @cache_col_exists = 0,
  'ALTER TABLE bi_menu ADD COLUMN cache_enabled TINYINT NOT NULL DEFAULT 0 COMMENT ''0 不缓存 1 缓存页面'' AFTER show_in_portal',
  'DO 0'
);
PREPARE add_col_stmt FROM @add_col_sql;
EXECUTE add_col_stmt;
DEALLOCATE PREPARE add_col_stmt;

SET @enable_cache_sql := IF(
  @cache_col_exists = 0,
  'UPDATE bi_menu SET cache_enabled = 1 WHERE route_name IN (''work-hours'', ''hr'')',
  'DO 0'
);
PREPARE enable_cache_stmt FROM @enable_cache_sql;
EXECUTE enable_cache_stmt;
DEALLOCATE PREPARE enable_cache_stmt;
