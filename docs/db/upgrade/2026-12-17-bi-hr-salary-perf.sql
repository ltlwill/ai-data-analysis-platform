-- 薪酬分析查询性能优化：规范化工号列与查询索引（MySQL 8，BI 业务库 master）
-- 执行：mysql -h <host> -P <port> -u <user> -p <bi_db> < 2026-12-17-bi-hr-salary-perf.sql
-- 前置：已执行 docs/db/upgrade/2026-12-17-bi-hr-salary.sql
-- 顺序：先执行本脚本，再发布/重启使用 emp_no_norm 的后端版本（未执行前新 SQL 会因缺少列失败）
-- 可重复执行：列与索引已存在时跳过

-- 1. 员工表规范化工号生成列（TRIM 后的工号），让关联条件可以走索引
SET @emp_no_norm_exists := (
  SELECT COUNT(*)
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'st_employee_info'
    AND COLUMN_NAME = 'emp_no_norm'
);
SET @add_emp_no_norm_sql := IF(
  @emp_no_norm_exists = 0,
  'ALTER TABLE st_employee_info ADD COLUMN `emp_no_norm` VARCHAR(255) GENERATED ALWAYS AS (TRIM(`工号`)) STORED COMMENT ''规范化工号，用于关联与索引''',
  'DO 0'
);
PREPARE add_emp_no_norm_stmt FROM @add_emp_no_norm_sql;
EXECUTE add_emp_no_norm_stmt;
DEALLOCATE PREPARE add_emp_no_norm_stmt;

-- 2. 员工表索引：按规范化工号取编号最大的一条记录
SET @emp_norm_idx_exists := (
  SELECT COUNT(*)
  FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'st_employee_info'
    AND INDEX_NAME = 'idx_emp_info_emp_no_norm_no'
);
SET @create_emp_norm_idx_sql := IF(
  @emp_norm_idx_exists = 0,
  'CREATE INDEX idx_emp_info_emp_no_norm_no ON st_employee_info (`emp_no_norm`, `编号` DESC)',
  'DO 0'
);
PREPARE create_emp_norm_idx_stmt FROM @create_emp_norm_idx_sql;
EXECUTE create_emp_norm_idx_stmt;
DEALLOCATE PREPARE create_emp_norm_idx_stmt;

-- 3. 工资条表薪资月份索引：已有以薪资月份开头的索引（如薪资月份+工号唯一索引）时跳过
SET @salary_bill_month_idx_exists := (
  SELECT COUNT(*)
  FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'st_emp_salary_bill'
    AND COLUMN_NAME = '薪资月份'
    AND SEQ_IN_INDEX = 1
);
SET @create_salary_bill_month_idx_sql := IF(
  @salary_bill_month_idx_exists = 0,
  'CREATE INDEX idx_salary_bill_month_emp ON st_emp_salary_bill (`薪资月份`, `工号`)',
  'DO 0'
);
PREPARE create_salary_bill_month_idx_stmt FROM @create_salary_bill_month_idx_sql;
EXECUTE create_salary_bill_month_idx_stmt;
DEALLOCATE PREPARE create_salary_bill_month_idx_stmt;
