package com.xh.bi.system.access.service;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.dynamic.datasource.annotation.DS;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.xh.bi.framework.common.BizException;
import com.xh.bi.framework.datasource.DataSourceNames;
import com.xh.bi.framework.security.PermissionCodes;
import com.xh.bi.system.access.dto.AuthorizedUser;
import com.xh.bi.system.access.dto.AuthorizedUserPage;
import com.xh.bi.system.access.dto.AuthorizedUserUpdate;
import com.xh.bi.system.access.dto.BusinessNode;
import com.xh.bi.system.access.dto.PermissionNode;
import com.xh.bi.system.access.entity.BiBusiness;
import com.xh.bi.system.access.entity.BiPermission;
import com.xh.bi.system.access.entity.BiUserPermission;
import com.xh.bi.system.access.mapper.BiBusinessMapper;
import com.xh.bi.system.access.mapper.BiPermissionMapper;
import com.xh.bi.system.access.mapper.BiUserPermissionMapper;
import com.xh.bi.system.menu.entity.BiMenu;
import com.xh.bi.system.menu.mapper.BiMenuMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@DS(DataSourceNames.AUTH)
public class AccessService {

    private final BiBusinessMapper businessMapper;
    private final BiPermissionMapper permissionMapper;
    private final BiUserPermissionMapper userPermissionMapper;
    private final PermissionQueryService permissionQueryService;
    private final BiMenuMapper menuMapper;

    public AccessService(BiBusinessMapper businessMapper,
                         BiPermissionMapper permissionMapper,
                         BiUserPermissionMapper userPermissionMapper,
                         PermissionQueryService permissionQueryService,
                         BiMenuMapper menuMapper) {
        this.businessMapper = businessMapper;
        this.permissionMapper = permissionMapper;
        this.userPermissionMapper = userPermissionMapper;
        this.permissionQueryService = permissionQueryService;
        this.menuMapper = menuMapper;
    }

    public List<BusinessNode> catalog() {
        List<BiBusiness> businesses = businessMapper.selectList(new LambdaQueryWrapper<BiBusiness>()
            .orderByAsc(BiBusiness::getSort)
            .orderByAsc(BiBusiness::getId));
        List<BiPermission> permissions = permissionMapper.selectList(new LambdaQueryWrapper<BiPermission>()
            .orderByAsc(BiPermission::getBizCode)
            .orderByAsc(BiPermission::getSort));
        List<BiMenu> menus = menuMapper.selectList(new LambdaQueryWrapper<BiMenu>()
            .orderByAsc(BiMenu::getSort)
            .orderByAsc(BiMenu::getId));

        Map<String, BiPermission> permissionByCode = new LinkedHashMap<>();
        Map<String, List<BiPermission>> permissionsByBiz = new LinkedHashMap<>();
        for (BiPermission permission : permissions) {
            if (StrUtil.isBlank(permission.getCode())) continue;
            permissionByCode.putIfAbsent(permission.getCode(), permission);
            permissionsByBiz.computeIfAbsent(permission.getBizCode(), key -> new ArrayList<>()).add(permission);
        }
        Set<String> menuPermissionCodes = menus.stream()
            .map(BiMenu::getPermissionCode)
            .filter(StrUtil::isNotBlank)
            .collect(Collectors.toCollection(LinkedHashSet::new));

        Map<Long, List<BiMenu>> childrenByParent = new LinkedHashMap<>();
        List<BiMenu> topLevel = new ArrayList<>();
        for (BiMenu menu : menus) {
            if (menu.getParentId() == null) {
                topLevel.add(menu);
            } else {
                childrenByParent.computeIfAbsent(menu.getParentId(), key -> new ArrayList<>()).add(menu);
            }
        }

        Set<String> usedCodes = new HashSet<>();
        List<BusinessNode> result = new ArrayList<>();
        for (BiMenu node : topLevel) {
            List<BiMenu> leaves = "group".equals(node.getNodeType())
                ? childrenByParent.getOrDefault(node.getId(), List.of())
                : List.of(node);
            List<PermissionNode> permissionsInMenu = menuPermissions(
                node, leaves, permissionByCode, permissionsByBiz, menuPermissionCodes, usedCodes);
            if (CollUtil.isNotEmpty(permissionsInMenu)) {
                result.add(new BusinessNode(
                    "menu-" + node.getId(),
                    node.getTitle(),
                    nvl(node.getSort()),
                    nvl(node.getStatus()),
                    permissionsInMenu));
            }
        }

        Set<String> knownBiz = new LinkedHashSet<>();
        for (BiBusiness biz : businesses) {
            knownBiz.add(biz.getCode());
            List<PermissionNode> remaining = remainingPermissions(
                permissionsByBiz.getOrDefault(biz.getCode(), List.of()), usedCodes);
            if (CollUtil.isNotEmpty(remaining)) {
                result.add(new BusinessNode(
                    "unbound-" + biz.getCode(),
                    biz.getName() + "（未绑定菜单）",
                    10000 + nvl(biz.getSort()),
                    nvl(biz.getStatus()),
                    remaining));
            }
        }
        for (Map.Entry<String, List<BiPermission>> entry : permissionsByBiz.entrySet()) {
            if (knownBiz.contains(entry.getKey())) continue;
            List<PermissionNode> remaining = remainingPermissions(entry.getValue(), usedCodes);
            if (CollUtil.isNotEmpty(remaining)) {
                result.add(new BusinessNode(
                    "unbound-" + entry.getKey(),
                    entry.getKey() + "（未绑定菜单）",
                    10001,
                    0,
                    remaining));
            }
        }
        return result;
    }

    private List<PermissionNode> menuPermissions(BiMenu group,
                                                 List<BiMenu> leaves,
                                                 Map<String, BiPermission> permissionByCode,
                                                 Map<String, List<BiPermission>> permissionsByBiz,
                                                 Set<String> menuPermissionCodes,
                                                 Set<String> usedCodes) {
        int groupStatus = nvl(group.getStatus());
        List<PermissionNode> result = new ArrayList<>();
        Set<String> relatedBiz = new LinkedHashSet<>();
        for (BiMenu leaf : leaves) {
            String code = leaf.getPermissionCode();
            if (StrUtil.isBlank(code) || !usedCodes.add(code)) continue;
            BiPermission base = permissionByCode.get(code);
            boolean publicMenu = "public".equals(leaf.getAccessMode());
            if (!publicMenu) {
                int leafStatus = nvl(leaf.getStatus());
                int baseStatus = base == null ? 0 : nvl(base.getStatus());
                int status = groupStatus != 0 ? 1 : (leafStatus != 0 ? 1 : baseStatus);
                result.add(new PermissionNode(code, leaf.getTitle(), "menu", nvl(leaf.getSort()), status));
            }
            String bizCode = base != null && StrUtil.isNotBlank(base.getBizCode()) ? base.getBizCode() : codePrefix(code);
            if (bizCode != null) relatedBiz.add(bizCode);
        }
        for (String bizCode : relatedBiz) {
            for (BiPermission permission : permissionsByBiz.getOrDefault(bizCode, List.of())) {
                String code = permission.getCode();
                if (StrUtil.isBlank(code) || menuPermissionCodes.contains(code) || !usedCodes.add(code)) continue;
                int status = groupStatus != 0 ? 1 : nvl(permission.getStatus());
                result.add(new PermissionNode(
                    code,
                    permission.getName(),
                    permission.getCategory(),
                    nvl(permission.getSort()),
                    status));
            }
        }
        return result;
    }

    private List<PermissionNode> remainingPermissions(List<BiPermission> permissions, Set<String> usedCodes) {
        return permissions.stream()
            .filter(permission -> StrUtil.isNotBlank(permission.getCode()) && !usedCodes.contains(permission.getCode()))
            .map(permission -> new PermissionNode(
                permission.getCode(),
                permission.getName(),
                permission.getCategory(),
                nvl(permission.getSort()),
                nvl(permission.getStatus())))
            .toList();
    }

    private static String codePrefix(String code) {
        if (StrUtil.isEmpty(code)) return null;
        int index = code.indexOf(':');
        return index > 0 ? code.substring(0, index) : null;
    }

    private static int nvl(Integer value) {
        return ObjectUtil.defaultIfNull(value, 0);
    }

    public AuthorizedUserPage authorizedUsers(String keyword, int page, int size) {
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 100);
        String kw = StrUtil.trimToEmpty(keyword);
        long total = userPermissionMapper.countAuthorizedUsers(kw);
        List<AuthorizedUser> items = userPermissionMapper
            .selectAuthorizedUsers(kw, (safePage - 1) * safeSize, safeSize)
            .stream()
            .map(row -> new AuthorizedUser(
                row.getEmpNo(),
                row.getEmpName(),
                Arrays.stream(row.getCodes().split(","))
                    .filter(StrUtil::isNotBlank)
                    .sorted()
                    .toList()))
            .toList();
        return new AuthorizedUserPage(items, total);
    }

    public List<String> permissionsOf(String empNo) {
        return permissionQueryService.permissionsOf(empNo);
    }

    @Transactional(rollbackFor = Exception.class)
    public List<String> saveUserPermissions(String empNo,
                                            AuthorizedUserUpdate body,
                                            String operator,
                                            boolean operatorIsAdmin) {
        List<String> requested = CollUtil.emptyIfNull(body.permissions());
        Set<String> enabledCodes;
        if (CollUtil.isEmpty(requested)) {
            enabledCodes = Set.of();
        } else {
            enabledCodes = permissionMapper.selectList(new LambdaQueryWrapper<BiPermission>()
                    .eq(BiPermission::getStatus, 0)
                    .in(BiPermission::getCode, requested))
                .stream()
                .map(BiPermission::getCode)
                .collect(Collectors.toSet());
        }
        List<String> codes = requested.stream()
            .filter(enabledCodes::contains)
            .distinct()
            .sorted()
            .toList();

        Long targetAdminCount = userPermissionMapper.selectCount(new LambdaQueryWrapper<BiUserPermission>()
            .eq(BiUserPermission::getEmpNo, empNo)
            .eq(BiUserPermission::getPermissionCode, PermissionCodes.SYSTEM_ADMIN));
        boolean existingHasAdmin = targetAdminCount != null && targetAdminCount > 0;
        boolean newHasAdmin = codes.contains(PermissionCodes.SYSTEM_ADMIN);
        if (newHasAdmin != existingHasAdmin && !operatorIsAdmin) {
            throw new BizException("仅超级管理员可调整超级管理员授权");
        }
        if (existingHasAdmin && !newHasAdmin) {
            Long adminTotal = userPermissionMapper.selectCount(new LambdaQueryWrapper<BiUserPermission>()
                .eq(BiUserPermission::getPermissionCode, PermissionCodes.SYSTEM_ADMIN));
            if (adminTotal == null || adminTotal <= 1) {
                throw new BizException("系统至少保留一名超级管理员");
            }
        }

        userPermissionMapper.delete(new LambdaQueryWrapper<BiUserPermission>()
            .eq(BiUserPermission::getEmpNo, empNo));
        for (String code : codes) {
            BiUserPermission row = new BiUserPermission();
            row.setEmpNo(empNo);
            row.setEmpName(body.empName());
            row.setPermissionCode(code);
            row.setGrantedBy(operator);
            userPermissionMapper.insert(row);
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    permissionQueryService.invalidate(empNo);
                }
            });
        } else {
            permissionQueryService.invalidate(empNo);
        }
        return codes;
    }
}
