package com.xh.bi.system.access.dto;

import jakarta.validation.constraints.NotNull;

import java.util.List;

public record AuthorizedUserUpdate(String empName, @NotNull List<String> permissions) {
}
