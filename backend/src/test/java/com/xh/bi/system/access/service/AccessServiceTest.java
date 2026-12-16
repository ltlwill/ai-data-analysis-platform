package com.xh.bi.system.access.service;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.xh.bi.framework.common.BizException;
import com.xh.bi.framework.security.PermissionCodes;
import com.xh.bi.system.access.dto.AuthorizedUserUpdate;
import com.xh.bi.system.access.dto.BusinessNode;
import com.xh.bi.system.access.entity.BiBusiness;
import com.xh.bi.system.access.entity.BiPermission;
import com.xh.bi.system.access.entity.BiUserPermission;
import com.xh.bi.system.access.mapper.BiBusinessMapper;
import com.xh.bi.system.access.mapper.BiPermissionMapper;
import com.xh.bi.system.access.mapper.BiUserPermissionMapper;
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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AccessServiceTest {

    @Mock
    private BiBusinessMapper businessMapper;
    @Mock
    private BiPermissionMapper permissionMapper;
    @Mock
    private BiUserPermissionMapper userPermissionMapper;
    @Mock
    private PermissionQueryService permissionQueryService;
    @Mock
    private BiMenuMapper menuMapper;

    private AccessService service;

    @BeforeEach
    void setUp() {
        service = new AccessService(businessMapper, permissionMapper, userPermissionMapper, permissionQueryService, menuMapper);
    }

    @Test
    void catalogFollowsPersistedMenuGroupsAndKeepsUnboundPermissions() {
        when(businessMapper.selectList(any(Wrapper.class))).thenReturn(List.of(
            business("workhours", "工时分析", 1),
            business("hr", "人事分析", 2),
            business("attendance", "考勤分析", 3)));
        when(permissionMapper.selectList(any(Wrapper.class))).thenReturn(List.of(
            permission("workhours:view", "workhours", "查看工时看板", "menu", 10),
            permission("workhours:export", "workhours", "导出工时数据", "action", 11),
            permission("hr:view", "hr", "查看人事看板", "menu", 20),
            permission("system:access:manage", "system", "权限分配管理", "menu", 30),
            permission("system:admin", "system", "超级管理员", "action", 31),
            permission("attendance:view", "attendance", "查看考勤看板", "menu", 40)));
        when(menuMapper.selectList(any(Wrapper.class))).thenReturn(List.of(
            menu(1L, null, "leaf", "门户", null, 1, 0),
            menu(2L, null, "group", "工时", null, 2, 0),
            menu(3L, 2L, "leaf", "工时分析", "workhours:view", 1, 0),
            menu(4L, 2L, "leaf", "人事分析", "hr:view", 2, 0),
            menu(5L, null, "group", "系统管理", null, 3, 0),
            menu(6L, 5L, "leaf", "权限分配", "system:access:manage", 1, 0)));

        List<BusinessNode> catalog = service.catalog();

        assertEquals(3, catalog.size());
        assertEquals("工时", catalog.get(0).name());
        assertEquals(List.of("workhours:view", "hr:view", "workhours:export"),
            catalog.get(0).permissions().stream().map(p -> p.code()).toList());
        assertEquals("工时分析", catalog.get(0).permissions().get(0).name());
        assertEquals("系统管理", catalog.get(1).name());
        assertEquals(List.of("system:access:manage", "system:admin"),
            catalog.get(1).permissions().stream().map(p -> p.code()).toList());
        assertEquals("考勤分析（未绑定菜单）", catalog.get(2).name());
        assertEquals(List.of("attendance:view"),
            catalog.get(2).permissions().stream().map(p -> p.code()).toList());
    }

    @Test
    void catalogHidesPublicMenuViewCodeButKeepsRelatedActions() {
        when(businessMapper.selectList(any(Wrapper.class))).thenReturn(List.of(
            business("workhours", "工时分析", 1)));
        when(permissionMapper.selectList(any(Wrapper.class))).thenReturn(List.of(
            permission("workhours:view", "workhours", "查看工时看板", "menu", 10),
            permission("workhours:export", "workhours", "导出工时数据", "action", 11)));
        BiMenu publicLeaf = menu(12L, 11L, "leaf", "工时分析", "workhours:view", 1, 0);
        publicLeaf.setAccessMode("public");
        when(menuMapper.selectList(any(Wrapper.class))).thenReturn(List.of(
            menu(11L, null, "group", "工时", null, 1, 0),
            publicLeaf));

        List<BusinessNode> catalog = service.catalog();

        assertEquals(1, catalog.size());
        assertEquals(List.of("workhours:export"),
            catalog.get(0).permissions().stream().map(p -> p.code()).toList());
    }

    @Test
    void saveFiltersUnknownCodesAndInvalidatesCache() {
        when(permissionMapper.selectList(any(Wrapper.class))).thenReturn(List.of(permission("workhours:view")));

        List<String> saved = service.saveUserPermissions(
            "E001",
            new AuthorizedUserUpdate("张三", List.of("workhours:view", "not:exists")),
            "admin",
            false);

        assertEquals(List.of("workhours:view"), saved);
        verify(userPermissionMapper).delete(any(Wrapper.class));
        ArgumentCaptor<BiUserPermission> captor = ArgumentCaptor.forClass(BiUserPermission.class);
        verify(userPermissionMapper).insert(captor.capture());
        assertEquals("workhours:view", captor.getValue().getPermissionCode());
        assertEquals("E001", captor.getValue().getEmpNo());
        assertEquals("张三", captor.getValue().getEmpName());
        assertEquals("admin", captor.getValue().getGrantedBy());
        verify(permissionQueryService).invalidate("E001");
    }

    @Test
    void saveEmptyPermissionListDeletesAllWithoutQueryingPermissions() {
        List<String> saved = service.saveUserPermissions(
            "E001",
            new AuthorizedUserUpdate(null, List.of()),
            "admin",
            false);

        assertEquals(List.of(), saved);
        verify(permissionMapper, never()).selectList(any(Wrapper.class));
        verify(userPermissionMapper).delete(any(Wrapper.class));
        verify(userPermissionMapper, times(0)).insert(any(BiUserPermission.class));
        verify(permissionQueryService).invalidate("E001");
    }

    @Test
    void nonAdminCannotGrantSystemAdmin() {
        when(permissionMapper.selectList(any(Wrapper.class)))
            .thenReturn(List.of(permission(PermissionCodes.SYSTEM_ADMIN)));

        BizException error = assertThrows(BizException.class, () ->
            service.saveUserPermissions(
                "E001",
                new AuthorizedUserUpdate("张三", List.of(PermissionCodes.SYSTEM_ADMIN)),
                "operator",
                false));

        assertEquals("仅超级管理员可调整超级管理员授权", error.getMessage());
        verify(userPermissionMapper, never()).delete(any(Wrapper.class));
        verify(userPermissionMapper, never()).insert(any(BiUserPermission.class));
        verify(permissionQueryService, never()).invalidate(anyString());
    }

    @Test
    void nonAdminCannotRevokeSystemAdmin() {
        when(userPermissionMapper.selectCount(any(Wrapper.class))).thenReturn(1L);

        BizException error = assertThrows(BizException.class, () ->
            service.saveUserPermissions(
                "E001",
                new AuthorizedUserUpdate("张三", List.of()),
                "operator",
                false));

        assertEquals("仅超级管理员可调整超级管理员授权", error.getMessage());
        verify(userPermissionMapper, never()).delete(any(Wrapper.class));
        verify(userPermissionMapper, never()).insert(any(BiUserPermission.class));
        verify(permissionQueryService, never()).invalidate(anyString());
    }

    @Test
    void adminCanRevokeSystemAdminWhenAnotherAdminExists() {
        when(permissionMapper.selectList(any(Wrapper.class)))
            .thenReturn(List.of(permission(PermissionCodes.WORKHOURS_VIEW)));
        when(userPermissionMapper.selectCount(any(Wrapper.class))).thenReturn(1L, 2L);

        List<String> saved = service.saveUserPermissions(
            "E001",
            new AuthorizedUserUpdate("张三", List.of(PermissionCodes.WORKHOURS_VIEW)),
            "admin",
            true);

        assertEquals(List.of(PermissionCodes.WORKHOURS_VIEW), saved);
        verify(userPermissionMapper).delete(any(Wrapper.class));
        ArgumentCaptor<BiUserPermission> captor = ArgumentCaptor.forClass(BiUserPermission.class);
        verify(userPermissionMapper).insert(captor.capture());
        assertEquals(PermissionCodes.WORKHOURS_VIEW, captor.getValue().getPermissionCode());
        verify(permissionQueryService).invalidate("E001");
    }

    @Test
    void lastSystemAdminCannotBeRemoved() {
        when(userPermissionMapper.selectCount(any(Wrapper.class))).thenReturn(1L, 1L);

        BizException error = assertThrows(BizException.class, () ->
            service.saveUserPermissions(
                "E001",
                new AuthorizedUserUpdate("张三", List.of()),
                "admin",
                true));

        assertEquals("系统至少保留一名超级管理员", error.getMessage());
        verify(userPermissionMapper, never()).delete(any(Wrapper.class));
        verify(userPermissionMapper, never()).insert(any(BiUserPermission.class));
        verify(permissionQueryService, never()).invalidate(anyString());
    }

    private BiPermission permission(String code) {
        BiPermission row = new BiPermission();
        row.setCode(code);
        row.setStatus(0);
        return row;
    }

    private BiPermission permission(String code, String bizCode, String name, String category, int sort) {
        BiPermission row = permission(code);
        row.setBizCode(bizCode);
        row.setName(name);
        row.setCategory(category);
        row.setSort(sort);
        return row;
    }

    private BiBusiness business(String code, String name, int sort) {
        BiBusiness row = new BiBusiness();
        row.setCode(code);
        row.setName(name);
        row.setSort(sort);
        row.setStatus(0);
        return row;
    }

    private BiMenu menu(Long id, Long parentId, String nodeType, String title, String permissionCode, int sort, int status) {
        BiMenu row = new BiMenu();
        row.setId(id);
        row.setParentId(parentId);
        row.setNodeType(nodeType);
        row.setTitle(title);
        row.setPermissionCode(permissionCode);
        row.setSort(sort);
        row.setStatus(status);
        return row;
    }
}
