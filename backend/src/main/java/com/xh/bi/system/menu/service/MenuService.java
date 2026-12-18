package com.xh.bi.system.menu.service;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.dynamic.datasource.annotation.DS;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.xh.bi.framework.common.BizException;
import com.xh.bi.framework.datasource.DataSourceNames;
import com.xh.bi.system.access.entity.BiBusiness;
import com.xh.bi.system.access.entity.BiPermission;
import com.xh.bi.system.access.entity.BiUserPermission;
import com.xh.bi.system.access.mapper.BiBusinessMapper;
import com.xh.bi.system.access.mapper.BiPermissionMapper;
import com.xh.bi.system.access.mapper.BiUserPermissionMapper;
import com.xh.bi.system.access.service.PermissionQueryService;
import com.xh.bi.system.menu.dto.MenuNode;
import com.xh.bi.system.menu.dto.MenuPermissionOption;
import com.xh.bi.system.menu.dto.MenuSaveRequest;
import com.xh.bi.system.menu.entity.BiMenu;
import com.xh.bi.system.menu.mapper.BiMenuMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
@DS(DataSourceNames.AUTH)
public class MenuService {

    private static final String NODE_GROUP = "group";
    private static final String NODE_LEAF = "leaf";
    private static final String LINK_INTERNAL = "internal";
    private static final String LINK_EXTERNAL = "external";
    private static final String OPEN_IFRAME = "iframe";
    private static final String OPEN_NEW_TAB = "new_tab";
    private static final String ROUTE_PORTAL = "portal";
    private static final String ROUTE_MENU_MANAGE = "system-menu";
    private static final Set<String> CORE_ROUTES = Set.of(ROUTE_PORTAL, ROUTE_MENU_MANAGE);
    private static final Pattern ROUTE_PATTERN = Pattern.compile("^[a-z][a-z0-9-]{0,99}$");
    private static final int MAX_SORT = 9999;
    private static final int MAX_EXTERNAL_URL = 1000;
    private static final String MANAGED_EXTERNAL_PREFIX = "menu:external:";
    private static final String EXTERNAL_BIZ_CODE = "external";
    private static final String EXTERNAL_BIZ_NAME = "外链看板";
    private static final String ACCESS_PUBLIC = "public";
    private static final String ACCESS_PERMISSION = "permission";

    private final BiMenuMapper menuMapper;
    private final BiPermissionMapper permissionMapper;
    private final BiBusinessMapper businessMapper;
    private final BiUserPermissionMapper userPermissionMapper;
    private final PermissionQueryService permissionQueryService;

    public MenuService(BiMenuMapper menuMapper,
                       BiPermissionMapper permissionMapper,
                       BiBusinessMapper businessMapper,
                       BiUserPermissionMapper userPermissionMapper,
                       PermissionQueryService permissionQueryService) {
        this.menuMapper = menuMapper;
        this.permissionMapper = permissionMapper;
        this.businessMapper = businessMapper;
        this.userPermissionMapper = userPermissionMapper;
        this.permissionQueryService = permissionQueryService;
    }

    public List<MenuNode> adminTree() {
        List<BiMenu> rows = listAll();
        Map<Long, List<BiMenu>> childrenByGroup = new LinkedHashMap<>();
        for (BiMenu row : rows) {
            if (NODE_LEAF.equals(row.getNodeType()) && row.getParentId() != null) {
                childrenByGroup.computeIfAbsent(row.getParentId(), key -> new ArrayList<>()).add(row);
            }
        }
        List<MenuNode> tree = new ArrayList<>();
        for (BiMenu row : rows) {
            if (row.getParentId() != null) {
                continue;
            }
            if (NODE_GROUP.equals(row.getNodeType())) {
                List<MenuNode> children = childrenByGroup.getOrDefault(row.getId(), List.of()).stream()
                    .map(child -> toNode(child, List.of(), isCoreRoute(child.getRouteName())))
                    .toList();
                boolean core = children.stream().anyMatch(MenuNode::core);
                tree.add(toNode(row, children, core));
            } else {
                tree.add(toNode(row, List.of(), isCoreRoute(row.getRouteName())));
            }
        }
        return tree;
    }

    public List<MenuNode> visibleTree(List<String> permissions) {
        List<MenuNode> result = new ArrayList<>();
        for (MenuNode node : adminTree()) {
            MenuNode visible = filterVisible(node, permissions);
            if (visible != null) {
                result.add(visible);
            }
        }
        return result;
    }

    public List<MenuPermissionOption> permissionOptions() {
        Map<String, String> bizNames = businessMapper.selectList(new LambdaQueryWrapper<BiBusiness>()
                .orderByAsc(BiBusiness::getSort))
            .stream()
            .collect(Collectors.toMap(BiBusiness::getCode, BiBusiness::getName, (left, right) -> left));
        return permissionMapper.selectList(new LambdaQueryWrapper<BiPermission>()
                .orderByAsc(BiPermission::getBizCode)
                .orderByAsc(BiPermission::getSort)
                .orderByAsc(BiPermission::getId))
            .stream()
            .map(permission -> new MenuPermissionOption(
                permission.getCode(),
                permission.getName(),
                permission.getBizCode(),
                bizNames.getOrDefault(permission.getBizCode(),
                    EXTERNAL_BIZ_CODE.equals(permission.getBizCode())
                        ? EXTERNAL_BIZ_NAME
                        : permission.getBizCode()),
                permission.getCategory(),
                nvl(permission.getStatus())))
            .toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public MenuNode create(MenuSaveRequest request) {
        NormalizedMenu normalized = normalize(request);
        validateForSave(normalized, null);
        BiMenu row = new BiMenu();
        apply(row, normalized);
        menuMapper.insert(row);
        if (LINK_EXTERNAL.equals(normalized.linkType()) && requiresAuth(normalized)) {
            String permissionCode = managedExternalCode(row.getId());
            row.setPermissionCode(permissionCode);
            menuMapper.updateById(row);
            syncManagedPermission(row, permissionCode);
        }
        invalidatePublicMenuCacheAfterCommit();
        return toNode(row, List.of(), NODE_LEAF.equals(row.getNodeType()) && isCoreRoute(row.getRouteName()));
    }

    @Transactional(rollbackFor = Exception.class)
    public MenuNode update(Long id, MenuSaveRequest request) {
        BiMenu existing = requireMenu(id);
        NormalizedMenu normalized = normalize(request);
        if (!Objects.equals(existing.getNodeType(), normalized.nodeType())) {
            throw new BizException("菜单类型创建后不可修改");
        }
        boolean coreLeaf = NODE_LEAF.equals(existing.getNodeType()) && isCoreRoute(existing.getRouteName());
        if (coreLeaf) {
            validateCoreLeafUpdate(existing, normalized);
        }
        if (NODE_GROUP.equals(existing.getNodeType())
            && normalized.status() == 1
            && hasCoreChild(id)) {
            throw new BizException("该目录包含核心菜单，不能停用");
        }
        validateForSave(normalized, id);
        String previousManagedCode = isManagedExternalCode(existing.getPermissionCode())
            ? existing.getPermissionCode()
            : null;
        apply(existing, normalized);
        boolean externalManaged = LINK_EXTERNAL.equals(normalized.linkType()) && requiresAuth(normalized);
        String managedCode = null;
        if (externalManaged) {
            managedCode = managedExternalCode(id);
            existing.setPermissionCode(managedCode);
        }
        menuMapper.updateById(existing);
        if (externalManaged) {
            syncManagedPermission(existing, managedCode);
        }
        if (previousManagedCode != null && !previousManagedCode.equals(existing.getPermissionCode())) {
            cleanupManagedPermission(previousManagedCode);
        }
        invalidatePublicMenuCacheAfterCommit();
        boolean core = coreLeaf || (NODE_GROUP.equals(existing.getNodeType()) && hasCoreChild(id));
        return toNode(existing, List.of(), core);
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        BiMenu existing = requireMenu(id);
        if (NODE_LEAF.equals(existing.getNodeType()) && isCoreRoute(existing.getRouteName())) {
            throw new BizException("核心菜单不允许删除");
        }
        if (NODE_GROUP.equals(existing.getNodeType())) {
            Long childCount = menuMapper.selectCount(new LambdaQueryWrapper<BiMenu>()
                .eq(BiMenu::getParentId, id));
            if (childCount != null && childCount > 0) {
                if (hasCoreChild(id)) {
                    throw new BizException("该目录包含核心菜单，请先将核心菜单移出后再删除");
                }
                throw new BizException("请先移除目录下的菜单后再删除");
            }
        }
        cleanupManagedPermission(existing.getPermissionCode());
        menuMapper.deleteById(id);
        invalidatePublicMenuCacheAfterCommit();
    }

    private void invalidatePublicMenuCacheAfterCommit() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    permissionQueryService.invalidatePublicMenus();
                }
            });
        } else {
            permissionQueryService.invalidatePublicMenus();
        }
    }

    private boolean requiresAuth(NormalizedMenu normalized) {
        return ACCESS_PERMISSION.equals(normalized.accessMode());
    }

    private void syncManagedPermission(BiMenu menu, String permissionCode) {
        BiPermission permission = permissionMapper.selectOne(new LambdaQueryWrapper<BiPermission>()
            .eq(BiPermission::getCode, permissionCode));
        if (permission == null) {
            permission = new BiPermission();
            permission.setCode(permissionCode);
            permission.setBizCode(EXTERNAL_BIZ_CODE);
            permission.setName(menu.getTitle());
            permission.setCategory("menu");
            permission.setSort(menu.getSort());
            permission.setStatus(menu.getStatus());
            permissionMapper.insert(permission);
            return;
        }
        permission.setBizCode(EXTERNAL_BIZ_CODE);
        permission.setName(menu.getTitle());
        permission.setCategory("menu");
        permission.setSort(menu.getSort());
        permission.setStatus(menu.getStatus());
        permissionMapper.updateById(permission);
    }

    private void cleanupManagedPermission(String permissionCode) {
        if (!isManagedExternalCode(permissionCode)) {
            return;
        }
        List<BiUserPermission> grants = userPermissionMapper.selectList(
            new LambdaQueryWrapper<BiUserPermission>()
                .eq(BiUserPermission::getPermissionCode, permissionCode));
        userPermissionMapper.delete(new LambdaQueryWrapper<BiUserPermission>()
            .eq(BiUserPermission::getPermissionCode, permissionCode));
        permissionMapper.delete(new LambdaQueryWrapper<BiPermission>()
            .eq(BiPermission::getCode, permissionCode));
        List<String> affectedUsers = CollUtil.emptyIfNull(grants).stream()
            .map(BiUserPermission::getEmpNo)
            .filter(Objects::nonNull)
            .distinct()
            .toList();
        if (CollUtil.isNotEmpty(affectedUsers)) {
            if (TransactionSynchronizationManager.isSynchronizationActive()) {
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        affectedUsers.forEach(permissionQueryService::invalidate);
                    }
                });
            } else {
                affectedUsers.forEach(permissionQueryService::invalidate);
            }
        }
    }

    private String managedExternalCode(Long menuId) {
        return MANAGED_EXTERNAL_PREFIX + menuId;
    }

    private boolean isManagedExternalCode(String permissionCode) {
        return StrUtil.isNotBlank(permissionCode) && permissionCode.startsWith(MANAGED_EXTERNAL_PREFIX);
    }

    private List<BiMenu> listAll() {
        return menuMapper.selectList(new LambdaQueryWrapper<BiMenu>()
            .orderByAsc(BiMenu::getSort)
            .orderByAsc(BiMenu::getId));
    }

    private MenuNode filterVisible(MenuNode node, List<String> permissions) {
        if (node.status() != 0) {
            return null;
        }
        if (NODE_GROUP.equals(node.nodeType())) {
            List<MenuNode> children = node.children().stream()
                .map(child -> filterVisible(child, permissions))
                .filter(Objects::nonNull)
                .toList();
            if (CollUtil.isEmpty(children)) {
                return null;
            }
            return new MenuNode(
                node.id(), node.parentId(), node.nodeType(), node.title(), node.routeName(),
                node.linkType(), node.externalUrl(), node.openMode(),
                node.icon(), node.permissionCode(), node.accessMode(), node.description(), node.sort(),
                node.showInPortal(), node.cacheEnabled(), node.status(), node.core(), children);
        }
        if (ACCESS_PUBLIC.equals(node.accessMode())) {
            return node;
        }
        return hasPermission(permissions, node.permissionCode()) ? node : null;
    }

    private boolean hasPermission(List<String> permissions, String code) {
        if (StrUtil.isBlank(code)) {
            return true;
        }
        if (CollUtil.isEmpty(permissions)) {
            return false;
        }
        return permissions.contains("*") || permissions.contains(code);
    }

    private MenuNode toNode(BiMenu row, List<MenuNode> children, boolean core) {
        String linkType = normalizeStoredLinkType(row.getLinkType());
        String openMode = normalizeStoredOpenMode(row.getOpenMode());
        boolean external = LINK_EXTERNAL.equals(linkType);
        String externalUrl = external ? StrUtil.trimToNull(row.getExternalUrl()) : null;
        boolean cacheEnabled = row.getCacheEnabled() != null && row.getCacheEnabled() != 0
            && (!external || OPEN_IFRAME.equals(openMode));
        return new MenuNode(
            row.getId(),
            row.getParentId(),
            row.getNodeType(),
            row.getTitle(),
            external ? null : row.getRouteName(),
            linkType,
            externalUrl,
            openMode,
            row.getIcon(),
            row.getPermissionCode(),
            normalizeStoredAccessMode(row, external),
            row.getDescription(),
            nvl(row.getSort()),
            row.getShowInPortal() != null && row.getShowInPortal() != 0,
            cacheEnabled,
            nvl(row.getStatus()),
            core,
            children);
    }

    private NormalizedMenu normalize(MenuSaveRequest request) {
        if (request == null) {
            throw new BizException("请求参数不能为空");
        }
        String nodeType = StrUtil.trimToNull(request.nodeType());
        if (!NODE_GROUP.equals(nodeType) && !NODE_LEAF.equals(nodeType)) {
            throw new BizException("菜单类型不正确");
        }
        String title = StrUtil.trimToNull(request.title());
        if (title == null) {
            throw new BizException("请输入菜单名称");
        }
        if (title.length() > 100) {
            throw new BizException("菜单名称不能超过 100 个字符");
        }
        if (request.sort() == null) {
            throw new BizException("请输入排序值");
        }
        if (request.sort() < 0 || request.sort() > MAX_SORT) {
            throw new BizException("排序值需为 0-" + MAX_SORT + " 的整数");
        }
        if (request.status() == null || (request.status() != 0 && request.status() != 1)) {
            throw new BizException("启用状态不正确");
        }
        Long parentId = request.parentId();
        if (parentId != null && parentId <= 0) {
            throw new BizException("所属目录不正确");
        }
        String icon = StrUtil.trimToNull(request.icon());
        if (icon == null) {
            icon = "grid";
        }
        if (icon.length() > 50) {
            throw new BizException("图标标识不能超过 50 个字符");
        }
        String routeName = StrUtil.trimToNull(request.routeName());
        String permissionCode = StrUtil.trimToNull(request.permissionCode());
        String description = StrUtil.trimToNull(request.description());
        boolean showInPortal = Boolean.TRUE.equals(request.showInPortal());
        boolean cacheEnabled = Boolean.TRUE.equals(request.cacheEnabled());
        int status = request.status();

        if (NODE_GROUP.equals(nodeType)) {
            if (parentId != null) {
                throw new BizException("目录只能位于顶层");
            }
            return new NormalizedMenu(null, nodeType, title, null, LINK_INTERNAL, null, OPEN_IFRAME,
                icon, null, null, request.sort(), false, false, status, ACCESS_PERMISSION);
        }

        String linkType = StrUtil.trimToNull(request.linkType());
        if (linkType == null) {
            linkType = LINK_INTERNAL;
        }
        if (!LINK_INTERNAL.equals(linkType) && !LINK_EXTERNAL.equals(linkType)) {
            throw new BizException("目标类型不正确");
        }
        if (StrUtil.isNotEmpty(permissionCode) && permissionCode.length() > 100) {
            throw new BizException("权限码不能超过 100 个字符");
        }
        if (StrUtil.isNotEmpty(description) && description.length() > 255) {
            throw new BizException("描述不能超过 255 个字符");
        }

        if (LINK_EXTERNAL.equals(linkType)) {
            String externalUrl = validateExternalUrl(request.externalUrl());
            String openMode = StrUtil.trimToNull(request.openMode());
            if (openMode == null) {
                openMode = OPEN_IFRAME;
            }
            if (!OPEN_IFRAME.equals(openMode) && !OPEN_NEW_TAB.equals(openMode)) {
                throw new BizException("打开方式不正确");
            }
            String accessMode = resolveAccessMode(request);
            boolean externalCacheEnabled = OPEN_IFRAME.equals(openMode) && Boolean.TRUE.equals(request.cacheEnabled());
            return new NormalizedMenu(parentId, nodeType, title, null, linkType, externalUrl, openMode,
                icon, null, description, request.sort(), showInPortal, externalCacheEnabled, status, accessMode);
        }

        if (routeName == null) {
            throw new BizException("请选择绑定页面");
        }
        if (!ROUTE_PATTERN.matcher(routeName).matches()) {
            throw new BizException("绑定页面标识格式不正确");
        }
        String accessMode = resolveAccessMode(request);
        if (ROUTE_PORTAL.equals(routeName)) {
            if (parentId != null) {
                throw new BizException("门户首页必须位于顶层");
            }
            if (permissionCode != null) {
                throw new BizException("门户首页不允许设置访问权限");
            }
            showInPortal = false;
            cacheEnabled = false;
            accessMode = ACCESS_PUBLIC;
        }
        if (ACCESS_PUBLIC.equals(accessMode) && isProtectedFromPublic(routeName, permissionCode)) {
            throw new BizException("系统管理或核心菜单不允许设为公开");
        }
        if (isCoreRoute(routeName) && status == 1) {
            throw new BizException("核心菜单不允许停用");
        }
        return new NormalizedMenu(parentId, nodeType, title, routeName, LINK_INTERNAL, null, OPEN_IFRAME,
            icon, permissionCode, description, request.sort(), showInPortal, cacheEnabled, status, accessMode);
    }

    private String resolveAccessMode(MenuSaveRequest request) {
        String explicit = StrUtil.trimToNull(request.accessMode());
        if (explicit != null) {
            if (!ACCESS_PUBLIC.equals(explicit) && !ACCESS_PERMISSION.equals(explicit)) {
                throw new BizException("访问方式不正确");
            }
            return explicit;
        }
        if (request.requireAuth() != null) {
            return request.requireAuth() ? ACCESS_PERMISSION : ACCESS_PUBLIC;
        }
        return ACCESS_PERMISSION;
    }

    private boolean isProtectedFromPublic(String routeName, String permissionCode) {
        if (isCoreRoute(routeName) && !ROUTE_PORTAL.equals(routeName)) {
            return true;
        }
        if (StrUtil.isNotBlank(routeName) && routeName.startsWith("system-")) {
            return true;
        }
        return StrUtil.isNotBlank(permissionCode) && permissionCode.startsWith("system:");
    }

    private String validateExternalUrl(String rawUrl) {
        String url = StrUtil.trimToNull(rawUrl);
        if (url == null) {
            throw new BizException("请输入外链地址");
        }
        if (url.length() > MAX_EXTERNAL_URL) {
            throw new BizException("外链地址不能超过 " + MAX_EXTERNAL_URL + " 个字符");
        }
        if (url.chars().anyMatch(Character::isISOControl)) {
            throw new BizException("外链地址格式不正确");
        }
        try {
            URI uri = new URI(url);
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if (StrUtil.isBlank(scheme)
                || (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme))
                || StrUtil.isBlank(host)) {
                throw new BizException("外链地址需为有效的 http/https 地址");
            }
            return url;
        } catch (URISyntaxException ex) {
            throw new BizException("外链地址需为有效的 http/https 地址");
        }
    }

    private void validateCoreLeafUpdate(BiMenu existing, NormalizedMenu normalized) {
        if (!Objects.equals(existing.getRouteName(), normalized.routeName())) {
            throw new BizException("核心菜单不允许修改绑定页面");
        }
        if (normalized.status() == 1) {
            throw new BizException("核心菜单不允许停用");
        }
        if (ROUTE_PORTAL.equals(existing.getRouteName()) && normalized.parentId() != null) {
            throw new BizException("门户首页必须位于顶层");
        }
        if (ROUTE_PORTAL.equals(existing.getRouteName()) && normalized.permissionCode() != null) {
            throw new BizException("门户首页不允许设置访问权限");
        }
    }

    private void validateForSave(NormalizedMenu normalized, Long excludeId) {
        if (NODE_GROUP.equals(normalized.nodeType())) {
            return;
        }
        if (normalized.parentId() != null) {
            BiMenu parent = menuMapper.selectById(normalized.parentId());
            if (parent == null || !NODE_GROUP.equals(parent.getNodeType())) {
                throw new BizException("所属目录不存在或不是目录");
            }
        }
        if (normalized.routeName() != null) {
            Long duplicate = menuMapper.selectCount(new LambdaQueryWrapper<BiMenu>()
                .eq(BiMenu::getRouteName, normalized.routeName())
                .ne(excludeId != null, BiMenu::getId, excludeId));
            if (duplicate != null && duplicate > 0) {
                throw new BizException("该页面已绑定到其他菜单");
            }
        }
        if (normalized.routeName() == null) {
            return;
        }
        if (ACCESS_PERMISSION.equals(normalized.accessMode()) && normalized.permissionCode() == null) {
            throw new BizException("需要授权访问的页面必须选择访问权限码");
        }
        if (normalized.permissionCode() != null) {
            Long permissionCount = permissionMapper.selectCount(new LambdaQueryWrapper<BiPermission>()
                .eq(BiPermission::getCode, normalized.permissionCode()));
            if (permissionCount == null || permissionCount == 0) {
                throw new BizException("权限码不存在，请先在权限目录中配置");
            }
        }
    }

    private BiMenu requireMenu(Long id) {
        if (id == null) {
            throw new BizException("菜单不存在");
        }
        BiMenu existing = menuMapper.selectById(id);
        if (existing == null) {
            throw new BizException("菜单不存在或已被删除");
        }
        return existing;
    }

    private boolean hasCoreChild(Long groupId) {
        Long count = menuMapper.selectCount(new LambdaQueryWrapper<BiMenu>()
            .eq(BiMenu::getParentId, groupId)
            .in(BiMenu::getRouteName, CORE_ROUTES));
        return count != null && count > 0;
    }

    private void apply(BiMenu row, NormalizedMenu normalized) {
        row.setParentId(normalized.parentId());
        row.setNodeType(normalized.nodeType());
        row.setTitle(normalized.title());
        row.setRouteName(normalized.routeName());
        row.setLinkType(normalized.linkType());
        row.setExternalUrl(normalized.externalUrl());
        row.setOpenMode(normalized.openMode());
        row.setIcon(normalized.icon());
        row.setPermissionCode(normalized.permissionCode());
        row.setAccessMode(normalized.accessMode());
        row.setDescription(normalized.description());
        row.setSort(normalized.sort());
        row.setShowInPortal(normalized.showInPortal() ? 1 : 0);
        row.setCacheEnabled(normalized.cacheEnabled() ? 1 : 0);
        row.setStatus(normalized.status());
    }

    private boolean isCoreRoute(String routeName) {
        return StrUtil.isNotEmpty(routeName) && CORE_ROUTES.contains(routeName);
    }

    private String normalizeStoredLinkType(String value) {
        return LINK_EXTERNAL.equals(value) ? LINK_EXTERNAL : LINK_INTERNAL;
    }

    private String normalizeStoredOpenMode(String value) {
        return OPEN_NEW_TAB.equals(value) ? OPEN_NEW_TAB : OPEN_IFRAME;
    }

    private String normalizeStoredAccessMode(BiMenu row, boolean external) {
        String value = StrUtil.trimToNull(row.getAccessMode());
        if (ACCESS_PUBLIC.equals(value) || ACCESS_PERMISSION.equals(value)) {
            if (ACCESS_PUBLIC.equals(value)
                && isProtectedFromPublic(row.getRouteName(), row.getPermissionCode())) {
                return ACCESS_PERMISSION;
            }
            return value;
        }
        if (ROUTE_PORTAL.equals(row.getRouteName())) {
            return ACCESS_PUBLIC;
        }
        if (external && StrUtil.trimToNull(row.getPermissionCode()) == null) {
            return ACCESS_PUBLIC;
        }
        return ACCESS_PERMISSION;
    }

    private int nvl(Integer value) {
        return ObjectUtil.defaultIfNull(value, 0);
    }

    private record NormalizedMenu(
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
        int sort,
        boolean showInPortal,
        boolean cacheEnabled,
        int status,
        String accessMode) {
    }
}
