package com.guilin.tourism.domain.row;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 热力图单元格：traffic_heat_stat 关联 spot_zone 的投影结果。
 */
@Data
public class HeatCellRow {

    private Long zoneId;
    private String zoneName;
    private Integer heatRow;
    private Integer heatCol;
    private Integer peopleCount;
    private BigDecimal heatScore;
    private Integer densityLevel;
    private Integer statHour;
}
