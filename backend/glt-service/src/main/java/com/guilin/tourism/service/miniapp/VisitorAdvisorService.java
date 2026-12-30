package com.guilin.tourism.service.miniapp;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.guilin.tourism.algorithm.model.PersonaType;
import com.guilin.tourism.domain.entity.content.Attraction;
import com.guilin.tourism.domain.entity.content.ScenicSpot;
import com.guilin.tourism.domain.mapper.content.AttractionMapper;
import com.guilin.tourism.domain.mapper.content.ScenicSpotMapper;
import com.guilin.tourism.service.route.RoutePlanService;
import com.guilin.tourism.service.traffic.TrafficForecastService;
import com.guilin.tourism.service.traffic.TrafficStatService;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 游客端智能服务：把「统计结果」变成游客能直接用的建议。
 *
 * <p>三件事，对应游客在出行中最常遇到的三类问题：</p>
 * <ol>
 *   <li><b>现在该不该去</b>：把实时客流与当日预测折算成出行建议（先玩哪儿、几点去、几点避开）；</li>
 *   <li><b>我这样排行程行不行</b>：行程体检——时间冲突、跨景区赶路时间不足、高峰时段、关闭时间越界；</li>
 *   <li><b>不同的人该走不同的路线</b>：用游客画像（人群标签）驱动算法，对同一个景区给出亲子/银发/摄影三套差异化方案。</li>
 * </ol>
 */
@Service
public class VisitorAdvisorService {

    private final ScenicSpotMapper spotMapper;
    private final AttractionMapper attractionMapper;
    private final TrafficStatService trafficStatService;
    private final TrafficForecastService forecastService;
    private final RoutePlanService routePlanService;
    private final com.guilin.tourism.service.profile.VisitorProfileService profileService;

    public VisitorAdvisorService(ScenicSpotMapper spotMapper, AttractionMapper attractionMapper,
                                 TrafficStatService trafficStatService, TrafficForecastService forecastService,
                                 RoutePlanService routePlanService,
                                 com.guilin.tourism.service.profile.VisitorProfileService profileService) {
        this.spotMapper = spotMapper;
        this.attractionMapper = attractionMapper;
        this.trafficStatService = trafficStatService;
        this.forecastService = forecastService;
        this.routePlanService = routePlanService;
        this.profileService = profileService;
    }

    /* ================== 一、实时客流 → 出行建议 ================== */

    public record Advice(Long spotId, String spotName, String travelDate,
                         int currentCount, double currentRate,
                         int predictedPeak, double predictedPeakRate, int peakHour,
                         List<Integer> bestHours, String level, String headline,
                         List<String> reasons, List<String> actions,
                         List<Map<String, Object>> alternatives) {
    }

    public Advice travelAdvice(Long spotId, LocalDate travelDate) {
        ScenicSpot spot = spotMapper.selectById(spotId);
        if (spot == null) {
            throw new IllegalArgumentException("景区不存在：" + spotId);
        }
        LocalDate date = travelDate == null ? LocalDate.now() : travelDate;

        int current = 0;
        double currentRate = 0;
        try {
            TrafficStatService.Realtime realtime = trafficStatService.realtime(spotId);
            current = realtime.currentCount();
            currentRate = realtime.capacityRate();
        } catch (Exception ignored) {
            // 该景区暂无实时上报
        }
        TrafficForecastService.Forecast forecast = forecastService.forecast(spotId, date);

        String level;
        String headline;
        List<String> actions = new ArrayList<>();
        Integer resumeHour = resumeHour(forecast.peakHour(), forecast.offPeakHours());
        if (forecast.predictedPeak() <= 0) {
            level = "unknown";
            headline = "暂缺该日预测数据，建议出行前 1 小时再查一次实时客流。";
        } else if (forecast.peakCapacityRate() >= 85) {
            level = "danger";
            headline = "预计 " + forecast.peakHour() + ":00 前后达到高峰（承载率约 "
                    + forecast.peakCapacityRate() + "%），建议先游其它景区，"
                    + (resumeHour == null ? "并尽量早到" : ("再在 " + resumeHour + ":00 之后返回本景区"));
            actions.add("上午先去承载率较低的景区，把" + spot.getSpotName()
                    + (resumeHour == null ? "放到下午错峰时段" : ("放到 " + resumeHour + ":00 之后再进")));
            actions.add("提前在小程序购票，减少现场排队时间");
            actions.add("如需当天往返，建议把集合点约在景区外围，避开入口最挤的 1 小时");
        } else if (forecast.peakCapacityRate() >= 60) {
            level = "warn";
            headline = "客流偏多但可控，建议避开 " + forecast.peakHour() + ":00 前后，选择错峰时段进入。";
            actions.add("优先选择 " + hoursText(forecast.offPeakHours()) + " 等相对宽松的时段");
            actions.add("关注景区公告中的限流与接驳信息");
        } else {
            level = "ok";
            headline = "客流宽松，按原计划前往即可；最佳时段 " + hoursText(forecast.offPeakHours()) + "。";
            actions.add("可直接按计划游览，拍照与排队压力都较小");
        }

        List<String> reasons = new ArrayList<>();
        if (current > 0) {
            reasons.add("实时在园 " + current + " 人，当前承载率 " + round1(currentRate) + "%");
        }
        if (forecast.predictedPeak() > 0) {
            reasons.add("预测峰值 " + forecast.predictedPeak() + " 人（" + forecast.peakHour() + ":00 前后，承载率约 "
                    + forecast.peakCapacityRate() + "%）");
        }
        reasons.add("预测依据：" + forecast.basisText());
        if (forecast.caveats() != null && !forecast.caveats().isEmpty()) {
            reasons.add("已知偏差来源：" + String.join("；", forecast.caveats()));
        }

        return new Advice(spotId, spot.getSpotName(), date.toString(), current, round1(currentRate),
                forecast.predictedPeak(), forecast.peakCapacityRate(), forecast.peakHour(),
                forecast.offPeakHours(), level, headline, reasons, actions,
                alternatives(spotId, date));
    }

    /** 同日其它景区的承载压力，用于「先去别处再回来」的具体建议 */
    private List<Map<String, Object>> alternatives(Long excludeSpotId, LocalDate date) {
        List<Map<String, Object>> list = new ArrayList<>();
        for (ScenicSpot s : spotMapper.selectList(Wrappers.<ScenicSpot>lambdaQuery()
                .eq(ScenicSpot::getStatus, 1).orderByAsc(ScenicSpot::getId))) {
            if (s.getId().equals(excludeSpotId)) {
                continue;
            }
            try {
                TrafficForecastService.Forecast f = forecastService.forecast(s.getId(), date);
                if (f.predictedPeak() <= 0) {
                    continue;
                }
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("spotId", s.getId());
                row.put("spotName", s.getSpotName());
                row.put("peakRate", f.peakCapacityRate());
                row.put("peakHour", f.peakHour());
                list.add(row);
            } catch (Exception ignored) {
                // 无数据跳过
            }
        }
        list.sort(Comparator.comparingDouble(m -> ((Number) m.get("peakRate")).doubleValue()));
        return list.size() > 4 ? list.subList(0, 4) : list;
    }

    /* ================== 二、行程体检（冲突检测） ================== */

    /** 游客自排行程的一项 */
    public record PlanItem(Long spotId, String spotName, String date, Integer arriveHour, Integer stayHours) {
    }

    public record Conflict(String type, String level, String title, String detail, String suggestion) {
    }

    public record CheckResult(int score, String summary, List<Conflict> conflicts, List<String> suggestions) {
    }

    public CheckResult checkItinerary(List<PlanItem> items) {
        List<Conflict> conflicts = new ArrayList<>();
        List<String> suggestions = new ArrayList<>();
        if (items == null || items.isEmpty()) {
            return new CheckResult(100, "行程为空，先添加要去的点位。", conflicts,
                    List.of("至少添加两个点位，系统才能检查冲突"));
        }

        Map<Long, Attraction> attractions = new HashMap<>();
        Map<Long, ScenicSpot> spots = new HashMap<>();
        for (PlanItem item : items) {
            if (item.spotId() != null && !spots.containsKey(item.spotId())) {
                ScenicSpot s = spotMapper.selectById(item.spotId());
                if (s != null) {
                    spots.put(item.spotId(), s);
                    for (Attraction a : attractionMapper.selectList(Wrappers.<Attraction>lambdaQuery()
                            .eq(Attraction::getSpotId, item.spotId()).eq(Attraction::getStatus, 1))) {
                        attractions.put(a.getId(), a);
                    }
                }
            }
        }

        // 规则一：同一天时间重叠
        Map<String, List<PlanItem>> byDate = new LinkedHashMap<>();
        for (PlanItem item : items) {
            byDate.computeIfAbsent(item.date() == null ? "" : item.date(), k -> new ArrayList<>()).add(item);
        }
        int score = 100;
        for (Map.Entry<String, List<PlanItem>> e : byDate.entrySet()) {
            List<PlanItem> day = new ArrayList<>(e.getValue());
            day.sort(Comparator.comparingInt(i -> i.arriveHour() == null ? 0 : i.arriveHour()));
            for (int i = 1; i < day.size(); i++) {
                PlanItem prev = day.get(i - 1);
                PlanItem cur = day.get(i);
                int prevEnd = hour(prev) + stay(prev);
                int curStart = hour(cur);
                if (curStart < prevEnd) {
                    score -= 20;
                    conflicts.add(new Conflict("overlap", "warn", "时间重叠",
                            e.getKey() + " 的「" + name(prev) + "」预计 " + prevEnd + ":00 结束，"
                                    + "但「" + name(cur) + "」安排在 " + curStart + ":00 开始。",
                            "把「" + name(cur) + "」推迟到 " + prevEnd + ":00 之后，或压缩前一个点位的游览时长。"));
                }
                // 规则二：跨景区赶路时间不足
                if (prev.spotId() != null && cur.spotId() != null && !prev.spotId().equals(cur.spotId())) {
                    int need = transferMinutes(spots.get(prev.spotId()), spots.get(cur.spotId()));
                    int gap = (curStart - prevEnd) * 60;
                    if (gap >= 0 && gap < need) {
                        score -= 15;
                        conflicts.add(new Conflict("transfer", "warn", "跨景区赶路时间不足",
                                "从「" + name(prev) + "」到「" + name(cur) + "」约需 " + need
                                        + " 分钟车程，行程只留了 " + gap + " 分钟。",
                                "把两点位分散到两天，或预留至少 " + need + " 分钟的接驳时间。"));
                    }
                }
            }
            int dayStart = hour(day.get(0));
            int dayEnd = hour(day.get(day.size() - 1)) + stay(day.get(day.size() - 1));
            if (dayStart < 8) {
                score -= 10;
                conflicts.add(new Conflict("open", "info", "早于开放时间",
                        e.getKey() + " 最早的点位安排在 " + dayStart + ":00，景区一般 8:00 后开放。",
                        "把首个点位调整到 8:00 之后。"));
            }
            if (dayEnd > 18) {
                score -= 10;
                conflicts.add(new Conflict("close", "info", "晚于闭园时间",
                        e.getKey() + " 行程预计到 " + dayEnd + ":00 结束，超过多数景区 18:00 的闭园时间。",
                        "删减一个点位，或把其中一项移到次日。"));
            }
            if (dayEnd - dayStart > 10) {
                score -= 10;
                conflicts.add(new Conflict("too_long", "info", "单日行程过长",
                        e.getKey() + " 当天从 " + dayStart + ":00 到 " + dayEnd + ":00 共 " + (dayEnd - dayStart)
                                + " 小时，容易疲劳且来不及应对排队。",
                        "单日控制在 8 小时左右，把高爬升点位分散开。"));
            }
            // 规则三：高峰时段
            for (PlanItem item : day) {
                if (item.spotId() == null) {
                    continue;
                }
                try {
                    TrafficForecastService.Forecast f = forecastService.forecast(item.spotId(),
                            item.date() == null || item.date().isBlank() ? LocalDate.now() : LocalDate.parse(item.date()));
                    if (f.peakCapacityRate() >= 85 && hour(item) >= f.peakHour() - 1 && hour(item) <= f.peakHour() + 1) {
                        score -= 15;
                        conflicts.add(new Conflict("crowd", "danger", "高峰时段安排",
                                "「" + name(item) + "」预计 " + f.peakHour() + ":00 前后承载率达 "
                                        + f.peakCapacityRate() + "%，正好落在你安排的时段。",
                                "把该点位改到 " + hoursText(f.offPeakHours()) + " 等错峰时段，或先安排其它景区。"));
                    }
                } catch (Exception ignored) {
                    // 无预测数据
                }
            }
        }

        // 规则四：重复点位
        Map<String, Integer> seen = new HashMap<>();
        for (PlanItem item : items) {
            String key = (item.date() == null ? "" : item.date()) + "#" + name(item);
            seen.merge(key, 1, Integer::sum);
        }
        for (Map.Entry<String, Integer> e : seen.entrySet()) {
            if (e.getValue() > 1) {
                score -= 5;
                conflicts.add(new Conflict("duplicate", "info", "重复安排",
                        e.getKey().split("#")[1] + " 在同一天被安排了 " + e.getValue() + " 次。",
                        "合并为一次游览，把省下的时间留给其它点位。"));
            }
        }

        score = Math.max(0, Math.min(100, score));
        if (conflicts.isEmpty()) {
            suggestions.add("行程安排没有发现冲突，按计划出行即可；出行当天记得再看一次实时客流。");
        } else {
            suggestions.add("先解决标红的冲突，再按「先玩低承载景区、把热门景区放到错峰时段」的顺序微调。");
            suggestions.add("调整后可以再点一次「行程体检」，确认冲突清零。");
        }
        String summary = conflicts.isEmpty()
                ? "行程体检通过（健康度 " + score + " 分），没有发现时间或客流冲突。"
                : "行程体检发现 " + conflicts.size() + " 处需要调整的地方（健康度 " + score + " 分）。";
        return new CheckResult(score, summary, conflicts, suggestions);
    }

    private int transferMinutes(ScenicSpot a, ScenicSpot b) {
        if (a == null || b == null || a.getLongitude() == null || b.getLongitude() == null) {
            return 60;
        }
        double km = com.guilin.tourism.common.util.GeoUtils.distanceKm(
                a.getLatitude().doubleValue(), a.getLongitude().doubleValue(),
                b.getLatitude().doubleValue(), b.getLongitude().doubleValue());
        // 桂林景区之间以旅游大巴/自驾为主，按 45km/h 估算并留 10 分钟缓冲
        return (int) Math.round(km / 45 * 60) + 10;
    }

    /* ================== 三、画像驱动的个性化推荐 ================== */

    public record PersonaPlan(int personaCode, String personaName, String theme, String routeName,
                              List<String> itinerary, Integer totalHours, Integer totalCost,
                              String difference, List<String> highlights) {
    }

    public record Personalize(Long userId, String personaName, String personaTheme,
                              String portraitHint, List<String> tags, List<PersonaPlan> plans) {
    }

    /** 同一个景区，针对三类人群各出一套方案，并说明差异来自哪里 */
    public Personalize personalize(Long userId, Long spotId, LocalDate travelDate, boolean avoidCrowd) {
        ScenicSpot spot = spotMapper.selectById(spotId);
        if (spot == null) {
            throw new IllegalArgumentException("景区不存在：" + spotId);
        }
        LocalDate date = travelDate == null ? LocalDate.now().plusDays(1) : travelDate;
        com.guilin.tourism.service.profile.VisitorProfileService.PortraitBrief portrait =
                profileService.portraitBrief(userId);
        int mine = portrait == null ? PersonaType.NORMAL.getCode() : portrait.personaType();

        List<PersonaPlan> plans = new ArrayList<>();
        for (PersonaType type : List.of(PersonaType.FAMILY, PersonaType.ELDER, PersonaType.PHOTO)) {
            RoutePlanService.PlanOutcome outcome;
            try {
                outcome = routePlanService.plan(new RoutePlanService.PlanCommand(
                        userId, spotId, List.of(type.getCode()), 1.0, null, null,
                        null, null, null, date, 1, 20261003L + type.getCode(), null, avoidCrowd, null));
            } catch (Exception e) {
                continue;
            }
            if (outcome.plan().isEmpty() || outcome.plan().getSolutions().isEmpty()) {
                continue;
            }
            com.guilin.tourism.algorithm.model.RouteSolution solution = outcome.plan().getSolutions().get(0);
            List<String> itinerary = new ArrayList<>();
            for (com.guilin.tourism.algorithm.model.RoutePlanNode node : solution.getNodes()) {
                itinerary.add(node.getStartTime() + " " + node.getSpotName()
                        + "（约 " + (node.getStayMinutes() == null ? 0 : node.getStayMinutes()) + " 分钟）");
            }
            List<String> highlights = new ArrayList<>();
            for (RoutePlanService.ExplainItem item : outcome.insights()) {
                highlights.add(item.title() + "：" + item.detail());
            }
            String difference = type == PersonaType.FAMILY
                    ? "亲子方案优先把平缓步道、可按按钮的互动点位排在上午，单点游览时间较短，避免孩子疲劳。"
                    : type == PersonaType.ELDER
                    ? "银发方案压低总爬升与步行距离，中午安排较长的休息间隔，点位之间尽量用接驳。"
                    : "摄影方案把顺光时段排在清晨与傍晚，优先保留观景台与机位点位，中午安排机动时间。";
            plans.add(new PersonaPlan(type.getCode(), type.getLabel(), type.getTheme(),
                    solution.getName(), itinerary, solution.getTotalHours() == null ? 0
                    : (int) Math.round(solution.getTotalHours()), solution.getTotalCost(),
                    difference, highlights));
        }
        return new Personalize(userId,
                com.guilin.tourism.service.agent.AgentIntentResolver.personaName(mine),
                PersonaType.fromCode(mine).getTheme(),
                portrait == null ? "暂无该游客的历史画像，先按普通游客推荐；下单与浏览行为会逐步沉淀画像。"
                        : ("画像依据：近 " + portrait.visitCount() + " 次到访，人均消费 "
                            + portrait.avgAmount() + " 元，标签 " + String.join("、", portrait.tags())),
                portrait == null ? List.of() : portrait.tags(),
                plans);
    }

    /* ================== 工具 ================== */

    private static int hour(PlanItem item) {
        return item.arriveHour() == null ? 9 : item.arriveHour();
    }

    private static int stay(PlanItem item) {
        return item.stayHours() == null || item.stayHours() <= 0 ? 2 : item.stayHours();
    }

    private static String name(PlanItem item) {
        return item.spotName() == null ? ("景区 " + item.spotId()) : item.spotName();
    }

    private static String hoursText(List<Integer> hours) {
        if (hours == null || hours.isEmpty()) {
            return "全天各时段";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(3, hours.size()); i++) {
            if (i > 0) {
                sb.append("、");
            }
            sb.append(hours.get(i)).append(":00");
        }
        return sb.toString();
    }

    /**
     * 找一个「高峰之后」的错峰时段作为返回时间。
     * 上午的 8~9 点虽然也宽松，但那是刚开园，不构成「先去别处再回来」的建议。
     */
    private static Integer resumeHour(int peakHour, List<Integer> offPeak) {
        if (offPeak == null || offPeak.isEmpty()) {
            return null;
        }
        Integer best = null;
        for (Integer h : offPeak) {
            if (h != null && h > peakHour && (best == null || h < best)) {
                best = h;
            }
        }
        if (best != null) {
            return best;
        }
        return offPeak.get(offPeak.size() - 1);
    }

    private static double round1(double v) {
        return Math.round(v * 10) / 10.0;
    }

    /** 供其它服务复用：把 LocalTime 转成 8~18 的整数小时 */
    static int hourOf(LocalTime time) {
        return time == null ? 9 : time.getHour();
    }
}
