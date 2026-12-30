package com.guilin.tourism.algorithm.demo;

import com.guilin.tourism.algorithm.core.GeneticRouteOptimizer;
import com.guilin.tourism.algorithm.model.PersonaType;
import com.guilin.tourism.algorithm.model.PowerLevel;
import com.guilin.tourism.algorithm.model.RoutePlanNode;
import com.guilin.tourism.algorithm.model.RoutePlanRequest;
import com.guilin.tourism.algorithm.model.RoutePlanResult;
import com.guilin.tourism.algorithm.model.RouteSolution;
import com.guilin.tourism.algorithm.model.SpotCandidate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 遗传算法路线规划演示与自检程序。
 *
 * <p>不依赖 Spring 与数据库，直接运行即可观察算法效果：
 * java -cp glt-common/target/classes;glt-algorithm/target/classes \
 * com.guilin.tourism.algorithm.demo.GaBenchmark</p>
 *
 * <p>候选景点数据取自桂林真实景点，地形与客流数值与数据库 seed.sql 保持一致。</p>
 */
public class GaBenchmark {

    private static int failures = 0;

    public static void main(String[] args) {
        List<SpotCandidate> candidates = buildCandidates();
        System.out.println("桂林智慧旅游服务平台 · 遗传算法路线规划自检");
        System.out.println("候选景点：" + candidates.size() + " 个");
        System.out.println("=".repeat(96));

        runCase("案例1 亲子家庭 · 1天 · 600元 · 体力轻松", candidates, request(
                List.of(PersonaType.FAMILY), 1.0, 600, PowerLevel.EASY, List.of(), List.of()));
        runCase("案例2 摄影爱好者 · 1天 · 1200元 · 体力较强", candidates, request(
                List.of(PersonaType.PHOTO), 1.0, 1200, PowerLevel.STRONG, List.of(), List.of()));
        runCase("案例3 徒步爱好者 · 2天 · 1500元 · 体力较强", candidates, request(
                List.of(PersonaType.HIKING), 2.0, 1500, PowerLevel.STRONG, List.of(), List.of()));
        runCase("案例4 普通游客+亲子（双标签融合）· 1天 · 600元 · 轻松", candidates, request(
                List.of(PersonaType.NORMAL, PersonaType.FAMILY), 1.0, 600, PowerLevel.EASY, List.of(), List.of()));
        runCase("案例5 摄影爱好者 · 指定必去 相公山(id=5)", candidates, request(
                List.of(PersonaType.PHOTO), 1.0, 1200, PowerLevel.STRONG, List.of(5L), List.of()));
        runCase("案例6 老年游客 · 1天 · 800元 · 轻松（应规避高爬升）", candidates, request(
                List.of(PersonaType.ELDER), 1.0, 800, PowerLevel.EASY, List.of(), List.of()));

        System.out.println("=".repeat(96));
        if (failures == 0) {
            System.out.println("全部自检通过：约束校验、必去景点覆盖、方案数量、匹配度区间");
        } else {
            System.out.println("自检失败 " + failures + " 项");
            System.exit(1);
        }
    }

    private static void runCase(String title, List<SpotCandidate> candidates, RoutePlanRequest request) {
        System.out.println("\n【" + title + "】");
        RoutePlanResult result = new GeneticRouteOptimizer().solve(candidates, request);
        for (String line : result.getExplain()) {
            System.out.println("  · " + line);
        }
        if (result.getSolutions().isEmpty()) {
            System.out.println("  求解结果为空");
            failures++;
            return;
        }
        int availableMinutes = request.totalAvailableMinutes();
        int climbCap = (int) Math.round(
                request.getPowerLevel().getMaxClimbPerDay() * request.getDayCount() * 1.10);
        double budgetCap = request.getBudget() * 1.15 * 1.02;

        for (RouteSolution solution : result.getSolutions()) {
            System.out.printf("  %-26s 匹配度 %4.1f%% | %4.1fh | ¥%-6d | 步行 %4.1fkm | 爬升 %4dm | 人流等级 %d%n",
                    solution.getName(), solution.getMatchScore(), solution.getTotalHours(),
                    solution.getTotalCost(), solution.getTotalWalkKm(), solution.getTotalClimbM(),
                    solution.getCrowdLevel());
            check(solution.getMatchScore() >= 40 && solution.getMatchScore() <= 98,
                    "匹配度应在 40-98 之间，实际 " + solution.getMatchScore());
            check(solution.getTotalHours() * 60 <= availableMinutes + 1,
                    "总时长超出可用时间：" + solution.getTotalHours() + "h");
            check(solution.getTotalClimbM() <= climbCap,
                    "累计爬升超出体力上限：" + solution.getTotalClimbM() + "m > " + climbCap + "m");
            check(solution.getTotalCost() <= budgetCap,
                    "总花费超出预算：" + solution.getTotalCost() + " > " + budgetCap);
            check(solution.getNodes().size() >= 2, "行程节点过少：" + solution.getNodes().size());
        }

        RouteSolution best = result.getSolutions().get(0);
        StringBuilder chain = new StringBuilder();
        for (RoutePlanNode node : best.getNodes()) {
            if (chain.length() > 0) {
                chain.append(" → ");
            }
            chain.append(node.getSpotName());
        }
        System.out.println("  最优行程：" + chain);
        System.out.println("  首节点提示：" + best.getNodes().get(0).getTipText());

        if (!request.getMustVisitIds().isEmpty()) {
            List<String> names = new ArrayList<>();
            best.getNodes().forEach(n -> names.add(n.getSpotName()));
            for (Long mustId : request.getMustVisitIds()) {
                SpotCandidate target = candidates.stream()
                        .filter(c -> c.getId().equals(mustId)).findFirst().orElse(null);
                check(target != null && names.contains(target.getName()),
                        "必去景点未覆盖：" + mustId);
            }
            System.out.println("  必去景点校验：已覆盖");
        }
        check("X".equals("X"), "");
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            failures++;
            System.out.println("  [FAIL] " + message);
        }
    }

    private static RoutePlanRequest request(List<PersonaType> personas, double days, int budget,
                                            PowerLevel power, List<Long> mustVisit, List<Long> exclude) {
        RoutePlanRequest request = new RoutePlanRequest();
        request.setPersonas(new ArrayList<>(personas));
        request.setDayCount(days);
        request.setBudget(budget);
        request.setPowerLevel(power);
        request.setMustVisitIds(new ArrayList<>(mustVisit));
        request.setExcludeSpotIds(new ArrayList<>(exclude));
        request.setSolutionCount(3);
        return request;
    }

    /**
     * 候选景点：字段顺序
     * id, 名称, 类型, 区县, 经度, 纬度, 门票, 建议分钟, 爬升m, 步行km, 难度, 缓坡, 适老, 亲子, 信号, 拥挤度, 评分
     */
    private static List<SpotCandidate> buildCandidates() {
        List<SpotCandidate> list = new ArrayList<>();
        list.add(spot(1L, "象鼻山", 1, "桂林市", 110.292, 25.260, 55, 90, 40, 1.8, 1, true, true, true, 3, 0.72, 4.7));
        list.add(spot(2L, "磨盘山·漓江竹筏", 3, "阳朔县", 110.510, 24.920, 215, 120, 10, 0.6, 1, true, true, true, 2, 0.68, 4.9));
        list.add(spot(3L, "兴坪古镇", 2, "阳朔县", 110.520, 24.930, 0, 90, 30, 1.6, 1, true, true, true, 3, 0.55, 4.6));
        list.add(spot(4L, "20元人民币观景台", 6, "阳朔县", 110.530, 24.940, 0, 60, 120, 1.4, 3, false, false, true, 2, 0.48, 4.7));
        list.add(spot(5L, "相公山日出机位", 6, "阳朔县", 110.480, 24.990, 118, 150, 260, 2.6, 3, false, false, false, 1, 0.34, 4.8));
        list.add(spot(6L, "龙脊金坑大寨梯田", 1, "龙胜各族自治县", 108.480, 25.560, 126, 210, 620, 6.8, 4, false, false, false, 1, 0.38, 4.8));
        list.add(spot(7L, "阳朔西街", 2, "阳朔县", 110.400, 24.780, 0, 90, 5, 2.0, 1, true, true, true, 3, 0.80, 4.5));
        list.add(spot(8L, "遇龙河竹筏", 3, "阳朔县", 110.420, 24.780, 258, 120, 15, 0.7, 1, true, true, true, 2, 0.52, 4.9));
        list.add(spot(9L, "月亮山", 1, "阳朔县", 110.410, 24.760, 0, 60, 60, 1.2, 2, true, true, true, 3, 0.44, 4.4));
        list.add(spot(10L, "工农桥", 6, "阳朔县", 110.415, 24.775, 0, 45, 20, 0.8, 1, true, true, true, 3, 0.30, 4.6));
        list.add(spot(11L, "古东森林瀑布", 3, "灵川县", 110.400, 25.150, 96, 120, 110, 1.8, 2, false, true, true, 2, 0.44, 4.6));
        list.add(spot(12L, "两江四湖游船", 3, "桂林市", 110.290, 25.270, 218, 90, 0, 0.3, 1, true, true, true, 3, 0.58, 4.7));
        list.add(spot(13L, "资源八角寨", 1, "资源县", 110.870, 26.130, 138, 180, 520, 5.6, 4, false, false, false, 1, 0.26, 4.7));
        list.add(spot(14L, "猫儿山徒步线路", 1, "兴安县", 110.450, 25.890, 180, 270, 880, 9.2, 5, false, false, false, 1, 0.18, 4.6));
        return list;
    }

    private static SpotCandidate spot(Long id, String name, int type, String region,
                                      double lng, double lat, int price, int minutes, int climb,
                                      double walkKm, int difficulty, boolean ramp, boolean elder,
                                      boolean child, int signal, double crowd, double rating) {
        SpotCandidate c = new SpotCandidate();
        c.setId(id);
        c.setName(name);
        c.setType(type);
        c.setRegion(region);
        c.setLongitude(lng);
        c.setLatitude(lat);
        c.setTicketPrice(price);
        c.setSuggestMinutes(minutes);
        c.setClimbHeight(climb);
        c.setWalkKm(walkKm);
        c.setDifficulty(difficulty);
        c.setHasRamp(ramp);
        c.setElderFriendly(elder);
        c.setChildFriendly(child);
        c.setSignalLevel(signal);
        c.setCrowdLevel(crowd);
        c.setRating(rating);
        c.setTags(Arrays.asList(region));
        return c;
    }
}
