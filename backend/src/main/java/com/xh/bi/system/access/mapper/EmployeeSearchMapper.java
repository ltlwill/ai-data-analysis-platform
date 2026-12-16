package com.xh.bi.system.access.mapper;

import com.xh.bi.system.access.dto.EmployeeRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface EmployeeSearchMapper {

    List<EmployeeRow> searchEmployees(@Param("keyword") String keyword);
}
