package com.xh.bi.system.access.service;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.dynamic.datasource.annotation.DS;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.xh.bi.framework.datasource.DataSourceNames;
import com.xh.bi.system.access.entity.BiUserPermission;
import com.xh.bi.system.access.mapper.BiUserPermissionMapper;
import com.xh.bi.system.menu.entity.BiMenu;
import com.xh.bi.system.menu.mapper.BiMenuMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;

@Service
@DS(DataSourceNames.AUTH)
public class PermissionQueryService {

    private static final Duration CACHE_TTL = Duration.ofSeconds(60);
    private static final String ACCESS_PUBLIC = "public";

    private final BiUserPermissionMapper mapper;
    private final BiMenuMapper menuMapper;
    private final Clock clock;
    private final Map<String, CachedPermissions> cache = new ConcurrentHashMap<>();
    private volatile CachedPermissions publicMenuCache;

    @Autowired
    public PermissionQueryService(BiUserPermissionMapper mapper, BiMenuMapper menuMapper) {
        this(mapper, menuMapper, Clock.systemUTC());
    }

    PermissionQueryService(BiUserPermissionMapper mapper, BiMenuMapper menuMapper, Clock clock) {
        this.mapper = mapper;
        this.menuMapper = menuMapper;
        this.clock = clock;
    }

    public List<String> permissionsOf(String empNo) {
        if (StrUtil.isBlank(empNo)) {
            return List.of();
        }
        Instant now = clock.instant();
        CachedPermissions cached = cache.get(empNo);
        List<String> granted;
        if (cached != null && cached.expiresAt().isAfter(now)) {
            granted = cached.codes();
        } else {
            granted = mapper.selectList(
                    new LambdaQueryWrapper<BiUserPermission>().eq(BiUserPermission::getEmpNo, empNo))
                .stream()
                .map(BiUserPermission::getPermissionCode)
                .distinct()
                .sorted()
                .toList();
            cache.put(empNo, new CachedPermissions(now.plus(CACHE_TTL), granted));
        }
        List<String> publicCodes = publicMenuPermissionCodes(now);
        if (CollUtil.isEmpty(publicCodes)) {
            return granted;
        }
        Set<String> merged = new TreeSet<>(granted);
        merged.addAll(publicCodes);
        return List.copyOf(merged);
    }

    public void invalidate(String empNo) {
        if (StrUtil.isNotBlank(empNo)) {
            cache.remove(empNo);
        }
    }

    public void invalidatePublicMenus() {
        publicMenuCache = null;
    }

    private List<String> publicMenuPermissionCodes(Instant now) {
        CachedPermissions cached = publicMenuCache;
        if (cached != null && cached.expiresAt().isAfter(now)) {
            return cached.codes();
        }
        List<BiMenu> menus = menuMapper.selectList(new LambdaQueryWrapper<BiMenu>()
            .orderByAsc(BiMenu::getSort)
            .orderByAsc(BiMenu::getId));
        List<BiMenu> rows = CollUtil.emptyIfNull(menus);
        Map<Long, BiMenu> byId = new LinkedHashMap<>();
        for (BiMenu row : rows) {
            if (row.getId() != null) {
                byId.put(row.getId(), row);
            }
        }
        List<String> codes = new ArrayList<>();
        for (BiMenu row : rows) {
            if (!"leaf".equals(row.getNodeType())
                || !ACCESS_PUBLIC.equals(row.getAccessMode())
                || nvl(row.getStatus()) != 0) {
                continue;
            }
            String code = row.getPermissionCode();
            if (StrUtil.isBlank(code) || code.startsWith("system:")) {
                continue;
            }
            if (row.getParentId() != null) {
                BiMenu parent = byId.get(row.getParentId());
                if (parent == null || nvl(parent.getStatus()) != 0) {
                    continue;
                }
            }
            codes.add(code);
        }
        List<String> sorted = codes.stream().distinct().sorted().toList();
        publicMenuCache = new CachedPermissions(now.plus(CACHE_TTL), sorted);
        return sorted;
    }

    private static int nvl(Integer value) {
        return ObjectUtil.defaultIfNull(value, 0);
    }

    private record CachedPermissions(Instant expiresAt, List<String> codes) {
    }
}
