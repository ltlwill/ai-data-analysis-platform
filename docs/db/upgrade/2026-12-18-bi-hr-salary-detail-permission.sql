-- 人事-薪酬分析人员薪资明细板块权限（MySQL 8）
-- 执行：mysql -h <host> -P <port> -u <user> -p <auth_db> < 2026-12-18-bi-hr-salary-detail-permission.sql
-- 前置：已执行 docs/db/upgrade/2026-12-17-bi-hr-salary.sql
-- 可重复执行：权限按唯一键幂等写入；该权限仅控制前端「人员薪资明细」板块显示，不改变 /api/hr/salary/overview 接口
-- 执行后请在「权限分配」页为需要查看明细的账号勾选「查看人员薪资明细」（system:admin 自动拥有）

INSERT INTO bi_permission (biz_code, code, name, category, sort, status) VALUES
  ('hr', 'hr:salary:detail:view', '查看人员薪资明细', 'action', 20, 0)
ON DUPLICATE KEY UPDATE
  biz_code = VALUES(biz_code),
  name = VALUES(name),
  category = VALUES(category),
  sort = VALUES(sort),
  status = VALUES(status);
