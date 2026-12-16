package com.xh.bi.system.menu.service;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.xh.bi.framework.common.BizException;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MenuServiceTest {

    @Mock
    private BiMenuMapper menuMapper;
    @Mock
    private BiPermissionMapper permissionMapper;
    @Mock
    private BiBusinessMapper businessMapper;
    @Mock
    private BiUserPermissionMapper userPermissionMapper;
    @Mock
    private PermissionQueryService permissionQueryService;

    private MenuService service;

    @BeforeEach
    void setUp() {
        service = new MenuService(menuMapper, permissionMapper, businessMapper,
            userPermissionMapper, permissionQueryService);
    }

    @Test
    void adminTreeBuildsSortedTwoLevelTreeAndMarksCoreItems() {
        when(menuMapper.selectList(any(Wrapper.class))).thenReturn(List.of(
            row(1L, null, "leaf", "门户首页", "portal", "home", null, 0, 0, 0),
            row(2L, null, "group", "业务看板", null, "dashboard", null, 10, 0, 0),
            row(3L, 2L, "leaf", "工时分析", "work-hours", "time", "workhours:view", 10, 1, 0),
            row(4L, 2L, "leaf", "人事分析", "hr", "people", "hr:view", 20, 1, 0),
            row(5L, null, "group", "系统管理", null, "settings", null, 20, 0, 0),
            row(6L, 5L, "leaf", "权限分配", "system-access", "shield", "system:access:manage", 10, 1, 0),
            row(7L, 5L, "leaf", "菜单管理", "system-menu", "menu", "system:menu:manage", 20, 1, 0)));

        List<MenuNode> tree = service.adminTree();

        assertEquals(List.of("门户首页", "业务看板", "系统管理"),
            tree.stream().map(MenuNode::title).toList());
        assertTrue(tree.get(0).core());
        assertTrue(tree.get(0).children().isEmpty());
        assertEquals(List.of("工时分析", "人事分析"),
            tree.get(1).children().stream().map(MenuNode::title).toList());
        assertFalse(tree.get(1).core());
        assertEquals(List.of("权限分配", "菜单管理"),
            tree.get(2).children().stream().map(MenuNode::title).toList());
        assertTrue(tree.get(2).core());
        assertFalse(tree.get(2).children().get(0).core());
        assertTrue(tree.get(2).children().get(1).core());
    }

    @Test
    void visibleTreeAppliesPermissionFilterAndDisabledCascade() {
        when(menuMapper.selectList(any(Wrapper.class))).thenReturn(List.of(
            row(1L, null, "leaf", "门户首页", "portal", "home", null, 0, 0, 0),
            row(2L, null, "group", "业务看板", null, "dashboard", null, 10, 0, 0),
            row(3L, 2L, "leaf", "工时分析", "work-hours", "time", "workhours:view", 10, 1, 0),
            row(4L, 2L, "leaf", "人事分析", "hr", "people", "hr:view", 20, 1, 0),
            row(5L, null, "group", "系统管理", null, "settings", null, 20, 0, 0),
            row(6L, 5L, "leaf", "权限分配", "system-access", "shield", "system:access:manage", 10, 1, 0),
            row(7L, 5L, "leaf", "停用页面", "disabled-page", "grid", null, 30, 1, 1),
            row(8L, null, "group", "停用目录", null, "grid", null, 30, 0, 1),
            row(9L, 8L, "leaf", "销售分析", "sales", "chart", "sales:view", 10, 1, 0)));

        List<MenuNode> workhoursOnly = service.visibleTree(List.of("workhours:view"));
        assertEquals(List.of("门户首页", "业务看板"),
            workhoursOnly.stream().map(MenuNode::title).toList());
        assertEquals(List.of("工时分析"),
            workhoursOnly.get(1).children().stream().map(MenuNode::title).toList());

        List<MenuNode> accessOnly = service.visibleTree(List.of("system:access:manage"));
        assertEquals(List.of("门户首页", "系统管理"),
            accessOnly.stream().map(MenuNode::title).toList());
        assertEquals(List.of("权限分配"),
            accessOnly.get(1).children().stream().map(MenuNode::title).toList());

        List<MenuNode> admin = service.visibleTree(List.of("*"));
        assertEquals(List.of("门户首页", "业务看板", "系统管理"),
            admin.stream().map(MenuNode::title).toList());
        assertEquals(2, admin.get(1).children().size());
        assertEquals(1, admin.get(2).children().size());
    }

    @Test
    void createLeafPersistsAllFieldsIncludingSort() {
        when(menuMapper.selectById(2L)).thenReturn(group(2L, "业务看板"));
        when(menuMapper.selectCount(any(Wrapper.class))).thenReturn(0L);
        when(permissionMapper.selectCount(any(Wrapper.class))).thenReturn(1L);
        doAnswer(invocation -> {
            BiMenu inserted = invocation.getArgument(0);
            inserted.setId(88L);
            return 1;
        }).when(menuMapper).insert(any(BiMenu.class));

        MenuNode node = service.create(new MenuSaveRequest(
            2L, "leaf", " 销售分析 ", "sales", "internal", null, "iframe", "stats-chart", "sales:view", " 销售看板 ", 30, true, true, 0));

        assertEquals(88L, node.id());
        assertEquals("销售分析", node.title());
        assertEquals(30, node.sort());
        assertTrue(node.showInPortal());
        assertTrue(node.cacheEnabled());
        ArgumentCaptor<BiMenu> captor = ArgumentCaptor.forClass(BiMenu.class);
        verify(menuMapper).insert(captor.capture());
        assertEquals(2L, captor.getValue().getParentId());
        assertEquals("sales", captor.getValue().getRouteName());
        assertEquals("sales:view", captor.getValue().getPermissionCode());
        assertEquals("销售看板", captor.getValue().getDescription());
        assertEquals(1, captor.getValue().getShowInPortal());
        assertEquals(1, captor.getValue().getCacheEnabled());
        assertEquals(0, captor.getValue().getStatus());
    }

    @Test
    void createGroupMustBeTopLevelAndNormalizesLeafOnlyFields() {
        doAnswer(invocation -> {
            BiMenu inserted = invocation.getArgument(0);
            inserted.setId(90L);
            return 1;
        }).when(menuMapper).insert(any(BiMenu.class));

        MenuNode node = service.create(new MenuSaveRequest(
            null, "group", "新业务", "ignored", "internal", null, "iframe", "layers", "sales:view", "ignored", 40, true, true, 0));

        assertEquals("group", node.nodeType());
        assertEquals(40, node.sort());
        assertFalse(node.cacheEnabled());
        ArgumentCaptor<BiMenu> captor = ArgumentCaptor.forClass(BiMenu.class);
        verify(menuMapper).insert(captor.capture());
        assertEquals(null, captor.getValue().getRouteName());
        assertEquals(null, captor.getValue().getPermissionCode());
        assertEquals(null, captor.getValue().getDescription());
        assertEquals(0, captor.getValue().getShowInPortal());
        assertEquals(0, captor.getValue().getCacheEnabled());

        BizException error = assertThrows(BizException.class, () -> service.create(new MenuSaveRequest(
            1L, "group", "子目录", null, "internal", null, "iframe", "layers", null, null, 10, false, false, 0)));
        assertEquals("目录只能位于顶层", error.getMessage());
    }

    @Test
    void createRejectsDuplicatePageAndUnknownPermissionAndNonGroupParent() {
        when(menuMapper.selectCount(any(Wrapper.class))).thenReturn(1L);
        BizException duplicate = assertThrows(BizException.class, () -> service.create(leafRequest(
            null, "sales", "sales:view")));
        assertEquals("该页面已绑定到其他菜单", duplicate.getMessage());

        when(menuMapper.selectCount(any(Wrapper.class))).thenReturn(0L);
        when(permissionMapper.selectCount(any(Wrapper.class))).thenReturn(0L);
        BizException unknownPermission = assertThrows(BizException.class, () -> service.create(leafRequest(
            null, "sales", "sales:view")));
        assertEquals("权限码不存在，请先在权限目录中配置", unknownPermission.getMessage());

        when(menuMapper.selectById(3L)).thenReturn(leaf(3L, 2L, "work-hours", "workhours:view"));
        BizException badParent = assertThrows(BizException.class, () -> service.create(leafRequest(
            3L, "sales", "sales:view")));
        assertEquals("所属目录不存在或不是目录", badParent.getMessage());
        verify(menuMapper, never()).insert(any(BiMenu.class));
    }

    @Test
    void createValidatesRequiredFieldsAndSortRange() {
        assertEquals("请输入菜单名称", assertThrows(BizException.class, () -> service.create(
            new MenuSaveRequest(null, "leaf", "  ", "sales", "internal", null, "iframe", "grid", null, null, 10, true, false, 0))).getMessage());
        assertEquals("请输入排序值", assertThrows(BizException.class, () -> service.create(
            new MenuSaveRequest(null, "leaf", "销售", "sales", "internal", null, "iframe", "grid", null, null, null, true, false, 0))).getMessage());
        assertEquals("排序值需为 0-9999 的整数", assertThrows(BizException.class, () -> service.create(
            new MenuSaveRequest(null, "leaf", "销售", "sales", "internal", null, "iframe", "grid", null, null, -1, true, false, 0))).getMessage());
        assertEquals("请选择绑定页面", assertThrows(BizException.class, () -> service.create(
            new MenuSaveRequest(null, "leaf", "销售", " ", "internal", null, "iframe", "grid", null, null, 10, true, false, 0))).getMessage());
    }

    @Test
    void updateMovesLeafAndPersistsSortField() {
        when(menuMapper.selectById(3L)).thenReturn(leaf(3L, 2L, "work-hours", "workhours:view"));
        when(menuMapper.selectById(5L)).thenReturn(group(5L, "系统管理"));
        when(menuMapper.selectCount(any(Wrapper.class))).thenReturn(0L);
        when(permissionMapper.selectCount(any(Wrapper.class))).thenReturn(1L);

        MenuNode node = service.update(3L, new MenuSaveRequest(
            5L, "leaf", "工时看板", "work-hours", "internal", null, "iframe", "time", "workhours:view", "新描述", 5, false, true, 0));

        assertEquals(5, node.sort());
        assertFalse(node.showInPortal());
        assertTrue(node.cacheEnabled());
        ArgumentCaptor<BiMenu> captor = ArgumentCaptor.forClass(BiMenu.class);
        verify(menuMapper).updateById(captor.capture());
        assertEquals(5L, captor.getValue().getParentId());
        assertEquals(5, captor.getValue().getSort());
        assertEquals("工时看板", captor.getValue().getTitle());
        assertEquals(0, captor.getValue().getShowInPortal());
        assertEquals(1, captor.getValue().getCacheEnabled());
    }

    @Test
    void coreMenuCannotBeDisabledRenamedOrDeleted() {
        when(menuMapper.selectById(1L)).thenReturn(leaf(1L, null, "portal", null));

        BizException disable = assertThrows(BizException.class, () -> service.update(1L,
            new MenuSaveRequest(null, "leaf", "门户首页", "portal", "internal", null, "iframe", "home", null, null, 0, false, false, 1)));
        assertEquals("核心菜单不允许停用", disable.getMessage());

        BizException rename = assertThrows(BizException.class, () -> service.update(1L,
            new MenuSaveRequest(null, "leaf", "门户首页", "work-hours", "internal", null, "iframe", "home", null, null, 0, false, false, 0)));
        assertEquals("核心菜单不允许修改绑定页面", rename.getMessage());

        BizException permission = assertThrows(BizException.class, () -> service.update(1L,
            new MenuSaveRequest(null, "leaf", "门户首页", "portal", "internal", null, "iframe", "home", "workhours:view", null, 0, false, false, 0)));
        assertEquals("门户首页不允许设置访问权限", permission.getMessage());

        when(menuMapper.selectById(7L)).thenReturn(leaf(7L, 5L, "system-menu", "system:menu:manage"));
        BizException remove = assertThrows(BizException.class, () -> service.delete(7L));
        assertEquals("核心菜单不允许删除", remove.getMessage());
        verify(menuMapper, never()).updateById(any(BiMenu.class));
        verify(menuMapper, never()).deleteById(anyLong());
    }

    @Test
    void portalMenuCannotEnableCache() {
        when(menuMapper.selectById(1L)).thenReturn(leaf(1L, null, "portal", null));
        when(menuMapper.selectCount(any(Wrapper.class))).thenReturn(0L);

        MenuNode node = service.update(1L, new MenuSaveRequest(
            null, "leaf", "门户首页", "portal", "internal", null, "iframe", "home", null, null, 0, false, true, 0));

        assertFalse(node.cacheEnabled());
        assertEquals("public", node.accessMode());
        ArgumentCaptor<BiMenu> captor = ArgumentCaptor.forClass(BiMenu.class);
        verify(menuMapper).updateById(captor.capture());
        assertEquals(0, captor.getValue().getCacheEnabled());
    }

    @Test
    void updateRejectsNodeTypeChange() {
        when(menuMapper.selectById(3L)).thenReturn(leaf(3L, 2L, "work-hours", "workhours:view"));
        BizException error = assertThrows(BizException.class, () -> service.update(3L,
            new MenuSaveRequest(null, "group", "工时分析", null, "internal", null, "iframe", "time", null, null, 10, false, false, 0)));
        assertEquals("菜单类型创建后不可修改", error.getMessage());
    }

    @Test
    void groupContainingCoreMenuCannotBeDisabledOrDeleted() {
        when(menuMapper.selectById(5L)).thenReturn(group(5L, "系统管理"));
        when(menuMapper.selectCount(any(Wrapper.class))).thenReturn(1L);

        BizException disable = assertThrows(BizException.class, () -> service.update(5L,
            new MenuSaveRequest(null, "group", "系统管理", null, "internal", null, "iframe", "settings", null, null, 20, false, false, 1)));
        assertEquals("该目录包含核心菜单，不能停用", disable.getMessage());
        verify(menuMapper, never()).updateById(any(BiMenu.class));

        BizException remove = assertThrows(BizException.class, () -> service.delete(5L));
        assertEquals("该目录包含核心菜单，请先将核心菜单移出后再删除", remove.getMessage());
        verify(menuMapper, never()).deleteById(anyLong());
    }

    @Test
    void groupWithChildrenCannotBeDeletedButLeafCan() {
        when(menuMapper.selectById(2L)).thenReturn(group(2L, "业务看板"));
        when(menuMapper.selectCount(any(Wrapper.class))).thenReturn(2L, 0L);

        BizException error = assertThrows(BizException.class, () -> service.delete(2L));
        assertEquals("请先移除目录下的菜单后再删除", error.getMessage());
        verify(menuMapper, never()).deleteById(anyLong());

        when(menuMapper.selectById(3L)).thenReturn(leaf(3L, 2L, "work-hours", "workhours:view"));
        service.delete(3L);
        verify(menuMapper).deleteById(3L);
    }

    @Test
    void permissionOptionsCarryBusinessName() {
        BiBusiness business = new BiBusiness();
        business.setCode("sales");
        business.setName("销售分析");
        business.setSort(40);
        business.setStatus(0);
        when(businessMapper.selectList(any(Wrapper.class))).thenReturn(List.of(business));
        BiPermission permission = new BiPermission();
        permission.setCode("sales:view");
        permission.setName("查看销售看板");
        permission.setBizCode("sales");
        permission.setCategory("menu");
        permission.setSort(10);
        permission.setStatus(0);
        when(permissionMapper.selectList(any(Wrapper.class))).thenReturn(List.of(permission));

        List<MenuPermissionOption> options = service.permissionOptions();

        assertEquals(1, options.size());
        assertEquals("销售分析", options.get(0).bizName());
        assertEquals("查看销售看板", options.get(0).name());
        assertEquals("sales:view", options.get(0).code());
    }

    @Test
    void createExternalLeafPersistsLinkFieldsCreatesManagedPermissionAndCachesIframe() {
        when(menuMapper.selectById(2L)).thenReturn(group(2L, "业务看板"));
        doAnswer(invocation -> {
            BiMenu inserted = invocation.getArgument(0);
            inserted.setId(91L);
            return 1;
        }).when(menuMapper).insert(any(BiMenu.class));

        MenuNode node = service.create(new MenuSaveRequest(
            2L, "leaf", " 历史经营看板 ", null, "external", " https://bi.example.com/dashboard/1 ", null,
            "bar-chart", "sales:view", "历史看板", 15, true, true, 0));

        assertEquals(91L, node.id());
        assertEquals("external", node.linkType());
        assertEquals("https://bi.example.com/dashboard/1", node.externalUrl());
        assertEquals("iframe", node.openMode());
        assertEquals("menu:external:91", node.permissionCode());
        assertEquals(null, node.routeName());
        assertTrue(node.cacheEnabled());
        assertFalse(node.core());
        ArgumentCaptor<BiMenu> captor = ArgumentCaptor.forClass(BiMenu.class);
        verify(menuMapper).insert(captor.capture());
        assertEquals("external", captor.getValue().getLinkType());
        assertEquals("https://bi.example.com/dashboard/1", captor.getValue().getExternalUrl());
        assertEquals("iframe", captor.getValue().getOpenMode());
        assertEquals(null, captor.getValue().getRouteName());
        assertEquals(1, captor.getValue().getCacheEnabled());
        assertEquals(1, captor.getValue().getShowInPortal());
        assertEquals("menu:external:91", captor.getValue().getPermissionCode());
        ArgumentCaptor<BiPermission> permissionCaptor = ArgumentCaptor.forClass(BiPermission.class);
        verify(permissionMapper).insert(permissionCaptor.capture());
        assertEquals("menu:external:91", permissionCaptor.getValue().getCode());
        assertEquals("external", permissionCaptor.getValue().getBizCode());
        assertEquals("历史经营看板", permissionCaptor.getValue().getName());
        assertEquals("menu", permissionCaptor.getValue().getCategory());
        assertEquals(15, permissionCaptor.getValue().getSort());
        assertEquals(0, permissionCaptor.getValue().getStatus());
    }

    @Test
    void createExternalLeafSupportsNewTabAndValidatesUrl() {
        doAnswer(invocation -> {
            BiMenu inserted = invocation.getArgument(0);
            inserted.setId(92L);
            return 1;
        }).when(menuMapper).insert(any(BiMenu.class));

        MenuNode node = service.create(new MenuSaveRequest(
            null, "leaf", "外部看板", null, "external", "http://bi.example.com/report", "new_tab",
            "grid", null, null, 3, false, true, 0));
        assertEquals("new_tab", node.openMode());
        assertFalse(node.cacheEnabled());
        assertEquals("menu:external:92", node.permissionCode());

        assertEquals("请输入外链地址", assertThrows(BizException.class, () -> service.create(
            externalRequest("   ", "iframe"))).getMessage());
        assertEquals("外链地址需为有效的 http/https 地址", assertThrows(BizException.class, () -> service.create(
            externalRequest("javascript:alert(1)", "iframe"))).getMessage());
        assertEquals("外链地址需为有效的 http/https 地址", assertThrows(BizException.class, () -> service.create(
            externalRequest("https:///no-host", "iframe"))).getMessage());
        assertEquals("外链地址需为有效的 http/https 地址", assertThrows(BizException.class, () -> service.create(
            externalRequest("ftp://bi.example.com/report", "iframe"))).getMessage());
        assertEquals("外链地址不能超过 1000 个字符", assertThrows(BizException.class, () -> service.create(
            externalRequest("https://bi.example.com/" + "a".repeat(1000), "iframe"))).getMessage());
        assertEquals("打开方式不正确", assertThrows(BizException.class, () -> service.create(
            externalRequest("https://bi.example.com/report", "popup"))).getMessage());
        assertEquals("目标类型不正确", assertThrows(BizException.class, () -> service.create(
            new MenuSaveRequest(null, "leaf", "外部看板", null, "embed", "https://bi.example.com/report", "iframe",
                "grid", null, null, 3, false, false, 0))).getMessage());
    }

    @Test
    void externalLeafSkipsRouteDuplicateAndAutoManagesPermission() {
        when(menuMapper.selectById(2L)).thenReturn(group(2L, "业务看板"));
        doAnswer(invocation -> {
            BiMenu inserted = invocation.getArgument(0);
            inserted.setId(93L);
            return 1;
        }).when(menuMapper).insert(any(BiMenu.class));

        MenuNode node = service.create(new MenuSaveRequest(
            2L, "leaf", "外部看板", null, "external", "https://bi.example.com/report", "iframe",
            "grid", "sales:view", null, 10, false, false, 0, true));

        assertEquals("menu:external:93", node.permissionCode());
        assertEquals("permission", node.accessMode());
        verify(menuMapper, never()).selectCount(any(Wrapper.class));
        ArgumentCaptor<BiPermission> permissionCaptor = ArgumentCaptor.forClass(BiPermission.class);
        verify(permissionMapper).insert(permissionCaptor.capture());
        assertEquals("menu:external:93", permissionCaptor.getValue().getCode());
    }

    @Test
    void createInternalLeafCanBePublicAndRetainsViewPermissionForApiAccess() {
        when(menuMapper.selectById(2L)).thenReturn(group(2L, "业务看板"));
        when(menuMapper.selectCount(any(Wrapper.class))).thenReturn(0L);
        when(permissionMapper.selectCount(any(Wrapper.class))).thenReturn(1L);
        doAnswer(invocation -> {
            BiMenu inserted = invocation.getArgument(0);
            inserted.setId(95L);
            return 1;
        }).when(menuMapper).insert(any(BiMenu.class));

        MenuNode node = service.create(new MenuSaveRequest(
            2L, "leaf", "工时分析", "work-hours", "internal", null, "iframe", "time",
            "workhours:view", "公开页面", 10, true, true, 0, null, "public"));

        assertEquals("public", node.accessMode());
        assertEquals("workhours:view", node.permissionCode());
        ArgumentCaptor<BiMenu> captor = ArgumentCaptor.forClass(BiMenu.class);
        verify(menuMapper).insert(captor.capture());
        assertEquals("public", captor.getValue().getAccessMode());
        assertEquals("workhours:view", captor.getValue().getPermissionCode());
        verify(permissionQueryService).invalidatePublicMenus();
    }

    @Test
    void publicAccessModeRejectsCoreAndSystemManagedMenus() {
        BizException system = assertThrows(BizException.class, () -> service.create(new MenuSaveRequest(
            null, "leaf", "权限分配", "system-access", "internal", null, "iframe", "shield",
            "system:access:manage", null, 10, true, false, 0, null, "public")));
        assertEquals("系统管理或核心菜单不允许设为公开", system.getMessage());

        BizException core = assertThrows(BizException.class, () -> service.create(new MenuSaveRequest(
            null, "leaf", "菜单管理", "system-menu", "internal", null, "iframe", "menu",
            "system:menu:manage", null, 20, true, false, 0, null, "public")));
        assertEquals("系统管理或核心菜单不允许设为公开", core.getMessage());

        BizException invalid = assertThrows(BizException.class, () -> service.create(new MenuSaveRequest(
            null, "leaf", "销售分析", "sales", "internal", null, "iframe", "grid",
            "sales:view", null, 10, true, false, 0, null, "anyone")));
        assertEquals("访问方式不正确", invalid.getMessage());

        BizException missingCode = assertThrows(BizException.class, () -> service.create(new MenuSaveRequest(
            null, "leaf", "销售分析", "sales", "internal", null, "iframe", "grid",
            null, null, 10, true, false, 0, null, "permission")));
        assertEquals("需要授权访问的页面必须选择访问权限码", missingCode.getMessage());
        verify(menuMapper, never()).insert(any(BiMenu.class));
    }

    @Test
    void storedPublicSystemMenuIsAlwaysTreatedAsPermission() {
        BiMenu groupRow = group(5L, "系统管理");
        BiMenu accessLeaf = row(6L, 5L, "leaf", "权限分配", "system-access", "shield", "system:access:manage", 10, 1, 0);
        accessLeaf.setAccessMode("public");
        when(menuMapper.selectList(any(Wrapper.class))).thenReturn(List.of(groupRow, accessLeaf));

        List<MenuNode> tree = service.adminTree();
        assertEquals("permission", tree.get(0).children().get(0).accessMode());
        assertTrue(service.visibleTree(List.of()).isEmpty());
    }

    @Test
    void visibleTreeKeepsPublicLeafWithoutAnyGrantAndHidesPermissionLeaf() {
        BiMenu groupRow = group(2L, "业务看板");
        BiMenu publicLeaf = row(3L, 2L, "leaf", "工时分析", "work-hours", "time", "workhours:view", 10, 1, 0);
        publicLeaf.setAccessMode("public");
        BiMenu securedLeaf = row(4L, 2L, "leaf", "人事分析", "hr", "people", "hr:view", 20, 1, 0);
        securedLeaf.setAccessMode("permission");
        when(menuMapper.selectList(any(Wrapper.class))).thenReturn(List.of(groupRow, publicLeaf, securedLeaf));

        List<MenuNode> visible = service.visibleTree(List.of());

        assertEquals(List.of("业务看板"), visible.stream().map(MenuNode::title).toList());
        List<MenuNode> children = visible.get(0).children();
        assertEquals(List.of("工时分析"), children.stream().map(MenuNode::title).toList());
        assertEquals("public", children.get(0).accessMode());
    }

    @Test
    void createExternalLeafAccessModePublicSkipsManagedPermission() {
        when(menuMapper.selectById(2L)).thenReturn(group(2L, "业务看板"));
        doAnswer(invocation -> {
            BiMenu inserted = invocation.getArgument(0);
            inserted.setId(96L);
            return 1;
        }).when(menuMapper).insert(any(BiMenu.class));

        MenuNode node = service.create(new MenuSaveRequest(
            2L, "leaf", "公开外链", null, "external", "https://bi.example.com/report", "iframe",
            "grid", null, null, 10, true, true, 0, null, "public"));

        assertNull(node.permissionCode());
        assertEquals("public", node.accessMode());
        verify(menuMapper, never()).updateById(any(BiMenu.class));
        verify(permissionMapper, never()).insert(any(BiPermission.class));
        verify(permissionQueryService).invalidatePublicMenus();
    }

    @Test
    void createExternalLeafWithAuthOffLeavesPermissionEmpty() {
        when(menuMapper.selectById(2L)).thenReturn(group(2L, "业务看板"));
        doAnswer(invocation -> {
            BiMenu inserted = invocation.getArgument(0);
            inserted.setId(94L);
            return 1;
        }).when(menuMapper).insert(any(BiMenu.class));

        MenuNode node = service.create(new MenuSaveRequest(
            2L, "leaf", "外部看板", null, "external", "https://bi.example.com/report", "iframe",
            "grid", null, null, 10, false, true, 0, false));

        assertNull(node.permissionCode());
        assertEquals("public", node.accessMode());
        assertTrue(node.cacheEnabled());
        verify(menuMapper, never()).updateById(any(BiMenu.class));
        verify(permissionMapper, never()).insert(any(BiPermission.class));
        verify(permissionMapper, never()).selectOne(any(Wrapper.class));
    }

    @Test
    void updateExternalLeafSyncsManagedPermissionNameAndStatus() {
        BiMenu existing = external(10L, null, "旧看板", "https://bi.example.com/report", "menu:external:10", 0);
        existing.setCacheEnabled(1);
        existing.setOpenMode("iframe");
        when(menuMapper.selectById(10L)).thenReturn(existing);
        BiPermission permission = new BiPermission();
        permission.setId(50L);
        permission.setCode("menu:external:10");
        permission.setBizCode("external");
        permission.setName("旧看板");
        permission.setCategory("menu");
        permission.setSort(10);
        permission.setStatus(0);
        when(permissionMapper.selectOne(any(Wrapper.class))).thenReturn(permission);

        MenuNode node = service.update(10L, new MenuSaveRequest(
            null, "leaf", "新看板", null, "external", "https://bi.example.com/report", "iframe",
            "grid", null, "描述", 25, true, true, 1, true));

        assertEquals("menu:external:10", node.permissionCode());
        assertEquals(1, node.status());
        assertTrue(node.cacheEnabled());
        ArgumentCaptor<BiPermission> permissionCaptor = ArgumentCaptor.forClass(BiPermission.class);
        verify(permissionMapper).updateById(permissionCaptor.capture());
        assertEquals("新看板", permissionCaptor.getValue().getName());
        assertEquals(25, permissionCaptor.getValue().getSort());
        assertEquals(1, permissionCaptor.getValue().getStatus());
    }

    @Test
    void updateExternalLeafDisablingAuthCleansManagedPermissionAndGrants() {
        BiMenu existing = external(11L, null, "外部看板", "https://bi.example.com/report", "menu:external:11", 0);
        existing.setOpenMode("iframe");
        when(menuMapper.selectById(11L)).thenReturn(existing);
        BiUserPermission grant = new BiUserPermission();
        grant.setEmpNo("E001");
        grant.setPermissionCode("menu:external:11");
        when(userPermissionMapper.selectList(any(Wrapper.class))).thenReturn(List.of(grant));

        MenuNode node = service.update(11L, new MenuSaveRequest(
            null, "leaf", "外部看板", null, "external", "https://bi.example.com/report", "iframe",
            "grid", null, null, 10, true, false, 0, false));

        assertNull(node.permissionCode());
        ArgumentCaptor<BiMenu> menuCaptor = ArgumentCaptor.forClass(BiMenu.class);
        verify(menuMapper).updateById(menuCaptor.capture());
        assertNull(menuCaptor.getValue().getPermissionCode());
        verify(userPermissionMapper).delete(any(Wrapper.class));
        verify(permissionMapper).delete(any(Wrapper.class));
        verify(permissionQueryService).invalidate("E001");
    }

    @Test
    void deleteExternalLeafCleansManagedPermissionAndGrants() {
        BiMenu existing = external(12L, null, "外部看板", "https://bi.example.com/report", "menu:external:12", 0);
        when(menuMapper.selectById(12L)).thenReturn(existing);
        BiUserPermission grant = new BiUserPermission();
        grant.setEmpNo("E002");
        grant.setPermissionCode("menu:external:12");
        when(userPermissionMapper.selectList(any(Wrapper.class))).thenReturn(List.of(grant));

        service.delete(12L);

        verify(menuMapper).deleteById(12L);
        verify(userPermissionMapper).delete(any(Wrapper.class));
        verify(permissionMapper).delete(any(Wrapper.class));
        verify(permissionQueryService).invalidate("E002");
    }

    @Test
    void coreInternalLeafCannotSwitchToExternalLink() {
        when(menuMapper.selectById(1L)).thenReturn(leaf(1L, null, "portal", null));

        BizException error = assertThrows(BizException.class, () -> service.update(1L, new MenuSaveRequest(
            null, "leaf", "门户首页", null, "external", "https://bi.example.com/report", "iframe",
            "home", null, null, 0, false, false, 0)));
        assertEquals("核心菜单不允许修改绑定页面", error.getMessage());
    }

    @Test
    void visibleTreeKeepsAuthorizedExternalLeafFields() {
        BiMenu external = external(10L, 2L, "历史经营看板", "https://bi.example.com/dashboard/1", "sales:view", 0);
        when(menuMapper.selectList(any(Wrapper.class))).thenReturn(List.of(
            row(2L, null, "group", "业务看板", null, "dashboard", null, 10, 0, 0),
            external));

        List<MenuNode> visible = service.visibleTree(List.of("sales:view"));
        assertEquals(1, visible.size());
        MenuNode leaf = visible.get(0).children().get(0);
        assertEquals("external", leaf.linkType());
        assertEquals("https://bi.example.com/dashboard/1", leaf.externalUrl());
        assertEquals("new_tab", leaf.openMode());
        assertEquals(null, leaf.routeName());
        assertFalse(leaf.cacheEnabled());
        assertFalse(leaf.core());

        assertTrue(service.visibleTree(List.of("hr:view")).isEmpty());
    }

    private MenuSaveRequest externalRequest(String url, String openMode) {
        return new MenuSaveRequest(null, "leaf", "外部看板", null, "external", url, openMode,
            "grid", null, null, 10, false, false, 0);
    }

    private BiMenu external(Long id, Long parentId, String title, String url, String permissionCode, int status) {
        BiMenu row = row(id, parentId, "leaf", title, null, "grid", permissionCode, 10, 1, status);
        row.setLinkType("external");
        row.setExternalUrl(url);
        row.setOpenMode("new_tab");
        row.setCacheEnabled(1);
        return row;
    }

    private MenuSaveRequest leafRequest(Long parentId, String routeName, String permissionCode) {
        return new MenuSaveRequest(parentId, "leaf", "销售分析", routeName, "internal", null, "iframe", "stats-chart",
            permissionCode, null, 10, true, false, 0);
    }

    private BiMenu row(Long id, Long parentId, String nodeType, String title, String routeName,
                       String icon, String permissionCode, int sort, int showInPortal, int status) {
        BiMenu row = new BiMenu();
        row.setId(id);
        row.setParentId(parentId);
        row.setNodeType(nodeType);
        row.setTitle(title);
        row.setRouteName(routeName);
        row.setIcon(icon);
        row.setPermissionCode(permissionCode);
        row.setSort(sort);
        row.setShowInPortal(showInPortal);
        row.setCacheEnabled(0);
        row.setStatus(status);
        return row;
    }

    private BiMenu group(Long id, String title) {
        return row(id, null, "group", title, null, "folder", null, 10, 0, 0);
    }

    private BiMenu leaf(Long id, Long parentId, String routeName, String permissionCode) {
        return row(id, parentId, "leaf", routeName, routeName, "grid", permissionCode, 10, 1, 0);
    }
}
