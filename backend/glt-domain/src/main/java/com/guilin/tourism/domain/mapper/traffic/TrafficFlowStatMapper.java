package com.guilin.tourism.domain.mapper.traffic;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.guilin.tourism.domain.entity.traffic.TrafficFlowStat;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Result;
import org.apache.ibatis.annotations.Results;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;
import java.util.List;

/** 客流小时统计 Mapper（硬件感知与客流域）。 */
@Mapper
public interface TrafficFlowStatMapper extends BaseMapper<TrafficFlowStat> {

    /**
     * 查询某天景区级（zone_id 为空）的小时客流曲线。
     */
    @Select("""
            SELECT * FROM traffic_flow_stat
            WHERE spot_id = #{spotId} AND stat_date = #{statDate} AND zone_id IS NULL
            ORDER BY stat_hour
            """)
    List<TrafficFlowStat> selectDailyCurve(@Param("spotId") Long spotId,
                                           @Param("statDate") LocalDate statDate);

    /**
     * 查询某天最新的小时统计，用于实时客流看板。
     */
    @Select("""
            SELECT * FROM traffic_flow_stat
            WHERE spot_id = #{spotId} AND stat_date = #{statDate} AND zone_id IS NULL
            ORDER BY stat_hour DESC
            LIMIT 1
            """)
    TrafficFlowStat selectLatest(@Param("spotId") Long spotId,
                                 @Param("statDate") LocalDate statDate);

    /**
     * 各景区当日客流概览（取各景区峰值在园人数），供管理端全局看板使用。
     */
    @Results({@Result(column = "label", property = "label"), @Result(column = "cnt", property = "value")})
    @Select("SELECT s.spot_name AS label, MAX(f.current_count) AS cnt "
            + "FROM traffic_flow_stat f JOIN scenic_spot s ON s.id = f.spot_id "
            + "WHERE f.stat_date = #{statDate} AND f.zone_id IS NULL "
            + "GROUP BY s.spot_name ORDER BY cnt DESC")
    List<com.guilin.tourism.domain.row.DistributionRow> selectSpotOverview(@Param("statDate") LocalDate statDate);

    /**
     * 某天全域累计入园人次（各景区当日累计入园量之和）。
     */
    @Select("SELECT COALESCE(SUM(t.max_in), 0) FROM ("
            + "  SELECT MAX(in_count) AS max_in FROM traffic_flow_stat"
            + "  WHERE stat_date = #{statDate} AND zone_id IS NULL GROUP BY spot_id"
            + ") t")
    Integer sumDailyInCount(@Param("statDate") LocalDate statDate);

    /**
     * 某个日期区间内全域累计入园人次（各景区每天先取当日累计入园的最大值，再跨天求和）。
     * 与 sumDailyInCount 保持同一口径，供经营分析的「客流对照」使用。
     */
    @Select("SELECT COALESCE(SUM(t.max_in), 0) FROM ("
            + "  SELECT MAX(in_count) AS max_in FROM traffic_flow_stat"
            + "  WHERE stat_date BETWEEN #{from} AND #{to} AND zone_id IS NULL"
            + "  GROUP BY spot_id, stat_date"
            + ") t")
    Integer sumInCountBetween(@Param("from") LocalDate from, @Param("to") LocalDate to);

    /** 某个日期区间内各景区的累计入园人次（键为 spot_id / CNT） */
    @Select("SELECT t.spot_id AS spot_id, COALESCE(SUM(t.max_in), 0) AS cnt FROM ("
            + "  SELECT spot_id, MAX(in_count) AS max_in FROM traffic_flow_stat"
            + "  WHERE stat_date BETWEEN #{from} AND #{to} AND zone_id IS NULL"
            + "  GROUP BY spot_id, stat_date"
            + ") t GROUP BY t.spot_id")
    List<java.util.Map<String, Object>> sumInCountBySpot(@Param("from") LocalDate from,
                                                         @Param("to") LocalDate to);

    /** 单个景区在某个日期区间的累计入园人次（数据范围过滤用） */
    @Select("SELECT COALESCE(SUM(t.max_in), 0) FROM ("
            + "  SELECT MAX(in_count) AS max_in FROM traffic_flow_stat"
            + "  WHERE spot_id = #{spotId} AND stat_date BETWEEN #{from} AND #{to} AND zone_id IS NULL"
            + "  GROUP BY stat_date"
            + ") t")
    Integer sumInCountForSpot(@Param("spotId") Long spotId,
                              @Param("from") LocalDate from, @Param("to") LocalDate to);

    /**
     * 按日期区间查询景区级小时客流，用于管理端历史客流查询与报表导出。
     */
    @Select("SELECT * FROM traffic_flow_stat WHERE spot_id = #{spotId} AND zone_id IS NULL "
            + "AND stat_date BETWEEN #{startDate} AND #{endDate} ORDER BY stat_date, stat_hour")
    List<TrafficFlowStat> selectRange(@Param("spotId") Long spotId,
                                      @Param("startDate") LocalDate startDate,
                                      @Param("endDate") LocalDate endDate);
}
