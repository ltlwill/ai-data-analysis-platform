package com.xh.bi.hr.salary.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.xh.bi.hr.salary.dto.SalaryOverviewResponse;
import com.xh.bi.hr.salary.dto.SalaryOverviewResponse.CostItem;
import com.xh.bi.hr.salary.dto.SalaryOverviewResponse.DepartmentMetric;
import com.xh.bi.hr.salary.dto.SalaryOverviewResponse.DimensionMetric;
import com.xh.bi.hr.salary.dto.SalaryOverviewResponse.KpiGroup;
import com.xh.bi.hr.salary.dto.SalaryOverviewResponse.MetricChange;
import com.xh.bi.hr.salary.dto.SalaryOverviewResponse.PeriodComparison;
import com.xh.bi.hr.salary.dto.SalaryOverviewResponse.SalaryDetailRow;
import com.xh.bi.hr.salary.repository.SalaryAnalysisRepository;
import com.xh.bi.hr.salary.repository.SalaryAnalysisRepository.SalaryBillRow;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class SalaryAnalysisServiceTest {

    @Test
    void computesMonthlyYearlyMetricsChartsAndDetails() {
        SalaryAnalysisRepository repo = repository();
        SalaryAnalysisService service = new SalaryAnalysisService(repo);

        SalaryOverviewResponse result = service.overview(null, null, null, null, null);

        assertEquals("2026-10", result.asOfMonth());
        assertEquals(List.of("2026"), result.filterOptions().years());
        assertEquals(List.of("2026-10", "2026-09"), result.filterOptions().months());
        assertEquals(List.of("IDL", "DL"), result.filterOptions().positions());
        assertEquals(new KpiGroup(
            new BigDecimal("15500.00"),
            new BigDecimal("7750.00"),
            new BigDecimal("13000.00"),
            new BigDecimal("6500.00"),
            2), result.monthly());
        assertEquals(new KpiGroup(
            new BigDecimal("26200.00"),
            new BigDecimal("8733.33"),
            new BigDecimal("22000.00"),
            new BigDecimal("7333.33"),
            3), result.yearly());
        assertEquals(List.of(
            new CostItem("应付工资", new BigDecimal("13000.00")),
            new CostItem("单位社保", new BigDecimal("1300.00")),
            new CostItem("单位公积金", new BigDecimal("700.00")),
            new CostItem("离职补贴", new BigDecimal("300.00")),
            new CostItem("年终奖", new BigDecimal("200.00"))), result.costComposition());
        assertEquals(List.of(
            new DepartmentMetric("其他", 1, new BigDecimal("8400.00"), new BigDecimal("7000.00"), List.of()),
            new DepartmentMetric("研发部", 1, new BigDecimal("7100.00"), new BigDecimal("6000.00"), List.of())),
            result.departmentComparison());
        assertEquals(List.of(
            new DimensionMetric("7.1", 1, new BigDecimal("8400.00"), new BigDecimal("7000.00")),
            new DimensionMetric("3", 1, new BigDecimal("7100.00"), new BigDecimal("6000.00"))),
            result.multiDimension().jobLevel());
        assertEquals(List.of(
            new DimensionMetric("一年以下", 1, new BigDecimal("7100.00"), new BigDecimal("6000.00")),
            new DimensionMetric("其他", 1, new BigDecimal("8400.00"), new BigDecimal("7000.00"))),
            result.multiDimension().seniority());
        assertEquals(List.of(
            new DimensionMetric("本科", 1, new BigDecimal("7100.00"), new BigDecimal("6000.00")),
            new DimensionMetric("大专", 1, new BigDecimal("8400.00"), new BigDecimal("7000.00"))),
            result.multiDimension().education());
        assertEquals(List.of(
            new SalaryDetailRow("E1", "张三", "IDL", "时薪", "0.5", "3",
                new BigDecimal("80.00"), new BigDecimal("200.00"), new BigDecimal("100.00"),
                new BigDecimal("310.00"), new BigDecimal("5500.00")),
            new SalaryDetailRow("E3", "王五", "DL", "时薪", null, "7.1",
                new BigDecimal("100.00"), new BigDecimal("300.00"), new BigDecimal("150.00"),
                new BigDecimal("220.00"), new BigDecimal("6000.00"))),
            result.details());
        assertComparison(result.comparison().monthly().mom(), "2026-09",
            new MetricChange(new BigDecimal("10700.00"), new BigDecimal("44.86")),
            new MetricChange(new BigDecimal("5350.00"), new BigDecimal("44.86")),
            new MetricChange(new BigDecimal("9000.00"), new BigDecimal("44.44")),
            new MetricChange(new BigDecimal("4500.00"), new BigDecimal("44.44")));
        assertComparison(result.comparison().monthly().yoy(), "2025-10",
            new MetricChange(null, null), new MetricChange(null, null),
            new MetricChange(null, null), new MetricChange(null, null));
        assertComparison(result.comparison().yearly(), "2025 年同期",
            new MetricChange(null, null), new MetricChange(null, null),
            new MetricChange(null, null), new MetricChange(null, null));
    }

    @Test
    void buildsThreeLevelDepartmentTreeWithPerCapitaMetrics() {
        SalaryAnalysisRepository repo = mock(SalaryAnalysisRepository.class);
        when(repo.availableMonths()).thenReturn(List.of("2026-10"));
        when(repo.billsByMonthRange("2025-01", "2026-12")).thenReturn(List.of(
            billDept("2026-10", "E1", "研发中心", "研发一部", "前端组", "10000"),
            billDept("2026-10", "E2", "研发中心", "研发一部", "后端组", "6000"),
            billDept("2026-10", "E3", "研发中心", "研发二部", null, "8000"),
            billDept("2026-10", "E4", "制造部", "生产一部", null, "4000"),
            billDept("2026-10", "E5", "研发中心", "研发一部", null, "2000")));

        List<DepartmentMetric> tree = new SalaryAnalysisService(repo)
            .overview("2026", "2026-10", null, null, null)
            .departmentComparison();

        assertEquals(2, tree.size());
        DepartmentMetric rd = tree.get(0);
        assertEquals("研发中心", rd.department());
        assertEquals(4, rd.headcount());
        assertEquals(new BigDecimal("6500.00"), rd.perCapitaCost());
        assertEquals(2, rd.children().size());
        DepartmentMetric team2 = rd.children().get(0);
        assertEquals("研发二部", team2.department());
        assertEquals(1, team2.headcount());
        assertEquals(new BigDecimal("8000.00"), team2.perCapitaCost());
        assertTrue(team2.children().isEmpty());
        DepartmentMetric team1 = rd.children().get(1);
        assertEquals("研发一部", team1.department());
        assertEquals(3, team1.headcount());
        assertEquals(new BigDecimal("6000.00"), team1.perCapitaCost());
        assertEquals(List.of("前端组", "后端组", "其他"), team1.children().stream()
            .map(DepartmentMetric::department).toList());
        assertEquals(new BigDecimal("2000.00"), team1.children().get(2).perCapitaCost());
        assertTrue(team1.children().stream().allMatch(node -> node.children().isEmpty()));
        DepartmentMetric mfg = tree.get(1);
        assertEquals("制造部", mfg.department());
        assertEquals("生产一部", mfg.children().get(0).department());
        assertTrue(mfg.children().get(0).children().isEmpty());
    }

    @Test
    void aggregatesWholeYearWhenMonthFilterIsAll() {
        SalaryAnalysisService service = new SalaryAnalysisService(repository());

        SalaryOverviewResponse result = service.overview("2026", null, null, null, null);

        assertEquals("2026-10", result.asOfMonth());
        assertEquals(result.yearly(), result.monthly());
        assertEquals(new BigDecimal("22000.00"), result.costComposition().get(0).value());
        assertNull(result.comparison().monthly().mom().previousPeriod());
        assertNull(result.comparison().monthly().yoy().previousPeriod());
        assertEquals(4, result.details().size());
    }

    @Test
    void computesNaturalMonthAndYearToDateComparisons() {
        SalaryAnalysisRepository repo = comparisonRepository();
        SalaryAnalysisService service = new SalaryAnalysisService(repo);

        SalaryOverviewResponse result = service.overview("2026", "2026-10", null, null, null);

        assertEquals(new KpiGroup(
            new BigDecimal("2300.00"),
            new BigDecimal("2300.00"),
            new BigDecimal("2000.00"),
            new BigDecimal("2000.00"),
            1), result.monthly());
        assertComparison(result.comparison().monthly().mom(), "2026-09",
            new MetricChange(new BigDecimal("1150.00"), new BigDecimal("100.00")),
            new MetricChange(new BigDecimal("1150.00"), new BigDecimal("100.00")),
            new MetricChange(new BigDecimal("1000.00"), new BigDecimal("100.00")),
            new MetricChange(new BigDecimal("1000.00"), new BigDecimal("100.00")));
        assertComparison(result.comparison().monthly().yoy(), "2025-10",
            new MetricChange(new BigDecimal("1500.00"), new BigDecimal("53.33")),
            new MetricChange(new BigDecimal("1500.00"), new BigDecimal("53.33")),
            new MetricChange(new BigDecimal("1000.00"), new BigDecimal("100.00")),
            new MetricChange(new BigDecimal("1000.00"), new BigDecimal("100.00")));
        assertComparison(result.comparison().yearly(), "2025 年同期",
            new MetricChange(new BigDecimal("2420.00"), new BigDecimal("42.56")),
            new MetricChange(new BigDecimal("2420.00"), new BigDecimal("42.56")),
            new MetricChange(new BigDecimal("1800.00"), new BigDecimal("66.67")),
            new MetricChange(new BigDecimal("1800.00"), new BigDecimal("66.67")));
    }

    @Test
    void comparesJanuaryAgainstPreviousDecemberAndLastYearJanuary() {
        SalaryAnalysisRepository repo = mock(SalaryAnalysisRepository.class);
        when(repo.availableMonths()).thenReturn(List.of("2025-01", "2025-12", "2026-01"));
        when(repo.billsByMonthRange("2025-01", "2026-12")).thenReturn(List.of(
            bill("2025-01", "E1", "甲", "甲", "500", "50", "20", "0", "0",
                "0", "0", "0", "0", "0", "0", "0", "400",
                "IDL", "2", "0.5", "3", "研发部", "深圳基地", null, "本科"),
            bill("2025-12", "E1", "甲", "甲", "1000", "100", "50", "0", "0",
                "0", "0", "0", "0", "0", "0", "0", "800",
                "IDL", "2", "0.5", "3", "研发部", "深圳基地", null, "本科"),
            bill("2026-01", "E1", "甲", "甲", "1200", "120", "60", "0", "0",
                "0", "0", "0", "0", "0", "0", "0", "950",
                "IDL", "2", "0.5", "3", "研发部", "深圳基地", null, "本科")));
        SalaryAnalysisService service = new SalaryAnalysisService(repo);

        SalaryOverviewResponse result = service.overview("2026", "2026-01", null, null, null);

        assertEquals("2025-12", result.comparison().monthly().mom().previousPeriod());
        assertEquals(new BigDecimal("20.00"),
            result.comparison().monthly().mom().laborCost().rate());
        assertEquals("2025-01", result.comparison().monthly().yoy().previousPeriod());
        assertEquals(new BigDecimal("142.11"),
            result.comparison().monthly().yoy().laborCost().rate());
        assertEquals("2025 年同期", result.comparison().yearly().previousPeriod());
        assertEquals(new BigDecimal("142.11"),
            result.comparison().yearly().laborCost().rate());
    }

    @Test
    void returnsNullRatesWhenPreviousPeriodMissingOrBaseZero() {
        SalaryAnalysisRepository missingRepo = repositoryWithoutPreviousPeriod();
        SalaryAnalysisService missingService = new SalaryAnalysisService(missingRepo);

        SalaryOverviewResponse missing = missingService.overview("2026", "2026-10", null, null, null);
        assertComparison(missing.comparison().monthly().mom(), "2026-09",
            new MetricChange(null, null), new MetricChange(null, null),
            new MetricChange(null, null), new MetricChange(null, null));
        assertComparison(missing.comparison().monthly().yoy(), "2025-10",
            new MetricChange(null, null), new MetricChange(null, null),
            new MetricChange(null, null), new MetricChange(null, null));
        assertComparison(missing.comparison().yearly(), "2025 年同期",
            new MetricChange(null, null), new MetricChange(null, null),
            new MetricChange(null, null), new MetricChange(null, null));

        SalaryAnalysisRepository zeroRepo = zeroBaseRepository();
        SalaryAnalysisService zeroService = new SalaryAnalysisService(zeroRepo);
        SalaryOverviewResponse zero = zeroService.overview("2026", "2026-10", null, null, null);
        assertComparison(zero.comparison().monthly().mom(), "2026-09",
            new MetricChange(new BigDecimal("1000.00"), new BigDecimal("-100.00")),
            new MetricChange(new BigDecimal("1000.00"), new BigDecimal("-100.00")),
            new MetricChange(new BigDecimal("1000.00"), new BigDecimal("-100.00")),
            new MetricChange(new BigDecimal("1000.00"), new BigDecimal("-100.00")));
        assertComparison(zero.comparison().monthly().yoy(), "2025-10",
            new MetricChange(new BigDecimal("0.00"), null),
            new MetricChange(new BigDecimal("0.00"), null),
            new MetricChange(new BigDecimal("0.00"), null),
            new MetricChange(new BigDecimal("0.00"), null));
    }

    @Test
    void appliesTransformedFiltersToBothYearlyAndMonthlyScopes() {
        SalaryAnalysisRepository repo = repository();
        SalaryAnalysisService service = new SalaryAnalysisService(repo);

        SalaryOverviewResponse dl = service.overview("2026", "2026-10", "DL", null, null);
        assertEquals(new KpiGroup(
            new BigDecimal("8400.00"),
            new BigDecimal("8400.00"),
            new BigDecimal("7000.00"),
            new BigDecimal("7000.00"),
            1), dl.monthly());
        assertEquals(new KpiGroup(
            new BigDecimal("13200.00"),
            new BigDecimal("6600.00"),
            new BigDecimal("11000.00"),
            new BigDecimal("5500.00"),
            2), dl.yearly());
        assertEquals(2, dl.details().size() + 1);
        assertEquals("2026-09", dl.comparison().monthly().mom().previousPeriod());
        assertEquals(new BigDecimal("75.00"), dl.comparison().monthly().mom().laborCost().rate());

        SalaryOverviewResponse dongguan = service.overview("2026", "2026-10", null, "东莞", null);
        assertEquals(1, dongguan.monthly().headcount());
        assertEquals(new BigDecimal("13000.00"), dongguan.yearly().laborCost());
        assertEquals(1, dongguan.yearly().headcount());
        assertEquals(new BigDecimal("20.34"),
            dongguan.comparison().monthly().mom().laborCost().rate());
        assertEquals(List.of("E1"), dongguan.details().stream().map(SalaryDetailRow::empNo).toList());

        SalaryOverviewResponse dispatched = service.overview("2026", "2026-10", null, null, "派遣");
        assertEquals(List.of("E3"), dispatched.details().stream().map(SalaryDetailRow::empNo).toList());
        assertEquals(1, dispatched.yearly().headcount());
        assertNull(dispatched.comparison().monthly().mom().laborCost().rate());
    }

    @Test
    void derivesYearAndMonthAndReturnsEmptyWhenNoSalaryData() {
        SalaryAnalysisService service = new SalaryAnalysisService(repository());

        SalaryOverviewResponse september = service.overview(null, "2026-09", null, null, null);
        assertEquals("2026-09", september.asOfMonth());
        assertEquals(new KpiGroup(
            new BigDecimal("10700.00"),
            new BigDecimal("5350.00"),
            new BigDecimal("9000.00"),
            new BigDecimal("4500.00"),
            2), september.monthly());
        assertEquals(new BigDecimal("26200.00"), september.yearly().laborCost());

        SalaryAnalysisRepository emptyRepo = mock(SalaryAnalysisRepository.class);
        when(emptyRepo.availableMonths()).thenReturn(List.of());
        SalaryOverviewResponse empty = new SalaryAnalysisService(emptyRepo).overview(null, null, null, null, null);
        assertNull(empty.asOfMonth());
        assertEquals(new KpiGroup(
            new BigDecimal("0.00"), new BigDecimal("0.00"), new BigDecimal("0.00"), new BigDecimal("0.00"), 0),
            empty.monthly());
        assertEquals(5, empty.costComposition().size());
        assertTrue(empty.details().isEmpty());
        assertTrue(empty.departmentComparison().isEmpty());
        assertTrue(empty.multiDimension().jobLevel().isEmpty());
        assertTrue(empty.multiDimension().seniority().isEmpty());
        assertTrue(empty.multiDimension().education().isEmpty());
        assertNull(empty.comparison().monthly().mom().previousPeriod());
        assertNull(empty.comparison().monthly().mom().laborCost().rate());
        assertNull(empty.comparison().monthly().yoy().laborCost().rate());
        assertNull(empty.comparison().yearly().laborCost().rate());
    }

    @Test
    void cachesOverviewAndAvailableMonthsUntilManualRefresh() {
        SalaryAnalysisRepository repo = repository();
        SalaryAnalysisService service = new SalaryAnalysisService(repo);

        SalaryOverviewResponse initial = service.overview("2026", "2026-10", null, null, null);
        SalaryOverviewResponse cached = service.overview("2026", "2026-10", null, null, null);

        assertEquals(initial, cached);
        verify(repo, times(1)).availableMonths();
        verify(repo, times(1)).billsByMonthRange("2025-01", "2026-12");

        SalaryOverviewResponse filtered = service.overview("2026", "2026-10", "DL", null, null);
        assertEquals(List.of("E3"), filtered.details().stream().map(SalaryDetailRow::empNo).toList());
        verify(repo, times(1)).availableMonths();
        verify(repo, times(2)).billsByMonthRange("2025-01", "2026-12");

        SalaryOverviewResponse refreshed = service.overview("2026", "2026-10", null, null, null, true);
        assertEquals(initial, refreshed);
        verify(repo, times(2)).availableMonths();
        verify(repo, times(3)).billsByMonthRange("2025-01", "2026-12");
    }

    @Test
    void manualRefreshReloadsAvailableMonths() {
        SalaryAnalysisRepository repo = mock(SalaryAnalysisRepository.class);
        when(repo.availableMonths()).thenReturn(List.of("2026-10"), List.of("2026-10", "2026-11"));
        when(repo.billsByMonthRange("2025-01", "2026-12")).thenReturn(List.of());
        SalaryAnalysisService service = new SalaryAnalysisService(repo);

        assertEquals(List.of("2026-10"),
            service.overview("2026", "2026-10", null, null, null).filterOptions().months());
        assertEquals(List.of("2026-10"),
            service.overview("2026", "2026-10", null, null, null).filterOptions().months());
        assertEquals(List.of("2026-11", "2026-10"),
            service.overview("2026", "2026-10", null, null, null, true).filterOptions().months());
        verify(repo, times(2)).availableMonths();
    }

    @Test
    void validatesQueryParametersAndYearMonthConsistency() {
        SalaryAnalysisService service = new SalaryAnalysisService(repository());

        assertThrows(IllegalArgumentException.class, () -> service.overview("26", null, null, null, null));
        assertThrows(IllegalArgumentException.class, () -> service.overview("2026", "2026-13", null, null, null));
        assertThrows(IllegalArgumentException.class, () -> service.overview("2026", "2025-10", null, null, null));
        assertThrows(IllegalArgumentException.class, () -> service.overview(null, null, "研发", null, null));
        assertThrows(IllegalArgumentException.class, () -> service.overview(null, null, null, "广州", null));
        assertThrows(IllegalArgumentException.class, () -> service.overview(null, null, null, null, "外包"));
    }

    private SalaryAnalysisRepository repository() {
        SalaryAnalysisRepository repo = mock(SalaryAnalysisRepository.class);
        when(repo.availableMonths()).thenReturn(List.of("2026-09", "2026-10"));
        when(repo.billsByMonthRange("2025-01", "2026-12")).thenReturn(List.of(
            bill("2026-09", "E1", "张三", "张三", "5000", "500", "300", "100", "0",
                "50", "200", "100", "20", "100", "30", "50", "4500",
                "IDL", "1", "0.5", "3", "研发部", "东莞基地", null, "本科"),
            bill("2026-09", "E2", " ", "李四", "4000", "400", "200", "0", "200",
                "20", "100", "50", "0", "0", "0", "0", "3800",
                "DL", "2", "4", "", "制造部", "深圳基地", "普工", "硕士"),
            bill("2026-10", "E1", "张三", "张三", "6000", "600", "300", "200", "0",
                "80", "200", "100", "10", "200", "40", "60", "5500",
                "IDL", "1", "0.5", "3", "研发部", "东莞基地", null, "本科"),
            bill("2026-10", "E3", "王五", "王五", "7000", "700", "400", "0", "300",
                "100", "300", "150", "0", "100", "50", "70", "6000",
                "DL", "计时", null, "7.1", " ", null, "深圳XX劳务派遣有限公司", "大专")));
        return repo;
    }

    private SalaryAnalysisRepository comparisonRepository() {
        SalaryAnalysisRepository repo = mock(SalaryAnalysisRepository.class);
        when(repo.availableMonths()).thenReturn(List.of("2025-09", "2025-10", "2026-09", "2026-10"));
        when(repo.billsByMonthRange("2025-01", "2026-12")).thenReturn(List.of(
            bill("2025-09", "E1", "甲", "甲", "800", "80", "40", "0", "0",
                "0", "0", "0", "0", "0", "0", "0", "700",
                "IDL", "2", "0.5", "3", "研发部", "深圳基地", null, "本科"),
            bill("2025-10", "E1", "甲", "甲", "1000", "400", "100", "0", "0",
                "0", "0", "0", "0", "0", "0", "0", "900",
                "IDL", "2", "0.5", "3", "研发部", "深圳基地", null, "本科"),
            bill("2026-09", "E1", "甲", "甲", "1000", "100", "50", "0", "0",
                "0", "0", "0", "0", "0", "0", "0", "800",
                "IDL", "2", "0.5", "3", "研发部", "深圳基地", null, "本科"),
            bill("2026-10", "E1", "甲", "甲", "2000", "200", "100", "0", "0",
                "0", "0", "0", "0", "0", "0", "0", "1600",
                "IDL", "2", "0.5", "3", "研发部", "深圳基地", null, "本科")));
        return repo;
    }

    private SalaryAnalysisRepository repositoryWithoutPreviousPeriod() {
        SalaryAnalysisRepository repo = mock(SalaryAnalysisRepository.class);
        when(repo.availableMonths()).thenReturn(List.of("2026-10"));
        when(repo.billsByMonthRange("2025-01", "2026-12")).thenReturn(List.of(
            bill("2026-10", "E1", "甲", "甲", "2000", "200", "100", "0", "0",
                "0", "0", "0", "0", "0", "0", "0", "1600",
                "IDL", "2", "0.5", "3", "研发部", "深圳基地", null, "本科")));
        return repo;
    }

    private SalaryAnalysisRepository zeroBaseRepository() {
        SalaryAnalysisRepository repo = mock(SalaryAnalysisRepository.class);
        when(repo.availableMonths()).thenReturn(List.of("2025-10", "2026-09", "2026-10"));
        when(repo.billsByMonthRange("2025-01", "2026-12")).thenReturn(List.of(
            bill("2025-10", "E1", "甲", "甲", "0", "0", "0", "0", "0",
                "0", "0", "0", "0", "0", "0", "0", "0",
                "IDL", "2", "0.5", "3", "研发部", "深圳基地", null, "本科"),
            bill("2026-09", "E1", "甲", "甲", "1000", "0", "0", "0", "0",
                "0", "0", "0", "0", "0", "0", "0", "800",
                "IDL", "2", "0.5", "3", "研发部", "深圳基地", null, "本科"),
            bill("2026-10", "E1", "甲", "甲", "0", "0", "0", "0", "0",
                "0", "0", "0", "0", "0", "0", "0", "0",
                "IDL", "2", "0.5", "3", "研发部", "深圳基地", null, "本科")));
        return repo;
    }

    private void assertComparison(
        PeriodComparison comparison,
        String previousPeriod,
        MetricChange laborCost,
        MetricChange perCapitaCost,
        MetricChange salaryTotal,
        MetricChange perCapitaSalary
    ) {
        assertEquals(previousPeriod, comparison.previousPeriod());
        assertEquals(laborCost, comparison.laborCost(), "laborCost");
        assertEquals(perCapitaCost, comparison.perCapitaCost(), "perCapitaCost");
        assertEquals(salaryTotal, comparison.salaryTotal(), "salaryTotal");
        assertEquals(perCapitaSalary, comparison.perCapitaSalary(), "perCapitaSalary");
    }

    private SalaryBillRow bill(
        String month,
        String empNo,
        String billName,
        String infoName,
        String grossPay,
        String employerSocial,
        String employerFund,
        String yearEndBonus,
        String severance,
        String incomeTax,
        String personalSocial,
        String personalFund,
        String nightAllowance,
        String overtimePay,
        String projectBonus,
        String paidLeavePay,
        String netSalary,
        String positionType,
        String salaryType,
        String seniority,
        String jobLevel,
        String department,
        String location,
        String dispatchCompany,
        String education
    ) {
        return new SalaryBillRow(
            month, empNo, billName, infoName,
            decimal(grossPay), decimal(employerSocial), decimal(employerFund),
            decimal(yearEndBonus), decimal(severance), decimal(incomeTax),
            decimal(personalSocial), decimal(personalFund), decimal(nightAllowance),
            decimal(overtimePay), decimal(projectBonus), decimal(paidLeavePay),
            decimal(netSalary), positionType, salaryType, seniority, jobLevel,
            department, null, null, location, dispatchCompany, education, "在职");
    }

    private SalaryBillRow billDept(
        String month,
        String empNo,
        String department1,
        String department2,
        String department3,
        String grossPay
    ) {
        return new SalaryBillRow(
            month, empNo, "甲", "甲",
            decimal(grossPay), decimal("0"), decimal("0"), decimal("0"), decimal("0"),
            decimal("0"), decimal("0"), decimal("0"), decimal("0"), decimal("0"),
            decimal("0"), decimal("0"), decimal("0"),
            "IDL", "2", "0.5", "3",
            department1, department2, department3, "深圳基地", null, "本科", "在职");
    }

    private BigDecimal decimal(String value) {
        return value == null ? null : new BigDecimal(value);
    }
}
