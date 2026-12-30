package com.guilin.tourism.algorithm.core;

import com.guilin.tourism.algorithm.config.PersonaProfile;
import com.guilin.tourism.algorithm.config.RoutePlanConfig;
import com.guilin.tourism.algorithm.model.PersonaType;
import com.guilin.tourism.algorithm.model.RoutePlanNode;
import com.guilin.tourism.algorithm.model.RoutePlanRequest;
import com.guilin.tourism.algorithm.model.RoutePlanResult;
import com.guilin.tourism.algorithm.model.RouteSolution;
import com.guilin.tourism.algorithm.model.SpotCandidate;
import com.guilin.tourism.algorithm.model.StrategyType;
import com.guilin.tourism.common.util.GeoUtils;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * 遗传算法路线规划引擎。
 *
 * <p>求解流程：候选景点集 → 随机初始化种群 → 锦标赛选择 → 有序交叉(OX) → 交换/逆序变异
 * → 精英保留 → 迭代至收敛或达到最大代数 → 解码输出多条方案。</p>
 *
 * <p>同一组输入会按三种策略（高效优选 / 慢游人文 / 错峰小众）各跑一次，
 * 对应小程序上返回的「方案 A / B / C」。</p>
 */
public class GeneticRouteOptimizer {

    private static final LocalTime DEFAULT_START = LocalTime.of(8, 0);

    private final RoutePlanConfig config;
    private final FitnessCalculator calculator = new FitnessCalculator();

    public GeneticRouteOptimizer() {
        this(RoutePlanConfig.defaults());
    }

    public GeneticRouteOptimizer(RoutePlanConfig config) {
        this.config = config == null ? RoutePlanConfig.defaults() : config;
    }

    public RoutePlanConfig getConfig() {
        return config;
    }

    /**
     * 求解个性化路线。
     */
    public RoutePlanResult solve(List<SpotCandidate> allCandidates, RoutePlanRequest request) {
        long startedAt = System.currentTimeMillis();
        RoutePlanResult result = new RoutePlanResult();
        result.setPopulationSize(config.getPopulationSize());

        List<SpotCandidate> pool = filterCandidates(allCandidates, request);
        result.getExplain().add("候选景点 " + (allCandidates == null ? 0 : allCandidates.size())
                + " 个，过滤后进入求解 " + pool.size() + " 个");

        if (pool.size() < 2) {
            result.setGenerations(0);
            result.setCostMs(System.currentTimeMillis() - startedAt);
            result.setBestFitness(0.0);
            result.getExplain().add("可用景点不足，无法生成路线");
            return result;
        }

        PersonaProfile profile = PersonaProfile.merge(request.getPersonas());
        result.getExplain().add("人群标签：" + personaLabel(request) + "，权重融合完成");

        int strategyCount = Math.max(1, Math.min(3, request.getSolutionCount() == null ? 3 : request.getSolutionCount()));
        int maxGenerations = 0;
        double bestFitness = Double.NEGATIVE_INFINITY;

        for (int i = 0; i < strategyCount; i++) {
            StrategyType strategy = StrategyType.values()[i];
            Evolution evolution = evolve(pool, request, profile.forStrategy(strategy.getCode()), strategy);
            maxGenerations = Math.max(maxGenerations, evolution.generations);
            bestFitness = Math.max(bestFitness, evolution.best.getFitness());
            RouteSolution solution = toSolution(evolution.best, pool, request, strategy, i + 1);
            if (solution != null) {
                result.getSolutions().add(solution);
            }
        }

        result.setGenerations(maxGenerations);
        result.setCostMs(System.currentTimeMillis() - startedAt);
        result.setBestFitness(round4(bestFitness));
        result.getExplain().add("完成 " + result.getSolutions().size() + " 套方案求解，迭代 "
                + maxGenerations + " 代，耗时 " + result.getCostMs() + " ms");
        return result;
    }

    /** 过滤掉被排除的景点，得到真正的候选集 */
    private List<SpotCandidate> filterCandidates(List<SpotCandidate> candidates, RoutePlanRequest request) {
        List<SpotCandidate> pool = new ArrayList<>();
        if (candidates == null) {
            return pool;
        }
        Set<Long> excluded = new HashSet<>(request.getExcludeSpotIds() == null ? List.of() : request.getExcludeSpotIds());
        for (SpotCandidate c : candidates) {
            if (c.getId() == null || !excluded.contains(c.getId())) {
                pool.add(c);
            }
        }
        return pool;
    }

    /** 单策略进化过程 */
    private Evolution evolve(List<SpotCandidate> pool, RoutePlanRequest request,
                             PersonaProfile profile, StrategyType strategy) {

        Random random = new Random(seedOf(request, strategy));
        int chromosomeLength = pool.size();

        List<int[]> population = new ArrayList<>(config.getPopulationSize());
        for (int i = 0; i < config.getPopulationSize(); i++) {
            population.add(randomPermutation(chromosomeLength, random));
        }

        List<FitnessCalculator.DecodedRoute> evaluated = evaluate(population, pool, request, profile, strategy);
        evaluated.sort(Comparator.naturalOrder());

        double lastBest = Double.NEGATIVE_INFINITY;
        int stagnation = 0;
        int generation = 0;

        while (generation < config.getMaxGeneration()) {
            generation++;
            FitnessCalculator.DecodedRoute currentBest = evaluated.get(0);
            if (currentBest.getFitness() > lastBest + 1e-6) {
                lastBest = currentBest.getFitness();
                stagnation = 0;
            } else {
                stagnation++;
            }
            if (stagnation >= config.getConvergenceGenerations()) {
                break;
            }

            List<int[]> nextGeneration = new ArrayList<>(config.getPopulationSize());
            for (int i = 0; i < config.getEliteCount() && i < evaluated.size(); i++) {
                nextGeneration.add(evaluated.get(i).getGenes().clone());
            }
            while (nextGeneration.size() < config.getPopulationSize()) {
                int[] parentA = tournament(evaluated, random);
                int[] parentB = tournament(evaluated, random);
                int[] child = random.nextDouble() < config.getCrossoverRate()
                        ? orderCrossover(parentA, parentB, random)
                        : parentA.clone();
                if (random.nextDouble() < config.getMutationRate()) {
                    mutate(child, random);
                }
                repair(child, pool, request);
                nextGeneration.add(child);
            }
            evaluated = evaluate(nextGeneration, pool, request, profile, strategy);
            evaluated.sort(Comparator.naturalOrder());
        }

        return new Evolution(evaluated.get(0), generation);
    }

    private List<FitnessCalculator.DecodedRoute> evaluate(List<int[]> population, List<SpotCandidate> pool,
                                                          RoutePlanRequest request, PersonaProfile profile,
                                                          StrategyType strategy) {
        List<FitnessCalculator.DecodedRoute> list = new ArrayList<>(population.size());
        for (int[] genes : population) {
            list.add(calculator.evaluate(genes, pool, request, profile, config,
                    strategy.getDurationFactor(), strategy.getBudgetFactor(), strategy.getCrowdAdjust()));
        }
        return list;
    }

    /** 锦标赛选择：随机抽 k 个，取适应度最高的一个 */
    private int[] tournament(List<FitnessCalculator.DecodedRoute> evaluated, Random random) {
        FitnessCalculator.DecodedRoute best = null;
        for (int i = 0; i < config.getTournamentSize(); i++) {
            FitnessCalculator.DecodedRoute candidate = evaluated.get(random.nextInt(evaluated.size()));
            if (best == null || candidate.getFitness() > best.getFitness()) {
                best = candidate;
            }
        }
        return best.getGenes().clone();
    }

    /** 有序交叉 OX：保留父代一段连续基因，其余按另一父代顺序补齐，保证排列合法 */
    private int[] orderCrossover(int[] parentA, int[] parentB, Random random) {
        int length = parentA.length;
        int[] child = new int[length];
        boolean[] used = new boolean[length];
        int cutA = random.nextInt(length);
        int cutB = random.nextInt(length);
        int from = Math.min(cutA, cutB);
        int to = Math.max(cutA, cutB);

        for (int i = from; i <= to; i++) {
            child[i] = parentA[i];
            used[parentA[i]] = true;
        }
        int cursor = (to + 1) % length;
        for (int k = 0; k < length; k++) {
            int gene = parentB[(to + 1 + k) % length];
            if (used[gene]) {
                continue;
            }
            child[cursor] = gene;
            used[gene] = true;
            cursor = (cursor + 1) % length;
        }
        return child;
    }

    /** 变异：等概率使用交换变异或逆序变异 */
    private void mutate(int[] genes, Random random) {
        int length = genes.length;
        int i = random.nextInt(length);
        int j = random.nextInt(length);
        if (i == j) {
            j = (j + 1) % length;
        }
        if (random.nextBoolean()) {
            int tmp = genes[i];
            genes[i] = genes[j];
            genes[j] = tmp;
        } else {
            int from = Math.min(i, j);
            int to = Math.max(i, j);
            while (from < to) {
                int tmp = genes[from];
                genes[from] = genes[to];
                genes[to] = tmp;
                from++;
                to--;
            }
        }
    }

    /** 修复：把必去景点移到染色体前段，保证解码时优先纳入行程 */
    private void repair(int[] genes, List<SpotCandidate> pool, RoutePlanRequest request) {
        if (request.getMustVisitIds() == null || request.getMustVisitIds().isEmpty()) {
            return;
        }
        Set<Long> mustVisit = new HashSet<>(request.getMustVisitIds());
        List<Integer> front = new ArrayList<>();
        List<Integer> rest = new ArrayList<>();
        boolean[] isMust = new boolean[genes.length];
        for (int i = 0; i < genes.length; i++) {
            Long id = pool.get(genes[i]).getId();
            if (id != null && mustVisit.contains(id)) {
                front.add(genes[i]);
                isMust[i] = true;
            }
        }
        for (int i = 0; i < genes.length; i++) {
            if (!isMust[i]) {
                rest.add(genes[i]);
            }
        }
        int cursor = 0;
        for (Integer gene : front) {
            genes[cursor++] = gene;
        }
        for (Integer gene : rest) {
            genes[cursor++] = gene;
        }
    }

    private int[] randomPermutation(int length, Random random) {
        int[] genes = new int[length];
        for (int i = 0; i < length; i++) {
            genes[i] = i;
        }
        for (int i = length - 1; i > 0; i--) {
            int j = random.nextInt(i + 1);
            int tmp = genes[i];
            genes[i] = genes[j];
            genes[j] = tmp;
        }
        return genes;
    }

    /** 把最优染色体转成对外输出结构（含时间轴） */
    private RouteSolution toSolution(FitnessCalculator.DecodedRoute route, List<SpotCandidate> pool,
                                     RoutePlanRequest request, StrategyType strategy, int index) {
        if (route.size() == 0) {
            return null;
        }
        RouteSolution solution = new RouteSolution();
        solution.setSolutionIndex(index);
        solution.setStrategy(strategy);
        solution.setName("方案" + (char) ('A' + index - 1) + " · "
                + request.primaryPersona().getTheme() + " " + strategy.getLabel() + "解");
        solution.setFitness(round4(route.getFitness()));
        solution.setMatchScore(route.getMatchScore());
        solution.setTotalHours(round1(route.getTotalMinutes() / 60.0));
        solution.setTotalCost(route.getTotalCost());
        solution.setTotalWalkKm(route.getTotalWalkKm());
        solution.setTotalClimbM(route.getTotalClimb());
        solution.setCrowdLevel(crowdLevel(route.getAvgCrowd()));

        LocalTime cursor = DEFAULT_START;
        int seq = 1;
        for (int i = 0; i < route.getSelected().size(); i++) {
            SpotCandidate spot = pool.get(route.getSelected().get(i));
            double legKm = route.getLegDistances().get(i);
            int travelMinutes = TravelModel.minutes(legKm);
            cursor = cursor.plusMinutes(travelMinutes);

            RoutePlanNode node = new RoutePlanNode();
            node.setSeq(seq++);
            node.setSpotId(spot.getId());
            node.setSpotName(spot.getName());
            node.setItemType(spot.getType());
            node.setStartTime(cursor);
            int stayMinutes = (int) Math.round(spot.getSuggestMinutes() * strategy.getDurationFactor());
            cursor = cursor.plusMinutes(stayMinutes);
            node.setEndTime(cursor);
            node.setStayMinutes(stayMinutes);
            node.setCostAmount(spot.getTicketPrice());
            node.setWalkKm(round1(spot.getWalkKm() + TravelModel.walkKm(legKm)));
            node.setClimbHeight(spot.getClimbHeight());
            node.setTransportMode(transportMode(spot, legKm));
            node.setCrowdLevel(round2(route.getAvgCrowd()));
            node.setTipText(tipOf(spot));
            solution.getNodes().add(node);
        }
        return solution;
    }

    private int transportMode(SpotCandidate spot, double legKm) {
        String name = spot.getName() == null ? "" : spot.getName();
        if (name.contains("竹筏") || name.contains("游船")) {
            return 3;
        }
        return TravelModel.mode(legKm);
    }

    private String tipOf(SpotCandidate spot) {
        StringBuilder sb = new StringBuilder();
        if (spot.getClimbHeight() != null && spot.getClimbHeight() >= 100) {
            sb.append("累计爬升 ").append(spot.getClimbHeight()).append("m，台阶较陡，可绕行缓坡；");
        }
        if (spot.getSignalLevel() != null && spot.getSignalLevel() == 1) {
            sb.append("山区信号弱，建议提前缓存离线地图；");
        }
        if (spot.getCrowdLevel() != null && spot.getCrowdLevel() >= 0.7) {
            sb.append("当前人流较高，建议错峰前往；");
        }
        if (sb.length() == 0) {
            return "行程顺畅，按计划游览即可";
        }
        return sb.substring(0, sb.length() - 1);
    }

    /** 平均拥挤度换算为人流等级 1-4 */
    static int crowdLevel(double avgCrowd) {
        if (avgCrowd < 0.35) {
            return 1;
        }
        if (avgCrowd < 0.58) {
            return 2;
        }
        if (avgCrowd < 0.75) {
            return 3;
        }
        return 4;
    }

    private String personaLabel(RoutePlanRequest request) {
        if (request.getPersonas() == null || request.getPersonas().isEmpty()) {
            return PersonaType.NORMAL.getLabel();
        }
        StringBuilder sb = new StringBuilder();
        for (PersonaType p : request.getPersonas()) {
            if (sb.length() > 0) {
                sb.append(" + ");
            }
            sb.append(p.getLabel());
        }
        return sb.toString();
    }

    private long seedOf(RoutePlanRequest request, StrategyType strategy) {
        if (request.getRandomSeed() != null) {
            return request.getRandomSeed() * 31 + strategy.getCode();
        }
        return System.nanoTime() + strategy.getCode() * 7919L;
    }

    static double round1(double v) {
        return Math.round(v * 10) / 10.0;
    }

    static double round2(double v) {
        return Math.round(v * 100) / 100.0;
    }

    static double round4(double v) {
        return Math.round(v * 10000) / 10000.0;
    }

    /** 一次进化的结果 */
    private static class Evolution {
        private final FitnessCalculator.DecodedRoute best;
        private final int generations;

        Evolution(FitnessCalculator.DecodedRoute best, int generations) {
            this.best = best;
            this.generations = generations;
        }
    }
}
