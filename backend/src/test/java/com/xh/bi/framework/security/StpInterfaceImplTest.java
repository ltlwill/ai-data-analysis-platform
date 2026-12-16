package com.xh.bi.framework.security;

import com.xh.bi.system.access.service.PermissionQueryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StpInterfaceImplTest {

    @Mock
    private PermissionQueryService permissionQueryService;

    private StpInterfaceImpl stpInterface;

    @BeforeEach
    void setUp() {
        stpInterface = new StpInterfaceImpl(permissionQueryService);
    }

    @Test
    void systemAdminGetsWildcard() {
        when(permissionQueryService.permissionsOf("E001"))
            .thenReturn(List.of("workhours:view", "system:admin"));

        assertEquals(List.of("*"), stpInterface.getPermissionList("E001", "login"));
    }

    @Test
    void normalUserGetsGrantedCodes() {
        when(permissionQueryService.permissionsOf("E002"))
            .thenReturn(List.of("workhours:view", "workhours:export"));

        assertEquals(List.of("workhours:view", "workhours:export"),
            stpInterface.getPermissionList("E002", "login"));
    }
}
