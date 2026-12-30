package com.guilin.tourism.service.insight;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.guilin.tourism.domain.entity.content.ScenicSpot;
import com.guilin.tourism.domain.entity.merchant.Product;
import com.guilin.tourism.domain.entity.trade.BizOrder;
import com.guilin.tourism.domain.mapper.content.ScenicSpotMapper;
import com.guilin.tourism.domain.mapper.merchant.ProductMapper;
import com.guilin.tourism.domain.mapper.trade.BizOrderMapper;
import com.guilin.tourism.domain.mapper.traffic.TrafficFlowStatMapper;
import com.guilin.tourism.domain.entity.traffic.TrafficFlowStat;
import com.guilin.tourism.service.dashboard.DashboardService;
import com.guilin.tourism.service.traffic.TrafficStatService;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 主动洞察服务：让系统「找人」，而不是「等人查」。
 *
 * <p>分工原则很重要，也是答辩最该讲清的一点：</p>
 * <ul>
 *   <li><b>规则引擎负责找事实</b>：环比、承载率、库存周转、退款异常等都由确定性规则算出，
 *       每个结论都能追溯到具体数字与口径；</li>
 *   <li><b>大模型负责说人话</b>：把事实组织成一段管理者看得懂的简报，并在可用时润色表达。</li>
 * </ul>
 *
 * <p>这样既不会让模型编数字（数字全部来自规则），也不会因为没配模型就失去智能。</p>
 */
@Service
public class InsightService {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(InsightService.class);

    /** 洞察条目：事实 + 建议动作 */
    public record Insight(String code, String level, String category, String title, String detail,
                          String metric, Map<String, Object> action) {
    }

    /** 简报：一段总结 + 若干条目 */
    public record Briefing(LocalDate statDate, String summary, String provider,
                           int dangerCount, int warnCount, List<Insight> items) {
    }

    /** 承载率预警阈值：与平台配置 traffic.warn_rate 的默认值保持一致 */
    private static final double WARN_RATE = 60.0;
    private static final double DANGER_RATE = 85.0;
    /** 库存低于该值且最近动销较好时，提示补货 */
    private static final int LOW_STOCK = 50;

    private final DashboardService dashboardService;
    private final TrafficStatService trafficStatService;
    private final TrafficFlowStatMapper flowStatMapper;
    private final ScenicSpotMapper spotMapper;
    private final ProductMapper productMapper;
    private final BizOrderMapper orderMapper;
    private final com.guilin.tourism.service.manage.OrderAnalyticsService orderAnalyticsService;

    public InsightService(DashboardService dashboardService, TrafficStatService trafficStatService,
                          TrafficFlowStatMapper flowStatMapper, ScenicSpotMapper spotMapper,
                          ProductMapper productMapper, BizOrderMapper orderMapper,
                          com.guilin.tourism.service.manage.OrderAnalyticsService orderAnalyticsService) {
        this.dashboardService = dashboardService;
        this.trafficStatService = trafficStatService;
        this.flowStatMapper = flowStatMapper;
        this.spotMapper = spotMapper;
        this.productMapper = productMapper;
        this.orderMapper = orderMapper;
        this.orderAnalyticsService = orderAnalyticsService;
    }

    /**
     * 订单经营洞察：本月订单与上月同期比较，给出「发生了什么 → 为什么 → 建议做什么」。
     *
     * <p>与订单工具共用同一套口径与分析服务，管理端看到的数字和问智能体得到的数字完全一致。</p>
     */
    private void collectOrderTrend(List<Insight> items) {
        com.guilin.tourism.service.manage.OrderAnalyticsService.Analysis a =
                orderAnalyticsService.analyze(com.guilin.tourism.service.manage.OrderAnalyticsService.RangeType.MONTH);
        if (a.orders() == 0 && a.prevOrders() == 0) {
            return;
        }
        String level = "info";
        StringBuilder detail = new StringBuilder();
        detail.append("本月（").append(a.periodText()).append("）订单 ").append(a.orders())
                .append(" 笔、成交额 ").append(a.amount().toPlainString()).append(" 元，客单价 ")
                .append(a.avgTicket().toPlainString()).append(" 元。");
        if (a.ordersDelta() != null) {
            double d = a.ordersDelta();
            if (d <= -15 || d >= 25) {
                level = "warn";
            }
            detail.append("较上月同期订单量 ").append(d >= 0 ? "+" : "").append(d).append("%，成交额 ")
                    .append(a.amountDelta() == null ? "—" : ((a.amountDelta() >= 0 ? "+" : "") + a.amountDelta()))
                    .append("%。");
        }
        if (a.causes() != null && !a.causes().isEmpty()) {
            detail.append("原因：").append(a.causes().get(0));
        }
        if (a.suggestions() != null && !a.suggestions().isEmpty()) {
            detail.append("建议：").append(a.suggestions().get(0));
        }
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "ask-agent");
        action.put("code", "order.stats");
        action.put("label", "问智能体看订单变化明细");
        action.put("params", Map.of("question", "本月订单情况怎么样？"));
        items.add(new Insight("order.trend", level, "订单",
                "本月订单 " + a.orders() + " 笔"
                        + (a.ordersDelta() == null ? "" : "（环比 " + (a.ordersDelta() >= 0 ? "+" : "") + a.ordersDelta() + "%）"),
                detail.toString(), a.orders() + " 笔", action));
    }

    /* ================== 事实采集 ================== */

    /** 按规则收集所有洞察，按严重程度排序 */
    public List<Insight> collect() {
        List<Insight> items = new ArrayList<>();
        DashboardService.DashboardOverview overview;
        try {
            overview = dashboardService.overview();
        } catch (Exception e) {
            return items;
        }

        safeRun(items, () -> collectTrafficTrend(items, overview));
        safeRun(items, () -> collectCrowdAlert(items, overview));
        safeRun(items, () -> collectForecast(items));
        safeRun(items, () -> collectStockRisk(items));
        safeRun(items, () -> collectRefundRisk(items));
        safeRun(items, () -> collectBacklog(items, overview));
        safeRun(items, () -> collectFarmerContribution(items, overview));
        safeRun(items, () -> collectSameUserRefund(items));
        safeRun(items, () -> collectDeviceHealth(items, overview));
        safeRun(items, () -> collectSlowMoving(items));
        safeRun(items, () -> collectOrderTrend(items));

        items.sort(Comparator.comparingInt(i -> levelWeight(i.level())));
        return items;
    }

    private int levelWeight(String level) {
        return switch (level) {
            case "danger" -> 0;
            case "warn" -> 1;
            default -> 2;
        };
    }

    /** 单条规则失败不影响其它规则，但会记录日志便于排查 */
    private void safeRun(List<Insight> items, Runnable rule) {
        try {
            rule.run();
        } catch (Exception e) {
            log.warn("[insight] 规则执行失败，已跳过：{}", e.toString());
        }
    }

    /** 规则一：今日客流与上周同日环比 */
    private void collectTrafficTrend(List<Insight> items, DashboardService.DashboardOverview overview) {
        LocalDate today = LocalDate.now();
        int todayIn = sumInCount(today);
        int lastWeek = sumInCount(today.minusWeeks(1));
        if (todayIn <= 0 && lastWeek <= 0) {
            return;
        }
        String metric;
        String level = "info";
        String detail;
        if (lastWeek > 0) {
            double delta = (todayIn - lastWeek) * 100.0 / lastWeek;
            metric = String.format("%+.1f%%", delta);
            if (delta <= -25) {
                level = "warn";
            } else if (delta >= 30) {
                level = "warn";
            }
            detail = "今日累计入园 " + todayIn + " 人次，上周同日 " + lastWeek + " 人次，环比 "
                    + String.format("%+.1f%%", delta) + "。";
            if (delta >= 30) {
                detail += "增长明显，建议提前确认接驳运力与保洁排班。";
            } else if (delta <= -25) {
                detail += "降幅较大，可检查是否有设备离线或统计断档。";
            }
        } else {
            metric = todayIn + " 人";
            detail = "今日累计入园 " + todayIn + " 人次（上周同日无数据，暂不计算环比）。";
        }
        items.add(new Insight("traffic.trend", level, "客流",
                "今日入园 " + todayIn + " 人次", detail, metric, null));
    }

    /** 规则二：承载率最高的景区是否接近或超过阈值 */
    private void collectCrowdAlert(List<Insight> items, DashboardService.DashboardOverview overview) {
        List<ScenicSpot> spots = spotMapper.selectList(Wrappers.<ScenicSpot>lambdaQuery()
                .eq(ScenicSpot::getStatus, 1));
        TrafficStatService.Realtime busiest = null;
        for (ScenicSpot spot : spots) {
            try {
                TrafficStatService.Realtime realtime = trafficStatService.realtime(spot.getId());
                if (busiest == null || realtime.capacityRate() > busiest.capacityRate()) {
                    busiest = realtime;
                }
            } catch (Exception ignored) {
                // 该景区暂无上报数据
            }
        }
        if (busiest == null) {
            return;
        }
        double rate = busiest.capacityRate();
        if (rate < WARN_RATE) {
            items.add(new Insight("crowd.normal", "info", "客流",
                    busiest.spotName() + " 客流宽松",
                    busiest.spotName() + " 当前在园 " + busiest.currentCount() + " 人，承载率 "
                            + rate + "%，适合游览。", rate + "%", null));
            return;
        }
        String level = rate >= DANGER_RATE ? "danger" : "warn";
        String advice = rate >= DANGER_RATE
                ? "已接近上限，建议立即发布限流公告并疏导至周边景区。"
                : "客流偏多，建议提醒游客错峰，或提前准备限流预案。";
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "quick-action");
        action.put("code", "notice.publish");
        action.put("label", rate >= DANGER_RATE ? "一键发布限流公告" : "一键发布错峰提示");
        action.put("params", Map.of(
                "title", busiest.spotName() + " 客流提示：当前承载率 " + rate + "%",
                "spotId", busiest.spotId()));
        items.add(new Insight("crowd.alert", level, "客流",
                busiest.spotName() + " 承载率 " + rate + "%",
                busiest.spotName() + " 当前在园 " + busiest.currentCount() + "/" + busiest.maxCapacity()
                        + " 人，承载率 " + rate + "%。" + advice, rate + "%", action));
    }

    /**
     * 规则三：客流预期（可解释的轻量预测）。
     *
     * <p>优先取「上周同星期几」的峰值作为基准；若该日无数据，则退化为近 7 天均值。
     * 每条预测都写明基准日期与口径，避免出现无法解释的黑盒数字。</p>
     */
    private void collectForecast(List<Insight> items) {
        LocalDate today = LocalDate.now();
        DayOfWeek dow = today.getDayOfWeek();
        List<ScenicSpot> spots = spotMapper.selectList(Wrappers.<ScenicSpot>lambdaQuery()
                .eq(ScenicSpot::getStatus, 1).orderByAsc(ScenicSpot::getId));
        if (spots.isEmpty()) {
            return;
        }

        ScenicSpot target = null;
        int basisPeak = 0;
        String basisText = null;
        int weekDays = 0;

        for (ScenicSpot spot : spots) {
            List<TrafficStatService.DailyTraffic> week;
            try {
                week = trafficStatService.history(spot.getId(), today.minusDays(7), today.minusDays(1));
            } catch (Exception e) {
                // 该景区没有历史数据时跳过，不影响其它景区
                continue;
            }
            if (week == null || week.isEmpty()) {
                continue;
            }
            // 1) 同星期几优先：可解释性最强
            TrafficStatService.DailyTraffic sameDow = week.stream()
                    .filter(d -> d.statDate() != null && d.statDate().getDayOfWeek() == dow)
                    .findFirst().orElse(null);
            int peak;
            String text;
            if (sameDow != null && sameDow.peakCount() > 0) {
                peak = sameDow.peakCount();
                text = "上周" + dowText(dow) + "（" + sameDow.statDate() + "）";
            } else {
                // 2) 退化：近 7 天均值，保证一定有输出
                peak = (int) Math.round(week.stream()
                        .mapToInt(TrafficStatService.DailyTraffic::peakCount).average().orElse(0));
                text = "近 " + week.size() + " 天平均";
            }
            if (peak > basisPeak) {
                basisPeak = peak;
                target = spot;
                basisText = text;
                weekDays = week.size();
            }
        }
        log.info("[insight] 客流预测规则：候选景区 {}，基准峰值 {}，基准口径 {}，窗口天数 {}",
                target == null ? "无" : target.getSpotName(), basisPeak, basisText, weekDays);
        if (target == null || basisPeak <= 0) {
            return;
        }

        int maxCapacity = target.getMaxCapacity() == null ? 0 : target.getMaxCapacity();
        double rate = maxCapacity > 0 ? basisPeak * 100.0 / maxCapacity : 0;
        String detail = "依据：" + basisText + "，" + target.getSpotName() + " 峰值在园 " + basisPeak
                + " 人（近 " + weekDays + " 天口径），据此预计今日同量级；\n"
                + "若承载率超过 " + Math.round(DANGER_RATE) + "% 将触发限流建议。"
                + "算法口径：周内模式法（同星期几优先，缺失时取近 7 天均值），未含天气与节假日修正。";
        Map<String, Object> action = null;
        if (rate >= WARN_RATE) {
            action = new LinkedHashMap<>();
            action.put("type", "quick-action");
            action.put("code", "notice.publish");
            action.put("label", "提前发布客流提示");
            action.put("params", Map.of(
                    "title", target.getSpotName() + " 今日客流预计偏高，请错峰出行",
                    "spotId", target.getId()));
        }
        items.add(new Insight("traffic.forecast", rate >= DANGER_RATE ? "warn" : "info", "预测",
                target.getSpotName() + " 今日峰值预计约 " + basisPeak + " 人",
                detail, String.format("%.1f%%", rate), action));
    }

    /** 规则四：热销但库存告急 */
    private void collectStockRisk(List<Insight> items) {
        List<Product> products = productMapper.selectList(Wrappers.<Product>lambdaQuery()
                .eq(Product::getAuditStatus, 1)
                .orderByDesc(Product::getSoldCount)
                .last("LIMIT 10"));
        for (Product p : products) {
            int stock = p.getStock() == null ? 0 : p.getStock();
            int sold = p.getSoldCount() == null ? 0 : p.getSoldCount();
            if (sold > 0 && stock <= LOW_STOCK) {
                items.add(new Insight("stock.low", "warn", "助农",
                        "「" + p.getProductName() + "」需要补货",
                        "该商品已售 " + sold + " 件，当前库存仅 " + stock + " 件。"
                                + "建议在农户端提醒补货，避免下单后无法履约。",
                        stock + " 件", null));
                return;
            }
        }
    }

    /** 规则五：退款异常提示 */
    private void collectRefundRisk(List<Insight> items) {
        LocalDateTime start = LocalDate.now().atStartOfDay();
        List<BizOrder> refunds = orderMapper.selectList(Wrappers.<BizOrder>lambdaQuery()
                .ge(BizOrder::getCreatedAt, start)
                .isNotNull(BizOrder::getRefundStatus)
                .ne(BizOrder::getRefundStatus, 0));
        if (refunds.isEmpty()) {
            return;
        }
        long sameUser = refunds.stream().map(BizOrder::getUserId).filter(java.util.Objects::nonNull)
                .distinct().count();
        items.add(new Insight("order.refund", refunds.size() >= 3 ? "warn" : "info", "订单",
                "今日退款申请 " + refunds.size() + " 笔",
                "涉及 " + sameUser + " 个账号，建议核查是否存在集中退款或服务问题；"
                        + "退款审核在「订单交易管理」处理。", refunds.size() + " 笔", null));
    }

    /** 规则六：待办积压 */
    private void collectBacklog(List<Insight> items, DashboardService.DashboardOverview overview) {
        long pending = overview.pendingApply() + overview.pendingProducts() + overview.refundingOrders();
        if (pending <= 0) {
            return;
        }
        List<String> parts = new ArrayList<>();
        if (overview.pendingApply() > 0) {
            parts.add("入驻申请 " + overview.pendingApply() + " 条");
        }
        if (overview.pendingProducts() > 0) {
            parts.add("商品待审核 " + overview.pendingProducts() + " 条");
        }
        if (overview.refundingOrders() > 0) {
            parts.add("退款待处理 " + overview.refundingOrders() + " 笔");
        }
        items.add(new Insight("todo.backlog", "info", "待办",
                "有 " + pending + " 项待处理", String.join("、", parts) + "。建议优先处理退款，避免影响游客体验。",
                pending + " 项", null));
    }

    /** 规则七：助农贡献度 */
    private void collectFarmerContribution(List<Insight> items, DashboardService.DashboardOverview overview) {
        if (overview.todayOrders() <= 0) {
            return;
        }
        double ratio = overview.farmerOrders() * 100.0 / overview.todayOrders();
        String detail = "今日助农订单 " + overview.farmerOrders() + " 笔，占全部订单 "
                + BigDecimal.valueOf(ratio).setScale(1, RoundingMode.HALF_UP) + "%；"
                + "助农销售额 ¥" + overview.farmerAmount() + "。平台按 10% 收取分成，其余直达农户。";
        items.add(new Insight("farmer.ratio", "info", "助农",
                "助农订单占比 " + BigDecimal.valueOf(ratio).setScale(1, RoundingMode.HALF_UP) + "%",
                detail, "¥" + overview.farmerAmount(), null));
    }

    /** 规则八：同一账号短时间内多次退款（可能是套现、恶意退款或服务问题） */
    private void collectSameUserRefund(List<Insight> items) {
        LocalDateTime start = LocalDate.now().atStartOfDay();
        List<BizOrder> refunds = orderMapper.selectList(Wrappers.<BizOrder>lambdaQuery()
                .ge(BizOrder::getCreatedAt, start)
                .isNotNull(BizOrder::getRefundStatus)
                .ne(BizOrder::getRefundStatus, 0));
        if (refunds.size() < 2) {
            return;
        }
        Map<Long, Long> byUser = refunds.stream()
                .filter(o -> o.getUserId() != null)
                .collect(java.util.stream.Collectors.groupingBy(BizOrder::getUserId,
                        java.util.stream.Collectors.counting()));
        Long worstUser = null;
        long worstCount = 0;
        for (Map.Entry<Long, Long> e : byUser.entrySet()) {
            if (e.getValue() > worstCount) {
                worstCount = e.getValue();
                worstUser = e.getKey();
            }
        }
        if (worstUser == null || worstCount < 2) {
            return;
        }
        // 账号做脱敏展示，避免在简报里暴露完整用户编号
        String masked = "用户" + String.valueOf(worstUser).replaceAll(".(?=.)", "*");
        items.add(new Insight("order.refund.user", "warn", "风控",
                "账号 " + masked + " 今日退款 " + worstCount + " 笔",
                "同一账号在 24 小时内多次申请退款，建议核查是否存在重复下单、行程变更或异常退款行为；"
                        + "可在「订单交易管理 → 退款处理」逐笔查看。",
                worstCount + " 笔", null));
    }

    /** 规则九：设备在线率偏低，提示客流统计可能不完整 */
    private void collectDeviceHealth(List<Insight> items, DashboardService.DashboardOverview overview) {
        if (overview.deviceTotal() <= 0) {
            return;
        }
        double rate = overview.deviceOnlineRate();
        if (rate >= 80) {
            return;
        }
        items.add(new Insight("device.offline", "warn", "设备",
                "设备在线率 " + rate + "%",
                "共 " + overview.deviceTotal() + " 台采集设备，在线 " + overview.deviceOnline()
                        + " 台。设备离线会导致客流统计偏低，建议先排查网络与供电，"
                        + "恢复后设备会自动补传缓存数据。",
                String.format("%.1f%%", rate), null));
    }

    /** 规则十：上架后长期零动销的商品（占着货架但没人买） */
    private void collectSlowMoving(List<Insight> items) {
        List<Product> products = productMapper.selectList(Wrappers.<Product>lambdaQuery()
                .eq(Product::getAuditStatus, 1)
                .eq(Product::getStatus, 1)
                .and(w -> w.isNull(Product::getSoldCount).or().eq(Product::getSoldCount, 0))
                .last("LIMIT 20"));
        if (products.size() < 3) {
            return;
        }
        List<String> names = products.stream().limit(3).map(Product::getProductName).toList();
        items.add(new Insight("product.slow", "info", "助农",
                "有 " + products.size() + " 件商品上架后零动销",
                "包括「" + String.join("」「", names) + "」等。建议在首页「助农好物」位或小程序弹窗中做一次推荐，"
                        + "也可以让农户补充实拍图与产地故事提升转化。",
                products.size() + " 件", null));
    }

    /* ================== 取数工具 ================== */

    private int sumInCount(LocalDate date) {
        // 注意口径：traffic_flow_stat 里每个 spot 每小时都有一行，in_count 是「当日累计入园」的
        // 快照值，不是当小时的增量。因此这里不能把当天所有行直接相加（那会把 10 点、11 点……
        // 的累计值全部叠加，得出一个量级明显偏大的数字），而应取每个景区当日的最大值再求和，
        // 与仪表盘 KPI（DashboardService → sumDailyInCount）保持同一口径。
        Integer total = flowStatMapper.sumDailyInCount(date);
        return total == null ? 0 : total;
    }

    private String dowText(DayOfWeek dow) {
        return switch (dow) {
            case MONDAY -> "周一";
            case TUESDAY -> "周二";
            case WEDNESDAY -> "周三";
            case THURSDAY -> "周四";
            case FRIDAY -> "周五";
            case SATURDAY -> "周六";
            case SUNDAY -> "周日";
        };
    }
}
