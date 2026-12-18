package com.xh.bi.hr.salary.service;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.xh.bi.hr.salary.dto.SalaryOverviewResponse;
import com.xh.bi.hr.salary.dto.SalaryOverviewResponse.CostItem;
import com.xh.bi.hr.salary.dto.SalaryOverviewResponse.DepartmentMetric;
import com.xh.bi.hr.salary.dto.SalaryOverviewResponse.DimensionMetric;
import com.xh.bi.hr.salary.dto.SalaryOverviewResponse.FilterOptions;
import com.xh.bi.hr.salary.dto.SalaryOverviewResponse.KpiComparison;
import com.xh.bi.hr.salary.dto.SalaryOverviewResponse.KpiGroup;
import com.xh.bi.hr.salary.dto.SalaryOverviewResponse.MetricChange;
import com.xh.bi.hr.salary.dto.SalaryOverviewResponse.MonthlyComparison;
import com.xh.bi.hr.salary.dto.SalaryOverviewResponse.MultiDimension;
import com.xh.bi.hr.salary.dto.SalaryOverviewResponse.PeriodComparison;
import com.xh.bi.hr.salary.dto.SalaryOverviewResponse.SalaryDetailRow;
import com.xh.bi.hr.salary.repository.SalaryAnalysisRepository;
import com.xh.bi.hr.salary.repository.SalaryAnalysisRepository.SalaryBillRow;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

@Service
public class SalaryAnalysisService {

    private static final BigDecimal ZERO_MONEY = new BigDecimal("0.00");
    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final Pattern YEAR_PATTERN = Pattern.compile("^\\d{4}$");
    private static final Pattern MONTH_PATTERN = Pattern.compile("^\\d{4}-\\d{2}$");
    private static final List<String> POSITION_OPTIONS = List.of("IDL", "DL");
    private static final List<String> LOCATION_OPTIONS = List.of("东莞", "深圳");
    private static final List<String> EMPLOYMENT_OPTIONS = List.of("正式", "派遣");
    private static final List<String> COST_NAMES = List.of("应付工资", "单位社保", "单位公积金", "离职补贴", "年终奖");
    private static final Duration CACHE_TTL = Duration.ofSeconds(60);
    private static final String AVAILABLE_MONTHS_KEY = "available_months";

    private final SalaryAnalysisRepository repo;
    private final Cache<String, List<String>> availableMonthsCache = Caffeine.newBuilder()
        .expireAfterWrite(CACHE_TTL)
        .maximumSize(1)
        .build();
    private final Cache<String, SalaryOverviewResponse> overviewCache = Caffeine.newBuilder()
        .expireAfterWrite(CACHE_TTL)
        .maximumSize(128)
        .build();

    public SalaryAnalysisService(SalaryAnalysisRepository repo) {
        this.repo = repo;
    }

    public SalaryOverviewResponse overview(
        String rawYear,
        String rawMonth,
        String rawPositionType,
        String rawLocation,
        String rawEmploymentType
    ) {
        return overview(rawYear, rawMonth, rawPositionType, rawLocation, rawEmploymentType, false);
    }

    public SalaryOverviewResponse overview(
        String rawYear,
        String rawMonth,
        String rawPositionType,
        String rawLocation,
        String rawEmploymentType,
        boolean refresh
    ) {
        String requestedYear = normalizeYear(rawYear);
        String requestedMonth = normalizeMonth(rawMonth);
        String positionType = normalizeOption(rawPositionType, POSITION_OPTIONS, "职位类型");
        String location = normalizeOption(rawLocation, LOCATION_OPTIONS, "办公地点");
        String employmentType = normalizeOption(rawEmploymentType, EMPLOYMENT_OPTIONS, "用工类型");
        if (requestedMonth != null && requestedYear != null && !requestedMonth.startsWith(requestedYear + "-")) {
            throw new IllegalArgumentException("月份与所选年份不匹配");
        }

        String cacheKey = String.join("|",
            String.valueOf(requestedYear),
            String.valueOf(requestedMonth),
            String.valueOf(positionType),
            String.valueOf(location),
            String.valueOf(employmentType));
        if (!refresh) {
            SalaryOverviewResponse cached = overviewCache.getIfPresent(cacheKey);
            if (cached != null) {
                return cached;
            }
        }

        SalaryOverviewResponse result = computeOverview(
            requestedYear, requestedMonth, positionType, location, employmentType, refresh);
        overviewCache.put(cacheKey, result);
        return result;
    }

    private SalaryOverviewResponse computeOverview(
        String requestedYear,
        String requestedMonth,
        String positionType,
        String location,
        String employmentType,
        boolean refresh
    ) {
        List<String> availableMonths = availableMonths(refresh);
        String latestMonth = CollUtil.isEmpty(availableMonths) ? null : availableMonths.get(availableMonths.size() - 1);
        List<String> years = availableMonths.stream()
            .map(month -> month.substring(0, 4))
            .distinct()
            .sorted(Comparator.reverseOrder())
            .toList();
        List<String> monthsDesc = availableMonths.stream()
            .sorted(Comparator.reverseOrder())
            .toList();
        FilterOptions filterOptions = new FilterOptions(
            years, monthsDesc, POSITION_OPTIONS, LOCATION_OPTIONS, EMPLOYMENT_OPTIONS);

        if (requestedYear == null && requestedMonth == null && latestMonth == null) {
            return empty(null, filterOptions);
        }
        String year = requestedYear;
        if (year == null) {
            year = requestedMonth != null ? requestedMonth.substring(0, 4) : latestMonth.substring(0, 4);
        }
        boolean allMonths = requestedYear != null && requestedMonth == null;
        String month = requestedMonth;
        if (month == null && !allMonths) {
            month = latestMonthForYear(monthsDesc, year);
        }

        String targetYear = year;
        String previousYear = String.format("%04d", Integer.parseInt(targetYear) - 1);
        List<SalaryRecord> rangeRecords = repo.billsByMonthRange(previousYear + "-01", targetYear + "-12").stream()
            .map(this::toRecord)
            .filter(record -> matches(record, positionType, location, employmentType))
            .toList();
        List<SalaryRecord> yearRecords = rangeRecords.stream()
            .filter(record -> StrUtil.isNotEmpty(record.month()) && record.month().startsWith(targetYear + "-"))
            .toList();
        String targetMonth = month;
        List<SalaryRecord> monthRecords = allMonths
            ? yearRecords
            : targetMonth == null
                ? List.of()
                : yearRecords.stream().filter(record -> targetMonth.equals(record.month())).toList();
        KpiGroup monthlyGroup = kpi(monthRecords);
        KpiGroup yearlyGroup = kpi(yearRecords);

        return new SalaryOverviewResponse(
            allMonths ? latestMonthForYear(monthsDesc, year) : month,
            filterOptions,
            monthlyGroup,
            yearlyGroup,
            buildComparison(allMonths ? null : month, targetYear, previousYear, monthlyGroup, yearlyGroup,
                availableMonths, rangeRecords),
            costComposition(monthRecords),
            departmentMetrics(monthRecords),
            multiDimension(monthRecords),
            details(monthRecords));
    }

    private List<String> availableMonths(boolean refresh) {
        if (refresh) {
            List<String> months = queryAvailableMonths();
            availableMonthsCache.put(AVAILABLE_MONTHS_KEY, months);
            return months;
        }
        return availableMonthsCache.get(AVAILABLE_MONTHS_KEY, key -> queryAvailableMonths());
    }

    private List<String> queryAvailableMonths() {
        return repo.availableMonths().stream()
            .map(SalaryTransform::trimToNull)
            .filter(month -> month != null)
            .distinct()
            .sorted()
            .toList();
    }

    private SalaryOverviewResponse empty(String asOfMonth, FilterOptions filterOptions) {
        return new SalaryOverviewResponse(
            asOfMonth,
            filterOptions,
            emptyKpi(),
            emptyKpi(),
            emptyComparison(),
            COST_NAMES.stream().map(name -> new CostItem(name, ZERO_MONEY)).toList(),
            List.of(),
            new MultiDimension(List.of(), List.of(), List.of()),
            List.of());
    }

    private KpiComparison emptyComparison() {
        return new KpiComparison(
            new MonthlyComparison(emptyPeriodComparison(), emptyPeriodComparison()),
            emptyPeriodComparison());
    }

    private PeriodComparison emptyPeriodComparison() {
        MetricChange none = new MetricChange(null, null);
        return new PeriodComparison(null, none, none, none, none);
    }

    private KpiComparison buildComparison(
        String month,
        String year,
        String previousYear,
        KpiGroup monthlyGroup,
        KpiGroup yearlyGroup,
        List<String> availableMonths,
        List<SalaryRecord> records
    ) {
        PeriodComparison mom = emptyPeriodComparison();
        PeriodComparison yoy = emptyPeriodComparison();
        if (month != null) {
            YearMonth current = YearMonth.parse(month);
            String previousMonth = current.minusMonths(1).toString();
            String previousYearMonth = current.minusYears(1).toString();
            mom = periodComparison(monthlyGroup, recordsForMonth(records, previousMonth), previousMonth);
            yoy = periodComparison(monthlyGroup, recordsForMonth(records, previousYearMonth), previousYearMonth);
        }

        List<String> currentYearMonths = availableMonths.stream()
            .filter(item -> MONTH_PATTERN.matcher(item).matches() && item.startsWith(year + "-"))
            .map(item -> item.substring(5, 7))
            .distinct()
            .sorted()
            .toList();
        Set<String> previousYearMonths = new LinkedHashSet<>();
        for (String monthNumber : currentYearMonths) {
            previousYearMonths.add(previousYear + "-" + monthNumber);
        }
        List<SalaryRecord> previousYearRecords = records.stream()
            .filter(record -> StrUtil.isNotEmpty(record.month()) && previousYearMonths.contains(record.month()))
            .toList();
        String previousYearPeriod = formatYearPeriod(previousYear, currentYearMonths);
        PeriodComparison yearly = periodComparison(yearlyGroup, previousYearRecords, previousYearPeriod);
        return new KpiComparison(new MonthlyComparison(mom, yoy), yearly);
    }

    private List<SalaryRecord> recordsForMonth(List<SalaryRecord> records, String month) {
        return records.stream().filter(record -> month.equals(record.month())).toList();
    }

    private PeriodComparison periodComparison(
        KpiGroup current,
        List<SalaryRecord> previousRecords,
        String previousPeriod
    ) {
        boolean hasPreviousData = CollUtil.isNotEmpty(previousRecords);
        KpiGroup previous = kpi(previousRecords);
        return new PeriodComparison(
            previousPeriod,
            change(current.laborCost(), previous.laborCost(), hasPreviousData),
            change(current.perCapitaCost(), previous.perCapitaCost(), hasPreviousData),
            change(current.salaryTotal(), previous.salaryTotal(), hasPreviousData),
            change(current.perCapitaSalary(), previous.perCapitaSalary(), hasPreviousData));
    }

    private MetricChange change(BigDecimal current, BigDecimal previous, boolean hasPreviousData) {
        if (!hasPreviousData) {
            return new MetricChange(null, null);
        }
        BigDecimal base = money(previous);
        BigDecimal rate = base.signum() == 0
            ? null
            : current.subtract(base).multiply(HUNDRED).divide(base, 2, RoundingMode.HALF_UP);
        return new MetricChange(base, rate);
    }

    private String formatYearPeriod(String previousYear, List<String> monthNumbers) {
        if (monthNumbers.size() == 12) {
            return previousYear + " 年";
        }
        return previousYear + " 年同期";
    }

    private KpiGroup emptyKpi() {
        return new KpiGroup(ZERO_MONEY, ZERO_MONEY, ZERO_MONEY, ZERO_MONEY, 0);
    }

    private String normalizeYear(String raw) {
        String value = SalaryTransform.trimToNull(raw);
        if (value == null) {
            return null;
        }
        if (!YEAR_PATTERN.matcher(value).matches()) {
            throw new IllegalArgumentException("年份格式应为 YYYY");
        }
        return value;
    }

    private String normalizeMonth(String raw) {
        String value = SalaryTransform.trimToNull(raw);
        if (value == null) {
            return null;
        }
        if (!MONTH_PATTERN.matcher(value).matches()) {
            throw new IllegalArgumentException("年月格式应为 YYYY-MM");
        }
        int month = Integer.parseInt(value.substring(5, 7));
        if (month < 1 || month > 12) {
            throw new IllegalArgumentException("年月格式应为 YYYY-MM");
        }
        return value;
    }

    private String normalizeOption(String raw, List<String> options, String label) {
        String value = SalaryTransform.trimToNull(raw);
        if (value == null) {
            return null;
        }
        if (!options.contains(value)) {
            throw new IllegalArgumentException(label + "筛选值无效");
        }
        return value;
    }

    private String latestMonthForYear(List<String> monthsDesc, String year) {
        return monthsDesc.stream().filter(month -> month.startsWith(year + "-")).findFirst().orElse(null);
    }

    private SalaryRecord toRecord(SalaryBillRow row) {
        return new SalaryRecord(
            SalaryTransform.trimToNull(row.month()),
            StrUtil.trimToEmpty(row.empNo()),
            SalaryTransform.transformName(row.billName(), row.infoName()),
            SalaryTransform.transformPositionType(row.positionType()),
            SalaryTransform.transformSalaryType(row.salaryType()),
            SalaryTransform.trimToNull(row.seniority()),
            SalaryTransform.transformSeniorityBand(row.seniority()),
            SalaryTransform.transformJobLevel(row.jobLevel()),
            SalaryTransform.transformDepartment(row.department1()),
            SalaryTransform.trimToNull(row.department2()),
            SalaryTransform.trimToNull(row.department3()),
            SalaryTransform.transformLocation(row.location()),
            SalaryTransform.transformEmploymentType(row.dispatchCompany()),
            SalaryTransform.transformEducation(row.education()),
            SalaryTransform.transformEmploymentStatus(row.employmentStatus()),
            nz(row.grossPay()),
            nz(row.employerSocial()),
            nz(row.employerFund()),
            nz(row.yearEndBonus()),
            nz(row.severance()),
            nz(row.incomeTax()),
            nz(row.personalSocial()),
            nz(row.personalFund()),
            nz(row.nightAllowance()),
            nz(row.overtimePay()),
            nz(row.projectBonus()),
            nz(row.paidLeavePay()),
            nz(row.netSalary()));
    }

    private boolean matches(
        SalaryRecord record,
        String positionType,
        String location,
        String employmentType
    ) {
        if (positionType != null && !positionType.equals(record.positionType())) {
            return false;
        }
        if (location != null && !location.equals(record.location())) {
            return false;
        }
        return employmentType == null || employmentType.equals(record.employmentType());
    }

    private KpiGroup kpi(List<SalaryRecord> records) {
        BigDecimal laborCost = sum(records, SalaryRecord::laborCost);
        BigDecimal salaryTotal = sum(records, SalaryRecord::grossPay);
        int headcount = headcount(records);
        return new KpiGroup(
            money(laborCost),
            perCapita(laborCost, headcount),
            money(salaryTotal),
            perCapita(salaryTotal, headcount),
            headcount);
    }

    private List<CostItem> costComposition(List<SalaryRecord> records) {
        return List.of(
            new CostItem("应付工资", money(sum(records, SalaryRecord::grossPay))),
            new CostItem("单位社保", money(sum(records, SalaryRecord::employerSocial))),
            new CostItem("单位公积金", money(sum(records, SalaryRecord::employerFund))),
            new CostItem("离职补贴", money(sum(records, SalaryRecord::severance))),
            new CostItem("年终奖", money(sum(records, SalaryRecord::yearEndBonus))));
    }

    private List<DepartmentMetric> departmentMetrics(List<SalaryRecord> records) {
        return departmentNodes(records, 1);
    }

    private List<DepartmentMetric> departmentNodes(List<SalaryRecord> records, int level) {
        Function<SalaryRecord, String> classifier = departmentClassifier(level);
        Function<SalaryRecord, String> rawChild = level < 3 ? rawDepartmentExtractor(level + 1) : null;
        Map<String, List<SalaryRecord>> groups = groupBy(records, classifier);
        List<DepartmentMetric> result = new ArrayList<>();
        for (Map.Entry<String, List<SalaryRecord>> entry : groups.entrySet()) {
            List<SalaryRecord> group = entry.getValue();
            int headcount = headcount(group);
            boolean hasChildren = rawChild != null
                && group.stream().anyMatch(record -> rawChild.apply(record) != null);
            List<DepartmentMetric> children = hasChildren
                ? departmentNodes(group, level + 1)
                : List.of();
            result.add(new DepartmentMetric(
                entry.getKey(),
                headcount,
                perCapita(sum(group, SalaryRecord::laborCost), headcount),
                perCapita(sum(group, SalaryRecord::grossPay), headcount),
                children));
        }
        result.sort(Comparator.comparing(DepartmentMetric::perCapitaCost).reversed()
            .thenComparing(DepartmentMetric::department));
        return result;
    }

    private Function<SalaryRecord, String> departmentClassifier(int level) {
        if (level == 1) {
            return SalaryRecord::department;
        }
        Function<SalaryRecord, String> raw = rawDepartmentExtractor(level);
        return record -> {
            String value = raw.apply(record);
            return value != null ? value : SalaryTransform.OTHER;
        };
    }

    private Function<SalaryRecord, String> rawDepartmentExtractor(int level) {
        if (level == 2) {
            return SalaryRecord::department2;
        }
        if (level == 3) {
            return SalaryRecord::department3;
        }
        return SalaryRecord::department;
    }

    private MultiDimension multiDimension(List<SalaryRecord> records) {
        return new MultiDimension(
            dimensionMetrics(records, SalaryRecord::jobLevel, SalaryTransform::compareJobLevelDesc),
            dimensionMetrics(records, SalaryRecord::seniorityBand, Comparator.comparingInt(
                SalaryTransform.SENIORITY_ORDER::indexOf)),
            dimensionMetrics(records, SalaryRecord::education, SalaryTransform::compareEducation));
    }

    private List<DimensionMetric> dimensionMetrics(
        List<SalaryRecord> records,
        Function<SalaryRecord, String> classifier,
        Comparator<String> nameOrder
    ) {
        Map<String, List<SalaryRecord>> groups = groupBy(records, classifier);
        List<DimensionMetric> result = new ArrayList<>();
        for (Map.Entry<String, List<SalaryRecord>> entry : groups.entrySet()) {
            List<SalaryRecord> group = entry.getValue();
            int headcount = headcount(group);
            result.add(new DimensionMetric(
                entry.getKey(),
                headcount,
                perCapita(sum(group, SalaryRecord::laborCost), headcount),
                perCapita(sum(group, SalaryRecord::grossPay), headcount)));
        }
        result.sort(Comparator.comparing(DimensionMetric::name, nameOrder));
        return result;
    }

    private List<SalaryDetailRow> details(List<SalaryRecord> records) {
        return records.stream()
            .sorted(Comparator.comparing(SalaryRecord::empNo).thenComparing(SalaryRecord::name))
            .map(record -> new SalaryDetailRow(
                record.empNo(),
                record.name(),
                record.positionType(),
                record.salaryType(),
                record.seniority(),
                record.jobLevel(),
                money(record.incomeTax()),
                money(record.personalSocial()),
                money(record.personalFund()),
                money(record.otherPay()),
                money(record.netSalary())))
            .toList();
    }

    private Map<String, List<SalaryRecord>> groupBy(
        List<SalaryRecord> records,
        Function<SalaryRecord, String> classifier
    ) {
        Map<String, List<SalaryRecord>> groups = new LinkedHashMap<>();
        for (SalaryRecord record : records) {
            groups.computeIfAbsent(classifier.apply(record), key -> new ArrayList<>()).add(record);
        }
        return groups;
    }

    private int headcount(List<SalaryRecord> records) {
        return (int) records.stream()
            .map(SalaryRecord::empNo)
            .filter(StrUtil::isNotBlank)
            .distinct()
            .count();
    }

    private BigDecimal sum(List<SalaryRecord> records, Function<SalaryRecord, BigDecimal> extractor) {
        BigDecimal total = BigDecimal.ZERO;
        for (SalaryRecord record : records) {
            total = total.add(extractor.apply(record));
        }
        return total;
    }

    private BigDecimal perCapita(BigDecimal total, int headcount) {
        if (headcount <= 0) {
            return ZERO_MONEY;
        }
        return total.divide(BigDecimal.valueOf(headcount), 2, RoundingMode.HALF_UP);
    }

    private BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal nz(BigDecimal value) {
        return ObjectUtil.defaultIfNull(value, BigDecimal.ZERO);
    }

    private record SalaryRecord(
        String month,
        String empNo,
        String name,
        String positionType,
        String salaryType,
        String seniority,
        String seniorityBand,
        String jobLevel,
        String department,
        String department2,
        String department3,
        String location,
        String employmentType,
        String education,
        String employmentStatus,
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
        BigDecimal netSalary
    ) {
        BigDecimal laborCost() {
            return grossPay.add(employerSocial).add(employerFund).add(yearEndBonus).add(severance);
        }

        BigDecimal otherPay() {
            return nightAllowance.add(overtimePay).add(projectBonus).add(paidLeavePay);
        }
    }
}
