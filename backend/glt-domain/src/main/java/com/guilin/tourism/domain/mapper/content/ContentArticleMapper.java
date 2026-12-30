package com.guilin.tourism.domain.mapper.content;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.guilin.tourism.domain.entity.content.ContentArticle;
import org.apache.ibatis.annotations.Mapper;

/** 旅游资讯 Mapper（景区与内容域）。 */
@Mapper
public interface ContentArticleMapper extends BaseMapper<ContentArticle> {
}
