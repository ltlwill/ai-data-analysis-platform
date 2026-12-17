package com.xh.bi.hr.salary.dto;

import java.math.BigDecimal;
import java.util.List;

public record SalaryOverviewResponse(
    String asOfMonth,
    FilterOptions filterOptions,
    KpiGroup monthly,
    KpiGroup yearly,
    KpiComparison comparison,
    List<CostItem> costComposition,
    List<DepartmentMetric> departmentComparison,
    MultiDimension multiDimension,
    List<SalaryDetailRow> details
) {

    public record FilterOptions(
        List<String> years,
        List<String> months,
        List<String> positions,
        List<String> locations,
        List<String> employmentTypes
    ) {
    }

    public record KpiGroup(
        BigDecimal laborCost,
        BigDecimal perCapitaCost,
        BigDecimal salaryTotal,
        BigDecimal perCapitaSalary,
        int headcount
    ) {
    }

    public record KpiComparison(
        MonthlyComparison monthly,
        PeriodComparison yearly
    ) {
    }

    public record MonthlyComparison(
        PeriodComparison mom,
        PeriodComparison yoy
    ) {
    }

    public record PeriodComparison(
        String previousPeriod,
        MetricChange laborCost,
        MetricChange perCapitaCost,
        MetricChange salaryTotal,
        MetricChange perCapitaSalary
    ) {
    }

    public record MetricChange(
        BigDecimal previousValue,
        BigDecimal rate
    ) {
    }

    public record CostItem(String name, BigDecimal value) {
    }

    public record DepartmentMetric(
        String department,
        int headcount,
        BigDecimal perCapitaCost,
        BigDecimal perCapitaSalary,
        List<DepartmentMetric> children
    ) {
    }

    public record MultiDimension(
        List<DimensionMetric> jobLevel,
        List<DimensionMetric> seniority,
        List<DimensionMetric> education
    ) {
    }

    public record DimensionMetric(
        String name,
        int headcount,
        BigDecimal perCapitaCost,
        BigDecimal perCapitaSalary
    ) {
    }

    public record SalaryDetailRow(
        String empNo,
        String name,
        String positionType,
        String salaryType,
        String seniority,
        String jobLevel,
        BigDecimal tax,
        BigDecimal socialInsurance,
        BigDecimal housingFund,
        BigDecimal other,
        BigDecimal netSalary
    ) {
    }
}
