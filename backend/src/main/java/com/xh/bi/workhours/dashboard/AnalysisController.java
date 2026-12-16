package com.xh.bi.workhours.dashboard;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.xh.bi.workhours.dashboard.dto.OverviewResponse;
import com.xh.bi.framework.common.ApiResponse;
import com.xh.bi.framework.common.BizException;
import com.xh.bi.framework.security.PermissionCodes;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/analysis")
public class AnalysisController {

    private final AnalysisService service;

    public AnalysisController(AnalysisService service) {
        this.service = service;
    }

    @GetMapping("/overview")
    @SaCheckPermission(PermissionCodes.WORKHOURS_VIEW)
    public ApiResponse<OverviewResponse> overview(
        @RequestParam(required = false) String start,
        @RequestParam(required = false) String end,
        @RequestParam(defaultValue = "false") boolean refresh
    ) {
        try {
            return ApiResponse.ok(service.overview(start, end, refresh));
        } catch (IllegalArgumentException e) {
            throw new BizException(e.getMessage());
        }
    }
}
