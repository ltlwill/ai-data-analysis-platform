package com.xh.bi.system.menu.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

@TableName("bi_menu")
public class BiMenu {

    @TableId(type = IdType.AUTO)
    private Long id;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Long parentId;
    private String nodeType;
    private String title;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String routeName;
    private String linkType;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String externalUrl;
    private String openMode;
    private String icon;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String permissionCode;
    private String accessMode;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String description;
    private Integer sort;
    private Integer showInPortal;
    private Integer cacheEnabled;
    private Integer status;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getParentId() { return parentId; }
    public void setParentId(Long parentId) { this.parentId = parentId; }
    public String getNodeType() { return nodeType; }
    public void setNodeType(String nodeType) { this.nodeType = nodeType; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getRouteName() { return routeName; }
    public void setRouteName(String routeName) { this.routeName = routeName; }
    public String getLinkType() { return linkType; }
    public void setLinkType(String linkType) { this.linkType = linkType; }
    public String getExternalUrl() { return externalUrl; }
    public void setExternalUrl(String externalUrl) { this.externalUrl = externalUrl; }
    public String getOpenMode() { return openMode; }
    public void setOpenMode(String openMode) { this.openMode = openMode; }
    public String getIcon() { return icon; }
    public void setIcon(String icon) { this.icon = icon; }
    public String getPermissionCode() { return permissionCode; }
    public void setPermissionCode(String permissionCode) { this.permissionCode = permissionCode; }
    public String getAccessMode() { return accessMode; }
    public void setAccessMode(String accessMode) { this.accessMode = accessMode; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public Integer getSort() { return sort; }
    public void setSort(Integer sort) { this.sort = sort; }
    public Integer getShowInPortal() { return showInPortal; }
    public void setShowInPortal(Integer showInPortal) { this.showInPortal = showInPortal; }
    public Integer getCacheEnabled() { return cacheEnabled; }
    public void setCacheEnabled(Integer cacheEnabled) { this.cacheEnabled = cacheEnabled; }
    public Integer getStatus() { return status; }
    public void setStatus(Integer status) { this.status = status; }
}
