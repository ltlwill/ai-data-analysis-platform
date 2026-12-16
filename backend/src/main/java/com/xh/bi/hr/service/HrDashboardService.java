package com.xh.bi.hr.service;

import com.xh.bi.hr.dto.HrOverviewResponse;
import org.springframework.stereotype.Service;

@Service
public class HrDashboardService {

    public HrOverviewResponse overview() {
        return HrOverviewResponse.empty();
    }
}
