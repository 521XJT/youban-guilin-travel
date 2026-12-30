package com.guilin.tourism.algorithm.model;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 一套完整的路线方案。
 */
@Data
public class RouteSolution {

    /** 方案序号 1/2/3，对应前端「方案 A/B/C」 */
    private Integer solutionIndex;
    private String name;
    private StrategyType strategy;
    /** 遗传算法适应度，用于算法内部比较与调参 */
    private Double fitness;
    /** 需求匹配度 %，用于前端展示 */
    private Double matchScore;

    private Double totalHours;
    private Integer totalCost;
    private Double totalWalkKm;
    private Integer totalClimbM;
    /** 整体人流等级 1较低 2适中 3偏高 4拥挤 */
    private Integer crowdLevel;

    private List<RoutePlanNode> nodes = new ArrayList<>();
}
