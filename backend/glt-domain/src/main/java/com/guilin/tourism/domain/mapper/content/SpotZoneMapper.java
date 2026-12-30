package com.guilin.tourism.domain.mapper.content;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.guilin.tourism.domain.entity.content.SpotZone;
import org.apache.ibatis.annotations.Mapper;

/**
 * 景区分区 Mapper（景区与内容域）。
 */
@Mapper
public interface SpotZoneMapper extends BaseMapper<SpotZone> {
}
