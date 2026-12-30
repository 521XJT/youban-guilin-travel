package com.guilin.tourism.service.manage;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.guilin.tourism.domain.entity.content.ScenicSpot;
import com.guilin.tourism.domain.entity.trade.BizOrder;
import com.guilin.tourism.domain.mapper.content.ScenicSpotMapper;
import com.guilin.tourism.domain.mapper.trade.BizOrderMapper;
import com.guilin.tourism.domain.mapper.traffic.TrafficFlowStatMapper;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 订单经营分析：把「订单统计」从一堆数字升级成管理者能用的经营判断。
 *
 * <p>回答四件事：</p>
 * <ol>
 *   <li><b>口径说清楚</b>：本月指自然月（1 日到今天），与「近 30 天」不是一个东西，
 *       每个结论都带起止日期，避免口径含糊；</li>
 *   <li><b>变化有多大</b>：与「上月同期 / 上一等长周期」做环比，给出增减额与百分比；</li>
 *   <li><b>变化在哪里</b>：按景区、按日拆解，指出增量主要来自哪个景区、集中在哪几天；</li>
 *   <li><b>为什么、怎么办</b>：用订单环比与同景区客流环比交叉判断是「需求变化」还是
 *       「转化变化」，再给出可执行的运营建议。</li>
 * </ol>
 *
 * <p>所有结论都由规则引擎计算，数字可追溯到具体口径；不做任何无依据的推断。</p>
 */
@Service
public class OrderAnalyticsService {

    private static final DateTimeFormatter MD = DateTimeFormatter.ofPattern("MM-dd");
    private static final DateTimeFormatter YMD = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    /** 统计口径：自然月 / 上月 / 近 7 天 / 近 30 天 / 本周 / 今天 / 昨天 */
    public enum RangeType {
        MONTH("本月"),
        LAST_MONTH("上月"),
        LAST_7("近 7 天"),
        LAST_30("近 30 天"),
        WEEK("本周"),
        TODAY("今天"),
        YESTERDAY("昨天");

        private final String label;

        RangeType(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    /** 时间窗口，to 为闭区间末日 */
    public record Window(String label, LocalDate from, LocalDate to) {
        LocalDateTime fromTs() {
            return from.atStartOfDay();
        }

        LocalDateTime toTs() {
            return to.plusDays(1).atStartOfDay();
        }

        int days() {
            return (int) (to.toEpochDay() - from.toEpochDay() + 1);
        }

        String text() {
            return from.format(YMD) + " ~ " + to.format(YMD) + "（共 " + days() + " 天）";
        }
    }

    /** 单个景区的订单与变化 */
    public record SpotChange(String spotName, long orders, BigDecimal amount,
                             long prevOrders, long deltaOrders, Double deltaPct) {
    }

    /** 逐日订单 */
    public record DailyPoint(LocalDate date, long orders, BigDecimal amount) {
    }

    /** 经营分析结果 */
    public record Analysis(String rangeLabel, String periodText, String compareText,
                           long orders, BigDecimal amount, BigDecimal avgTicket, BigDecimal commission,
                           long farmerOrders, double farmerRatio,
                           long unpaid, long refunded, double refundRate,
                           long prevOrders, BigDecimal prevAmount,
                           Double ordersDelta, Double amountDelta,
                           long traffic, long prevTraffic, Double trafficDelta,
                           List<SpotChange> spotChanges, List<DailyPoint> daily,
                           List<String> findings, List<String> causes, List<String> suggestions) {
    }

    private final BizOrderMapper orderMapper;
    private final ScenicSpotMapper spotMapper;
    private final TrafficFlowStatMapper flowStatMapper;

    public OrderAnalyticsService(BizOrderMapper orderMapper, ScenicSpotMapper spotMapper,
                                 TrafficFlowStatMapper flowStatMapper) {
        this.orderMapper = orderMapper;
        this.spotMapper = spotMapper;
        this.flowStatMapper = flowStatMapper;
    }

    /* ===================== 口径解析 ===================== */

    /** 把口径解析成「统计窗口 + 对比窗口」 */
    public List<Window> windows(RangeType type) {
        LocalDate today = LocalDate.now();
        return windows(type, today);
    }

    public List<Window> windows(RangeType type, LocalDate today) {
        LocalDate from;
        LocalDate to = today;
        switch (type) {
            case MONTH -> from = today.withDayOfMonth(1);
            case LAST_MONTH -> {
                LocalDate firstOfThisMonth = today.withDayOfMonth(1);
                from = firstOfThisMonth.minusMonths(1);
                to = firstOfThisMonth.minusDays(1);
            }
            case WEEK -> from = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            case TODAY -> from = today;
            case YESTERDAY -> {
                from = today.minusDays(1);
                to = today.minusDays(1);
            }
            case LAST_7 -> from = today.minusDays(6);
            default -> from = today.minusDays(29);
        }
        Window current = new Window(type.label(), from, to);

        // 对比窗口：自然月对「上月同期」，其余对「上一个等长周期」
        Window previous;
        if (type == RangeType.MONTH) {
            LocalDate prevFrom = from.minusMonths(1);
            LocalDate prevTo = prevFrom.plusDays(current.days() - 1L);
            LocalDate lastDayOfPrevMonth = from.minusDays(1);
            if (prevTo.isAfter(lastDayOfPrevMonth)) {
                prevTo = lastDayOfPrevMonth;
            }
            previous = new Window("上月同期", prevFrom, prevTo);
        } else if (type == RangeType.LAST_MONTH) {
            LocalDate prevFrom = from.minusMonths(1);
            LocalDate prevTo = to.minusMonths(1);
            previous = new Window("上上月", prevFrom, prevTo);
        } else {
            int days = current.days();
            previous = new Window("上一周期", to.minusDays(days * 2L - 1), to.minusDays(days));
        }
        return List.of(current, previous);
    }

    public static RangeType parse(String code) {
        if (code == null || code.isBlank()) {
            return RangeType.MONTH;
        }
        try {
            return RangeType.valueOf(code.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return RangeType.MONTH;
        }
    }

    /* ===================== 分析主体 ===================== */

    public Analysis analyze(RangeType type) {
        return analyze(type, null);
    }

    /**
     * 带数据范围的经营分析。
     *
     * <p>{@code spotIdFilter} 不为空时，只统计该景区——景区管理员登录后走的就是这条路径，
     * 避免"打开别人的角色能看到全平台数据"这类越权。</p>
     */
    public Analysis analyze(RangeType type, Long spotIdFilter) {
        List<Window> ws = windows(type);
        Window cur = ws.get(0);
        Window prev = ws.get(1);

        List<BizOrder> curOrders = ordersIn(cur, spotIdFilter);
        List<BizOrder> prevOrders = ordersIn(prev, spotIdFilter);

        Map<Long, String> spotNames = spotNameMap();
        long traffic = trafficIn(cur, spotIdFilter);
        long prevTraffic = trafficIn(prev, spotIdFilter);
        Map<Long, Long> spotTraffic = spotIdFilter == null ? trafficBySpot(cur) : Map.of();
        Map<Long, Long> prevSpotTraffic = spotIdFilter == null ? trafficBySpot(prev) : Map.of();

        BigDecimal amount = sumAmount(curOrders);
        BigDecimal commission = sumCommission(curOrders);
        long farmer = curOrders.stream().filter(OrderAnalyticsService::isFarmer).count();
        long unpaid = curOrders.stream().filter(o -> o.getPayStatus() != null && o.getPayStatus() == 0).count();
        long refunded = curOrders.stream().filter(o -> o.getRefundStatus() != null && o.getRefundStatus() == 2).count();
        BigDecimal prevAmount = sumAmount(prevOrders);

        Double ordersDelta = pct(curOrders.size(), prevOrders.size());
        Double amountDelta = pct(amount, prevAmount);
        Double trafficDelta = pct(traffic, prevTraffic);

        List<SpotChange> spotChanges = spotChanges(curOrders, prevOrders, spotNames);
        List<DailyPoint> daily = dailyPoints(curOrders);

        List<String> findings = new ArrayList<>();
        List<String> causes = new ArrayList<>();
        List<String> suggestions = new ArrayList<>();

        if (spotIdFilter != null) {
            findings.add("数据范围：仅本景区（" + spotNames.getOrDefault(spotIdFilter, "ID " + spotIdFilter)
                    + "），已按登录人数据范围强制过滤，不含其它景区数据。");
        }
        findings.add("口径：" + cur.label() + " = " + cur.text()
                + "；对比 " + prev.label() + " = " + prev.text() + "。");
        findings.add("规模：" + cur.label() + "订单 " + curOrders.size() + " 笔、成交额 "
                + money(amount) + " 元、客单价 " + money(avgTicket(amount, curOrders.size()))
                + " 元、平台佣金 " + money(commission) + " 元。");
        if (ordersDelta != null) {
            findings.add("变化：订单量较" + prev.label() + "（" + prevOrders.size() + " 笔）"
                    + signed(ordersDelta) + "，成交额（" + money(prevAmount) + " 元）" + signed(amountDelta) + "。");
        }
        if (!spotChanges.isEmpty()) {
            SpotChange top = spotChanges.get(0);
            long totalDelta = spotChanges.stream().mapToLong(SpotChange::deltaOrders).sum();
            if (top.deltaOrders() != 0) {
                String share = totalDelta == 0 ? "—"
                        : Math.round(Math.abs(top.deltaOrders()) * 100.0 / Math.max(1, Math.abs(totalDelta))) + "%";
                findings.add("结构：变化主要集中在「" + top.spotName() + "」（" + cur.label() + " "
                        + top.orders() + " 笔 vs " + prev.label() + " " + top.prevOrders() + " 笔，"
                        + (top.deltaOrders() >= 0 ? "增加 " : "减少 ") + Math.abs(top.deltaOrders())
                        + " 笔，占全部变化量的 " + share + "）。");
            }
        }
        if (traffic > 0) {
            findings.add("客流对照：" + cur.label() + "累计入园 " + traffic + " 人次，"
                    + prev.label() + " " + prevTraffic + " 人次"
                    + (trafficDelta == null ? "。" : "，环比" + signed(trafficDelta) + "。"));
        }

        // —— 归因：需求侧变化 还是 转化侧变化 ——
        if (ordersDelta != null && trafficDelta != null) {
            if (ordersDelta >= 10 && trafficDelta >= 0) {
                causes.add("订单增长与客流增长同向（客流 " + signed(trafficDelta) + "），属于需求带动，增长是可持续的。");
            } else if (ordersDelta <= -10 && trafficDelta <= 0) {
                causes.add("订单与客流同步回落（客流 " + signed(trafficDelta) + "），属于需求侧波动，"
                        + "而非平台运营问题；重点应放在平峰期的引流。");
            } else if (ordersDelta < 0 && trafficDelta > 3) {
                causes.add("客流 " + signed(trafficDelta) + " 但订单 " + signed(ordersDelta)
                        + "，说明到访转化率在下降：可能是票务/住宿库存不足、价格上调或下单链路变长。");
            } else if (ordersDelta > 0 && trafficDelta < -3) {
                causes.add("客流 " + signed(trafficDelta) + " 而订单 " + signed(ordersDelta)
                        + "，说明客单价或转化率提升（如线上套餐、助农礼包带动），属于运营改善。");
            }
        }
        if (!spotChanges.isEmpty()) {
            SpotChange top = spotChanges.get(0);
            Long spotId = topSpotId(curOrders, spotNames, top.spotName());
            Long st = spotId == null ? null : spotTraffic.get(spotId);
            Long pst = spotId == null ? null : prevSpotTraffic.get(spotId);
            Double spotTrafficDelta = (st == null || pst == null) ? null : pct(st, pst);
            if (spotTrafficDelta != null) {
                causes.add("「" + top.spotName() + "」客流环比" + signed(spotTrafficDelta)
                        + "，订单环比" + (top.deltaPct() == null ? "—" : signed(top.deltaPct()))
                        + "，两者关系可作为该景区供需匹配度的直接证据。");
            }
        }
        if (refunded > 0) {
            double rate = refunded * 100.0 / Math.max(1, curOrders.size());
            if (rate >= 10) {
                causes.add("退款单占比 " + round1(rate) + "%（" + refunded + " 笔），需要核查退款原因是否集中在行程变更或商品描述不符。");
            }
        }
        if (unpaid > 0) {
            double rate = unpaid * 100.0 / Math.max(1, curOrders.size());
            if (rate >= 25) {
                causes.add("待付款订单占比 " + round1(rate) + "%（" + unpaid + " 笔），下单后流失偏多。");
            }
        }

        // —— 建议措施 ——
        if (!spotChanges.isEmpty()) {
            SpotChange top = spotChanges.get(0);
            if (top.deltaOrders() > 0) {
                suggestions.add("对「" + top.spotName() + "」增加票务与接驳供给，并把该景区的助农商品与套票放到小程序首页优先展示"
                        + "（增量已集中在这里，缺货会直接损失成交）。");
                suggestions.add("在该景区临近的承载率预警时段（预计峰值时段）提前推送错峰提示，避免高承载影响体验后带来退款。");
            } else if (top.deltaOrders() < 0) {
                suggestions.add("排查「" + top.spotName() + "」的可售库存与价格：先确认是否缺货或价格变动，再决定是否用限时优惠拉动。");
            }
        }
        if (ordersDelta != null && ordersDelta <= -10 && trafficDelta != null && trafficDelta > 0) {
            suggestions.add("发起一次「到访未下单」召回：对当月入园但未下单的游客推送客房/门票券，把客流转化为成交。");
        }
        if (curOrders.size() > 0) {
            double farmerRatio = farmer * 100.0 / curOrders.size();
            if (farmerRatio < 20) {
                suggestions.add("助农订单占比 " + round1(farmerRatio) + "%，建议把农户直供商品纳入景区套票或满减门槛，提高助农成交占比。");
            }
        }
        if (refunded > 0 && refunded * 100.0 / Math.max(1, curOrders.size()) >= 10) {
            suggestions.add("对退款订单做原因归类（行程变更 / 天气 / 商品描述），把高频原因回写到商品详情与出行提醒中。");
        }
        if (daily.size() >= 4) {
            DailyPoint best = daily.stream().max(Comparator.comparingLong(DailyPoint::orders)).orElse(null);
            DailyPoint worst = daily.stream().min(Comparator.comparingLong(DailyPoint::orders)).orElse(null);
            if (best != null && worst != null && best.orders() > worst.orders() * 2) {
                suggestions.add("订单在 " + best.date().format(MD) + "（" + best.orders() + " 笔）与 "
                        + worst.date().format(MD) + "（" + worst.orders() + " 笔）之间波动较大，"
                        + "建议把营销活动与人力排班对齐到高峰日，平峰日主推到访打卡类低价商品。");
            }
        }
        if (suggestions.isEmpty()) {
            suggestions.add("本期各项指标平稳，保持现有供给与价格策略，继续按周复盘景区结构变化即可。");
        }

        return new Analysis(cur.label(), cur.text(), prev.label() + " " + prev.text(),
                curOrders.size(), scale(amount), avgTicket(amount, curOrders.size()), scale(commission),
                farmer, curOrders.size() == 0 ? 0 : round1(farmer * 100.0 / curOrders.size()),
                unpaid, refunded, curOrders.size() == 0 ? 0 : round1(refunded * 100.0 / curOrders.size()),
                prevOrders.size(), scale(prevAmount), ordersDelta, amountDelta,
                traffic, prevTraffic, trafficDelta, spotChanges, daily, findings, causes, suggestions);
    }

    /** 渲染成智能体回答用的文本（结论 → 原因 → 建议） */
    public String render(Analysis a) {
        StringBuilder sb = new StringBuilder();
        sb.append("【统计口径】").append(a.periodText()).append('\n');
        sb.append("【关键指标】订单 ").append(a.orders()).append(" 笔，成交额 ").append(money(a.amount()))
                .append(" 元，客单价 ").append(money(a.avgTicket())).append(" 元")
                .append("，平台佣金 ").append(money(a.commission())).append(" 元")
                .append("；助农订单 ").append(a.farmerOrders()).append(" 笔（占 ")
                .append(round1(a.farmerRatio())).append("%）\n");
        if (a.ordersDelta() != null) {
            sb.append("【环比").append(a.compareText().split(" ")[0]).append("】订单量")
                    .append(signed(a.ordersDelta())).append("，成交额")
                    .append(a.amountDelta() == null ? "—" : signed(a.amountDelta())).append('\n');
        }
        if (a.traffic() > 0) {
            sb.append("【客流对照】累计入园 ").append(a.traffic()).append(" 人次")
                    .append(a.trafficDelta() == null ? "" : "，环比" + signed(a.trafficDelta())).append('\n');
        }
        if (!a.spotChanges().isEmpty()) {
            sb.append("【景区结构】");
            for (int i = 0; i < Math.min(3, a.spotChanges().size()); i++) {
                SpotChange s = a.spotChanges().get(i);
                if (i > 0) {
                    sb.append("；");
                }
                sb.append(s.spotName()).append(' ').append(s.orders()).append(" 笔")
                        .append(s.deltaOrders() == 0 ? "" : "（较对比期" + (s.deltaOrders() > 0 ? "+" : "") + s.deltaOrders() + " 笔）");
            }
            sb.append('\n');
        }
        if (!a.daily().isEmpty()) {
            sb.append("【时间分布】");
            int from = Math.max(0, a.daily().size() - 5);
            for (int i = from; i < a.daily().size(); i++) {
                DailyPoint d = a.daily().get(i);
                sb.append(d.date().format(MD)).append(' ').append(d.orders()).append(" 笔");
                if (i < a.daily().size() - 1) {
                    sb.append("、");
                }
            }
            sb.append('\n');
        }
        if (!a.findings().isEmpty()) {
            sb.append("【发现的问题】").append(String.join(" ", a.findings())).append('\n');
        }
        if (!a.causes().isEmpty()) {
            sb.append("【原因分析】").append(String.join(" ", a.causes())).append('\n');
        }
        if (!a.suggestions().isEmpty()) {
            sb.append("【建议措施】");
            for (int i = 0; i < a.suggestions().size(); i++) {
                sb.append(i + 1).append("）").append(a.suggestions().get(i));
                if (i < a.suggestions().size() - 1) {
                    sb.append(' ');
                }
            }
        }
        return sb.toString().trim();
    }

    /* ===================== 取数与计算 ===================== */

    private List<BizOrder> ordersIn(Window w, Long spotIdFilter) {
        return orderMapper.selectList(Wrappers.<BizOrder>lambdaQuery()
                .ge(BizOrder::getCreatedAt, w.fromTs())
                .lt(BizOrder::getCreatedAt, w.toTs())
                .eq(spotIdFilter != null, BizOrder::getSpotId, spotIdFilter)
                .orderByAsc(BizOrder::getCreatedAt));
    }

    private Map<Long, String> spotNameMap() {
        Map<Long, String> map = new HashMap<>();
        for (ScenicSpot spot : spotMapper.selectList(Wrappers.<ScenicSpot>lambdaQuery())) {
            map.put(spot.getId(), spot.getSpotName());
        }
        return map;
    }

    private long trafficIn(Window w, Long spotIdFilter) {
        Integer v = spotIdFilter == null
                ? flowStatMapper.sumInCountBetween(w.from(), w.to())
                : flowStatMapper.sumInCountForSpot(spotIdFilter, w.from(), w.to());
        return v == null ? 0 : v;
    }

    private Map<Long, Long> trafficBySpot(Window w) {
        Map<Long, Long> map = new HashMap<>();
        List<Map<String, Object>> rows = flowStatMapper.sumInCountBySpot(w.from(), w.to());
        for (Map<String, Object> row : rows) {
            Object id = row.get("SPOT_ID") == null ? row.get("spot_id") : row.get("SPOT_ID");
            Object cnt = row.get("CNT") == null ? row.get("cnt") : row.get("CNT");
            if (id != null && cnt != null) {
                map.put(((Number) id).longValue(), ((Number) cnt).longValue());
            }
        }
        return map;
    }

    private List<SpotChange> spotChanges(List<BizOrder> cur, List<BizOrder> prev,
                                         Map<Long, String> names) {
        Map<Long, long[]> counts = new HashMap<>();
        Map<Long, BigDecimal> amounts = new HashMap<>();
        for (BizOrder o : cur) {
            if (o.getSpotId() == null) {
                continue;
            }
            counts.computeIfAbsent(o.getSpotId(), k -> new long[2])[0]++;
            amounts.merge(o.getSpotId(), nz(o.getPayAmount()), BigDecimal::add);
        }
        for (BizOrder o : prev) {
            if (o.getSpotId() == null) {
                continue;
            }
            counts.computeIfAbsent(o.getSpotId(), k -> new long[2])[1]++;
        }
        List<SpotChange> list = new ArrayList<>();
        for (Map.Entry<Long, long[]> e : counts.entrySet()) {
            long c = e.getValue()[0];
            long p = e.getValue()[1];
            list.add(new SpotChange(names.getOrDefault(e.getKey(), "景区 " + e.getKey()),
                    c, scale(amounts.getOrDefault(e.getKey(), BigDecimal.ZERO)), p, c - p, pct(c, p)));
        }
        // 变化最大（绝对值）的排前面，纯增量为 0 时按订单量排序
        list.sort(Comparator.comparingLong((SpotChange s) -> Math.abs(s.deltaOrders())).reversed()
                .thenComparing(Comparator.comparingLong(SpotChange::orders).reversed()));
        return list;
    }

    private List<DailyPoint> dailyPoints(List<BizOrder> orders) {
        Map<LocalDate, long[]> counts = new LinkedHashMap<>();
        Map<LocalDate, BigDecimal> amounts = new LinkedHashMap<>();
        for (BizOrder o : orders) {
            LocalDate d = o.getCreatedAt() == null ? null : o.getCreatedAt().toLocalDate();
            if (d == null) {
                continue;
            }
            counts.computeIfAbsent(d, k -> new long[1])[0]++;
            amounts.merge(d, nz(o.getPayAmount()), BigDecimal::add);
        }
        List<DailyPoint> list = new ArrayList<>();
        counts.forEach((d, v) -> list.add(new DailyPoint(d, v[0], scale(amounts.getOrDefault(d, BigDecimal.ZERO)))));
        list.sort(Comparator.comparing(DailyPoint::date));
        return list;
    }

    private Long topSpotId(List<BizOrder> orders, Map<Long, String> names, String spotName) {
        for (BizOrder o : orders) {
            if (o.getSpotId() != null && spotName.equals(names.get(o.getSpotId()))) {
                return o.getSpotId();
            }
        }
        return null;
    }

    private static boolean isFarmer(BizOrder o) {
        return o.getHasFarmerItem() != null && o.getHasFarmerItem() == 1;
    }

    private static BigDecimal nz(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    private static BigDecimal sumAmount(List<BizOrder> orders) {
        return orders.stream().filter(o -> o.getPayStatus() != null && o.getPayStatus() == 1)
                .map(o -> nz(o.getPayAmount())).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal sumCommission(List<BizOrder> orders) {
        return orders.stream().filter(o -> o.getPayStatus() != null && o.getPayStatus() == 1)
                .map(o -> nz(o.getCommissionAmount())).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal avgTicket(BigDecimal amount, long orders) {
        return orders == 0 ? BigDecimal.ZERO
                : amount.divide(BigDecimal.valueOf(orders), 2, RoundingMode.HALF_UP);
    }

    private static BigDecimal scale(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v.setScale(2, RoundingMode.HALF_UP);
    }

    private static double round1(double v) {
        return Math.round(v * 10) / 10.0;
    }

    private static Double pct(long cur, long prev) {
        return prev <= 0 ? null : round1((cur - prev) * 100.0 / prev);
    }

    private static Double pct(BigDecimal cur, BigDecimal prev) {
        return prev == null || prev.signum() <= 0 ? null
                : round1(cur.subtract(prev).doubleValue() * 100.0 / prev.doubleValue());
    }

    private static String signed(Double v) {
        if (v == null) {
            return "—";
        }
        return (v >= 0 ? "+" : "") + round1(v) + "%";
    }

    private static String money(BigDecimal v) {
        return (v == null ? BigDecimal.ZERO : v).setScale(2, RoundingMode.HALF_UP).toPlainString();
    }
}
