package com.guilin.tourism.domain.mapper.profile;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.guilin.tourism.domain.entity.profile.UserFavorite;
import org.apache.ibatis.annotations.Mapper;

/** 用户收藏 Mapper（游客与画像域）。 */
@Mapper
public interface UserFavoriteMapper extends BaseMapper<UserFavorite> {
}