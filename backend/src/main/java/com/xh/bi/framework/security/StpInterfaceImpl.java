package com.xh.bi.framework.security;

import cn.dev33.satoken.stp.StpInterface;
import com.xh.bi.system.access.service.PermissionQueryService;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class StpInterfaceImpl implements StpInterface {

    private final PermissionQueryService permissionQueryService;

    public StpInterfaceImpl(PermissionQueryService permissionQueryService) {
        this.permissionQueryService = permissionQueryService;
    }

    @Override
    public List<String> getPermissionList(Object loginId, String loginType) {
        if (loginId == null) {
            return List.of();
        }
        List<String> codes = permissionQueryService.permissionsOf(String.valueOf(loginId));
        if (codes.contains(PermissionCodes.SYSTEM_ADMIN)) {
            return List.of("*");
        }
        return codes;
    }

    @Override
    public List<String> getRoleList(Object loginId, String loginType) {
        return List.of();
    }
}
