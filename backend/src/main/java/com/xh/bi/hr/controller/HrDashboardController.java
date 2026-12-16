package com.xh.bi.hr.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.xh.bi.framework.common.ApiResponse;
import com.xh.bi.framework.security.PermissionCodes;
import com.xh.bi.hr.dto.HrOverviewResponse;
import com.xh.bi.hr.service.HrDashboardService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/hr")
public class HrDashboardController {

    private final HrDashboardService service;

    public HrDashboardController(HrDashboardService service) {
        this.service = service;
    }

    @GetMapping("/overview")
    @SaCheckPermission(PermissionCodes.HR_VIEW)
    public ApiResponse<HrOverviewResponse> overview() {
        return ApiResponse.ok(service.overview());
    }
}
