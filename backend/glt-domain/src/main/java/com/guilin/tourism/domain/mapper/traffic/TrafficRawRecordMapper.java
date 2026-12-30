package com.guilin.tourism.domain.mapper.traffic;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.guilin.tourism.domain.entity.traffic.TrafficRawRecord;
import com.guilin.tourism.domain.row.HourAggRow;
import com.guilin.tourism.domain.row.ZoneAggRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 客流原始采集记录 Mapper（硬件感知与客流域）。
 * 统计类查询在这里完成，避免管理端直接扫大表。
 */
@Mapper
public interface TrafficRawRecordMapper extends BaseMapper<TrafficRawRecord> {

    /**
     * 按小时聚合入园 / 出园客流，用于生成 traffic_flow_stat。
     * record_type: 1 入园客流计数，3 出园客流计数，2 定位轨迹点不参与进出统计。
     */
    @Select("""
            SELECT HOUR(collect_time) AS stat_hour,
                   SUM(CASE WHEN record_type = 1 THEN visitor_count ELSE 0 END) AS in_count,
                   SUM(CASE WHEN record_type = 3 THEN visitor_count ELSE 0 END) AS out_count
            FROM traffic_raw_record
            WHERE spot_id = #{spotId} AND collect_time >= #{startTime} AND collect_time < #{endTime}
            GROUP BY HOUR(collect_time)
            ORDER BY stat_hour
            """)
    List<HourAggRow> aggregateByHour(@Param("spotId") Long spotId,
                                     @Param("startTime") LocalDateTime startTime,
                                     @Param("endTime") LocalDateTime endTime);

    /**
     * 按分区聚合「分区在园人数」，用于生成 traffic_heat_stat。
     *
     * <p>口径：入园计数 - 出园计数 + 定位轨迹点。即用该分区入口的双向客流计数
     * 得到瞬时在园人数；没有双向计数设备的分区退化为定位轨迹点数。</p>
     */
    @Select("""
            SELECT zone_id,
                   SUM(CASE WHEN record_type = 1 THEN visitor_count ELSE 0 END)
                 - SUM(CASE WHEN record_type = 3 THEN visitor_count ELSE 0 END)
                 + SUM(CASE WHEN record_type = 2 THEN visitor_count ELSE 0 END) AS people_count
            FROM traffic_raw_record
            WHERE spot_id = #{spotId} AND zone_id IS NOT NULL
              AND collect_time >= #{startTime} AND collect_time < #{endTime}
            GROUP BY zone_id
            """)
    List<ZoneAggRow> aggregateByZone(@Param("spotId") Long spotId,
                                     @Param("startTime") LocalDateTime startTime,
                                     @Param("endTime") LocalDateTime endTime);

    /**
     * 统计待补传记录数（弱网恢复后的对账口径）。
     */
    @Select("SELECT COUNT(*) FROM traffic_raw_record WHERE sync_status = 0")
    Integer countPendingSync();
}
