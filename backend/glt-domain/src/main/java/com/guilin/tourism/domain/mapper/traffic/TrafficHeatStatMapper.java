package com.guilin.tourism.domain.mapper.traffic;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.guilin.tourism.domain.entity.traffic.TrafficHeatStat;
import com.guilin.tourism.domain.row.HeatCellRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;
import java.util.List;

/**
 * 客流热力统计 Mapper（硬件感知与客流域）。
 */
@Mapper
public interface TrafficHeatStatMapper extends BaseMapper<TrafficHeatStat> {

    /**
     * 查询某小时的热力图单元格，关联分区得到名称与网格坐标。
     */
    @Select("""
            SELECT h.zone_id, z.zone_name, z.heat_row, z.heat_col,
                   h.people_count, h.heat_score, h.density_level, h.stat_hour
            FROM traffic_heat_stat h
            JOIN spot_zone z ON z.id = h.zone_id
            WHERE h.spot_id = #{spotId} AND h.stat_date = #{statDate} AND h.stat_hour = #{statHour}
            ORDER BY z.heat_row, z.heat_col
            """)
    List<HeatCellRow> selectHeatCells(@Param("spotId") Long spotId,
                                      @Param("statDate") LocalDate statDate,
                                      @Param("statHour") Integer statHour);

    /**
     * 查询当天最新的热力统计小时。
     */
    @Select("""
            SELECT MAX(stat_hour) FROM traffic_heat_stat
            WHERE spot_id = #{spotId} AND stat_date = #{statDate}
            """)
    Integer selectLatestHour(@Param("spotId") Long spotId,
                             @Param("statDate") LocalDate statDate);
}
