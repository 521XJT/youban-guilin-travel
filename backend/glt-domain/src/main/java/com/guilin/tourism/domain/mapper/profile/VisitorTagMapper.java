package com.guilin.tourism.domain.mapper.profile;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.guilin.tourism.domain.entity.profile.VisitorTag;
import org.apache.ibatis.annotations.Mapper;

/** 画像标签字典 Mapper（游客与画像域）。 */
@Mapper
public interface VisitorTagMapper extends BaseMapper<VisitorTag> {
}
