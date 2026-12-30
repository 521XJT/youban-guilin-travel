package com.guilin.tourism.domain.row;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 路线规划的景点候选行：attraction 左连接 attraction_terrain 的投影结果。
 * 由服务层转换为算法模块的 SpotCandidate。
 */
@Data
public class AttractionCandidateRow {

    private Long id;
    private String attrName;
    private Integer attrType;
    private Long spotId;
    /** 所属分区，用于关联实时热力数据得到拥挤度 */
    private Long zoneId;
    private String regionName;
    private BigDecimal longitude;
    private BigDecimal latitude;
    private BigDecimal ticketPrice;
    private Integer suggestMinutes;
    private String tags;

    private Integer climbHeight;
    private BigDecimal walkDistance;
    private Integer difficulty;
    private Integer hasRamp;
    private Integer elderFriendly;
    private Integer childFriendly;
    private Integer signalLevel;
}
