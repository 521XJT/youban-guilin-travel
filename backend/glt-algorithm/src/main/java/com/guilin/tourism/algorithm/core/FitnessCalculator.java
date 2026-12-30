package com.guilin.tourism.algorithm.core;

import com.guilin.tourism.algorithm.config.PersonaProfile;
import com.guilin.tourism.algorithm.config.RoutePlanConfig;
import com.guilin.tourism.algorithm.model.RoutePlanRequest;
import com.guilin.tourism.algorithm.model.SpotCandidate;
import com.guilin.tourism.common.util.GeoUtils;
import lombok.Getter;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 适应度计算器，遗传算法的评价函数。
 *
 * <p>染色体编码：候选景点下标的一个排列（permutation）。解码时按排列顺序依次取点，
 * 只要加上该点后不突破「时间 / 爬升 / 预算」硬约束就纳入行程，否则跳过，
 * 这样染色体长度固定、可行解空间连续，便于交叉变异。</p>
 *
 * <p>适应度综合考虑：人群偏好匹配、评分、类型多样性、地理紧凑度、实时人流、
 * 爬升强度与预算占用；同时输出一个对游客可解释的「需求匹配度」百分比。</p>
 */
public class FitnessCalculator {

    /** 解码后的路线，携带评价所需的全部中间量 */
    @Getter
    public static class DecodedRoute implements Comparable<DecodedRoute> {

        private final int[] genes;
        private double fitness;
        private double matchScore;
        private boolean feasible = true;
        private String infeasibleReason;

        private final List<Integer> selected = new ArrayList<>();
        /** 与 selected 一一对应：从上一个点到该点的移动距离（公里），首个为 0 */
        private final List<Double> legDistances = new ArrayList<>();

        private int totalMinutes;
        private int totalCost;
        private int totalClimb;
        private double totalWalkKm;
        private double avgCrowd;
        private double spreadKm;
        private double preferenceHit;
        private double ratingAvg;
        private final Set<Integer> types = new HashSet<>();

        public DecodedRoute(int[] genes) {
            this.genes = genes;
        }

        public int size() {
            return selected.size();
        }

        @Override
        public int compareTo(DecodedRoute other) {
            return Double.compare(other.fitness, this.fitness);
        }
    }

    /**
     * 将染色体解码为行程并计算适应度。
     *
     * @param durationFactor 策略停留时长系数
     * @param budgetFactor   策略预算系数
     * @param crowdAdjust    策略拥挤度修正（错峰方案为负值，倾向于选择人流更低的点）
     */
    public DecodedRoute evaluate(int[] genes,
                                 List<SpotCandidate> candidates,
                                 RoutePlanRequest request,
                                 PersonaProfile profile,
                                 RoutePlanConfig config,
                                 double durationFactor,
                                 double budgetFactor,
                                 double crowdAdjust) {

        DecodedRoute route = new DecodedRoute(genes);

        int availableMinutes = request.totalAvailableMinutes();
        int baseBudget = request.getBudget() == null ? 600 : request.getBudget();
        double budgetCap = baseBudget * budgetFactor * 1.02;
        int climbCap = (int) Math.round(
                request.getPowerLevel().getMaxClimbPerDay() * (request.getDayCount() == null ? 1.0 : request.getDayCount()) * 1.10);
        Set<Long> excluded = new HashSet<>(request.getExcludeSpotIds() == null ? List.of() : request.getExcludeSpotIds());

        int minutes = 0;
        int cost = 0;
        int climb = 0;
        double walk = 0;
        double crowdSum = 0;
        Integer prevIndex = null;

        for (int gene : genes) {
            SpotCandidate spot = candidates.get(gene);
            if (spot.getId() != null && excluded.contains(spot.getId())) {
                continue;
            }
            int stayMinutes = (int) Math.round(spot.getSuggestMinutes() * durationFactor);
            double legKm = 0;
            int travelMinutes = 0;
            if (prevIndex != null) {
                SpotCandidate prev = candidates.get(prevIndex);
                if (prev.getLatitude() != null && spot.getLatitude() != null) {
                    legKm = GeoUtils.distanceKm(prev.getLatitude(), prev.getLongitude(),
                            spot.getLatitude(), spot.getLongitude());
                    travelMinutes = TravelModel.minutes(legKm);
                }
            }
            // 硬约束：时间、爬升、预算，任一不满足则跳过该点，继续尝试后面的候选
            if (minutes + stayMinutes + travelMinutes > availableMinutes) {
                continue;
            }
            if (climb + spot.getClimbHeight() > climbCap) {
                continue;
            }
            if (cost + spot.getTicketPrice() > budgetCap) {
                continue;
            }

            route.selected.add(gene);
            route.legDistances.add(legKm);
            minutes += stayMinutes + travelMinutes;
            cost += spot.getTicketPrice();
            climb += spot.getClimbHeight();
            walk += spot.getWalkKm() + TravelModel.walkKm(legKm);
            crowdSum += clamp(spot.getCrowdLevel() + crowdAdjust, 0, 1);
            route.types.add(spot.getType());
            prevIndex = gene;
        }

        route.totalMinutes = minutes;
        route.totalCost = cost;
        route.totalClimb = climb;
        route.totalWalkKm = round1(walk);

        int size = route.selected.size();
        if (size == 0) {
            route.feasible = false;
            route.infeasibleReason = "当前约束下无可用景点";
            route.fitness = -100;
            route.matchScore = 0;
            return route;
        }

        route.avgCrowd = crowdSum / size;
        double ratingSum = 0;
        int hit = 0;
        for (Integer idx : route.selected) {
            SpotCandidate spot = candidates.get(idx);
            ratingSum += spot.getRating() == null ? 4.5 : spot.getRating();
            if (profile.getPreferType() != null && profile.getPreferType().equals(spot.getType())) {
                hit++;
            }
        }
        route.ratingAvg = ratingSum / size;
        route.preferenceHit = (double) hit / size;
        route.spreadKm = spreadKm(route, candidates);

        // 必去点位缺失判定
        if (request.getMustVisitIds() != null && !request.getMustVisitIds().isEmpty()) {
            Set<Long> landed = new HashSet<>();
            route.selected.forEach(i -> landed.add(candidates.get(i).getId()));
            List<Long> missing = new ArrayList<>();
            request.getMustVisitIds().forEach(id -> {
                if (!landed.contains(id)) {
                    missing.add(id);
                }
            });
            if (!missing.isEmpty()) {
                route.feasible = false;
                route.infeasibleReason = "未覆盖必去景点：" + missing;
            }
        }

        route.fitness = fitness(route, profile, config, budgetCap, climbCap);
        route.matchScore = matchScore(route, budgetCap);
        return route;
    }

    /** 适应度：算法内部寻优使用，权重来自人群画像 */
    private double fitness(DecodedRoute r, PersonaProfile p, RoutePlanConfig config,
                           double budgetCap, int climbCap) {

        double variety = r.types.size() / (double) Math.max(1, r.selected.size());
        double climbNorm = r.totalClimb / (double) Math.max(1, climbCap);
        double compact = 1 - Math.min(1, r.spreadKm / 60.0);
        double budgetRatio = r.totalCost / budgetCap;
        double budgetPenalty = Math.max(0, budgetRatio - 0.75);
        double tooFew = r.selected.size() >= config.getMinNodes()
                ? 0
                : (config.getMinNodes() - r.selected.size()) * 0.9;
        double walkNorm = Math.min(1.5, r.totalWalkKm / 15.0);

        double score = 1.0
                + p.getTypeWeight() * r.preferenceHit * 2.0
                + p.getRatingWeight() * (r.ratingAvg / 5.0) * 1.5
                + p.getVarietyWeight() * variety
                + p.getCompactWeight() * compact
                + p.getHikeReward() * climbNorm * 1.5
                - p.getCrowdWeight() * r.avgCrowd * 2.0
                - p.getClimbWeight() * climbNorm * 1.5
                - p.getWalkWeight() * walkNorm
                - p.getBudgetWeight() * budgetPenalty * 3.0
                - tooFew;
        if (!r.isFeasible()) {
            score -= 3.0;
        }
        return score;
    }

    /** 需求匹配度（%）：面向游客的可解释指标 */
    private double matchScore(DecodedRoute r, double budgetCap) {
        double budgetRatio = r.totalCost / budgetCap;
        double budgetFit = budgetRatio <= 0.95
                ? (budgetRatio >= 0.45 ? 1.0 : budgetRatio / 0.45)
                : Math.max(0, 1 - (budgetRatio - 0.95) * 2);
        double crowdFit = 1 - r.avgCrowd;
        double variety = r.types.size() / (double) Math.max(1, r.selected.size());
        double ratingFit = r.ratingAvg / 5.0;

        double score = 100 * (0.30 * r.preferenceHit
                + 0.25 * budgetFit
                + 0.20 * crowdFit
                + 0.15 * ratingFit
                + 0.10 * variety);
        return round1(Math.max(40, Math.min(98, score)));
    }

    /** 行程点位之间的最大跨度，用于衡量路线是否绕路 */
    private double spreadKm(DecodedRoute r, List<SpotCandidate> candidates) {
        double max = 0;
        for (Integer i : r.selected) {
            for (Integer j : r.selected) {
                if (i >= j) {
                    continue;
                }
                SpotCandidate a = candidates.get(i);
                SpotCandidate b = candidates.get(j);
                if (a.getLatitude() == null || b.getLatitude() == null) {
                    continue;
                }
                max = Math.max(max, GeoUtils.distanceKm(a.getLatitude(), a.getLongitude(),
                        b.getLatitude(), b.getLongitude()));
            }
        }
        return max;
    }

    static double clamp(double v, double min, double max) {
        return Math.max(min, Math.min(max, v));
    }

    static double round1(double v) {
        return Math.round(v * 10) / 10.0;
    }
}
