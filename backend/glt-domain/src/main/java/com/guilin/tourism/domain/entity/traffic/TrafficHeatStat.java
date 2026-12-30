package com.guilin.tourism.domain.entity.traffic;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 客流热力分布统计（数据库域：硬件感知与客流域 / traffic_heat_stat）。
 */
@Data
@TableName("traffic_heat_stat")
public class TrafficHeatStat {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long spotId;
    private Long zoneId;
    private LocalDate statDate;
    private Integer statHour;
    private Integer peopleCount;
    private BigDecimal heatScore;
    /** 1宽松 2适中 3偏高 4拥挤 */
    private Integer densityLevel;
}
