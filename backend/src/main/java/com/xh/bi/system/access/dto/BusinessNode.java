package com.xh.bi.system.access.dto;

import java.util.List;

public record BusinessNode(String code, String name, int sort, int status, List<PermissionNode> permissions) {
}
