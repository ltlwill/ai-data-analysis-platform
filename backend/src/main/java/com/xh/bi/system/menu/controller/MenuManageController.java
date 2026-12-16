package com.xh.bi.system.menu.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.xh.bi.framework.common.ApiResponse;
import com.xh.bi.framework.security.PermissionCodes;
import com.xh.bi.system.menu.dto.MenuNode;
import com.xh.bi.system.menu.dto.MenuPermissionOption;
import com.xh.bi.system.menu.dto.MenuSaveRequest;
import com.xh.bi.system.menu.service.MenuService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/system/menu")
public class MenuManageController {

    private final MenuService menuService;

    public MenuManageController(MenuService menuService) {
        this.menuService = menuService;
    }

    @GetMapping("/tree")
    @SaCheckPermission(PermissionCodes.SYSTEM_MENU_MANAGE)
    public ApiResponse<List<MenuNode>> tree() {
        return ApiResponse.ok(menuService.adminTree());
    }

    @GetMapping("/permission-options")
    @SaCheckPermission(PermissionCodes.SYSTEM_MENU_MANAGE)
    public ApiResponse<List<MenuPermissionOption>> permissionOptions() {
        return ApiResponse.ok(menuService.permissionOptions());
    }

    @PostMapping("/items")
    @SaCheckPermission(PermissionCodes.SYSTEM_MENU_MANAGE)
    public ApiResponse<MenuNode> create(@RequestBody MenuSaveRequest body) {
        return ApiResponse.ok(menuService.create(body));
    }

    @PutMapping("/items/{id}")
    @SaCheckPermission(PermissionCodes.SYSTEM_MENU_MANAGE)
    public ApiResponse<MenuNode> update(@PathVariable Long id, @RequestBody MenuSaveRequest body) {
        return ApiResponse.ok(menuService.update(id, body));
    }

    @DeleteMapping("/items/{id}")
    @SaCheckPermission(PermissionCodes.SYSTEM_MENU_MANAGE)
    public ApiResponse<Void> delete(@PathVariable Long id) {
        menuService.delete(id);
        return ApiResponse.ok(null);
    }
}
