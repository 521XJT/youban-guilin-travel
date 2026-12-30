package com.guilin.tourism.domain.row;

import lombok.Data;

/**
 * 按分区聚合的原始客流结果。
 */
@Data
public class ZoneAggRow {

    private Long zoneId;
    private Integer peopleCount;
}
