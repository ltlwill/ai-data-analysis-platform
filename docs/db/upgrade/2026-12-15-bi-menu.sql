-- 多业务 BI 菜单管理建表与种子数据（MySQL 8）
-- 执行：mysql -h <host> -P <port> -u <user> -p <auth_db> < 2026-12-15-bi-menu.sql
-- 前置：已执行 docs/db/upgrade/2026-12-14-bi-auth.sql
-- 可重复执行：建表 IF NOT EXISTS；种子数据 INSERT IGNORE，已存在的行不会被覆盖，保留后台调整结果
-- system:admin 通过通配符自动拥有菜单管理权限；非超管需在「权限分配」页勾选「菜单管理」（system:menu:manage）

CREATE TABLE IF NOT EXISTS bi_menu (
  id              BIGINT AUTO_INCREMENT PRIMARY KEY,
  parent_id       BIGINT       NULL COMMENT '父级目录 ID；NULL 表示顶层',
  node_type       VARCHAR(10)  NOT NULL DEFAULT 'leaf' COMMENT 'group 目录 / leaf 页面',
  title           VARCHAR(100) NOT NULL COMMENT '菜单名称',
  route_name      VARCHAR(100) NULL COMMENT '前端路由 name，仅 leaf 必填',
  icon            VARCHAR(50)  NULL COMMENT '图标键',
  permission_code VARCHAR(100) NULL COMMENT '访问权限码；为空表示登录后即可见',
  description     VARCHAR(255) NULL COMMENT '门户卡片描述',
  sort            INT          NOT NULL DEFAULT 0 COMMENT '同级排序值，越小越靠前',
  show_in_portal  TINYINT      NOT NULL DEFAULT 1 COMMENT '0 隐藏 1 显示在门户首页',
  cache_enabled   TINYINT      NOT NULL DEFAULT 0 COMMENT '0 不缓存 1 缓存页面',
  status          TINYINT      NOT NULL DEFAULT 0 COMMENT '0 启用 1 停用（停用目录会级联隐藏其下页面）',
  created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_bi_menu_route (route_name),
  KEY idx_bi_menu_parent_sort (parent_id, sort),
  KEY idx_bi_menu_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='BI 菜单配置';

INSERT IGNORE INTO bi_menu
  (id, parent_id, node_type, title, route_name, icon, permission_code, description, sort, show_in_portal, cache_enabled, status)
VALUES
  (1, NULL, 'leaf',  '门户首页', 'portal',        'home',      NULL,                    '登录后的默认首页',                         0, 0, 0, 0),
  (2, NULL, 'group', '业务看板', NULL,            'dashboard', NULL,                    NULL,                                      10, 0, 0, 0),
  (3, 2,    'leaf',  '工时分析', 'work-hours',    'time',      'workhours:view',        '缺填、错填与人员填报动态',                 10, 1, 1, 0),
  (4, 2,    'leaf',  '人事分析', 'hr',            'people',    'hr:view',               '组织、编制与人员结构分析（建设中）',       20, 1, 1, 0),
  (5, NULL, 'group', '系统管理', NULL,            'settings',  NULL,                    NULL,                                      20, 0, 0, 0),
  (6, 5,    'leaf',  '权限分配', 'system-access', 'shield',    'system:access:manage',  '按人员分配业务与操作权限',                 10, 1, 0, 0),
  (7, 5,    'leaf',  '菜单管理', 'system-menu',   'menu',      'system:menu:manage',    '可视化配置侧边栏与门户菜单',               20, 1, 0, 0);

INSERT INTO bi_permission (biz_code, code, name, category, sort, status) VALUES
  ('system', 'system:menu:manage', '菜单管理', 'menu', 15, 0)
ON DUPLICATE KEY UPDATE biz_code = VALUES(biz_code), name = VALUES(name), category = VALUES(category), sort = VALUES(sort), status = VALUES(status);
