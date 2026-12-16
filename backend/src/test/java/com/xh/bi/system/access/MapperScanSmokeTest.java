package com.xh.bi.system.access;

import com.xh.bi.system.access.mapper.BiBusinessMapper;
import com.xh.bi.system.access.mapper.BiPermissionMapper;
import com.xh.bi.system.access.mapper.BiUserPermissionMapper;
import com.xh.bi.system.menu.mapper.BiMenuMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.assertNotNull;

@SpringBootTest
class MapperScanSmokeTest {

    @Autowired
    private BiBusinessMapper businessMapper;
    @Autowired
    private BiPermissionMapper permissionMapper;
    @Autowired
    private BiUserPermissionMapper userPermissionMapper;
    @Autowired
    private BiMenuMapper menuMapper;

    @Test
    void mappersAreRegistered() {
        assertNotNull(businessMapper);
        assertNotNull(permissionMapper);
        assertNotNull(userPermissionMapper);
        assertNotNull(menuMapper);
    }
}
