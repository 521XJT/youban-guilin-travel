package com.guilin.tourism.domain.mapper.system;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.guilin.tourism.domain.entity.system.SysUserRole;
import org.apache.ibatis.annotations.Mapper;

/** 用户角色关联 Mapper（用户与权限域）。 */
@Mapper
public interface SysUserRoleMapper extends BaseMapper<SysUserRole> {
}