package com.xh.bi.system.access.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xh.bi.system.access.dto.AuthorizedUserRow;
import com.xh.bi.system.access.entity.BiUserPermission;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface BiUserPermissionMapper extends BaseMapper<BiUserPermission> {

    List<AuthorizedUserRow> selectAuthorizedUsers(@Param("keyword") String keyword,
                                                  @Param("offset") int offset,
                                                  @Param("size") int size);

    long countAuthorizedUsers(@Param("keyword") String keyword);
}
