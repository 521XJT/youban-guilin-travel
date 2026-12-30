package com.guilin.tourism.domain.mapper.profile;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.guilin.tourism.domain.entity.profile.VisitorPortrait;
import com.guilin.tourism.domain.row.DistributionRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Result;
import org.apache.ibatis.annotations.Results;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.util.List;

/** 游客画像 Mapper（游客与画像域）。管理端画像模块的分布统计都在这里聚合。 */
@Mapper
public interface VisitorPortraitMapper extends BaseMapper<VisitorPortrait> {

    // visitor_portrait 没有 is_deleted 列（画像表按周期滚动覆盖，不做逻辑删除）
    @Select("SELECT COUNT(*) FROM visitor_portrait")
    Long countVisitors();

    @Select("SELECT COALESCE(AVG(avg_stay_days), 0) FROM visitor_portrait")
    BigDecimal avgStayDays();

    @Select("SELECT COALESCE(AVG(avg_amount), 0) FROM visitor_portrait")
    BigDecimal avgAmount();

    @Select("SELECT COALESCE(SUM(rural_amount), 0) FROM visitor_portrait")
    BigDecimal sumRuralAmount();

    // cnt 而不是 value：value 在 H2 中是保留字，用别名再映射到 DTO 的 value 字段
    @Results({@Result(column = "label", property = "label"), @Result(column = "cnt", property = "value")})
    @Select("SELECT source_province AS label, COUNT(*) AS cnt FROM visitor_portrait "
            + "GROUP BY source_province ORDER BY cnt DESC")
    List<DistributionRow> selectSourceDistribution();

    @Results({@Result(column = "label", property = "label"), @Result(column = "cnt", property = "value")})
    @Select("SELECT age_range AS label, COUNT(*) AS cnt FROM visitor_portrait "
            + "GROUP BY age_range ORDER BY label")
    List<DistributionRow> selectAgeDistribution();

    @Results({@Result(column = "label", property = "label"), @Result(column = "cnt", property = "value")})
    @Select("SELECT persona_type AS label, COUNT(*) AS cnt FROM visitor_portrait "
            + "GROUP BY persona_type ORDER BY cnt DESC")
    List<DistributionRow> selectPersonaDistribution();
}
