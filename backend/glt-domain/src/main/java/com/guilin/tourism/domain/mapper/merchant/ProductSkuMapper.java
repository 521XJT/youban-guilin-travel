package com.guilin.tourism.domain.mapper.merchant;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.guilin.tourism.domain.entity.merchant.ProductSku;
import org.apache.ibatis.annotations.Mapper;

/** 商品规格 Mapper（商户农户与商品域）。 */
@Mapper
public interface ProductSkuMapper extends BaseMapper<ProductSku> {
}
