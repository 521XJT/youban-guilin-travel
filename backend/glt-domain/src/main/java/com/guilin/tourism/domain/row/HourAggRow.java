package com.guilin.tourism.domain.row;

import lombok.Data;

/**
 * 按小时聚合的原始客流结果。
 */
@Data
public class HourAggRow {

    private Integer statHour;
    private Integer inCount;
    private Integer outCount;
}
