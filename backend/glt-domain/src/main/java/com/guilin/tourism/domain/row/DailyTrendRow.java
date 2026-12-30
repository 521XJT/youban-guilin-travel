package com.guilin.tourism.domain.row;

import lombok.Data;

import java.time.LocalDate;

/** 全域日客流趋势行：日期、当日峰值在园（各景区同小时相加后的最大值）与当日累计入园。 */
@Data
public class DailyTrendRow {

    private LocalDate statDate;
    private Integer peakCount;
    private Integer totalIn;
}
