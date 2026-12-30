package com.guilin.tourism.domain.mapper.system;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.guilin.tourism.domain.entity.system.SysRolePermission;
import org.apache.ibatis.annotations.Mapper;

/** 角色权限关联 Mapper（用户与权限域）。 */
@Mapper
public interface SysRolePermissionMapper extends BaseMapper<SysRolePermission> {
}