package com.guilin.tourism.domain.mapper.content;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.guilin.tourism.domain.entity.content.Attraction;
import com.guilin.tourism.domain.row.AttractionCandidateRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 景点 Mapper（景区与内容域）。
 */
@Mapper
public interface AttractionMapper extends BaseMapper<Attraction> {

    /**
     * 查询路线规划候选景点：景点基础信息 + 地形属性。
     * 地形属性是遗传算法「喀斯特地形约束」的输入。
     */
    @Select("""
            SELECT a.id, a.attr_name, a.attr_type, a.spot_id, a.zone_id, a.region_name, a.longitude, a.latitude,
                   a.ticket_price, a.suggest_minutes, a.tags,
                   t.climb_height, t.walk_distance, t.difficulty, t.has_ramp,
                   t.elder_friendly, t.child_friendly, t.signal_level
            FROM attraction a
            LEFT JOIN attraction_terrain t ON t.attraction_id = a.id
            WHERE a.status = 1
            ORDER BY a.id
            """)
    List<AttractionCandidateRow> selectAllCandidates();

    /**
     * 查询指定景区下的候选景点。
     */
    @Select("""
            SELECT a.id, a.attr_name, a.attr_type, a.spot_id, a.zone_id, a.region_name, a.longitude, a.latitude,
                   a.ticket_price, a.suggest_minutes, a.tags,
                   t.climb_height, t.walk_distance, t.difficulty, t.has_ramp,
                   t.elder_friendly, t.child_friendly, t.signal_level
            FROM attraction a
            LEFT JOIN attraction_terrain t ON t.attraction_id = a.id
            WHERE a.status = 1 AND a.spot_id = #{spotId}
            ORDER BY a.id
            """)
    List<AttractionCandidateRow> selectCandidatesBySpot(@Param("spotId") Long spotId);
}
