package com.guilin.tourism.domain.mapper.trade;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.guilin.tourism.domain.entity.trade.RefundRecord;
import org.apache.ibatis.annotations.Mapper;

/** 退款记录 Mapper（交易与结算域）。 */
@Mapper
public interface RefundRecordMapper extends BaseMapper<RefundRecord> {
}
