package com.xh.bi.hr.dto;

import java.time.LocalDate;
import java.util.List;

public record HrOverviewResponse(String asOf, List<HrMetric> metrics) {

    public static HrOverviewResponse empty() {
        return new HrOverviewResponse(LocalDate.now().toString(), List.of());
    }
}
