package com.guilin.tourism.domain.mapper.system;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.guilin.tourism.domain.entity.system.SysRole;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/** 角色 Mapper（用户与权限域）。 */
@Mapper
public interface SysRoleMapper extends BaseMapper<SysRole> {

    /** 查某个用户拥有的角色（按层级升序，平台级在前） */
    @Select("SELECT r.* FROM sys_role r JOIN sys_user_role ur ON ur.role_id = r.id "
            + "WHERE ur.user_id = #{userId} AND r.status = 1 ORDER BY r.role_level")
    List<SysRole> selectRolesByUserId(@Param("userId") Long userId);
}