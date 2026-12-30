package com.guilin.tourism.domain.mapper.trade;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.guilin.tourism.domain.entity.trade.CommissionRule;
import org.apache.ibatis.annotations.Mapper;

/** 分成规则 Mapper（交易与结算域）。 */
@Mapper
public interface CommissionRuleMapper extends BaseMapper<CommissionRule> {
}
