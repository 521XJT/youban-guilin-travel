package com.guilin.tourism.domain.entity.traffic;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 客流小时统计（数据库域：硬件感知与客流域 / traffic_flow_stat）。
 * 管理端趋势图直接读这张表，不扫原始数据。
 */
@Data
@TableName("traffic_flow_stat")
public class TrafficFlowStat {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long spotId;
    private Long zoneId;
    private LocalDate statDate;
    private Integer statHour;
    private Integer inCount;
    private Integer outCount;
    private Integer currentCount;
    private Integer peakCount;
    private BigDecimal capacityRate;
    /** 1硬件采集 2模型预估 3人工填报 */
    private Integer dataSource;
}
