package com.guilin.tourism.domain.mapper.system;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.guilin.tourism.domain.entity.system.SysLoginLog;
import org.apache.ibatis.annotations.Mapper;

/** 登录日志 Mapper（用户与权限域）。 */
@Mapper
public interface SysLoginLogMapper extends BaseMapper<SysLoginLog> {
}