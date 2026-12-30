package com.guilin.tourism.domain.mapper.security;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.guilin.tourism.domain.entity.security.AuditLog;
import org.apache.ibatis.annotations.Mapper;

/** 操作审计日志 Mapper（安全与存证域）。 */
@Mapper
public interface AuditLogMapper extends BaseMapper<AuditLog> {
}
