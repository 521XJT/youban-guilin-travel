package com.guilin.tourism.service.route;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.guilin.tourism.algorithm.core.GeneticRouteOptimizer;
import com.guilin.tourism.algorithm.model.PersonaType;
import com.guilin.tourism.algorithm.model.PowerLevel;
import com.guilin.tourism.algorithm.model.RoutePlanNode;
import com.guilin.tourism.algorithm.model.RoutePlanRequest;
import com.guilin.tourism.algorithm.model.RoutePlanResult;
import com.guilin.tourism.algorithm.model.RouteSolution;
import com.guilin.tourism.algorithm.model.SpotCandidate;
import com.guilin.tourism.common.api.PageResult;
import com.guilin.tourism.common.api.ResultCode;
import com.guilin.tourism.common.exception.BizException;
import com.guilin.tourism.common.util.BizNoGenerator;
import com.guilin.tourism.domain.entity.route.AlgoTask;
import com.guilin.tourism.domain.entity.route.RouteItem;
import com.guilin.tourism.domain.entity.route.UserRoute;
import com.guilin.tourism.domain.mapper.route.AlgoTaskMapper;
import com.guilin.tourism.domain.mapper.route.RouteItemMapper;
import com.guilin.tourism.domain.mapper.route.UserRouteMapper;
import com.guilin.tourism.domain.row.AttractionCandidateRow;
import com.guilin.tourism.service.content.AttractionService;
import com.guilin.tourism.service.convert.SpotCandidateConverter;
import com.guilin.tourism.service.traffic.TrafficStatService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 路线规划服务（路线与算法域）—— 核心链路之一。
 *
 * <p>编排流程：读取景点与地形属性 → 叠加实时拥挤度 → 调用遗传算法引擎
 * → 记录算法任务 → 落库路线方案与行程节点。</p>
 *
 * <p>算法引擎本身不依赖 Spring 与数据库，可以独立单测；
 * 生产环境可把 {@link GeneticRouteOptimizer} 换成云函数调用，本地接口保持不变。</p>
 */
@Service
public class RoutePlanService {

    /** 默认用户，接入微信登录前用于演示 */
    private static final long DEFAULT_USER_ID = 1L;
    private static final int MAX_SOLUTIONS = 3;

    private final AttractionService attractionService;
    private final TrafficStatService trafficStatService;
    private final com.guilin.tourism.service.traffic.TrafficForecastService trafficForecastService;
    private final UserRouteMapper userRouteMapper;
    private final RouteItemMapper routeItemMapper;
    private final AlgoTaskMapper algoTaskMapper;
    private final ObjectMapper objectMapper;
    private final GeneticRouteOptimizer optimizer = new GeneticRouteOptimizer();

    public RoutePlanService(AttractionService attractionService,
                            TrafficStatService trafficStatService,
                            com.guilin.tourism.service.traffic.TrafficForecastService trafficForecastService,
                            UserRouteMapper userRouteMapper,
                            RouteItemMapper routeItemMapper,
                            AlgoTaskMapper algoTaskMapper,
                            ObjectMapper objectMapper) {
        this.attractionService = attractionService;
        this.trafficStatService = trafficStatService;
        this.trafficForecastService = trafficForecastService;
        this.userRouteMapper = userRouteMapper;
        this.routeItemMapper = routeItemMapper;
        this.algoTaskMapper = algoTaskMapper;
        this.objectMapper = objectMapper;
    }

    /**
     * 路线规划入参。
     *
     * <p>后三项是小程序「出行偏好 / 约束设置」直接对应的字段，
     * 由 {@code RoutePlanService#applyPreferenceAndConstraints} 统一转成算法可用的约束。</p>
     */
    public record PlanCommand(Long userId,
                              Long spotId,
                              List<Integer> personaTypes,
                              Double dayCount,
                              Integer budget,
                              Integer powerLevel,
                              List<Long> preferSpotIds,
                              List<Long> excludeSpotIds,
                              List<Long> mustVisitIds,
                              LocalDate travelDate,
                              Integer solutionCount,
                              Long randomSeed,
                              /** 出行偏好：nature 自然风光 / culture 人文古迹 / food 美食 / rural 乡村打卡 */
                              List<String> preferenceTags,
                              /** 是否避开高人流点位 */
                              Boolean avoidCrowd,
                              /** 是否需要安排住宿 */
                              Boolean needHotel) {
    }

    /**
     * 结构化解释条目：把算法为什么这么排，翻译成游客看得懂的一句话 + 一个数字。
     * 前端用它渲染「算法为我做了什么」卡片，而不是丢一串技术文本。
     */
    public record ExplainItem(String code, String level, String title, String detail, String metric) {
    }

    /** 规划结果：算法输出 + 落库编号 + 结构化解释 */
    public record PlanOutcome(String taskNo, List<String> routeNos, RoutePlanResult plan,
                              List<ExplainItem> insights) {
    }

    /** 路线详情：主表 + 行程节点 */
    public record RouteDetail(UserRoute route, List<RouteItem> items) {
    }

    /**
     * 生成个性化路线。整套动作在一个事务里完成，保证算法任务、方案、节点同时成功。
     */
    @Transactional(rollbackFor = Exception.class)
    public PlanOutcome plan(PlanCommand command) {
        validate(command);
        long userId = command.userId() == null ? DEFAULT_USER_ID : command.userId();

        List<AttractionCandidateRow> rows = attractionService.candidates(command.spotId());
        if (rows.isEmpty()) {
            throw new BizException(ResultCode.NO_CANDIDATE_SPOT);
        }
        // 关键：出行日期在未来时用「预测人流」寻优，而不是当前的实时人流。
        // 游客规划明天的行程，按明天的拥挤度排线才有意义。
        LocalDate travelDate = command.travelDate() == null ? LocalDate.now().plusDays(1) : command.travelDate();
        boolean futureTrip = travelDate.isAfter(LocalDate.now());
        Map<Long, Double> crowdByZone = futureTrip
                ? trafficForecastService.forecastCrowdByZone(command.spotId(), travelDate)
                : trafficStatService.crowdByZone(command.spotId());
        List<SpotCandidate> candidates = new ArrayList<>(rows.stream()
                .map(row -> SpotCandidateConverter.convert(row, crowdByZone, objectMapper))
                .toList());

        RoutePlanRequest request = buildRequest(command);
        Map<String, Integer> stats = new java.util.HashMap<>();
        List<String> constraintNotes = applyPreferenceAndConstraints(candidates, command, request, stats);
        RoutePlanResult plan = optimizer.solve(candidates, request);
        if (plan.isEmpty()) {
            throw new BizException(ResultCode.ROUTE_SOLVE_FAILED);
        }
        plan.getExplain().addAll(constraintNotes);
        if (futureTrip) {
            String forecastText = trafficForecastService.explainText(command.spotId(), travelDate);
            if (forecastText != null) {
                // 放在最前面：这是本方案最核心的决策依据
                plan.getExplain().add(0, forecastText);
            }
        }

        AlgoTask task = saveTask(userId, command, request, plan);

        List<String> routeNos = new ArrayList<>();
        for (RouteSolution solution : plan.getSolutions()) {
            String routeNo = saveSolution(userId, command, solution, task.getId());
            routeNos.add(routeNo);
        }
        plan.getExplain().add("方案已入库：" + String.join("、", routeNos));

        // 把「算法为你做了什么」整理成游客看得懂的解释卡片
        List<ExplainItem> insights = buildInsights(command, request, plan, stats, futureTrip, travelDate);
        return new PlanOutcome(task.getTaskNo(), routeNos, plan, insights);
    }

    /** 路线详情：按路线编号查询方案与行程节点 */
    public RouteDetail detail(String routeNo) {
        UserRoute route = getRoute(routeNo);
        List<RouteItem> items = routeItemMapper.selectList(Wrappers.<RouteItem>lambdaQuery()
                .eq(RouteItem::getRouteId, route.getId())
                .orderByAsc(RouteItem::getSeqNo));
        return new RouteDetail(route, items);
    }

    /** 我的路线列表（分页） */
    public PageResult<UserRoute> myRoutes(Long userId, long current, long size) {
        long uid = userId == null ? DEFAULT_USER_ID : userId;
        Page<UserRoute> page = userRouteMapper.selectPage(new Page<>(current, size),
                Wrappers.<UserRoute>lambdaQuery()
                        .eq(UserRoute::getUserId, uid)
                        .orderByDesc(UserRoute::getCreatedAt));
        return PageResult.of(page.getTotal(), page.getCurrent(), page.getSize(), page.getRecords());
    }

    /** 收藏 / 取消收藏路线 */
    @Transactional(rollbackFor = Exception.class)
    public UserRoute changeSaved(String routeNo, boolean saved) {
        UserRoute route = getRoute(routeNo);
        UserRoute update = new UserRoute();
        update.setId(route.getId());
        update.setIsSaved(saved ? 1 : 0);
        update.setPlanStatus(saved ? 3 : 2);
        update.setUpdatedAt(LocalDateTime.now());
        userRouteMapper.updateById(update);
        return userRouteMapper.selectById(route.getId());
    }

    /** 生成分享码；分享过的路线会写入区块链存证（由安全存证服务异步处理） */
    @Transactional(rollbackFor = Exception.class)
    public String share(String routeNo) {
        UserRoute route = getRoute(routeNo);
        String shareCode = route.getShareCode() == null
                ? BizNoGenerator.next("SR").substring(2, 14)
                : route.getShareCode();
        UserRoute update = new UserRoute();
        update.setId(route.getId());
        update.setIsShared(1);
        update.setShareCode(shareCode);
        update.setUpdatedAt(LocalDateTime.now());
        userRouteMapper.updateById(update);
        return shareCode;
    }

    private void validate(PlanCommand command) {
        if (command == null || command.personaTypes() == null || command.personaTypes().isEmpty()) {
            throw new BizException(ResultCode.PARAM_ERROR, "请至少选择一个人群标签");
        }
        if (command.personaTypes().size() > 2) {
            throw new BizException(ResultCode.PARAM_ERROR, "人群标签最多选择 2 个");
        }
        double dayCount = command.dayCount() == null ? 1.0 : command.dayCount();
        if (dayCount <= 0 || dayCount > 5) {
            throw new BizException(ResultCode.PARAM_ERROR, "行程天数需在 0.5 - 5 天之间");
        }
        if (command.budget() != null && command.budget() < 0) {
            throw new BizException(ResultCode.PARAM_ERROR, "预算不能为负数");
        }
    }

    /** 出行偏好 → 景点类型：自然风光看自然景观与观景机位，乡村打卡看体验项目 */
    private static final Map<String, List<Integer>> PREFERENCE_TYPES = Map.of(
            "nature", List.of(1, 6),
            "culture", List.of(2),
            "food", List.of(4),
            "rural", List.of(3));

    private static final Map<String, String> PREFERENCE_LABELS = Map.of(
            "nature", "自然风光",
            "culture", "人文古迹",
            "food", "美食",
            "rural", "乡村打卡");

    /**
     * 把小程序填写的偏好与约束翻译成遗传算法能用的约束：
     * 偏好命中点位纳入必去集合、避开高人流剔除拥挤点位、不需要住宿则排除住宿类点位。
     *
     * @return 供算法结果展示的约束说明，会写进 plan.explain 反馈给小程序
     */
    private List<String> applyPreferenceAndConstraints(List<SpotCandidate> candidates,
                                                       PlanCommand command,
                                                       RoutePlanRequest request,
                                                       Map<String, Integer> stats) {
        List<String> notes = new ArrayList<>();
        if (candidates.isEmpty()) {
            return notes;
        }
        List<SpotCandidate> backup = new ArrayList<>(candidates);

        // ① 是否住宿：一日/半日行程默认不安排住宿点位，行程更紧凑
        if (Boolean.FALSE.equals(command.needHotel())) {
            boolean removed = candidates.removeIf(c -> c.getType() != null && c.getType() == 5);
            if (removed) {
                notes.add("按「不需要住宿」排除了住宿类点位");
                stats.put("hotelExcluded", 1);
            }
        } else if (Boolean.TRUE.equals(command.needHotel())) {
            notes.add("已按「需要住宿」保留住宿类点位，算法会为其预留时间");
        }

        // ② 避开高人流：拥挤度 ≥ 0.75 的点位直接从候选池剔除
        if (Boolean.TRUE.equals(command.avoidCrowd()) && !candidates.isEmpty()) {
            long crowded = candidates.stream()
                    .filter(c -> c.getCrowdLevel() != null && c.getCrowdLevel() >= 0.75)
                    .count();
            if (crowded > 0 && candidates.size() - crowded >= 4) {
                candidates.removeIf(c -> c.getCrowdLevel() != null && c.getCrowdLevel() >= 0.75);
                notes.add("按「避开高人流」剔除了 " + crowded + " 个当前拥挤点位");
                stats.put("crowdedRemoved", (int) crowded);
            } else if (crowded > 0) {
                notes.add("当前拥挤点位较多，已保留但由算法降低其权重");
            }
        }

        // ③ 出行偏好：命中的点位加入必去集合，让偏好真正体现在行程顺序里
        List<String> prefs = command.preferenceTags();
        if (prefs != null && !prefs.isEmpty()) {
            Set<Integer> wantTypes = new HashSet<>();
            for (String pref : prefs) {
                wantTypes.addAll(PREFERENCE_TYPES.getOrDefault(pref, List.of()));
            }
            List<Long> prefer = candidates.stream()
                    .filter(c -> c.getType() != null && wantTypes.contains(c.getType()))
                    .sorted(Comparator.comparing(c -> c.getCrowdLevel() == null ? 0.5 : c.getCrowdLevel()))
                    .limit(2)
                    .map(SpotCandidate::getId)
                    .toList();
            if (!prefer.isEmpty()) {
                Set<Long> must = new LinkedHashSet<>(request.getMustVisitIds());
                must.addAll(prefer);
                request.setMustVisitIds(new ArrayList<>(must));
                notes.add("已把 " + prefer.size() + " 个「" + prefLabels(prefs) + "」点位设为行程优先");
                stats.put("preferencePicked", prefer.size());
            } else {
                notes.add("所选偏好在当前景区没有匹配点位，已退化为按人群标签寻优");
            }
        }

        // 兜底：约束把候选池压得太小时放宽，保证一定求解得出方案
        if (candidates.size() < Math.min(4, backup.size())) {
            candidates.clear();
            candidates.addAll(backup);
            notes.add("可用点位偏少，已放宽约束以保证能生成路线");
        }
        if (notes.isEmpty()) {
            notes.add("未设置额外约束，按人群标签与实时人流寻优");
        }
        return notes;
    }

    private String prefLabels(List<String> prefs) {
        List<String> labels = new ArrayList<>();
        for (String pref : prefs) {
            labels.add(PREFERENCE_LABELS.getOrDefault(pref, pref));
        }
        return String.join("、", labels);
    }

    /**
     * 生成结构化解释。
     *
     * <p>原则：每条都要有<b>真实算出来的数字</b>，不写"已优化"这类空话。
     * 游客看到的应该是「避开了 3 个拥挤点位，少排队约 39 分钟」，
     * 而不是「已应用人流约束」这种技术文本。</p>
     */
    private List<ExplainItem> buildInsights(PlanCommand command, RoutePlanRequest request,
                                            RoutePlanResult plan, Map<String, Integer> stats,
                                            boolean futureTrip, LocalDate travelDate) {
        List<ExplainItem> items = new ArrayList<>();

        if (futureTrip) {
            String text = trafficForecastService.explainText(command.spotId(), travelDate);
            items.add(new ExplainItem("forecast", "good",
                    "按 " + travelDate + " 的预测人流寻优",
                    text == null ? "已使用该日期的预测客流作为约束条件。" : text + "。",
                    "预测数据"));
        }

        if (Boolean.TRUE.equals(command.avoidCrowd())) {
            int removed = stats.getOrDefault("crowdedRemoved", 0);
            if (removed > 0) {
                items.add(new ExplainItem("avoid_crowd", "good",
                        "避开了 " + removed + " 个拥挤点位",
                        "拥挤度 ≥75% 的点位已从候选池剔除；按每处平均排队 13 分钟估算，约为你省下 "
                                + (removed * 13) + " 分钟排队时间。",
                        "少排队约 " + (removed * 13) + " 分钟"));
            } else {
                items.add(new ExplainItem("avoid_crowd", "info", "已开启「避开高人流」",
                        "当前各点位拥挤度都不高，没有需要剔除的点位。", "无需剔除"));
            }
        }

        List<String> prefs = command.preferenceTags();
        if (prefs != null && !prefs.isEmpty()) {
            int picked = stats.getOrDefault("preferencePicked", 0);
            items.add(new ExplainItem("preference", picked > 0 ? "good" : "info",
                    picked > 0 ? ("按偏好优先安排了 " + picked + " 个点位") : "偏好暂无匹配点位",
                    picked > 0 ? ("已把「" + prefLabels(prefs) + "」点位设为行程优先，算法会尽量排进路线。")
                            : "所选偏好在当前景区没有匹配点位，已退化为按人群标签寻优。",
                    picked > 0 ? (picked + " 个") : "—"));
        }

        if (Boolean.TRUE.equals(command.needHotel())) {
            items.add(new ExplainItem("hotel", "info", "行程含住宿安排",
                    "为入住与次日出发预留了时间，住宿类点位已纳入候选。", "含住宿"));
        } else if (Boolean.FALSE.equals(command.needHotel())) {
            items.add(new ExplainItem("hotel", "info", "一日往返，不排住宿点",
                    "已排除住宿类点位，把有限的游览时间集中用在景点上。", "不含住宿"));
        }

        if (!plan.getSolutions().isEmpty()) {
            RouteSolution best = plan.getSolutions().get(0);
            String powerLabel = switch (command.powerLevel() == null ? 1 : command.powerLevel()) {
                case 3 -> "较强";
                case 2 -> "适中";
                default -> "轻松";
            };
            if (best.getTotalClimbM() != null) {
                int maxClimb = request.getPowerLevel().getMaxClimbPerDay();
                boolean ok = best.getTotalClimbM() <= maxClimb;
                items.add(new ExplainItem("climb", ok ? "good" : "warn",
                        "全程爬升 " + best.getTotalClimbM() + " 米",
                        ok ? ("低于你选择的「" + powerLabel + "」上限 " + maxClimb + " 米，体力压力可控。")
                                : ("略高于「" + powerLabel + "」的舒适上限 " + maxClimb + " 米，建议放慢节奏或看看更轻松的方案。"),
                        (ok ? "低于上限 " : "略超 ") + maxClimb + " 米"));
            }
            if (best.getTotalCost() != null && command.budget() != null) {
                int cost = (int) Math.round(best.getTotalCost());
                boolean within = cost <= command.budget();
                items.add(new ExplainItem("budget", within ? "good" : "warn",
                        "人均预计 " + cost + " 元",
                        within ? ("在你 " + command.budget() + " 元的预算内，还有约 " + (command.budget() - cost) + " 元余量。")
                                : ("超出预算约 " + (cost - command.budget()) + " 元，可参考其它更省钱的方案。"),
                        within ? "预算内" : "超预算"));
            }
        }
        return items;
    }

    private RoutePlanRequest buildRequest(PlanCommand command) {
        RoutePlanRequest request = new RoutePlanRequest();
        List<PersonaType> personas = command.personaTypes() == null
                ? List.of(PersonaType.NORMAL)
                : command.personaTypes().stream().map(PersonaType::fromCode).limit(2).toList();
        request.setPersonas(new ArrayList<>(personas));
        request.setDayCount(command.dayCount() == null ? 1.0 : command.dayCount());
        request.setBudget(command.budget() == null ? 600 : command.budget());
        request.setPowerLevel(PowerLevel.fromCode(command.powerLevel()));
        request.setPreferSpotIds(command.preferSpotIds() == null ? List.of() : command.preferSpotIds());
        request.setExcludeSpotIds(command.excludeSpotIds() == null ? List.of() : command.excludeSpotIds());
        request.setMustVisitIds(command.mustVisitIds() == null ? List.of() : command.mustVisitIds());
        request.setSolutionCount(command.solutionCount() == null ? MAX_SOLUTIONS
                : Math.min(MAX_SOLUTIONS, Math.max(1, command.solutionCount())));
        request.setRandomSeed(command.randomSeed());
        return request;
    }

    private AlgoTask saveTask(long userId, PlanCommand command, RoutePlanRequest request, RoutePlanResult plan) {
        AlgoTask task = new AlgoTask();
        task.setTaskNo(BizNoGenerator.nextTaskNo());
        task.setUserId(userId);
        task.setTaskType(1);
        task.setInputParams(writeJson(command));
        task.setConstraints(writeJson(Map.of(
                "maxClimb", request.getPowerLevel().getMaxClimbPerDay(),
                "dayCount", request.getDayCount(),
                "crowdWeight", "来自实时热力统计",
                "mustVisit", request.getMustVisitIds())));
        task.setPopulationSize(plan.getPopulationSize());
        task.setMaxGeneration(optimizer.getConfig().getMaxGeneration());
        task.setActualGeneration(plan.getGenerations());
        task.setBestFitness(plan.getBestFitness() == null ? null : BigDecimal.valueOf(plan.getBestFitness()));
        task.setResultCount(plan.getSolutions().size());
        task.setCostMs(plan.getCostMs() == null ? null : plan.getCostMs().intValue());
        task.setEngine(1);
        task.setStatus(2);
        task.setCreatedAt(LocalDateTime.now());
        task.setFinishedAt(LocalDateTime.now());
        algoTaskMapper.insert(task);
        return task;
    }

    private String saveSolution(long userId, PlanCommand command, RouteSolution solution, Long taskId) {
        String routeNo = BizNoGenerator.nextRouteNo();
        boolean firstSolution = solution.getSolutionIndex() != null && solution.getSolutionIndex() == 1;

        UserRoute route = new UserRoute();
        route.setRouteNo(routeNo);
        route.setUserId(userId);
        route.setRouteName(solution.getName());
        route.setPersonaType(command.personaTypes() == null || command.personaTypes().isEmpty()
                ? PersonaType.NORMAL.getCode() : command.personaTypes().get(0));
        route.setPersonaTags(writeJson(command.personaTypes()));
        route.setTravelDate(command.travelDate() == null ? LocalDate.now().plusDays(1) : command.travelDate());
        route.setDayCount(BigDecimal.valueOf(command.dayCount() == null ? 1.0 : command.dayCount()));
        route.setBudgetAmount(BigDecimal.valueOf(command.budget() == null ? 600 : command.budget()));
        route.setPowerLevel(solution.getStrategy() == null ? 1 : command.powerLevel() == null ? 1 : command.powerLevel());
        route.setStrategyType(solution.getStrategy() == null ? 1 : solution.getStrategy().getCode());
        route.setTotalHours(solution.getTotalHours() == null ? null : BigDecimal.valueOf(solution.getTotalHours()));
        route.setTotalCost(solution.getTotalCost() == null ? null : BigDecimal.valueOf(solution.getTotalCost()));
        route.setTotalWalkKm(solution.getTotalWalkKm() == null ? null : BigDecimal.valueOf(solution.getTotalWalkKm()));
        route.setTotalClimbM(solution.getTotalClimbM());
        route.setCrowdLevel(solution.getCrowdLevel());
        route.setMatchScore(solution.getMatchScore() == null ? null : BigDecimal.valueOf(solution.getMatchScore()));
        route.setAlgoTaskId(taskId);
        // 方案 A 默认帮游客存好，其余方案保持「已生成」状态
        route.setPlanStatus(firstSolution ? 3 : 2);
        route.setIsSaved(firstSolution ? 1 : 0);
        route.setIsShared(0);
        route.setCreatedAt(LocalDateTime.now());
        route.setUpdatedAt(LocalDateTime.now());
        userRouteMapper.insert(route);

        for (RoutePlanNode node : solution.getNodes()) {
            RouteItem item = new RouteItem();
            item.setRouteId(route.getId());
            item.setSeqNo(node.getSeq());
            item.setItemType(node.getItemType());
            item.setAttractionId(node.getSpotId());
            item.setItemName(node.getSpotName());
            item.setStartTime(node.getStartTime());
            item.setEndTime(node.getEndTime());
            item.setStayMinutes(node.getStayMinutes());
            item.setCostAmount(node.getCostAmount() == null ? BigDecimal.ZERO
                    : BigDecimal.valueOf(node.getCostAmount()));
            item.setWalkDistance(node.getWalkKm() == null ? BigDecimal.ZERO
                    : BigDecimal.valueOf(node.getWalkKm()));
            item.setClimbHeight(node.getClimbHeight());
            item.setTransportMode(node.getTransportMode());
            item.setCrowdLevel(solution.getCrowdLevel());
            item.setTipText(node.getTipText());
            routeItemMapper.insert(item);
        }
        return routeNo;
    }

    private UserRoute getRoute(String routeNo) {
        UserRoute route = userRouteMapper.selectOne(Wrappers.<UserRoute>lambdaQuery()
                .eq(UserRoute::getRouteNo, routeNo)
                .last("LIMIT 1"));
        if (route == null) {
            throw new BizException(ResultCode.ROUTE_NOT_FOUND);
        }
        return route;
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            return "{}";
        }
    }
}
