package com.guilin.tourism.domain.mapper.system;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.guilin.tourism.domain.entity.system.SysUser;
import org.apache.ibatis.annotations.Mapper;

/** 用户账号 Mapper（用户与权限域）。 */
@Mapper
public interface SysUserMapper extends BaseMapper<SysUser> {
}
