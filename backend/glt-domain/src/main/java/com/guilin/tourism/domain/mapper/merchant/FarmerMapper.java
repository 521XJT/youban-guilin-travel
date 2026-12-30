package com.guilin.tourism.domain.mapper.merchant;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.guilin.tourism.domain.entity.merchant.Farmer;
import org.apache.ibatis.annotations.Mapper;

/** 农户 Mapper（商户农户与商品域）。 */
@Mapper
public interface FarmerMapper extends BaseMapper<Farmer> {
}
