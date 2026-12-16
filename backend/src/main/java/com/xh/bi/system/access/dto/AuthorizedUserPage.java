package com.xh.bi.system.access.dto;

import java.util.List;

public record AuthorizedUserPage(List<AuthorizedUser> items, long total) {
}
