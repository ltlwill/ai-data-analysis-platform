package com.xh.bi.system.access.service;

import cn.hutool.core.util.StrUtil;
import com.baomidou.dynamic.datasource.annotation.DS;
import com.xh.bi.framework.datasource.DataSourceNames;
import com.xh.bi.system.access.dto.EmployeeOption;
import com.xh.bi.system.access.mapper.EmployeeSearchMapper;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class EmployeeSearchService {

    private final EmployeeSearchMapper mapper;

    public EmployeeSearchService(EmployeeSearchMapper mapper) {
        this.mapper = mapper;
    }

    @DS(DataSourceNames.USER)
    public List<EmployeeOption> search(String keyword) {
        String kw = StrUtil.trimToEmpty(keyword);
        if (StrUtil.isBlank(kw)) {
            return List.of();
        }
        return mapper.searchEmployees(kw).stream()
            .map(row -> new EmployeeOption(row.getEmpNo(), row.getEmpName()))
            .toList();
    }
}
