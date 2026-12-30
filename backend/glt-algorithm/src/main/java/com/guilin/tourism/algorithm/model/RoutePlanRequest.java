package com.guilin.tourism.algorithm.model;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 路线规划入参。对应小程序「智能路线规划」页面填写的内容。
 */
@Data
public class RoutePlanRequest {

    /** 人群标签，最多 2 个，第 2 个与第 1 个做权重融合 */
    private List<PersonaType> personas = new ArrayList<>();
    /** 行程天数 0.5 / 1 / 2 */
    private Double dayCount = 1.0;
    /** 人均预算（元） */
    private Integer budget = 600;
    /** 体力情况 */
    private PowerLevel powerLevel = PowerLevel.EASY;
    /** 偏好景点 ID */
    private List<Long> preferSpotIds = new ArrayList<>();
    /** 排除景点 ID */
    private List<Long> excludeSpotIds = new ArrayList<>();
    /** 必去景点 ID */
    private List<Long> mustVisitIds = new ArrayList<>();
    /** 随机种子，便于复现求解结果；为空则使用随机种子 */
    private Long randomSeed;
    /** 期望返回的方案数量，默认 3 */
    private Integer solutionCount = 3;

    /** 单日可用游览时间（分钟），默认 7.5 小时 */
    public int totalAvailableMinutes() {
        double days = dayCount == null ? 1.0 : dayCount;
        return (int) Math.round(days * 450);
    }

    public PersonaType primaryPersona() {
        return personas == null || personas.isEmpty() ? PersonaType.NORMAL : personas.get(0);
    }
}
