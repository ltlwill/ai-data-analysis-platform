package com.xh.bi.system.access.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.stp.StpUtil;
import com.xh.bi.framework.common.ApiResponse;
import com.xh.bi.framework.security.PermissionCodes;
import com.xh.bi.system.access.dto.AuthorizedUserPage;
import com.xh.bi.system.access.dto.AuthorizedUserUpdate;
import com.xh.bi.system.access.dto.BusinessNode;
import com.xh.bi.system.access.dto.EmployeeOption;
import com.xh.bi.system.access.service.AccessService;
import com.xh.bi.system.access.service.EmployeeSearchService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/system/access")
public class AccessController {

    private final AccessService accessService;
    private final EmployeeSearchService employeeSearchService;

    public AccessController(AccessService accessService, EmployeeSearchService employeeSearchService) {
        this.accessService = accessService;
        this.employeeSearchService = employeeSearchService;
    }

    @GetMapping("/catalog")
    @SaCheckPermission(PermissionCodes.SYSTEM_ACCESS_MANAGE)
    public ApiResponse<List<BusinessNode>> catalog() {
        return ApiResponse.ok(accessService.catalog());
    }

    @GetMapping("/employees")
    @SaCheckPermission(PermissionCodes.SYSTEM_ACCESS_MANAGE)
    public ApiResponse<List<EmployeeOption>> employees(@RequestParam(defaultValue = "") String keyword) {
        return ApiResponse.ok(employeeSearchService.search(keyword));
    }

    @GetMapping("/users")
    @SaCheckPermission(PermissionCodes.SYSTEM_ACCESS_MANAGE)
    public ApiResponse<AuthorizedUserPage> users(
            @RequestParam(defaultValue = "") String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(accessService.authorizedUsers(keyword, page, size));
    }

    @GetMapping("/users/{empNo}/permissions")
    @SaCheckPermission(PermissionCodes.SYSTEM_ACCESS_MANAGE)
    public ApiResponse<List<String>> permissionsOf(@PathVariable String empNo) {
        return ApiResponse.ok(accessService.permissionsOf(empNo));
    }

    @PutMapping("/users/{empNo}/permissions")
    @SaCheckPermission(PermissionCodes.SYSTEM_ACCESS_MANAGE)
    public ApiResponse<List<String>> savePermissions(
            @PathVariable String empNo,
            @RequestBody @Valid AuthorizedUserUpdate body) {
        return ApiResponse.ok(accessService.saveUserPermissions(
            empNo,
            body,
            StpUtil.getLoginIdAsString(),
            StpUtil.hasPermission(PermissionCodes.SYSTEM_ADMIN)));
    }
}
