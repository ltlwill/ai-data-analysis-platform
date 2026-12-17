package com.xh.bi.hr.salary.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.xh.bi.framework.common.ApiResponse;
import com.xh.bi.framework.common.BizException;
import com.xh.bi.framework.security.PermissionCodes;
import com.xh.bi.hr.salary.dto.SalaryOverviewResponse;
import com.xh.bi.hr.salary.service.SalaryAnalysisService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/hr/salary")
public class SalaryAnalysisController {

    private final SalaryAnalysisService service;

    public SalaryAnalysisController(SalaryAnalysisService service) {
        this.service = service;
    }

    @GetMapping("/overview")
    @SaCheckPermission(PermissionCodes.HR_SALARY_VIEW)
    public ApiResponse<SalaryOverviewResponse> overview(
        @RequestParam(required = false) String year,
        @RequestParam(required = false) String month,
        @RequestParam(required = false) String positionType,
        @RequestParam(required = false) String location,
        @RequestParam(required = false) String employmentType,
        @RequestParam(defaultValue = "false") boolean refresh
    ) {
        try {
            return ApiResponse.ok(service.overview(
                year, month, positionType, location, employmentType, refresh));
        } catch (IllegalArgumentException e) {
            throw new BizException(e.getMessage());
        }
    }
}
