package com.guilin.tourism.domain.mapper.system;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.guilin.tourism.domain.entity.system.SysMessage;
import org.apache.ibatis.annotations.Mapper;

/** 消息推送 Mapper（用户与权限域）。 */
@Mapper
public interface SysMessageMapper extends BaseMapper<SysMessage> {
}