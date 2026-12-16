package com.xh.bi.system.menu.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.xh.bi.framework.common.ApiResponse;
import com.xh.bi.system.menu.dto.MenuNode;
import com.xh.bi.system.menu.service.MenuService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/menu")
public class MenuController {

    private final MenuService menuService;

    public MenuController(MenuService menuService) {
        this.menuService = menuService;
    }

    @GetMapping("/current")
    public ApiResponse<List<MenuNode>> current() {
        return ApiResponse.ok(menuService.visibleTree(StpUtil.getPermissionList()));
    }
}
