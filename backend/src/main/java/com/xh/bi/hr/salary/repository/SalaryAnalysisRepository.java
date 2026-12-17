package com.xh.bi.hr.salary.repository;

import com.baomidou.dynamic.datasource.annotation.DS;
import com.xh.bi.framework.datasource.DataSourceNames;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@DS(DataSourceNames.MASTER)
public class SalaryAnalysisRepository {

    private static final String BILLS_BY_MONTH_RANGE_SQL =
        "WITH target_emp AS ("
            + "SELECT DISTINCT TRIM(`工号`) AS emp_no FROM st_emp_salary_bill "
            + "WHERE `薪资月份` BETWEEN ? AND ? AND `工号` IS NOT NULL AND TRIM(`工号`) <> ''"
            + "), ranked_employee AS ("
            + "SELECT e.`编号`, e.`工号`, e.`姓名`, e.`学历`, e.`在职情况`, e.`职位类型`, e.`薪资类型`, "
            + "e.`部门名称1`, e.`部门名称2`, e.`部门名称3`, e.`职级`, e.`办公地点`, e.`司龄`, e.`派遣公司`, "
            + "e.`emp_no_norm`, "
            + "ROW_NUMBER() OVER (PARTITION BY e.`emp_no_norm` ORDER BY e.`编号` DESC) AS rn "
            + "FROM st_employee_info e "
            + "INNER JOIN target_emp t ON t.emp_no = e.`emp_no_norm` "
            + "WHERE e.`工号` IS NOT NULL AND e.`emp_no_norm` <> ''"
            + ") "
            + "SELECT b.`薪资月份` AS month, b.`工号` AS emp_no, b.`姓名` AS bill_name, "
            + "e.`姓名` AS info_name, b.`应付工资` AS gross_pay, b.`单位社保` AS employer_social, "
            + "b.`单位公积金` AS employer_fund, b.`年终奖` AS year_end_bonus, b.`离职补贴` AS severance, "
            + "b.`个人所得税` AS income_tax, b.`个人社保` AS personal_social, b.`个人公积金` AS personal_fund, "
            + "b.`夜班补贴` AS night_allowance, b.`加班费` AS overtime_pay, "
            + "b.`奖金(项目奖及其他)` AS project_bonus, b.`有薪假别工资` AS paid_leave_pay, "
            + "b.`实发工资` AS net_salary, e.`职位类型` AS position_type, e.`薪资类型` AS salary_type, "
            + "e.`司龄` AS seniority, e.`职级` AS job_level, e.`部门名称1` AS department1, "
            + "e.`部门名称2` AS department2, e.`部门名称3` AS department3, "
            + "e.`办公地点` AS location, e.`派遣公司` AS dispatch_company, e.`学历` AS education, "
            + "e.`在职情况` AS employment_status "
            + "FROM st_emp_salary_bill b "
            + "LEFT JOIN ranked_employee e ON e.rn = 1 AND e.`emp_no_norm` = TRIM(b.`工号`) "
            + "WHERE b.`薪资月份` BETWEEN ? AND ?";

    private final JdbcTemplate jdbc;

    public SalaryAnalysisRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<String> availableMonths() {
        return jdbc.queryForList(
            "SELECT DISTINCT `薪资月份` FROM st_emp_salary_bill "
                + "WHERE `薪资月份` IS NOT NULL ORDER BY 1",
            String.class);
    }

    public List<SalaryBillRow> billsByMonthRange(String startMonth, String endMonth) {
        return jdbc.query(
            BILLS_BY_MONTH_RANGE_SQL,
            (rs, i) -> new SalaryBillRow(
                rs.getString("month"),
                rs.getString("emp_no"),
                rs.getString("bill_name"),
                rs.getString("info_name"),
                rs.getBigDecimal("gross_pay"),
                rs.getBigDecimal("employer_social"),
                rs.getBigDecimal("employer_fund"),
                rs.getBigDecimal("year_end_bonus"),
                rs.getBigDecimal("severance"),
                rs.getBigDecimal("income_tax"),
                rs.getBigDecimal("personal_social"),
                rs.getBigDecimal("personal_fund"),
                rs.getBigDecimal("night_allowance"),
                rs.getBigDecimal("overtime_pay"),
                rs.getBigDecimal("project_bonus"),
                rs.getBigDecimal("paid_leave_pay"),
                rs.getBigDecimal("net_salary"),
                rs.getString("position_type"),
                rs.getString("salary_type"),
                rs.getString("seniority"),
                rs.getString("job_level"),
                rs.getString("department1"),
                rs.getString("department2"),
                rs.getString("department3"),
                rs.getString("location"),
                rs.getString("dispatch_company"),
                rs.getString("education"),
                rs.getString("employment_status")),
            startMonth, endMonth, startMonth, endMonth);
    }

    public record SalaryBillRow(
        String month,
        String empNo,
        String billName,
        String infoName,
        BigDecimal grossPay,
        BigDecimal employerSocial,
        BigDecimal employerFund,
        BigDecimal yearEndBonus,
        BigDecimal severance,
        BigDecimal incomeTax,
        BigDecimal personalSocial,
        BigDecimal personalFund,
        BigDecimal nightAllowance,
        BigDecimal overtimePay,
        BigDecimal projectBonus,
        BigDecimal paidLeavePay,
        BigDecimal netSalary,
        String positionType,
        String salaryType,
        String seniority,
        String jobLevel,
        String department1,
        String department2,
        String department3,
        String location,
        String dispatchCompany,
        String education,
        String employmentStatus
    ) {
    }
}
