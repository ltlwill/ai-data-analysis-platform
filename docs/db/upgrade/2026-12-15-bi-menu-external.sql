-- 菜单管理支持外链与打开方式（MySQL 8）
-- 执行：mysql -h <host> -P <port> -u <user> -p <auth_db> < 2026-12-15-bi-menu-external.sql
-- 前置：已执行 docs/db/upgrade/2026-12-15-bi-menu.sql
-- 可重复执行：列已存在时不会重复添加，不覆盖已配置的外链数据

SET @link_type_exists := (
  SELECT COUNT(*)
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'bi_menu'
    AND COLUMN_NAME = 'link_type'
);
SET @add_link_type_sql := IF(
  @link_type_exists = 0,
  'ALTER TABLE bi_menu ADD COLUMN link_type VARCHAR(16) NOT NULL DEFAULT ''internal'' COMMENT ''internal 站内页面 / external 外链'' AFTER route_name',
  'DO 0'
);
PREPARE add_link_type_stmt FROM @add_link_type_sql;
EXECUTE add_link_type_stmt;
DEALLOCATE PREPARE add_link_type_stmt;

SET @external_url_exists := (
  SELECT COUNT(*)
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'bi_menu'
    AND COLUMN_NAME = 'external_url'
);
SET @add_external_url_sql := IF(
  @external_url_exists = 0,
  'ALTER TABLE bi_menu ADD COLUMN external_url VARCHAR(1000) NULL COMMENT ''外链地址，仅 link_type=external 时使用'' AFTER link_type',
  'DO 0'
);
PREPARE add_external_url_stmt FROM @add_external_url_sql;
EXECUTE add_external_url_stmt;
DEALLOCATE PREPARE add_external_url_stmt;

SET @open_mode_exists := (
  SELECT COUNT(*)
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'bi_menu'
    AND COLUMN_NAME = 'open_mode'
);
SET @add_open_mode_sql := IF(
  @open_mode_exists = 0,
  'ALTER TABLE bi_menu ADD COLUMN open_mode VARCHAR(16) NOT NULL DEFAULT ''iframe'' COMMENT ''iframe 内嵌 / new_tab 新窗口'' AFTER external_url',
  'DO 0'
);
PREPARE add_open_mode_stmt FROM @add_open_mode_sql;
EXECUTE add_open_mode_stmt;
DEALLOCATE PREPARE add_open_mode_stmt;
