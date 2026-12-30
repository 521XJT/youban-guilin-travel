package com.guilin.tourism.algorithm.model;

/**
 * 求解策略。同一组输入会用不同权重各跑一次遗传算法，返回多套方案供游客对比。
 */
public enum StrategyType {

    EFFICIENT(1, "高效优选", 1.00, 1.00, 0.00),
    SLOW(2, "慢游人文", 1.18, 1.12, -0.08),
    OFF_PEAK(3, "错峰小众", 1.08, 0.94, -0.22);

    private final int code;
    private final String label;
    /** 停留时长系数：慢游方案每个点停留更久 */
    private final double durationFactor;
    /** 预算放宽系数 */
    private final double budgetFactor;
    /** 参考拥挤度修正量，错峰方案优先选择人流更低的点位 */
    private final double crowdAdjust;

    StrategyType(int code, String label, double durationFactor, double budgetFactor, double crowdAdjust) {
        this.code = code;
        this.label = label;
        this.durationFactor = durationFactor;
        this.budgetFactor = budgetFactor;
        this.crowdAdjust = crowdAdjust;
    }

    public int getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    public double getDurationFactor() {
        return durationFactor;
    }

    public double getBudgetFactor() {
        return budgetFactor;
    }

    public double getCrowdAdjust() {
        return crowdAdjust;
    }
}
