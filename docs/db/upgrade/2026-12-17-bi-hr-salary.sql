-- 人事-薪酬分析菜单与权限（MySQL 8）
-- 执行：mysql -h <host> -P <port> -u <user> -p <auth_db> < 2026-12-17-bi-hr-salary.sql
-- 前置：已执行 docs/db/upgrade/2026-12-15-bi-menu-access-mode.sql
-- 可重复执行：权限与业务按唯一键幂等写入；人事目录与薪酬分析菜单仅在缺失时创建，不覆盖后台已调整的菜单

INSERT IGNORE INTO bi_business (code, name, icon, sort, status) VALUES
  ('hr', '人事分析', 'users', 20, 0);

INSERT INTO bi_permission (biz_code, code, name, category, sort, status) VALUES
  ('hr', 'hr:salary:view', '查看薪酬分析', 'menu', 15, 0)
ON DUPLICATE KEY UPDATE
  biz_code = VALUES(biz_code),
  name = VALUES(name),
  category = VALUES(category),
  sort = VALUES(sort),
  status = VALUES(status);

-- 查找顶层「人事」目录；不存在时自动创建
SET @hr_group_id := (
  SELECT id
  FROM bi_menu
  WHERE parent_id IS NULL
    AND node_type = 'group'
    AND title = '人事'
  ORDER BY id ASC
  LIMIT 1
);

INSERT INTO bi_menu (
  parent_id, node_type, title, route_name, link_type, icon,
  permission_code, access_mode, description, sort,
  show_in_portal, cache_enabled, status
)
SELECT
  NULL, 'group', '人事', NULL, 'internal', 'people',
  NULL, 'permission', NULL, 15,
  0, 0, 0
FROM DUAL
WHERE @hr_group_id IS NULL;

SET @hr_group_id := IF(@hr_group_id IS NULL, LAST_INSERT_ID(), @hr_group_id);

SET @salary_sort := COALESCE((
  SELECT MAX(sort)
  FROM bi_menu
  WHERE parent_id = @hr_group_id
), 0) + 10;

-- 在「人事」目录下创建「薪酬分析」页面菜单；已存在同路由菜单时不覆盖
INSERT INTO bi_menu (
  parent_id, node_type, title, route_name, link_type, icon,
  permission_code, access_mode, description, sort,
  show_in_portal, cache_enabled, status
)
SELECT
  @hr_group_id, 'leaf', '薪酬分析', 'hr-salary', 'internal', 'cash',
  'hr:salary:view', 'permission', '薪酬成本、人均水平与人员薪资明细', @salary_sort,
  1, 1, 0
FROM DUAL
WHERE NOT EXISTS (
  SELECT 1
  FROM bi_menu
  WHERE route_name = 'hr-salary'
);
