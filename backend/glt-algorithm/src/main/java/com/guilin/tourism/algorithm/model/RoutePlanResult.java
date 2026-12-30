package com.guilin.tourism.algorithm.model;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 路线求解结果。真实系统中该结果由云函数弹性计算返回，
 * 本模块同时支持在应用内直接调用。
 */
@Data
public class RoutePlanResult {

    private List<RouteSolution> solutions = new ArrayList<>();
    /** 实际迭代代数 */
    private Integer generations;
    private Integer populationSize;
    /** 求解耗时（毫秒） */
    private Long costMs;
    /** 最优适应度 */
    private Double bestFitness;
    /** 求解过程说明，便于前端展示与问题排查 */
    private List<String> explain = new ArrayList<>();

    public boolean isEmpty() {
        return solutions == null || solutions.isEmpty();
    }
}
