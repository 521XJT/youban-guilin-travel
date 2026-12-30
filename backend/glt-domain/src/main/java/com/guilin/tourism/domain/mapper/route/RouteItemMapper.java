package com.guilin.tourism.domain.mapper.route;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.guilin.tourism.domain.entity.route.RouteItem;
import org.apache.ibatis.annotations.Mapper;

/**
 * 路线行程节点 Mapper（路线与算法域）。
 */
@Mapper
public interface RouteItemMapper extends BaseMapper<RouteItem> {
}
