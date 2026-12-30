package com.guilin.tourism.domain.mapper.trade;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.guilin.tourism.domain.entity.trade.SettlementBatch;
import org.apache.ibatis.annotations.Mapper;

/** 结算批次 Mapper（交易与结算域）。 */
@Mapper
public interface SettlementBatchMapper extends BaseMapper<SettlementBatch> {
}
