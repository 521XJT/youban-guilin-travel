package com.guilin.tourism.domain.mapper.system;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.guilin.tourism.domain.entity.system.SysPermission;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/** 权限点 Mapper（用户与权限域）。 */
@Mapper
public interface SysPermissionMapper extends BaseMapper<SysPermission> {

    /** 查某个用户通过角色获得的全部权限编码 */
    @Select("SELECT DISTINCT p.perm_code FROM sys_permission p "
            + "JOIN sys_role_permission rp ON rp.permission_id = p.id "
            + "JOIN sys_user_role ur ON ur.role_id = rp.role_id "
            + "WHERE ur.user_id = #{userId} AND p.status = 1")
    List<String> selectPermCodesByUserId(@Param("userId") Long userId);
}