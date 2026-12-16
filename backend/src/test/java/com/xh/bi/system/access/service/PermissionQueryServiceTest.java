package com.xh.bi.system.access.service;

import com.xh.bi.system.access.entity.BiUserPermission;
import com.xh.bi.system.access.mapper.BiUserPermissionMapper;
import com.xh.bi.system.menu.entity.BiMenu;
import com.xh.bi.system.menu.mapper.BiMenuMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PermissionQueryServiceTest {

    private static final Instant T0 = Instant.parse("2026-01-01T00:00:00Z");

    @Mock
    private BiUserPermissionMapper mapper;
    @Mock
    private BiMenuMapper menuMapper;

    private MutableClock clock;

    private PermissionQueryService service;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(T0);
        lenient().when(menuMapper.selectList(any())).thenReturn(List.of());
        service = new PermissionQueryService(mapper, menuMapper, clock);
    }

    @Test
    void cachesPermissionsWithinTtl() {
        when(mapper.selectList(any())).thenReturn(List.of(
            permission("workhours:view"), permission("workhours:export")));

        assertEquals(List.of("workhours:export", "workhours:view"), service.permissionsOf("E001"));

        clock.advanceSeconds(59);
        assertEquals(2, service.permissionsOf("E001").size());
        verify(mapper, times(1)).selectList(any());
    }

    @Test
    void expiredEntryReloads() {
        when(mapper.selectList(any())).thenReturn(
            List.of(permission("workhours:view")),
            List.of(permission("workhours:export")));

        assertEquals(List.of("workhours:view"), service.permissionsOf("E001"));

        clock.advanceSeconds(61);

        assertEquals(List.of("workhours:export"), service.permissionsOf("E001"));
        verify(mapper, times(2)).selectList(any());
    }

    @Test
    void invalidateForcesReload() {
        when(mapper.selectList(any())).thenReturn(List.of(permission("workhours:view")));

        service.permissionsOf("E001");
        service.invalidate("E001");
        service.permissionsOf("E001");
        verify(mapper, times(2)).selectList(any());
    }

    @Test
    void invalidateOfOneEmpNoKeepsOthers() {
        when(mapper.selectList(any())).thenReturn(List.of(permission("workhours:view")));

        service.permissionsOf("E001");
        service.permissionsOf("E002");

        service.invalidate("E001");

        assertEquals(List.of("workhours:view"), service.permissionsOf("E002"));
        assertEquals(List.of("workhours:view"), service.permissionsOf("E001"));
        verify(mapper, times(3)).selectList(any());
    }

    @Test
    void blankEmpNoReturnsEmptyWithoutQuery() {
        assertEquals(List.of(), service.permissionsOf(" "));
        verify(mapper, times(0)).selectList(any());
    }

    @Test
    void mergesEnabledPublicMenuCodesIntoUserPermissionList() {
        when(mapper.selectList(any())).thenReturn(List.of(permission("workhours:export")));
        when(menuMapper.selectList(any())).thenReturn(List.of(
            menu(10L, null, "group", null, null, 0, "permission"),
            menu(11L, 10L, "leaf", "work-hours", "workhours:view", 0, "public"),
            menu(20L, null, "group", null, null, 1, "permission"),
            menu(21L, 20L, "leaf", "hr", "hr:view", 0, "public"),
            menu(30L, null, "leaf", "system-menu", "system:menu:manage", 0, "public"),
            menu(12L, 10L, "leaf", "disabled", "disabled:view", 1, "public"),
            menu(13L, 10L, "leaf", "secured", "sales:view", 0, "permission")));

        assertEquals(List.of("workhours:export", "workhours:view"), service.permissionsOf("E001"));
        verify(menuMapper, times(1)).selectList(any());
    }

    @Test
    void publicMenuCodesAreMergedForOtherUsersAndRefreshedAfterInvalidation() {
        when(mapper.selectList(any())).thenReturn(List.of(permission("workhours:export")));
        when(menuMapper.selectList(any())).thenReturn(
            List.of(menu(1L, null, "leaf", "work-hours", "workhours:view", 0, "public")),
            List.of(menu(2L, null, "leaf", "hr", "hr:view", 0, "public")));

        assertEquals(List.of("workhours:export", "workhours:view"), service.permissionsOf("E001"));
        assertEquals(List.of("workhours:export", "workhours:view"), service.permissionsOf("E002"));
        verify(menuMapper, times(1)).selectList(any());

        service.invalidatePublicMenus();
        assertEquals(List.of("hr:view", "workhours:export"), service.permissionsOf("E001"));
        verify(mapper, times(2)).selectList(any());
        verify(menuMapper, times(2)).selectList(any());
    }

    private BiMenu menu(Long id, Long parentId, String nodeType, String routeName,
                        String permissionCode, int status, String accessMode) {
        BiMenu row = new BiMenu();
        row.setId(id);
        row.setParentId(parentId);
        row.setNodeType(nodeType);
        row.setRouteName(routeName);
        row.setPermissionCode(permissionCode);
        row.setStatus(status);
        row.setAccessMode(accessMode);
        return row;
    }

    private BiUserPermission permission(String code) {
        BiUserPermission row = new BiUserPermission();
        row.setPermissionCode(code);
        return row;
    }

    private static final class MutableClock extends Clock {

        private final AtomicReference<Instant> now;
        private final ZoneId zone;

        private MutableClock(Instant instant) {
            this(new AtomicReference<>(instant), ZoneOffset.UTC);
        }

        private MutableClock(AtomicReference<Instant> now, ZoneId zone) {
            this.now = now;
            this.zone = zone;
        }

        private void advanceSeconds(long seconds) {
            now.updateAndGet(current -> current.plusSeconds(seconds));
        }

        @Override
        public ZoneId getZone() {
            return zone;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return new MutableClock(now, zone);
        }

        @Override
        public Instant instant() {
            return now.get();
        }
    }
}
