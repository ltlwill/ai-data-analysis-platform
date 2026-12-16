package com.xh.bi.system.auth.dto;

import java.util.List;

public record UserInfo(String empNo, String name, String workStatus, List<String> permissions) {
}
