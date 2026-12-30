package com.guilin.tourism.domain.mapper.system;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.guilin.tourism.domain.entity.system.SysConfig;
import org.apache.ibatis.annotations.Mapper;

/** 平台配置 Mapper（用户与权限域）。 */
@Mapper
public interface SysConfigMapper extends BaseMapper<SysConfig> {
}