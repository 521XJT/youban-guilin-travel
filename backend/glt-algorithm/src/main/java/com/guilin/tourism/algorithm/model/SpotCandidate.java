package com.guilin.tourism.algorithm.model;

import lombok.Data;

import java.util.List;

/**
 * 候选景点。由 attraction + attraction_terrain + 实时客流拼装而成，
 * 是遗传算法的基因来源。
 */
@Data
public class SpotCandidate {

    /** 景点 ID */
    private Long id;
    /** 景点名称 */
    private String name;
    /** 景点类型 1自然景观 2人文古迹 3体验项目 4餐饮 5住宿 6观景机位 */
    private Integer type;
    /** 所属区县，用于地理紧凑度计算 */
    private String region;
    private Double longitude;
    private Double latitude;

    /** 门票价格（元） */
    private Integer ticketPrice = 0;
    /** 建议游览时长（分钟），已按策略系数调整 */
    private Integer suggestMinutes = 60;
    /** 累计爬升（米） */
    private Integer climbHeight = 0;
    /** 步行距离（公里） */
    private Double walkKm = 0.0;
    /** 体力强度 1-5 */
    private Integer difficulty = 1;
    /** 是否有缓坡绕行 */
    private Boolean hasRamp = false;
    /** 是否适合老年游客 */
    private Boolean elderFriendly = true;
    /** 是否适合亲子 */
    private Boolean childFriendly = true;
    /** 通信信号强度 1弱 2一般 3良好 */
    private Integer signalLevel = 2;
    /** 实时拥挤度 0-1，来自客流热力统计 */
    private Double crowdLevel = 0.5;
    /** 评分 0-5 */
    private Double rating = 4.5;
    /** 标签，如 摄影 / 亲子 / 无爬升 */
    private List<String> tags;
    /** 是否游客指定必去 */
    private Boolean mustVisit = false;
}
