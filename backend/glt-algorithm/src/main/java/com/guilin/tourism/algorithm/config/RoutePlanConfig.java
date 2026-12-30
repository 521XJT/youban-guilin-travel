package com.guilin.tourism.algorithm.config;

import lombok.Data;

/**
 * 遗传算法参数。默认值按「120 种群 / 80 代 / 1~2 秒返回」的线上目标设定，
 * 实际部署时可结合云函数规格动态调整。
 */
@Data
public class RoutePlanConfig {

    private int populationSize = 120;
    private int maxGeneration = 80;
    private double crossoverRate = 0.85;
    private double mutationRate = 0.25;
    /** 精英保留个数 */
    private int eliteCount = 2;
    /** 锦标赛选择规模 */
    private int tournamentSize = 3;
    /** 连续多少代最优值无提升即提前收敛 */
    private int convergenceGenerations = 25;
    /** 方案最少节点数，低于该值给予惩罚 */
    private int minNodes = 3;

    public static RoutePlanConfig defaults() {
        return new RoutePlanConfig();
    }
}
