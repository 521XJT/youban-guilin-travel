package com.guilin.tourism.domain.mapper.route;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.guilin.tourism.domain.entity.route.AlgoTask;
import org.apache.ibatis.annotations.Mapper;

/**
 * 算法求解任务 Mapper（路线与算法域）。
 */
@Mapper
public interface AlgoTaskMapper extends BaseMapper<AlgoTask> {
}
