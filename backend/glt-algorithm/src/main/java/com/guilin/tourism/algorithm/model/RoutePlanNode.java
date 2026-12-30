package com.guilin.tourism.algorithm.model;

import lombok.Data;

import java.time.LocalTime;

/**
 * 路线行程节点，对应小程序路线详情页的时间轴。
 */
@Data
public class RoutePlanNode {

    /** 行程顺序，从 1 开始 */
    private Integer seq;
    private Long spotId;
    private String spotName;
    /** 节点类型 1景点 2餐饮 3住宿 4交通 5乡村体验 6购物 */
    private Integer itemType;
    private LocalTime startTime;
    private LocalTime endTime;
    private Integer stayMinutes;
    /** 该节点费用（元） */
    private Integer costAmount;
    /** 到达该节点需步行距离（公里） */
    private Double walkKm;
    /** 该节点爬升（米） */
    private Integer climbHeight;
    /** 交通方式 1步行 2接驳车 3竹筏游船 4骑行 5自驾 */
    private Integer transportMode;
    /** 该节点拥挤度 0-1 */
    private Double crowdLevel;
    /** 地形与弱网提示 */
    private String tipText;
}
