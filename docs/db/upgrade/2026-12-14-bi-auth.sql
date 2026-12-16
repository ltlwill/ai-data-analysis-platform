-- 多业务 BI 权限库初始化（MySQL 8）
-- 执行：mysql -h <host> -P <port> -u <user> -p <auth_db> < 2026-12-14-bi-auth.sql
-- 可重复执行：IF NOT EXISTS + ON DUPLICATE KEY UPDATE

CREATE TABLE IF NOT EXISTS bi_business (
  id          BIGINT AUTO_INCREMENT PRIMARY KEY,
  code        VARCHAR(50)  NOT NULL COMMENT '业务编码，如 workhours',
  name        VARCHAR(100) NOT NULL COMMENT '业务名称',
  icon        VARCHAR(50)  NULL,
  sort        INT          NOT NULL DEFAULT 0,
  status      TINYINT      NOT NULL DEFAULT 0 COMMENT '0启用 1停用',
  created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_bi_business_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='BI 业务目录';

CREATE TABLE IF NOT EXISTS bi_permission (
  id          BIGINT AUTO_INCREMENT PRIMARY KEY,
  biz_code    VARCHAR(50)  NOT NULL,
  code        VARCHAR(100) NOT NULL COMMENT '权限码，如 workhours:view',
  name        VARCHAR(100) NOT NULL,
  category    VARCHAR(20)  NOT NULL DEFAULT 'action' COMMENT 'menu/action',
  sort        INT          NOT NULL DEFAULT 0,
  status      TINYINT      NOT NULL DEFAULT 0,
  created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_bi_permission_code (code),
  KEY idx_bi_permission_biz (biz_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='BI 权限目录';

CREATE TABLE IF NOT EXISTS bi_user_permission (
  id              BIGINT AUTO_INCREMENT PRIMARY KEY,
  emp_no          VARCHAR(50)  NOT NULL,
  emp_name        VARCHAR(100) NULL COMMENT '授权时的人员姓名，用于管理页展示',
  permission_code VARCHAR(100) NOT NULL,
  granted_by      VARCHAR(50)  NULL,
  created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_bi_user_permission (emp_no, permission_code),
  KEY idx_bi_user_permission_emp (emp_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='人员 BI 权限授权';

INSERT INTO bi_business (code, name, icon, sort, status) VALUES
  ('workhours', '工时分析', 'clock', 10, 0),
  ('hr', '人事分析', 'users', 20, 0),
  ('attendance', '考勤分析', 'calendar', 30, 0),
  ('sales', '销售分析', 'chart', 40, 0),
  ('order', '订单分析', 'file', 50, 0),
  ('system', '系统管理', 'settings', 90, 0)
ON DUPLICATE KEY UPDATE name = VALUES(name), icon = VALUES(icon), sort = VALUES(sort), status = VALUES(status);

INSERT INTO bi_permission (biz_code, code, name, category, sort, status) VALUES
  ('workhours', 'workhours:view', '查看工时看板', 'menu', 10, 0),
  ('workhours', 'workhours:export', '导出工时数据', 'action', 20, 0),
  ('workhours', 'workhours:notify', '发送工时提醒', 'action', 30, 0),
  ('hr', 'hr:view', '查看人事看板', 'menu', 10, 0),
  ('hr', 'hr:export', '导出人事数据', 'action', 20, 0),
  ('attendance', 'attendance:view', '查看考勤看板', 'menu', 10, 0),
  ('attendance', 'attendance:export', '导出考勤数据', 'action', 20, 0),
  ('sales', 'sales:view', '查看销售看板', 'menu', 10, 0),
  ('sales', 'sales:export', '导出销售数据', 'action', 20, 0),
  ('order', 'order:view', '查看订单看板', 'menu', 10, 0),
  ('order', 'order:export', '导出订单数据', 'action', 20, 0),
  ('system', 'system:access:manage', '权限分配管理', 'menu', 10, 0),
  ('system', 'system:admin', '超级管理员', 'action', 99, 0)
ON DUPLICATE KEY UPDATE biz_code = VALUES(biz_code), name = VALUES(name), category = VALUES(category), sort = VALUES(sort), status = VALUES(status);
