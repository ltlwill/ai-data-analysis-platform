package com.xh.bi.system.menu.dto;

public record MenuPermissionOption(
    String code,
    String name,
    String bizCode,
    String bizName,
    String category,
    int status) {
}
