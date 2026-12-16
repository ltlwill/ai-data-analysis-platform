package com.xh.bi.system.menu.dto;

public record MenuSaveRequest(
    Long parentId,
    String nodeType,
    String title,
    String routeName,
    String linkType,
    String externalUrl,
    String openMode,
    String icon,
    String permissionCode,
    String description,
    Integer sort,
    Boolean showInPortal,
    Boolean cacheEnabled,
    Integer status,
    Boolean requireAuth,
    String accessMode) {

    public MenuSaveRequest(Long parentId,
                           String nodeType,
                           String title,
                           String routeName,
                           String linkType,
                           String externalUrl,
                           String openMode,
                           String icon,
                           String permissionCode,
                           String description,
                           Integer sort,
                           Boolean showInPortal,
                           Boolean cacheEnabled,
                           Integer status) {
        this(parentId, nodeType, title, routeName, linkType, externalUrl, openMode, icon,
            permissionCode, description, sort, showInPortal, cacheEnabled, status, null, null);
    }

    public MenuSaveRequest(Long parentId,
                           String nodeType,
                           String title,
                           String routeName,
                           String linkType,
                           String externalUrl,
                           String openMode,
                           String icon,
                           String permissionCode,
                           String description,
                           Integer sort,
                           Boolean showInPortal,
                           Boolean cacheEnabled,
                           Integer status,
                           Boolean requireAuth) {
        this(parentId, nodeType, title, routeName, linkType, externalUrl, openMode, icon,
            permissionCode, description, sort, showInPortal, cacheEnabled, status, requireAuth, null);
    }
}
