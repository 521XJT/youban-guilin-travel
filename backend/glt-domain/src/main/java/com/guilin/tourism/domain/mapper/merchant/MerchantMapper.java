package com.guilin.tourism.domain.mapper.merchant;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.guilin.tourism.domain.entity.merchant.Merchant;
import org.apache.ibatis.annotations.Mapper;

/** 商户 Mapper（商户农户与商品域）。 */
@Mapper
public interface MerchantMapper extends BaseMapper<Merchant> {
}
