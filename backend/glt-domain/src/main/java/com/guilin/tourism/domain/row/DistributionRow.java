package com.guilin.tourism.domain.row;

import lombok.Data;

/** 通用分布统计行：标签 + 数量，百分比由服务层换算。 */
@Data
public class DistributionRow {

    private String label;
    private Integer value;
}
