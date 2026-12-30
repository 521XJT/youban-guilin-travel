package com.guilin.tourism.domain.mapper.traffic;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.guilin.tourism.domain.entity.traffic.TrafficAlert;
import org.apache.ibatis.annotations.Mapper;

/**
 * 客流预警 Mapper（硬件感知与客流域）。
 */
@Mapper
public interface TrafficAlertMapper extends BaseMapper<TrafficAlert> {
}
