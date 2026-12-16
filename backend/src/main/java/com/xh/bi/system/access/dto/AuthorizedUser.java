package com.xh.bi.system.access.dto;

import java.util.List;

public record AuthorizedUser(String empNo, String empName, List<String> permissions) {
}
