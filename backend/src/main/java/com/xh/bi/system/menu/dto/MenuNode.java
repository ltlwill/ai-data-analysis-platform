package com.xh.bi.system.menu.dto;

import java.util.List;

public record MenuNode(
    Long id,
    Long parentId,
    String nodeType,
    String title,
    String routeName,
    String linkType,
    String externalUrl,
    String openMode,
    String icon,
    String permissionCode,
    String accessMode,
    String description,
    int sort,
    boolean showInPortal,
    boolean cacheEnabled,
    int status,
    boolean core,
    List<MenuNode> children) {
}
